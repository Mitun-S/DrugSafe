"""The recall server. Shops send the listed batches they hold, suppliers take them back, an inspector sees how far it is.
Every answer that is an error has the same form (RFC 9457) and never says whether someone else's data exists."""
import asyncio
import base64
import binascii
import hashlib
import json
import logging
import os
import re
import secrets
import threading
import time
import uuid
from collections import OrderedDict
from contextlib import asynccontextmanager
from datetime import UTC, datetime
from functools import cache
from typing import Annotated, Literal

import psycopg
from anyio import to_thread
from fastapi import APIRouter, Body, Depends, FastAPI, Path, Query, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import FileResponse, JSONResponse, Response, StreamingResponse
from fastapi.security import APIKeyHeader
from fastapi.staticfiles import StaticFiles
from nacl.exceptions import BadSignatureError
from nacl.signing import VerifyKey
from psycopg.types.json import Jsonb
from psycopg_pool import PoolClosed, PoolTimeout
from pydantic import BaseModel, ConfigDict, Field
from pydantic_core import to_json
from starlette.exceptions import HTTPException

from cloud import db as store
from cloud import rules

ROOT = store.HERE.parent
MOST, PER_MINUTE, WRONG_KEYS, STREAMS = 6_000_000, 300, 20, 200
log = logging.getLogger("drugsafe")


class Problem(Exception):
    def __init__(self, status: int, title: str, detail: str = ""):
        self.status, self.title, self.detail = status, title, detail


def problem(request: Request, status: int, title: str, detail: str = "", **headers) -> JSONResponse:
    return JSONResponse(dict(type="about:blank", title=title, status=status, detail=detail, request_id=getattr(request.state, "id", "")), status, media_type="application/problem+json", headers=headers)


class Strict(BaseModel):
    model_config = ConfigDict(extra="forbid")


class ListIn(Strict):
    data: Annotated[str, Field(max_length=MOST, description="The exact signed file, as base64")]
    sig: Annotated[str, Field(pattern=r"^[0-9a-f]{128}$")]


class DecisionIn(Strict):
    decision: Literal["confirmed", "rejected"]


class StepIn(Strict):
    step: Literal["aside", "returned", "destroyed"]
    quantity: Annotated[int, Field(ge=1, le=1_000_000)]


class NoteIn(Strict):
    text: Annotated[str, Field(min_length=1, max_length=4000)]


def fingerprint(key: str) -> str:
    return hashlib.sha256(key.encode("utf8", "replace")).hexdigest()  # keys are 32 random bytes, so a slow hash adds nothing


def add_org(c, name: str, role: str, place: str = "", made_up: bool = False) -> str:
    """The key is shown once and never stored."""
    key = "ds_" + secrets.token_urlsafe(32)
    c.execute("insert into org(name, role, place, made_up, key_hash) values (%s, %s, %s, %s, %s)", (name, role, place, made_up, fingerprint(key)))
    store.write_log(c, "server", "key made", name=name, role=role)
    return key


@cache
def public_key() -> VerifyKey:
    """The same key as in the app."""
    source = (ROOT / "brain/src/main/kotlin/drugsafe/brain/Lists.kt").read_text(encoding="utf8")
    return VerifyKey(bytes.fromhex(re.search(r'PUBLIC_KEY = "([0-9a-f]{64})"', source)[1]))


def ingest(c, raw: bytes, sig: str, who: str) -> dict:
    """Take a sealed list. The same list twice changes nothing, and a month cannot be replaced by another file."""
    try:
        public_key().verify(raw, bytes.fromhex(sig))
    except (BadSignatureError, ValueError):
        raise Problem(422, "The seal is wrong", "This list was changed, or was not made by us.") from None
    body, digest = json.loads(raw), hashlib.sha256(raw).hexdigest()
    c.execute("select pg_advisory_xact_lock(724002)")
    old = c.execute("select sha256 from list where month = %s", (body["month"],)).fetchone()
    if old:
        if old["sha256"] != digest:
            raise Problem(409, "This month is there already", "Another file with the same month was loaded before.")
        return dict(month=body["month"], rows=len(body["rows"]), new=False)
    rows = [dict(zip(body["cols"], r)) for r in body["rows"]]
    with c.cursor() as cur:
        cur.executemany("""insert into alert values (%(id)s, %(batch)s, %(fold)s, %(product)s, %(brand)s, %(maker)s, %(exp)s, %(reason)s, %(months)s, %(state)s)
                           on conflict (id) do update set months = (select array_agg(distinct m order by m) from unnest(alert.months || excluded.months) m)""", [r | dict(fold=rules.fold(r["batch"])) for r in rows])
    c.execute("insert into list(month, sha256, sig, rows) values (%s, %s, %s, %s)", (body["month"], digest, sig, len(rows)))
    store.write_log(c, who, "list added", month=body["month"], sha256=digest, rows=len(rows))
    return dict(month=body["month"], rows=len(rows), new=True)


class Limit:
    """So many requests a minute for each key or address. Counted in memory, so for each server process by itself."""
    def __init__(self):
        self.seen, self.lock = OrderedDict(), threading.Lock()

    def wait(self, who: str, most: int, cost: int = 1) -> int:
        with self.lock:
            t = time.monotonic()
            left, last = self.seen.pop(who, (float(most), t))
            left = min(most, left + (t - last) * most / 60)
            self.seen[who] = (left - cost if left >= cost else left, t)
            if len(self.seen) > 10_000:
                self.seen.popitem(last=False)
            return 0 if left >= max(cost, 1) else int((1 - left) * 60 / most) + 1


class Guard:
    """Around every request: size, request id, one line in the server's own log (never keys or contents), safe headers."""
    HEADERS = [(b"x-content-type-options", b"nosniff"), (b"referrer-policy", b"no-referrer"), (b"x-frame-options", b"DENY"), (b"cross-origin-opener-policy", b"same-origin"), (b"cross-origin-resource-policy", b"same-origin"),
               (b"content-security-policy", b"default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; font-src 'self'; img-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'")]

    def __init__(self, app):
        self.app = app

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http":
            return await self.app(scope, receive, send)
        rid, t, size, status = uuid.uuid4().hex[:12], time.perf_counter(), 0, 0
        scope.setdefault("state", {})["id"] = rid

        async def bounded():
            nonlocal size
            m = await receive()
            size += len(m.get("body", b""))
            if size > MOST:
                raise HTTPException(413, "Too large")
            return m

        async def out(m):
            nonlocal status
            if m["type"] == "http.response.start":
                status = m["status"]
                m["headers"] = [*m["headers"], *self.HEADERS, (b"x-request-id", rid.encode())] + ([(b"cache-control", b"no-store")] if scope["path"].startswith("/api") else [])
            await send(m)
        try:
            await self.app(scope, bounded, out)
        except Exception:
            log.exception(json.dumps(dict(id=rid, error=True)))
            if not status:
                await problem(Request(scope), 500, "The server failed", "Nothing was saved. Try again.")(scope, receive, out)
        log.info(json.dumps(dict(id=rid, method=scope["method"], path=getattr(scope.get("route"), "path", "?"), status=status, ms=round((time.perf_counter() - t) * 1000, 1))))


class Hub:
    """Hears from PostgreSQL that something was saved, and wakes the boards that may see it. It carries no data, only "look again"."""
    def __init__(self, url: str):
        self.url, self.boards, self.stop = url, {}, False

    def start(self):
        self.loop = asyncio.get_running_loop()
        threading.Thread(target=self.listen, daemon=True, name="changes").start()

    def listen(self):
        while not self.stop:
            try:
                with psycopg.connect(self.url, autocommit=True, connect_timeout=5) as c:
                    c.execute("listen changed")
                    self.loop.call_soon_threadsafe(self.wake, None)  # something may have been missed
                    while not self.stop:
                        for n in c.notifies(timeout=2):
                            self.loop.call_soon_threadsafe(self.wake, json.loads(n.payload))
            except psycopg.Error:
                time.sleep(1)
            except RuntimeError:
                return  # the server is closing

    def wake(self, what):
        for q, org in self.boards.values():
            if (what is None or org["role"] == "inspector" or org["id"] in (what["shop"], what["supplier"])) and q.empty():
                q.put_nowait(1)


ERRORS = {c: {"description": d, "content": {"application/problem+json": {"schema": {"type": "object"}}}} for c, d in
          {400: "Not readable", 401: "No key, or a wrong one", 403: "The key is for another job", 404: "Not found", 409: "Conflict", 413: "Too large", 422: "Not valid", 429: "Too many requests", 503: "The database does not answer"}.items()}
Id = Annotated[int, Path(ge=1, le=2**31 - 1)]
Alert = Annotated[str, Path(pattern=r"^[0-9a-f]{4,32}$")]

VIEW = """select m.alert, m.stock, m.answer, m.evidence, m.state, m.found, s.shop as shop_id, s.supplier as supplier_id, o.name as shop, o.place, o.made_up, coalesce(p.name, s.supplier_name) as supplier, s.name, s.batch, s.exp, s.maker, s.held,
  json_build_object('batch', a.batch, 'product', a.product, 'brand', a.brand, 'maker', a.maker, 'exp', a.exp, 'reason', a.reason, 'months', a.months) as listed, d.decision, w.name as decided_by,
  (select coalesce(json_object_agg(f.step, json_build_object('quantity', f.quantity, 'at', f.at, 'who', f2.name)), '{}') from finding f join org f2 on f2.id = f.who where f.alert = m.alert and f.stock = m.stock) as steps
  from match m join stock s on s.id = m.stock join org o on o.id = s.shop left join org p on p.id = s.supplier join alert a on a.id = m.alert
  left join decision d on d.alert = m.alert and d.stock = m.stock left join org w on w.id = d.who """


def direct(body: dict) -> Response:
    """The two answers every board asks for all the time, written without the slow detour through the framework."""
    return Response(to_json(body), media_type="application/json")


def seen_by(who: dict) -> tuple[str, dict]:
    """What a key may see. A supplier sees only confirmed lines that name them."""
    return {"inspector": ("true", {}), "shop": ("s.shop = %(me)s", dict(me=who["id"])), "supplier": ("s.supplier = %(me)s and m.state = 'confirmed'", dict(me=who["id"]))}[who["role"]]


def show(r: dict, now: datetime) -> dict:
    steps = {k: v | dict(at=datetime.fromisoformat(v["at"])) for k, v in r["steps"].items()}
    return {k: v for k, v in r.items() if k not in ("shop_id", "supplier_id")} | dict(steps=steps, clock=rules.clock(r["found"], steps, now) if r["state"] == "confirmed" else None)


def make_app(url: str = store.URL, per_minute: int = PER_MINUTE) -> FastAPI:
    pool, limit, hub, lists = store.connect(url), Limit(), Hub(url), {}
    read, building = store.readers(url), threading.Lock()

    def tie():
        while not hub.stop:
            time.sleep(.1)
            try:
                with pool.connection() as c:
                    store.tie_log(c)
            except (psycopg.Error, PoolTimeout, PoolClosed):
                time.sleep(1)  # the lines are saved; they are tied when the database answers again

    @asynccontextmanager
    async def life(_):
        with read.connection() as c:
            newest(c)  # before the first person comes
        hub.start()
        to_thread.current_default_thread_limiter().total_tokens = 80
        threading.Thread(target=tie, daemon=True, name="log").start()
        yield
        hub.stop = True
        pool.close()
        read.close()

    app = FastAPI(title="DrugSafe-Link recall server", version="7", docs_url=None, redoc_url=None, openapi_url="/api/openapi.json", lifespan=life)
    api = APIRouter(prefix="/api", responses=ERRORS)
    header = APIKeyHeader(name="X-Key", auto_error=False)

    def role(*allowed):
        def f(request: Request, key: Annotated[str | None, Depends(header)]) -> dict:
            address = request.client.host if request.client else "?"
            if w := limit.wait("wrong " + address, WRONG_KEYS, 0):
                raise Problem(429, "Too many wrong keys", f"Wait {w} seconds.")
            with read.connection() as c:
                who = c.execute("select id, name, role, place, made_up from org where key_hash = %s and active", (fingerprint(key or ""),)).fetchone()
            if not who:
                limit.wait("wrong " + address, WRONG_KEYS)
                raise Problem(401, "The key is not right")
            if w := limit.wait(f"key {who['id']}", per_minute):
                raise Problem(429, "Too many requests", f"Wait {w} seconds.")
            if who["role"] not in allowed:
                raise Problem(403, "This key is for another job")
            return who
        return Depends(f)

    def one(c, who: dict, alert: str, stock: int, lock: bool = False) -> dict:
        may, args = seen_by(who)
        r = c.execute(VIEW + f"where m.alert = %(a)s and m.stock = %(s)s and {may}" + (" for update of m" if lock else ""), dict(a=alert, s=stock, **args)).fetchone()  # nosec B608: [may] is one of three fixed texts
        if not r:
            raise Problem(404, "Not found")  # the same words for "not yours", so nobody can count what others have
        return r

    def newest(c) -> rules.Lists:
        """The lists stay in memory until another month is loaded. Built by one, while others wait for it."""
        months = tuple(r["month"] for r in c.execute("select month from list order by month"))
        if lists.get("months") != months:
            with building:
                if lists.get("months") != months:
                    book = rules.Lists(c.execute("select id, batch, fold, product, brand, maker, exp, reason, months from alert").fetchall())
                    lists.update(all=book, known={w for rows in book.exact.values() for r in rows for w in rules.words(r["brand"] or r["product"])}, months=months)
        return lists["all"]

    @api.post("/alerts/ingest")
    def alerts_ingest(body: ListIn, who: Annotated[dict, role("lists")]) -> dict:
        """Load a sealed monthly list."""
        try:
            raw = base64.b64decode(body.data, validate=True)
        except (binascii.Error, ValueError):
            raise Problem(422, "The list is not readable", "Send the exact file as base64.") from None
        with pool.connection() as c:
            return ingest(c, raw, body.sig, who["name"])

    @api.post("/stock/upload")
    def stock_upload(file: Annotated[bytes, Body(media_type="text/csv", min_length=1, max_length=rules.BYTES)], who: Annotated[dict, role("shop")]) -> dict:
        """A shop's stock file. Only lines that touch a listed batch are kept, all others are counted and forgotten. Safe to send again."""
        try:
            items = rules.read_stock(file)
        except rules.Bad as e:
            raise Problem(422, "The file cannot be used", str(e)) from None
        with pool.connection() as c:
            book = newest(c)
            hits = [(i, *h) for i in items if (h := book.check(i))]
            suppliers = {r["name"].lower(): r["id"] for r in c.execute("select id, name from org where role = 'supplier' and active")}
            c.execute("select pg_advisory_xact_lock(724003, %s)", (who["id"],))
            new, changed, told = 0, 0, set()
            for i, answer, row, evidence in hits:
                supplier = suppliers.get(i["supplier"].lower())
                old = c.execute("select id, held, exists(select from finding f where f.stock = stock.id) as begun from stock where (shop, batch, exp, name, supplier_name) = (%s, %s, %s, %s, %s)",
                                (who["id"], i["batch"], i["exp"], i["name"], i["supplier"])).fetchone()
                if old and old["held"] != i["held"] and not old["begun"]:  # once packs are set aside, the number they are counted against stays
                    c.execute("update stock set held = %s where id = %s", (i["held"], old["id"]))
                    changed += 1
                    told.add(supplier if answer == "MATCH" else None)
                s = old["id"] if old else c.execute("insert into stock(shop, supplier, supplier_name, name, batch, exp, maker, held) values (%s, %s, %s, %s, %s, %s, %s, %s) returning id",
                                                    (who["id"], supplier, i["supplier"], i["name"], i["batch"], i["exp"], i["maker"], i["held"])).fetchone()["id"]
                if c.execute("insert into match(alert, stock, answer, evidence, state) values (%s, %s, %s, %s, %s) on conflict do nothing", (row["id"], s, answer, Jsonb(evidence), "confirmed" if answer == "MATCH" else "review")).rowcount:
                    new += 1
                    told.add(supplier if answer == "MATCH" else None)
            count = dict(lines=len(items), match=sum(h[1] == "MATCH" for h in hits), near=sum(h[1] == "NEAR" for h in hits), new=new, changed=changed)
            if new or changed:
                for supplier in told or {None}:
                    store.write_log(c, who["name"], "stock checked", shop=who["id"], supplier=supplier, **count)
            return count | dict(month=lists["months"][-1] if lists["months"] else None)

    @api.get("/matches")
    def matches(who: Annotated[dict, role("shop", "supplier", "inspector")], state: Literal["review", "confirmed", "rejected"] = "review",
                after: Annotated[int, Query(ge=0, le=2**31 - 1)] = 0, limit: Annotated[int, Query(ge=1, le=200)] = 100) -> Response:
        may, args = seen_by(who)
        with read.connection() as c:
            got = c.execute(VIEW + f"where m.state = %(state)s and m.stock > %(after)s and {may} order by m.stock limit %(most)s", dict(state=state, after=after, most=limit, **args)).fetchall()  # nosec B608
        now = datetime.now(UTC)
        return direct(dict(items=[show(r, now) for r in got], next=got[-1]["stock"] if len(got) == limit else None))

    @api.post("/matches/{alert}/{stock}/decision")
    def decide(alert: Alert, stock: Id, body: DecisionIn, who: Annotated[dict, role("shop", "inspector")]) -> dict:
        """A person says whether a doubtful line is the listed batch."""
        with pool.connection() as c:
            m = one(c, who, alert, stock, lock=True)
            if m["state"] != body.decision:
                if m["state"] != "review":
                    raise Problem(409, "Already decided", f"This line is {m['state']}.")
                c.execute("update match set state = %s where alert = %s and stock = %s", (body.decision, alert, stock))
                c.execute("insert into decision(alert, stock, who, decision) values (%s, %s, %s, %s)", (alert, stock, who["id"], body.decision))
                store.write_log(c, who["name"], body.decision, shop=m["shop_id"], supplier=m["supplier_id"], alert=alert, stock=stock)
            return show(one(c, who, alert, stock), datetime.now(UTC))

    @api.post("/matches/{alert}/{stock}/step")
    def step(alert: Alert, stock: Id, body: StepIn, who: Annotated[dict, role("shop", "supplier")]) -> dict:
        """The shop sets the packs aside. The supplier says that they came back, and that they were destroyed. Nobody can report another's step."""
        if (body.step == "aside") != (who["role"] == "shop"):
            raise Problem(403, "This step is for another job")
        with pool.connection() as c:
            m = one(c, who, alert, stock, lock=True)
            if m["state"] != "confirmed":
                raise Problem(409, "Not confirmed yet", "A person must confirm the batch first.")
            if old := m["steps"].get(body.step):
                if old["quantity"] != body.quantity:
                    raise Problem(409, "Already reported", f"{old['quantity']} packs were reported before.")
                return show(m, datetime.now(UTC))
            at = rules.ORDER.index(body.step)
            before = m["steps"].get(rules.ORDER[at - 1], {}).get("quantity") if at else m["held"]
            if before is None:
                raise Problem(409, "Too early", f"The step before it is missing: {rules.ORDER[at - 1]}.")
            if body.quantity > before:
                raise Problem(409, "Too many", f"At most {before} packs.")
            c.execute("insert into finding(alert, stock, step, quantity, who) values (%s, %s, %s, %s, %s)", (alert, stock, body.step, body.quantity, who["id"]))
            store.write_log(c, who["name"], body.step, shop=m["shop_id"], supplier=m["supplier_id"], alert=alert, stock=stock, quantity=body.quantity)
            return show(one(c, who, alert, stock), datetime.now(UTC))

    @api.get("/recall")
    def recall(who: Annotated[dict, role("inspector", "supplier", "shop")]) -> Response:
        """How far each recall is, counted from what shops and suppliers reported. Shops that did not report are not in here."""
        may, args = seen_by(who)
        with read.connection() as c:
            rows = c.execute(f"""with x as (select m.alert, s.shop, s.held, m.found, max(f.quantity) filter (where f.step = 'aside') as aside, max(f.quantity) filter (where f.step = 'returned') as returned, max(f.quantity) filter (where f.step = 'destroyed') as destroyed
                  from match m join stock s on s.id = m.stock left join finding f on f.alert = m.alert and f.stock = m.stock where m.state = 'confirmed' and {may} group by m.alert, m.stock, s.shop, s.held, m.found)
                select a.batch, a.product, a.brand, a.months[array_upper(a.months, 1)] as month, count(distinct shop)::int as shops, sum(held)::int as held, coalesce(sum(aside), 0)::int as aside, coalesce(sum(returned), 0)::int as returned,
                  coalesce(sum(destroyed), 0)::int as destroyed, count(*) filter (where (aside is null and now() > found + interval '24 hours') or (aside is not null and returned is null and now() > found + interval '72 hours'))::int as overdue
                from x join alert a on a.id = x.alert group by a.id order by overdue desc, sum(held) - coalesce(sum(destroyed), 0) desc, a.batch limit 200""", args).fetchall()  # nosec B608
            shops = c.execute(f"select count(distinct s.shop)::int as n from match m join stock s on s.id = m.stock where m.state = 'confirmed' and {may}", args).fetchone()["n"]  # nosec B608
        return direct(dict(batches=rows, total={k: sum(r[k] for r in rows) for k in ("held", "aside", "returned", "destroyed", "overdue")} | dict(shops=shops, batches=len(rows))))

    @api.get("/matches/{alert}/{stock}/note")
    def note(alert: Alert, stock: Id, who: Annotated[dict, role("shop", "inspector")]) -> dict:
        """A note to the supplier, filled from the database. The server sends nothing: a person reads it and sends it."""
        with read.connection() as c:
            m = one(c, who, alert, stock)
        if m["state"] != "confirmed":
            raise Problem(409, "Not confirmed yet", "A person must confirm the batch first.")
        return dict(text=rules.note(m))

    @api.post("/matches/{alert}/{stock}/note/check")
    def note_check(alert: Alert, stock: Id, body: NoteIn, who: Annotated[dict, role("shop", "inspector")]) -> dict:
        """Compares a changed note with the database before a person sends it."""
        with read.connection() as c:
            m = one(c, who, alert, stock)
            newest(c)
        wrong = rules.check_note(body.text, m, lists.get("known", set()))
        return dict(ok=not wrong, wrong=wrong)

    @api.get("/me")
    def me(who: Annotated[dict, role("shop", "supplier", "inspector", "lists")]) -> dict:
        return {k: who[k] for k in ("name", "role", "place", "made_up")}

    @api.get("/log/check")
    def log_check(who: Annotated[dict, role("inspector")]) -> dict:
        """Walks the whole log and says whether a line was changed."""
        with pool.connection() as c:
            return store.check_log(c)

    @api.get("/health")
    def health() -> dict:
        with read.connection() as c:
            return dict(status="ok", list=c.execute("select max(month) as m from list").fetchone()["m"])

    @api.get("/events", response_class=StreamingResponse)
    async def events(who: Annotated[dict, role("shop", "supplier", "inspector")]):
        """Says "changed" when there is something new for this key. The board then asks again."""
        if len(hub.boards) >= STREAMS:
            raise Problem(429, "Too many open boards", "Wait 30 seconds.")
        key, q = uuid.uuid4().hex, (asyncio.Queue(1), who)

        async def stream():
            hub.boards[key] = q
            try:
                yield "retry: 1000\ndata: ready\n\n"
                while not hub.stop:
                    try:
                        await asyncio.wait_for(q[0].get(), 15)
                        yield "data: changed\n\n"
                    except TimeoutError:
                        yield ": still here\n\n"
            finally:
                hub.boards.pop(key, None)
        return StreamingResponse(stream(), media_type="text/event-stream", headers={"X-Accel-Buffering": "no"})

    app.include_router(api)
    app.exception_handler(Problem)(lambda r, e: problem(r, e.status, e.title, e.detail, **({"Retry-After": "".join(c for c in e.detail if c.isdigit())} if e.status == 429 else {})))
    app.exception_handler(HTTPException)(lambda r, e: problem(r, e.status_code, str(e.detail), **(e.headers or {})))
    for busy in (PoolTimeout, psycopg.OperationalError):
        app.exception_handler(busy)(lambda r, e: problem(r, 503, "The database does not answer", "Nothing was saved. Try again."))

    @app.exception_handler(RequestValidationError)
    def invalid(r: Request, e: RequestValidationError):
        return problem(r, 422, "Not valid", "; ".join(f"{'.'.join(map(str, x['loc']))}: {x['msg']}" for x in e.errors()[:5]).encode("ascii", "replace").decode())
    if (page := store.HERE / "board/dist").exists():
        app.get("/", include_in_schema=False)(lambda: FileResponse(page / "index.html", headers={"Cache-Control": "no-cache"}))
        app.mount("/", StaticFiles(directory=page))
    app.add_middleware(Guard)
    app.state.pool, app.state.limit = pool, limit
    return app


def serve() -> FastAPI:
    logging.basicConfig(level=logging.INFO, format="%(message)s")
    return make_app(per_minute=int(os.environ.get("DS_PER_MINUTE", PER_MINUTE)))

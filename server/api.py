"""The recall server's address book. Rules live in services.py."""
import json
import logging
import time
import uuid
from collections import Counter, OrderedDict
from datetime import UTC, datetime
from typing import Annotated, Literal

from fastapi import APIRouter, Depends, FastAPI, Path, Query, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import FileResponse, JSONResponse, PlainTextResponse
from fastapi.security import APIKeyHeader
from fastapi.staticfiles import StaticFiles
from pydantic import AfterValidator, AwareDatetime, BaseModel, ConfigDict, Field
from sqlalchemy import func, select
from sqlalchemy.exc import IntegrityError
from starlette.exceptions import HTTPException

from server import audit_log, services
from server.db import ROOT, Database, Finding, Shop
from server.services import Problem

MAX_BODY, PER_MINUTE, BAD_KEYS = 8_000_000, 240, 20
log = logging.getLogger("drugsafe")


def plain(s: str) -> str:
    if not s.isprintable():
        raise ValueError("letters, digits and signs only")
    return s


def sane(t: datetime) -> datetime:
    if not 2019 <= t.year <= 2100:
        raise ValueError("a time between 2019 and 2100")
    return t.astimezone(UTC)


Text = Annotated[str, AfterValidator(plain)]
Time = Annotated[AwareDatetime, AfterValidator(sane)]


class Strict(BaseModel):
    model_config = ConfigDict(extra="forbid")


class Steps(Strict):
    aside: Time | None = None
    told: Time | None = None
    back: Time | None = None


class FindingIn(Strict):
    """One listed batch a shop holds. Nothing else about the shop's stock is sent."""
    client_id: Annotated[str, Field(pattern=r"^[A-Za-z0-9_-]{1,40}$")]
    row_id: Annotated[str, Field(pattern=r"^[0-9a-f]{4,32}$")]
    batch: Annotated[Text, Field(min_length=1, max_length=40)]
    exp: Annotated[str, Field(pattern=r"^(20\d\d-(0[1-9]|1[0-2]))?$")] = ""
    answer: Literal["MATCH", "NEAR"]
    found_at: Time
    held: Annotated[int, Field(ge=0, le=1_000_000)] | None = None
    supplier: Annotated[Text, Field(max_length=80)] = ""
    steps: Steps = Steps()
    gone: bool = False


class StockIn(Strict):
    findings: Annotated[list[FindingIn], Field(min_length=1, max_length=200)]


class ListIn(Strict):
    data: Annotated[str, Field(max_length=MAX_BODY, description="The exact signed file, as base64")]
    sig: Annotated[str, Field(pattern=r"^[0-9a-f]{128}$")]


class DecisionIn(Strict):
    decision: Literal["confirmed", "rejected"]


class ProblemOut(BaseModel):
    type: str
    title: str
    status: int
    detail: str
    request_id: str


class Taken(BaseModel):
    client_id: str
    result: Literal["new", "updated", "same", "nothing", "unknown_row"]
    status: str | None


class StockOut(BaseModel):
    findings: list[Taken]


class Listed(BaseModel):
    id: str
    batch: str
    product: str
    maker: str
    exp: str
    reason: str
    months: list[str]


class ClockOut(BaseModel):
    stage: Literal["stop", "back", "done"]
    due: datetime | None
    late: list[str]
    overdue: bool


class Case(BaseModel):
    id: int
    client_id: str
    shop: str
    place: str
    made_up: bool
    status: str
    answer: str
    batch: str
    exp: str
    held: int | None
    supplier: str
    listed: Listed
    found_at: datetime
    received_at: datetime
    decided_by: str
    steps: dict[str, datetime | None]
    clock: ClockOut


class Page(BaseModel):
    items: list[Case]
    next: int | None


def problem(request: Request, status: int, title: str, detail: str = "", **headers) -> JSONResponse:
    body = dict(type="about:blank", title=title, status=status, detail=detail, request_id=getattr(request.state, "id", ""))
    return JSONResponse(body, status, media_type="application/problem+json", headers=headers)


class Limit:
    """So many requests a minute for each key or address. In memory, so it counts for one server process."""
    def __init__(self):
        self.seen: OrderedDict[str, tuple[float, float]] = OrderedDict()

    def wait(self, who: str, most: int, cost: int = 1) -> int:
        t = time.monotonic()
        left, last = self.seen.pop(who, (float(most), t))
        left = min(most, left + (t - last) * most / 60)
        self.seen[who] = (left - cost if left >= cost else left, t)
        if len(self.seen) > 10_000:
            self.seen.popitem(last=False)
        return 0 if left >= max(cost, 1) else int((1 - left) * 60 / most) + 1


class Guard:
    """Runs around every request: size limit, request id, one log line, counts and safe headers."""
    HEADERS = {b"x-content-type-options": b"nosniff", b"referrer-policy": b"no-referrer", b"x-frame-options": b"DENY",
               b"cross-origin-opener-policy": b"same-origin", b"cross-origin-embedder-policy": b"require-corp"}

    def __init__(self, app, counts):
        self.app, self.counts = app, counts

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http":
            return await self.app(scope, receive, send)
        rid, t, size, status = uuid.uuid4().hex[:12], time.perf_counter(), 0, 500
        scope.setdefault("state", {})["id"] = rid

        async def bounded():
            nonlocal size
            m = await receive()
            size += len(m.get("body", b""))
            if size > MAX_BODY:
                raise HTTPException(413, "Too large")
            return m

        async def out(m):
            nonlocal status
            if m["type"] == "http.response.start":
                status = m["status"]
                m["headers"] = [*m["headers"], *self.HEADERS.items(), (b"x-request-id", rid.encode())]
                if scope["path"].startswith("/api"):
                    m["headers"].append((b"cache-control", b"no-store"))
            await send(m)
        length = dict(scope["headers"]).get(b"content-length", b"0")
        try:
            if length.isdigit() and int(length) > MAX_BODY:
                await problem(Request(scope), 413, "Too large", f"At most {MAX_BODY // 1_000_000} MB.")(scope, receive, out)
            else:
                await self.app(scope, bounded, out)
        except Exception:
            log.exception(json.dumps(dict(id=rid, error=True)))
            await problem(Request(scope), 500, "The server failed", "Nothing was saved. Try again.")(scope, receive, out)
        ms = (time.perf_counter() - t) * 1000
        route = getattr(scope.get("route"), "path", None) or ("/api" if scope["path"].startswith("/api") else "app")
        self.counts.add(scope["method"], route, status, ms)
        if route != "app":
            log.info(json.dumps(dict(id=rid, method=scope["method"], route=route, status=status, ms=round(ms, 1))))  # never keys or bodies


class Counts:
    STEPS = (10, 25, 50, 100, 200, 500, 1000, 5000)

    def __init__(self):
        self.requests, self.times, self.sum = Counter(), Counter(), 0.0

    def add(self, method, route, status, ms):
        self.requests[(method, route, status)] += 1
        self.sum += ms
        for s in self.STEPS:
            self.times[s] += ms <= s

    def text(self, cases: dict) -> str:
        n = sum(self.requests.values())
        return "\n".join(["# TYPE drugsafe_requests_total counter", *(f'drugsafe_requests_total{{method="{m}",route="{r}",status="{s}"}} {v}' for (m, r, s), v in sorted(self.requests.items())),
                          "# TYPE drugsafe_request_ms histogram", *(f'drugsafe_request_ms_bucket{{le="{s}"}} {self.times[s]}' for s in self.STEPS), f'drugsafe_request_ms_bucket{{le="+Inf"}} {n}',
                          f"drugsafe_request_ms_sum {self.sum:.1f}", f"drugsafe_request_ms_count {n}", "# TYPE drugsafe_findings gauge", *(f'drugsafe_findings{{status="{k}"}} {v}' for k, v in sorted(cases.items()))]) + "\n"


ERRORS = {c: {"model": ProblemOut, "description": d, "content": {"application/problem+json": {"schema": {"$ref": "#/components/schemas/ProblemOut"}}}}
          for c, d in {400: "Not readable", 401: "No key, or a wrong one", 403: "The key is for another job", 404: "Not found", 409: "Conflict", 413: "Too large", 422: "Not valid", 429: "Too many requests"}.items()}


def make_app(db: Database | None = None, per_minute: int = PER_MINUTE) -> FastAPI:
    db, counts, limit = db or Database(), Counts(), Limit()
    app = FastAPI(title="DrugSafe-Link recall server", version="1", docs_url="/api/docs", openapi_url="/api/openapi.json", redoc_url=None)
    api = APIRouter(prefix="/api", responses=ERRORS)
    header = APIKeyHeader(name="X-Key", auto_error=False)

    def role(*allowed):
        def f(request: Request, key: Annotated[str | None, Depends(header)]) -> Shop:
            address = request.client.host if request.client else "?"
            if w := limit.wait("bad " + address, BAD_KEYS, 0):
                raise Problem(429, "Too many wrong keys", f"Wait {w} seconds.")
            with db.read() as s:
                shop = s.scalar(select(Shop).where(Shop.key_hash == services.fingerprint(key or ""), Shop.active))
            if not shop:
                limit.wait("bad " + address, BAD_KEYS)
                raise Problem(401, "The key is not right")
            if w := limit.wait(f"key {shop.id}", per_minute):
                raise Problem(429, "Too many requests", f"Wait {w} seconds.")
            if shop.role not in allowed:
                raise Problem(403, "This key is for another job")
            return shop
        return f

    @api.post("/lists/ingest")
    def lists_ingest(body: ListIn, who: Annotated[Shop, Depends(role("lists"))]) -> dict[str, str | int | bool]:
        """Load a signed monthly list. Loading it again changes nothing."""
        with db.write.begin() as s:
            snap, new = services.ingest(s, services.decode(body.data), body.sig, who.name)
            return dict(month=snap.month, rows=snap.rows, sha256=snap.sha256, new=new)

    @api.post("/stock")
    def stock(body: StockIn, who: Annotated[Shop, Depends(role("shop"))]) -> StockOut:
        """A shop shares the listed batches it found, and how far each recall is. Safe to send again."""
        with db.write.begin() as s:
            return StockOut(findings=services.take(s, who, body.findings))

    @api.get("/matches")
    def matches(who: Annotated[Shop, Depends(role("shop", "inspector"))], status: Literal["review", "confirmed", "rejected", "withdrawn"] = "review",
                after: Annotated[int, Query(ge=0, le=2**31)] = 0, limit: Annotated[int, Query(ge=1, le=200)] = 100) -> Page:
        with db.read() as s:
            return Page(**services.find(s, who, status, after, limit))

    @api.post("/matches/{id}/decision")
    def decision(id: Annotated[int, Path(ge=1, le=2**31 - 1)], body: DecisionIn, who: Annotated[Shop, Depends(role("shop", "inspector"))]) -> Case:
        """A person says whether the pack is the listed batch."""
        with db.write.begin() as s:
            return Case(**services.view(services.decide(s, who, id, body.decision), services.now()))

    @api.get("/cases")
    def cases(who: Annotated[Shop, Depends(role("shop", "inspector"))], after: Annotated[int, Query(ge=0, le=2**31)] = 0, limit: Annotated[int, Query(ge=1, le=200)] = 100) -> Page:
        """Confirmed findings with their 24 and 72 hour clocks."""
        with db.read() as s:
            return Page(**services.find(s, who, "confirmed", after, limit))

    @api.get("/me")
    def me(who: Annotated[Shop, Depends(role("shop", "inspector", "lists"))]) -> dict[str, str | bool]:
        return dict(name=who.name, role=who.role, made_up=who.made_up)

    @api.get("/log/check")
    def log_check(who: Annotated[Shop, Depends(role("inspector"))]) -> dict[str, bool | int | str | None]:
        """Walks the whole log and says whether any line was changed."""
        with db.read() as s:
            return audit_log.check(s)

    @api.get("/health", responses={503: ERRORS[400] | {"description": "The database does not answer"}})
    def health() -> dict[str, str | None]:
        try:
            with db.read() as s:
                return dict(status="ok", list=services.newest(s))
        except Exception:
            raise Problem(503, "The database does not answer") from None

    @api.get("/metrics", response_class=PlainTextResponse)
    def metrics() -> str:
        with db.read() as s:
            return counts.text(dict(s.execute(select(Finding.status, func.count()).group_by(Finding.status)).all()))

    app.include_router(api)

    @app.get("/board", include_in_schema=False)
    def board():
        return FileResponse(ROOT / "server/board.html", headers={"Content-Security-Policy": "default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; font-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'", "Cache-Control": "no-cache"})

    @app.get("/board/font.woff2", include_in_schema=False)
    def board_font():
        if font := next((ROOT / "web/dist/assets").glob("catamaran-latin-wght*.woff2"), None):
            return FileResponse(font)
        raise Problem(404, "The app is not built")

    @app.get("/board/{name}", include_in_schema=False)
    def board_file(name: Literal["board.js", "board.css"]):
        return FileResponse(ROOT / "server" / name, headers={"Cache-Control": "no-cache"})

    app.exception_handler(Problem)(lambda r, e: problem(r, e.status, e.title, e.detail, **({"Retry-After": "".join(c for c in e.detail if c.isdigit())} if e.status == 429 else {})))
    app.exception_handler(HTTPException)(lambda r, e: problem(r, e.status_code, str(e.detail), **(e.headers or {})))
    app.exception_handler(IntegrityError)(lambda r, e: problem(r, 409, "Saved by another request at the same moment", "Send it again."))

    @app.exception_handler(RequestValidationError)
    def invalid(r: Request, e: RequestValidationError):
        return problem(r, 422, "Not valid", "; ".join(f"{'.'.join(map(str, x['loc']))}: {x['msg']}" for x in e.errors()[:5]).encode("ascii", "replace").decode())
    if (dist := ROOT / "web/dist").exists():  # the app and the server share one address, so no other site gets access
        app.mount("/", StaticFiles(directory=dist, html=True))
    app.add_middleware(Guard, counts=counts)
    app.state.db = db
    return app

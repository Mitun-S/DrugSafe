"""The server against a real PostgreSQL. DS_CLOUD_TEST names an empty database; it is emptied first."""
import base64
import json
import os
import random
import re
import threading
import time
from concurrent.futures import ThreadPoolExecutor
from datetime import UTC, datetime, timedelta

import psycopg
import pytest
from fastapi.testclient import TestClient

from cloud import app as server
from cloud import db as store
from cloud import rules

URL = os.environ.get("DS_CLOUD_TEST", "postgresql://postgres:local@127.0.0.1:5433/test")
LISTS = server.ROOT / "app/src/main/assets/lists"
HEAD = "Item Name,Batch No,Expiry,Qty,Mfr,Supplier\n"


@pytest.fixture(scope="module")
def world():
    with psycopg.connect(URL, autocommit=True) as c:
        c.execute("drop schema public cascade; create schema public")
    api = server.make_app(URL, per_minute=10**6)
    with api.state.pool.connection() as c:
        keys = {n: server.add_org(c, n, r) for n, r in (("one", "shop"), ("two", "shop"), ("Annai", "supplier"), ("Metro", "supplier"), ("insp", "inspector"), ("loader", "lists"))}
    with TestClient(api) as t:
        def call(who, method, path, status=200, **k):
            r = t.request(method, "/api" + path, headers={"X-Key": keys.get(who, who)} | k.pop("headers", {}), **k)
            assert r.status_code == status, r.text
            if status >= 400:
                assert r.headers["content-type"] == "application/problem+json" and {"title", "status", "request_id"} <= r.json().keys()
            return r.json()
        for f in json.loads((LISTS / "manifest.json").read_text())["files"]:
            body = dict(data=base64.b64encode((LISTS / f["file"]).read_bytes()).decode(), sig=f["sig"])
            assert call("loader", "POST", "/alerts/ingest", json=body)["new"] and not call("loader", "POST", "/alerts/ingest", json=body)["new"]
        call.keys, call.pool, call.client, call.limit = keys, api.state.pool, t, api.state.limit
        yield call


def send(call, who, *lines, status=200):
    return call(who, "POST", "/stock/upload", status, content=(HEAD + "\n".join(lines)).encode(), headers={"content-type": "text/csv"})


def find(call, who, state, batch):
    return next((m for m in call(who, "GET", f"/matches?state={state}&limit=200")["items"] if m["batch"] == batch), None)


COLDRIF = "Coldrif Syrup,SR-13,Apr-27,{},Sresan Pharmaceutical,{}"


def test_recall_from_file_to_destroyed_counted_by_hand(world):
    """Two shops hold 40 and 25 packs. 40 + 20 are set aside, 38 come back, 38 are destroyed."""
    a = send(world, "one", COLDRIF.format(40, "Annai"), "Paracetamol,QZX90817,05/2028,99,Bluehill,Annai")
    assert (a["lines"], a["match"], a["near"], a["new"]) == (2, 1, 0, 1)
    assert send(world, "one", COLDRIF.format(40, "Annai"))["new"] == 0, "the same file twice changes nothing"
    send(world, "two", COLDRIF.format(25, "Metro"))
    m, n = find(world, "one", "confirmed", "SR-13"), find(world, "two", "confirmed", "SR-13")
    path = lambda x: f"/matches/{x['alert']}/{x['stock']}/step"
    assert m["clock"]["next"] == "aside" and not m["clock"]["overdue"]
    world("Annai", "POST", path(m), 409, json=dict(step="returned", quantity=1))  # nothing is set aside yet
    world("one", "POST", path(m), 409, json=dict(step="aside", quantity=41))
    world("one", "POST", path(m), json=dict(step="aside", quantity=40))
    world("one", "POST", path(m), json=dict(step="aside", quantity=40))  # sent twice
    world("one", "POST", path(m), 409, json=dict(step="aside", quantity=39))
    world("two", "POST", path(n), json=dict(step="aside", quantity=20))
    world("one", "POST", path(m), 403, json=dict(step="returned", quantity=38))  # a shop cannot say it for the supplier
    world("Annai", "POST", path(m), json=dict(step="returned", quantity=38))
    done = world("Annai", "POST", path(m), json=dict(step="destroyed", quantity=38))
    assert done["clock"]["next"] is None
    r = world("insp", "GET", "/recall")
    assert r["batches"][0] | dict(batch="SR-13", shops=2, held=65, aside=60, returned=38, destroyed=38, overdue=0) == r["batches"][0]
    assert r["total"] == dict(held=65, aside=60, returned=38, destroyed=38, overdue=0, shops=2, batches=1)
    assert world("Metro", "GET", "/recall")["total"]["held"] == 25
    assert send(world, "one", COLDRIF.format(3, "Annai"))["changed"] == 0, "sold or set aside later: the count of the recall stays"
    assert world("insp", "GET", "/recall")["total"]["held"] == 65


def test_nobody_sees_what_is_not_theirs(world):
    m, n = find(world, "one", "confirmed", "SR-13"), find(world, "two", "confirmed", "SR-13")
    assert m and n and find(world, "Annai", "confirmed", "SR-13")["stock"] == m["stock"] and find(world, "Metro", "confirmed", "SR-13")["stock"] == n["stock"]
    for who, other in (("Annai", n), ("Metro", m), ("one", n), ("two", m)):
        step = "aside" if who in ("one", "two") else "returned"
        a = world(who, "POST", f"/matches/{other['alert']}/{other['stock']}/step", 404, json=dict(step=step, quantity=1))
        b = world(who, "POST", f"/matches/{other['alert']}/999999/step", 404, json=dict(step=step, quantity=1))
        assert {k: a[k] for k in ("title", "detail")} == {k: b[k] for k in ("title", "detail")}
    world("two", "GET", f"/matches/{m['alert']}/{m['stock']}/note", 404)
    for who, method, path in (("one", "GET", "/log/check"), ("Annai", "POST", "/alerts/ingest"), ("insp", "POST", "/stock/upload"), ("loader", "GET", "/matches")):
        world(who, method, path, 403, **({} if method == "GET" else dict(json=dict(data="", sig="0" * 128)) if "ingest" in path else dict(content=b"x", headers={"content-type": "text/csv"})))
    world("ds_wrong", "GET", "/matches", 401)


def test_a_person_decides_a_doubtful_line(world):
    send(world, "one", "Coldrif Syrup,SR-I3,,7,Sresan,Annai", "Defcort 6,13240335A,05/2027,3,Macleods,Annai")
    m = find(world, "one", "review", "13240335A")
    assert m["evidence"] == dict(batch="one letter", exp="same", name="same", maker="same") and m["listed"]["batch"] == "13240334A" and m["answer"] == "NEAR"
    assert find(world, "Annai", "review", "13240335A") is None, "a supplier hears nothing before a person has decided"
    path = f"/matches/{m['alert']}/{m['stock']}"
    world("one", "POST", path + "/step", 409, json=dict(step="aside", quantity=3))
    world("one", "GET", path + "/note", 409)
    assert world("insp", "POST", path + "/decision", json=dict(decision="rejected"))["decided_by"] == "insp"
    world("insp", "POST", path + "/decision", json=dict(decision="rejected"))
    world("one", "POST", path + "/decision", 409, json=dict(decision="confirmed"))
    send(world, "one", "Defcort 6,13240335A,05/2027,3,Macleods,Annai")
    assert find(world, "one", "rejected", "13240335A"), "the same file again does not ask again"


def test_only_lines_that_touch_a_listed_batch_are_kept(world):
    send(world, "two", *(f"Secretol {i},ZZQ{7000000 + i * 37},05/2028,5,Nobody,Metro" for i in range(50)), COLDRIF.format(25, "Metro"))
    with world.pool.connection() as c:
        assert c.execute("select count(*) as n from stock where name like 'Secretol%'").fetchone()["n"] == 0


def test_one_shared_ingredient_is_not_the_same_medicine():
    row = dict(id="a", batch="MX1207", fold=rules.fold("MX1207"), product="Aceclofenac, Paracetamol and Serratiopeptidase Tablets", brand="Zerodol", maker="Bluehill Remedies", exp="2027-05")
    book = rules.Lists([row])
    line = lambda name: book.check(dict(name=name, batch="MX1207", exp="2027-05", maker=""))
    assert line("Paracetamol 500")[0] == "NEAR" and line("Aceclofenac + Paracetamol")[0] == "MATCH" and line("ZERODOL SP")[0] == "MATCH"


def test_the_same_answers_as_the_phone(world):
    """1,000 lines, compared one by one with what the phone's rule said (StockTest writes and checks proof/phone_answers.txt). Made-up shop around real listed batches."""
    truth = json.loads((server.ROOT / "eval/shop_test_answers.json").read_text())
    phone = (server.ROOT / "proof/phone_answers.txt").read_text().strip()
    items = rules.read_stock((server.ROOT / "demo/shop_test.csv").read_bytes())
    with world.pool.connection() as c:
        book = rules.Lists(c.execute("select * from alert").fetchall())
    got = [book.check(i) for i in items]
    mine = "".join("-" if h is None else h[0][0] for h in got)
    assert len(items) == len(truth) == len(phone) == 1000
    strength = "-NM".index
    stronger = [i for i in range(1000) if strength(mine[i]) > strength(phone[i])]
    silent = [i for i in range(1000) if strength(mine[i]) < strength(phone[i])]
    print(f"phone and server the same in {1000 - len(stronger) - len(silent)} of 1000, server stronger {stronger}, server weaker {silent}")
    assert all(h[1]["id"] == truth[i][1] for i, h in enumerate(got) if h and h[0] == "MATCH"), "a match with the wrong row"
    assert not [i for i in stronger if mine[i] == "M"] and not [i for i in silent if phone[i] == "M"]
    assert mine == phone, (stronger, silent)


def test_a_code_alone_is_never_a_match(world):
    with world.pool.connection() as c:
        rows = c.execute("select * from alert").fetchall()
    book = rules.Lists(rows)
    assert not [r["batch"] for r in rows if (h := book.check(dict(name="", batch=r["batch"], exp="", maker=""))) and h[0] == "MATCH"]
    assert not [r["batch"] for r in rows if (h := book.check(dict(name="", batch=r["batch"], exp=r["exp"], maker=""))) and h[0] == "MATCH"], "code and date alone are not enough here"


def test_another_expiry_is_never_a_match(world):
    """The right code, name and maker, but the pack says another month: a person must look."""
    with world.pool.connection() as c:
        rows = c.execute("select * from alert where exp <> ''").fetchall()
    book = rules.Lists(rows)
    got = [(r["batch"], h[1]["exp"]) for r in rows if (h := book.check(dict(name=r["brand"] or r["product"], batch=r["batch"], exp="2039-01", maker=r["maker"]))) and h[0] == "MATCH"]
    assert not got, (len(got), got[:3])
    assert sum((h := book.check(dict(name=r["brand"] or r["product"], batch=r["batch"], exp="2039-01", maker=r["maker"]))) is not None for r in rows) > .9 * len(rows), "it must still ask, not stay silent"


def test_1000_broken_requests(world):
    r = random.Random(42)
    junk = lambda: r.choice(["", "\0", "'; drop table log; --", "../../etc/passwd", "🧪" * r.randint(1, 50), "9" * 400, "{", "[[[[", "null", "-1", "1e999", "%00", "a" * r.randint(1, 9000)])
    paths = {"/alerts/ingest": "loader", "/stock/upload": "one", "/matches/{}/{}/decision": "insp", "/matches/{}/{}/step": "one", "/matches/{}/{}/note/check": "one"}
    reads = {"/matches": "insp", "/matches/{}/{}/note": "one", "/recall": "insp", "/me": "one", "/log/check": "insp", "/{}": "one"}
    real = find(world, "one", "confirmed", "SR-13")
    seen, before = {}, world("insp", "GET", "/recall")["total"]["aside"]
    for i in range(1000):
        write = r.random() < .75
        path, who = r.choice(list((paths if write else reads).items()))
        path = path.format(real["alert"], real["stock"]) if r.random() < .5 and "{}/{}" in path else path.format(*(re.sub(r"[^\w%.;' -]", "", junk())[:200].replace(" ", "%20") or "x" for _ in range(2)))
        body = r.choice([junk().encode(), json.dumps(dict(step=junk(), quantity=junk(), decision=junk(), data=junk(), sig=junk())).encode(), json.dumps([[junk()]] * 3).encode(), bytes(r.randrange(256) for _ in range(r.randint(0, 300))), (HEAD + junk() + "," + junk()).encode()])
        res = world.client.request(("POST" if write else "GET") if r.random() < .9 else r.choice(["PUT", "DELETE", "PATCH"]), "/api" + path + r.choice(["", "?after=" + str(r.randint(-9, 2**40)), "?state=x&limit=0"]), content=body,
                                   headers={"X-Key": world.keys[who if r.random() < .9 else r.choice(list(world.keys))], "content-type": ("text/csv" if "upload" in path else "application/json") if r.random() < .8 else r.choice(["text/plain", "x", "application/xml"])})
        seen[res.status_code] = seen.get(res.status_code, 0) + 1
        assert res.status_code < 500, (path, body[:80], res.text)
    print(dict(sorted(seen.items())))
    assert seen.get(405, 0) < 150 and seen.get(422, 0) > 300, "most must get past the door and into our own code"
    assert world("insp", "GET", "/recall")["total"]["aside"] == before and world("insp", "GET", "/log/check")["ok"], "broken requests changed something"


def test_lists_need_our_seal(world):
    f = json.loads((LISTS / "manifest.json").read_text())["files"][-1]
    raw = (LISTS / f["file"]).read_bytes()
    for data, sig in ((raw.replace(b"2026-11", b"2026-12", 1), f["sig"]), (raw, "0" * 128), (b"{}", f["sig"])):
        world("loader", "POST", "/alerts/ingest", 422, json=dict(data=base64.b64encode(data).decode(), sig=sig))
    world("loader", "POST", "/alerts/ingest", 422, json=dict(data="***", sig="0" * 128))


def test_notes(world):
    """100 true notes with changed greetings pass. 100 notes with one false fact do not."""
    r = random.Random(42)
    with world.pool.connection() as c:
        rows = c.execute("select * from alert where exp <> '' and product <> '' order by id").fetchall()
    known = {w for x in rows for w in rules.words(x["brand"] or x["product"])}
    passed, stopped = [], []
    for i in range(100):
        a, b = r.sample(rows, 2)
        m = dict(supplier="Annai", shop="one", held=r.randint(1, 500), listed=a)
        good = rules.note(m)
        if w := rules.check_note(r.choice(["Dear all,\n", "Good morning.\n", ""]) + good + r.choice(["\nThank you for your help.", "\nPlease call us.", ""]), m, known):
            stopped.append((a["product"], w))
        kind = i % 6
        bad = [lambda: good.replace(f"Batch: {a['batch']}", f"Batch: {b['batch']}"), lambda: good.replace(rules.month(a["months"][-1]), rules.month("2019-03")), lambda: good.replace(f"Medicine: {a['product']}", f"Medicine: {b['product']}"),
               lambda: good.replace(f"Quantity: {m['held']}", f"Quantity: {m['held'] + 7}"), lambda: good + "\nThis supplier is a fraud.", lambda: good + f"\nAlso batch {b['batch']} must come back."][kind]()
        if bad == good or b["product"] == a["product"] or rules.bare(a["batch"]) == rules.bare(b["batch"]) or not any(x.isdigit() for x in b["batch"]):
            bad = good + "\nAlso batch XK99817 must come back."
        if not rules.check_note(bad, m, known):
            passed.append((kind, bad))
    assert not passed and not stopped, (passed[:3], stopped[:5], len(passed), len(stopped))
    m = find(world, "one", "confirmed", "SR-13")
    path = f"/matches/{m['alert']}/{m['stock']}/note"
    text = world("one", "GET", path)["text"]
    assert world("one", "POST", path + "/check", json=dict(text=text)) == dict(ok=True, wrong=[])
    for wrong in (text.replace("SR-13", "SR-73"), text + "\nIt is on the list of March 2027.", text + "\nCall 98765 43210.", text + "\nThis pack is genuine."):
        assert not world("one", "POST", path + "/check", json=dict(text=wrong))["ok"], wrong


def test_clock():
    t = datetime(2026, 12, 31, 12, tzinfo=UTC)
    ago = lambda h: t - timedelta(hours=h)
    step = lambda h: dict(at=ago(h), quantity=1)
    assert rules.clock(ago(23), {}, t) == dict(next="aside", due=t + timedelta(hours=1), late=[], overdue=False)
    assert rules.clock(ago(25), {}, t)["overdue"]
    assert rules.clock(ago(73), dict(aside=step(60)), t) == dict(next="returned", due=ago(1), late=["returned"], overdue=True)
    assert rules.clock(ago(90), dict(aside=step(89), returned=step(30)), t) == dict(next="destroyed", due=None, late=[], overdue=False)


def test_files():
    assert [rules.day(x) for x in ("04/2027", "30/07/2029", "Apr-27", "2027-04-30", "apr 2027", "07-29", "13/2027", "soon", "")] == ["2027-04", "2029-07", "2027-04", "2027-04", "2027-04", "2029-07", "", "", ""]
    assert rules.read_stock("Batch;Qty\n'=SR-13;5".encode())[0]["held"] == 5
    for bad in (b"PK\0\0", b"a,b\n1,2", b"Batch\n\n", b"Batch\n" + b"A1\n" * 20_002, b"x" * 5_000_001):
        with pytest.raises(rules.Bad):
            rules.read_stock(bad)
    assert rules.one_away("SR13", "SR73") and rules.one_away("ABC", "ABCD") and rules.one_away("ABC", "XABC") and not rules.one_away("ABC", "ABC") and not rules.one_away("ABC", "CBA")


def test_the_log_shows_every_change(world):
    good = world("insp", "GET", "/log/check")
    assert good["ok"] and good["lines"] > 8
    with world.pool.connection() as c, pytest.raises(psycopg.errors.RaiseException):
        c.execute("update log set who = 'nobody' where id = 3")
    with psycopg.connect(URL, autocommit=True) as c:  # someone who controls the database
        c.execute("alter table log disable trigger log_only_grows")
        old = c.execute("select who from log where id = 3").fetchone()[0]
        c.execute("update log set who = 'nobody' where id = 3")
        assert world("insp", "GET", "/log/check")["broken_at"] == 3
        c.execute("update log set who = %s where id = 3", (old,))
        assert world("insp", "GET", "/log/check")["ok"]
        c.execute("alter table log enable trigger log_only_grows")


def test_who_only_looks_cannot_write_and_does_not_wait(world):
    """12 files of one shop stand in line for each other and take every writing connection. The board still answers at once."""
    read = store.readers(URL, 2)
    with read.connection() as c, pytest.raises(psycopg.errors.ReadOnlySqlTransaction):
        c.execute("update org set active = false")
    read.close()
    with psycopg.connect(URL) as hold:
        hold.execute("select pg_advisory_xact_lock(724003, id) from org where name = 'two'")
        with ThreadPoolExecutor(12) as p:
            waiting = [p.submit(send, world, "two", f"Coldrif {i} ml,SR-13,04/2027,{i + 1},Sresan,Metro") for i in range(12)]
            time.sleep(.5)
            t = time.perf_counter()
            world("insp", "GET", "/recall")
            world("insp", "GET", "/matches")
            took = time.perf_counter() - t
            hold.commit()
            assert all(w.result()["new"] == 1 for w in waiting)
    print(f"two looks while 12 writers wait: {took * 1000:.0f} ms")
    assert took < .5


def test_a_slow_disk_does_not_make_everyone_wait(world):
    """Every save takes 20 ms on the disk, as on the slow computers of GitHub. 60 shops send a file at the same moment; meanwhile an inspector looks."""
    with world.pool.connection() as c:
        shops = [server.add_org(c, f"slow {i}", "shop") for i in range(60)]
    with psycopg.connect(URL, autocommit=True) as c:
        c.execute("alter database test set commit_delay = 20000")
        c.execute("alter database test set commit_siblings = 0")
    slow = server.make_app(URL, per_minute=10**6)
    try:
        with TestClient(slow) as t, ThreadPoolExecutor(70) as p:
            begun = time.perf_counter()
            files = [p.submit(t.post, "/api/stock/upload", content=(HEAD + COLDRIF.format(5, "nobody")).encode(), headers={"X-Key": k, "content-type": "text/csv"}) for k in shops]
            time.sleep(.05)
            at = time.perf_counter()
            assert t.get("/api/recall", headers={"X-Key": world.keys["insp"]}).status_code == 200
            look = time.perf_counter() - at
            assert all(f.result().json()["new"] == 1 for f in files)
            took = time.perf_counter() - begun
            log = t.get("/api/log/check", headers={"X-Key": world.keys["insp"]}).json()
    finally:
        with psycopg.connect(URL, autocommit=True) as c:
            c.execute("alter database test reset all")
    print(f"slow disk: 60 files in {took * 1000:.0f} ms, a look meanwhile {look * 1000:.0f} ms")
    assert log["ok"] and took < 1 and look < .4


def test_many_at_once(world):
    """Two people press at the same moment, and 40 files arrive together: nothing double, the log stays whole."""
    send(world, "two", "Coldrif Syrup,SR-l3,,9,Sresan,Metro")
    with ThreadPoolExecutor(12) as p:
        list(p.map(lambda i: send(world, "one" if i % 2 else "two", COLDRIF.format(40 if i % 2 else 25, "Annai" if i % 2 else "Metro")), range(40)))
    assert world("insp", "GET", "/recall")["batches"][0]["held"] >= 65 and world("insp", "GET", "/log/check")["ok"]
    m = world("insp", "GET", "/matches?state=review&limit=200")["items"]
    assert m
    codes = []
    with ThreadPoolExecutor(2) as p:
        list(p.map(lambda d: codes.append(world.client.post(f"/api/matches/{m[0]['alert']}/{m[0]['stock']}/decision", json=dict(decision=d), headers={"X-Key": world.keys["insp"]}).status_code), ("confirmed", "rejected")))
    assert sorted(codes) == [200, 409]


def test_wrong_keys_are_slowed(world):
    api = server.make_app(URL, per_minute=5)
    with TestClient(api, client=("9.9.9.9", 1)) as t:
        assert [t.get("/api/me", headers={"X-Key": world.keys["one"]}).status_code for _ in range(7)].count(429) >= 1
        codes = [t.get("/api/me", headers={"X-Key": f"x{i}"}).status_code for i in range(25)]
        assert codes[0] == 401 and codes[-1] == 429


def test_a_change_is_heard_within_a_second(world):
    """A real server process, because the test client cannot stream: a shop's step reaches the inspector and its own supplier, nobody else."""
    import httpx
    import uvicorn
    s = uvicorn.Server(uvicorn.Config(server.make_app(URL, per_minute=10**6), port=8799, log_level="error"))
    threading.Thread(target=s.run, daemon=True).start()
    while not s.started:
        time.sleep(.05)
    heard = {}

    def listen(who):
        with httpx.stream("GET", "http://127.0.0.1:8799/api/events", headers={"X-Key": world.keys[who]}, timeout=6) as r:
            try:
                for line in r.iter_lines():
                    if line == "data: changed" and who in heard.get("go", {}):
                        heard.setdefault(who, time.perf_counter())
            except httpx.ReadTimeout:
                pass
    ears = [threading.Thread(target=listen, args=(w,), daemon=True) for w in ("insp", "Annai", "Metro")]
    [e.start() for e in ears]
    time.sleep(1.2)
    heard["go"] = {"insp", "Annai", "Metro"}
    t = time.perf_counter()
    send(world, "one", "Coldrif 60 ml,SR-13,04/2027,11,Sresan,Annai")
    time.sleep(1.5)
    first = {w: heard.pop(w) for w in ("insp", "Annai")}
    again = time.perf_counter()
    assert send(world, "one", "Coldrif 60 ml,SR-13,04/2027,12,Sresan,Annai")["changed"] == 1
    time.sleep(1.2)
    s.should_exit = True
    print({w: (round((first[w] - t) * 1000), round((heard[w] - again) * 1000)) for w in first}, "ms")
    assert all(first[w] - t < 1 and heard[w] - again < 1 for w in first) and "Metro" not in heard

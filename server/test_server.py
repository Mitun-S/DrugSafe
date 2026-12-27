import base64
import json
import os
from concurrent.futures import ThreadPoolExecutor
from datetime import UTC, datetime, timedelta

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import text

from server import services
from server.__main__ import prepare
from server.api import make_app
from server.clock import clock
from server.db import ROOT, Entry

NOW = datetime.now(UTC)
ago = lambda h: (NOW - timedelta(hours=h)).isoformat()


@pytest.fixture(scope="module")
def world(tmp_path_factory):
    # DS_TEST_DB: an empty PostgreSQL database, to run the same tests there
    db = prepare(os.environ.get("DS_TEST_DB") or f"sqlite:///{(tmp_path_factory.mktemp('db') / 's.sqlite').as_posix()}")
    with db.write.begin() as s:
        keys = {n: services.add_key(s, n, r)[1] for n, r in (("one", "shop"), ("two", "shop"), ("insp", "inspector"), ("lists", "lists"))}
        row = next(e for e in s.query(Entry).where(Entry.batch == "SR-13"))
        s.expunge_all()
    with TestClient(make_app(db, per_minute=100_000)) as c:
        yield db, c, keys, row


@pytest.fixture
def call(world):
    _, c, keys, row = world

    def f(who, method, url, **k):
        r = c.request(method, "/api" + url, headers={"X-Key": keys.get(who, who)} if who else {}, **k)
        if r.status_code >= 400:
            assert r.headers["content-type"] == "application/problem+json" and {"type", "title", "status", "request_id"} <= r.json().keys()
        return r
    f.item = lambda cid, **k: dict(client_id=cid, row_id=row.id, batch="SR-13", exp="2027-04", answer="MATCH", found_at=ago(30)) | k
    f.send = lambda who, *items: f(who, "POST", "/stock", json=dict(findings=list(items)))
    return f


def test_a_finding_becomes_a_case_with_clocks(call):
    assert call.send("one", call.item("a1", held=12, supplier="Kovai")).json()["findings"] == [dict(client_id="a1", result="new", status="confirmed")]
    c = next(x for x in call("insp", "GET", "/cases").json()["items"] if x["client_id"] == "a1")
    assert c["listed"]["batch"] == "SR-13" and c["clock"]["stage"] == "stop" and c["clock"]["overdue"] and c["clock"]["late"] == ["stop"]
    assert call.send("one", call.item("a1", held=12, supplier="Kovai", steps=dict(aside=ago(20)))).json()["findings"][0]["result"] == "updated"
    c = next(x for x in call("one", "GET", "/cases").json()["items"] if x["client_id"] == "a1")
    assert c["clock"]["stage"] == "back" and not c["clock"]["overdue"] and c["clock"]["late"] == []
    assert call.send("one", call.item("a1", held=12, supplier="Kovai")).json()["findings"][0]["result"] == "updated"  # undone


def test_five_fast_repeats_make_one_finding(world, call):
    with ThreadPoolExecutor(5) as pool:
        got = [r.json()["findings"][0]["result"] for r in pool.map(lambda _: call.send("one", call.item("fast")), range(5))]
    assert sorted(got) == ["new", "same", "same", "same", "same"]
    with world[0].read() as s:
        assert s.scalar(text("select count(*) from finding where client_id='fast'")) == 1


def test_the_server_lowers_a_claim_and_never_raises_one(call):
    ask = lambda cid, **k: call.send("two", call.item(cid, **k)).json()["findings"][0]["status"]
    assert ask("near", answer="NEAR") == "review"
    assert ask("other", batch="SR-14") == "review" and ask("date", exp="2027-05") == "review"
    assert ask("near", answer="MATCH") == "review"  # a later message cannot raise it either
    assert call.send("two", call.item("later", row_id="ffffffffff")).json()["findings"][0]["result"] == "unknown_row"


def test_a_person_decides_once(call):
    call.send("two", call.item("d1", answer="NEAR"))
    fid = next(x["id"] for x in call("two", "GET", "/matches").json()["items"] if x["client_id"] == "d1")
    say = lambda who, d: call(who, "POST", f"/matches/{fid}/decision", json=dict(decision=d))
    assert say("one", "confirmed").status_code == 404  # not their pack
    assert say("two", "confirmed").json()["status"] == "confirmed" and say("two", "confirmed").status_code == 200
    assert say("insp", "rejected").status_code == 409


def test_keys_and_jobs(world, call):
    db, _, keys, _ = world
    for who in (None, "ds_wrong", ""):
        assert call(who, "GET", "/cases").status_code == 401
    assert call("lists", "GET", "/cases").status_code == 403 and call("insp", "POST", "/stock", json=dict(findings=[call.item("x")])).status_code == 403
    assert call("one", "GET", "/log/check").status_code == 403 and call("one", "POST", "/lists/ingest", json=dict(data="", sig="0" * 128)).status_code == 403
    call.send("one", call.item("mine")), call.send("two", call.item("theirs"))
    seen = {x["client_id"] for x in call("one", "GET", "/cases?limit=200").json()["items"]}
    assert "mine" in seen and "theirs" not in seen
    with db.read() as s:
        stored = json.dumps([list(map(str, r)) for t in ("shop", "audit") for r in s.execute(text(f"select * from {t}"))])
    assert not any(k in stored for k in keys.values())


def test_withdrawn_when_the_shop_removes_it(call):
    call.send("one", call.item("w1"))
    assert call.send("one", call.item("w1", gone=True)).json()["findings"][0]["status"] == "withdrawn"
    assert call.send("one", call.item("never", gone=True)).json()["findings"][0]["result"] == "nothing"


@pytest.mark.parametrize("bad", [dict(found_at=(NOW + timedelta(hours=2)).isoformat()), dict(found_at="2026-11-01T10:00:00"), dict(found_at="0001-01-01T00:00:00+14:00"), dict(batch=""), dict(batch="A\x00B"), dict(batch="\ud800"), dict(batch="x" * 41),
                                 dict(exp="2027-13"), dict(held=-1), dict(held=10**30), dict(answer="SAFE"), dict(row_id="' or 1=1"), dict(client_id="../x"), dict(extra=1)])
def test_bad_input_gets_a_clear_no(call, bad):
    assert call("one", "POST", "/stock", content=json.dumps(dict(findings=[call.item("bad") | bad])), ).status_code == 422


def test_too_much_and_not_json(call):
    assert call.send("one", *[call.item(f"m{i}") for i in range(201)]).status_code == 422
    assert call("one", "POST", "/stock", content=b"x" * 8_100_000).status_code == 413
    assert call("one", "POST", "/stock", content=b"{not json").status_code == 422
    assert call("one", "GET", "/nothing").status_code == 404 and call("one", "DELETE", "/stock").status_code == 405


def test_lists_need_our_seal(call):
    f = json.loads((ROOT / "web/public/ledger/manifest.json").read_text())["files"][-1]
    raw = (ROOT / "web/public/ledger" / f["file"]).read_bytes()
    send = lambda b, sig=f["sig"]: call("lists", "POST", "/lists/ingest", json=dict(data=base64.b64encode(b).decode(), sig=sig))
    assert send(raw).json() | {"sha256": 0} == dict(month=f["month"], rows=f["rows"], sha256=0, new=False)
    assert send(raw[:-1] + b" ").status_code == 422 and send(raw, "0" * 128).status_code == 422
    ban = (ROOT / "web/public/data/fdc.json").read_bytes(), (ROOT / "web/public/data/fdc.sig").read_text().strip()
    assert send(*ban).status_code == 422  # our seal, but not a list
    assert call("lists", "POST", "/lists/ingest", json=dict(data="???", sig="0" * 128)).status_code == 422


def test_a_changed_log_line_is_found(world, call):
    call.send("one", call.item("log1")), call.send("one", call.item("log2"))
    assert call("insp", "GET", "/log/check").json()["ok"]
    db = world[0]
    for change, back in (("update audit set who='nobody' where id=3", "update audit set who=:who where id=3"), ("delete from audit where id=3", None)):
        with db.write.begin() as s:
            who = s.scalar(text("select who from audit where id=3"))
            s.execute(text(change))
        r = call("insp", "GET", "/log/check").json()
        assert not r["ok"] and r["broken_at"] == (3 if back else 4)
        if back:
            with db.write.begin() as s:
                s.execute(text(back), dict(who=who))
            assert call("insp", "GET", "/log/check").json()["ok"]


def test_clock():
    t = lambda h: NOW + timedelta(hours=h)
    assert clock(NOW, None, None, t(23)) == dict(stage="stop", due=t(24), late=[], overdue=False)
    assert clock(NOW, t(2), None, t(71))["overdue"] is False and clock(NOW, t(2), None, t(73))["overdue"] is True
    assert clock(NOW, t(30), t(60), t(99)) == dict(stage="done", due=None, late=["stop"], overdue=False)


def test_slowing_down_and_health(world):
    with TestClient(make_app(world[0], per_minute=5)) as c:
        got = [c.get("/api/me", headers={"X-Key": world[2]["one"]}) for _ in range(7)]
        assert [r.status_code for r in got].count(429) >= 1 and int(got[-1].headers["Retry-After"]) >= 1
        assert c.get("/api/me", headers={"X-Key": world[2]["two"]}).status_code == 200  # one busy shop does not stop another
        assert [c.get("/api/me", headers={"X-Key": "guess"}).status_code for _ in range(25)][-1] == 429
        assert c.get("/api/health").json()["list"] == "2026-11" and "drugsafe_requests_total" in c.get("/api/metrics").text
        assert c.get("/board").headers["x-frame-options"] == "DENY"

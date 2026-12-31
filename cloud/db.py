"""The connection, the tables and the log."""
import hashlib
import json
import os
from datetime import UTC, datetime
from pathlib import Path

from psycopg.rows import dict_row
from psycopg.types.json import Jsonb
from psycopg_pool import ConnectionPool

HERE = Path(__file__).parent
URL = os.environ.get("DS_CLOUD_DB", "postgresql://postgres:local@127.0.0.1:5433/drugsafe")


def connect(url: str = URL, size: int = 8) -> ConnectionPool:
    pool = ConnectionPool(url, min_size=2, max_size=size, timeout=5, kwargs=dict(row_factory=dict_row, options="-c statement_timeout=8000 -c lock_timeout=5000 -c timezone=UTC"), open=True)
    with pool.connection() as c:
        c.execute("select pg_advisory_xact_lock(724000)")  # several server processes start at once
        c.execute((HERE / "schema.sql").read_text(encoding="utf8"))
    return pool


def readers(url: str = URL, size: int = 12) -> ConnectionPool:
    """Connections of their own for reading. Writers wait in line for the log; nobody who only looks has to wait with them. They cannot write anything."""
    return ConnectionPool(url, min_size=2, max_size=size, timeout=5, kwargs=dict(row_factory=dict_row, autocommit=True, options="-c statement_timeout=8000 -c default_transaction_read_only=on -c timezone=UTC"), open=True)


def seal(prev: str, at: str, who: str, what: str, body: dict) -> str:
    return hashlib.sha256(json.dumps([prev, at, who, what, body], sort_keys=True, ensure_ascii=False, separators=(",", ":")).encode()).hexdigest()


def write_log(c, who: str, what: str, shop: int | None = None, supplier: int | None = None, **body) -> None:
    """Saved in the same step as the work, so there is never one without the other. Nobody waits here for anybody:
    on a slow disk a line of writers, each waiting for the disk, held up the whole server. For the same reason the notice to the boards is sent later, by tie_log."""
    c.execute("insert into log_new(at, who, what, body, shop, supplier) values (%s, %s, %s, %s, %s, %s)", (datetime.now(UTC).isoformat(), who, what, Jsonb(body), shop, supplier))


def tie_log(c, most: int = 500) -> int:
    """Moves saved lines into the chain, each tied to the one before, many in one step. One process at a time. After a crash the rest is tied at the next start.
    Limit: someone who controls the whole database could write all of it anew. Keep the last fingerprint elsewhere to catch that."""
    c.execute("select pg_advisory_xact_lock(724001)")
    new = c.execute("delete from log_new where id in (select id from log_new order by id limit %s) returning *", (most,)).fetchall()
    if new:
        last = c.execute("select id, hash from log order by id desc limit 1").fetchone() or dict(id=0, hash="0" * 64)
        n, prev, rows = last["id"], last["hash"], []
        for r in sorted(new, key=lambda r: r["id"]):
            n, h = n + 1, seal(prev, r["at"], r["who"], r["what"], r["body"])
            rows.append((n, r["at"], r["who"], r["what"], Jsonb(r["body"]), prev, h))
            prev = h
        with c.cursor() as cur:
            cur.executemany("insert into log values (%s, %s, %s, %s, %s, %s, %s)", rows)
        for shop, supplier in {(r["shop"], r["supplier"]) for r in new}:  # boards that may see it look again
            c.execute("select pg_notify('changed', %s)", (json.dumps(dict(shop=shop, supplier=supplier)),))
    return len(new)


def check_log(c) -> dict:
    """Ties what is still waiting, then walks the whole chain."""
    while tie_log(c):
        pass
    prev, n = "0" * 64, 0
    for r in c.execute("select * from log order by id"):
        if r["id"] != n + 1 or r["prev"] != prev or r["hash"] != seal(prev, r["at"], r["who"], r["what"], r["body"]):
            return dict(ok=False, lines=n, broken_at=r["id"], last=prev)
        prev, n = r["hash"], n + 1
    return dict(ok=True, lines=n, broken_at=None, last=prev)

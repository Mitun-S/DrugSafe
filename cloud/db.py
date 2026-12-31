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
    """One line, tied to the line before it. Boards that may see it hear of it when the work is saved.
    Limit: someone who controls the whole database could write all of it anew. Keep the last fingerprint elsewhere to catch that."""
    c.execute("select pg_advisory_xact_lock(724001)")  # one writer at a time
    last = c.execute("select id, hash from log order by id desc limit 1").fetchone() or dict(id=0, hash="0" * 64)
    at = datetime.now(UTC).isoformat()
    c.execute("insert into log values (%s, %s, %s, %s, %s, %s, %s)", (last["id"] + 1, at, who, what, Jsonb(body), last["hash"], seal(last["hash"], at, who, what, body)))
    c.execute("select pg_notify('changed', %s)", (json.dumps(dict(shop=shop, supplier=supplier)),))


def check_log(c) -> dict:
    prev, n = "0" * 64, 0
    for r in c.execute("select * from log order by id"):
        if r["id"] != n + 1 or r["prev"] != prev or r["hash"] != seal(prev, r["at"], r["who"], r["what"], r["body"]):
            return dict(ok=False, lines=n, broken_at=r["id"], last=prev)
        prev, n = r["hash"], n + 1
    return dict(ok=True, lines=n, broken_at=None, last=prev)

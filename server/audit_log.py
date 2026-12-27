"""A log where each line is tied to the one before. Change or remove a line in the middle and the check finds it.

Limit: someone who controls the whole database could rewrite all of it. Keep the last fingerprint somewhere else to catch that.
"""
import hashlib
import json
from datetime import datetime

from sqlalchemy import select, text
from sqlalchemy.orm import Session

from server.db import Audit

START = "0" * 64


def seal(prev, at, who, what, about, body) -> str:
    return hashlib.sha256(json.dumps([prev, at, who, what, about, body], sort_keys=True, ensure_ascii=False, separators=(",", ":")).encode()).hexdigest()


def add(s: Session, now: datetime, who: str, what: str, about: str, **body) -> None:
    if s.get_bind().dialect.name == "postgresql":
        s.execute(text("select pg_advisory_xact_lock(724001)"))  # one writer of the log at a time
    s.flush()
    prev = s.scalar(select(Audit.hash).order_by(Audit.id.desc()).limit(1)) or START
    at = now.isoformat()
    s.add(Audit(at=at, who=who, what=what, about=about, body=body, prev=prev, hash=seal(prev, at, who, what, about, body)))
    s.flush()


def check(s: Session) -> dict:
    prev, n = START, 0
    for a in s.scalars(select(Audit).order_by(Audit.id).execution_options(yield_per=500)):
        if a.prev != prev or a.hash != seal(prev, a.at, a.who, a.what, a.about, a.body):
            return dict(ok=False, lines=n, broken_at=a.id, last=prev)
        prev, n = a.hash, n + 1
    return dict(ok=True, lines=n, broken_at=None, last=prev)

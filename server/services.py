"""What the server does with findings. It never decides that a pack is listed: the phone's rule or a person does.
It may only lower a claim, from match to "a person must look"."""
import base64
import binascii
import hashlib
import json
import re
import secrets
from datetime import UTC, datetime, timedelta
from functools import cache

from nacl.exceptions import BadSignatureError
from nacl.signing import VerifyKey
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from server import audit_log
from server.clock import clock
from server.db import ROOT, Action, Entry, Finding, Shop, Snapshot

STEPS = ("aside", "told", "back")
NEEDED = {"id", "batch", "product", "maker", "exp", "reason", "months"}


class Problem(Exception):
    def __init__(self, status: int, title: str, detail: str = ""):
        self.status, self.title, self.detail = status, title, detail


def now() -> datetime:
    return datetime.now(UTC)


def fingerprint(key: str) -> str:
    return hashlib.sha256(key.encode()).hexdigest()  # keys are 32 random bytes, so a slow hash adds nothing


def add_key(s: Session, name: str, role: str, place: str = "", made_up: bool = False) -> tuple[Shop, str]:
    """The key is shown once and never stored."""
    key = "ds_" + secrets.token_urlsafe(32)
    shop = Shop(name=name, place=place, role=role, made_up=made_up, key_hash=fingerprint(key))
    s.add(shop)
    s.flush()
    audit_log.add(s, now(), "server", "key made", f"shop {shop.id}", role=role, name=name)
    return shop, key


@cache
def public_key() -> VerifyKey:
    return VerifyKey(bytes.fromhex(re.search(r"'([0-9a-f]{64})'", (ROOT / "web/src/core/key.ts").read_text()).group(1)))


def ingest(s: Session, raw: bytes, sig: str, who: str) -> tuple[Snapshot, bool]:
    """Take a signed list. The same list twice changes nothing."""
    try:
        public_key().verify(raw, bytes.fromhex(sig))
    except (BadSignatureError, ValueError):
        raise Problem(422, "The seal is wrong", "This list was changed, or was not made by us.") from None
    digest = hashlib.sha256(raw).hexdigest()
    if old := s.get(Snapshot, digest):
        return old, False
    body = json.loads(raw)
    if body.get("v") != 1 or not NEEDED <= set(body.get("cols", [])) or not re.fullmatch(r"20\d\d-(0[1-9]|1[0-2])", str(body.get("month"))):
        raise Problem(422, "This is not a list", "The seal is right, but the file is not a monthly list.")
    have = {e.id: e for e in s.scalars(select(Entry))}
    for r in body["rows"]:
        d = dict(zip(body["cols"], r))
        if e := have.get(d["id"]):
            if set(d["months"]) - set(e.months):
                e.months = sorted({*e.months, *d["months"]})
        else:
            s.add(Entry(**{k: d[k] for k in NEEDED}))
    snap = Snapshot(sha256=digest, month=body["month"], sig=sig, rows=len(body["rows"]), added_at=now())
    s.add(snap)
    audit_log.add(s, snap.added_at, who, "list added", body["month"], sha256=digest, rows=snap.rows)
    return snap, True


def decode(data: str) -> bytes:
    try:
        return base64.b64decode(data, validate=True)
    except (binascii.Error, ValueError):
        raise Problem(422, "The list is not readable", "Send the exact file as base64.") from None


LOOK = str.maketrans("OQDILSBZG", "000115826")


def fold(code: str) -> str:
    """Same as fold() in web/src/core/score.ts: letters that look like digits count as the digit."""
    return re.sub(r"^0+(?=.)", "", re.sub(r"[^A-Z0-9]", "", code.upper()).translate(LOOK))


def take(s: Session, shop: Shop, items: list) -> list[dict]:
    """Save findings a shop shares. The same finding again only brings its steps up to date."""
    t, out = now(), []
    known = {f.client_id: f for f in s.scalars(select(Finding).where(Finding.shop_id == shop.id, Finding.client_id.in_([i.client_id for i in items])))}
    rows = {e.id: e for e in s.scalars(select(Entry).where(Entry.id.in_([i.row_id for i in items])))}
    for i in items:
        for at in (i.found_at, *(getattr(i.steps, k) for k in STEPS)):
            if at and at > t + timedelta(minutes=10):
                raise Problem(422, "A time is in the future", f"Finding {i.client_id}. Check the clock on the phone.")
        f, row, about = known.get(i.client_id), rows.get(i.row_id), f"shop {shop.id} finding {i.client_id}"
        if not f and i.gone:
            out.append(dict(client_id=i.client_id, result="nothing", status=None))
            continue
        if not f and not row:
            out.append(dict(client_id=i.client_id, result="unknown_row", status=None))  # the phone's list is newer: it sends again later
            continue
        new = f is None
        if new:
            agrees = i.answer == "MATCH" and fold(i.batch) == fold(row.batch) and (not i.exp or not row.exp or i.exp == row.exp)
            f = known[i.client_id] = Finding(shop_id=shop.id, client_id=i.client_id, entry_id=row.id, batch=i.batch, exp=i.exp, answer=i.answer, status="confirmed" if agrees else "review",
                                             found_at=i.found_at, received_at=t, held=i.held, supplier=i.supplier, decided_by="the phone's rule" if agrees else "", decided_at=t if agrees else None)
            s.add(f)
            s.flush()
            audit_log.add(s, t, shop.name, "finding", about, entry=row.id, batch=i.batch, answer=i.answer, status=f.status)
        elif i.gone and f.status != "withdrawn":
            f.status = "withdrawn"
            audit_log.add(s, t, shop.name, "withdrawn", about)
        changed = _details(s, f, i, shop, about, t) if not i.gone else False
        out.append(dict(client_id=i.client_id, result="new" if new else "updated" if changed else "same", status=f.status))
    return out


def _details(s, f, i, shop, about, t) -> bool:
    changed = False
    if (f.held, f.supplier) != (i.held, i.supplier):
        f.held, f.supplier, changed = i.held, i.supplier, True
        audit_log.add(s, t, shop.name, "details", about, held=i.held, supplier=i.supplier)
    have = {a.step: a for a in f.actions}
    for step in STEPS:
        at, old = getattr(i.steps, step), have.get(step)
        if at and not old:
            f.actions.append(Action(step=step, at=at, received_at=t))
        elif at and old.at != at:
            old.at, old.received_at = at, t
        elif old and not at:
            f.actions.remove(old)
        else:
            continue
        changed = True
        audit_log.add(s, t, shop.name, "step" if at else "step undone", about, step=step, at=at.isoformat() if at else None)
    return changed


def decide(s: Session, who: Shop, fid: int, decision: str) -> Finding:
    f = s.get(Finding, fid)
    if not f or (who.role != "inspector" and f.shop_id != who.id):
        raise Problem(404, "No such finding")  # the same answer for "not yours", so nobody can count other shops' findings
    if f.status == decision:
        return f
    if f.status != "review":
        raise Problem(409, "Already decided", f"This finding is {f.status}.")
    f.status, f.decided_by, f.decided_at = decision, who.name, now()
    audit_log.add(s, f.decided_at, who.name, "decision", f"shop {f.shop_id} finding {f.client_id}", decision=decision)
    return f


def view(f: Finding, t: datetime) -> dict:
    steps = {a.step: a.at for a in f.actions}
    return dict(id=f.id, client_id=f.client_id, shop=f.shop.name, place=f.shop.place, made_up=f.shop.made_up, status=f.status, answer=f.answer, batch=f.batch, exp=f.exp, held=f.held, supplier=f.supplier,
                listed=dict(id=f.entry.id, batch=f.entry.batch, product=f.entry.product, maker=f.entry.maker, exp=f.entry.exp, reason=f.entry.reason, months=f.entry.months),
                found_at=f.found_at, received_at=f.received_at, decided_by=f.decided_by, steps={k: steps.get(k) for k in STEPS}, clock=clock(f.found_at, steps.get("aside"), steps.get("back"), t))


def find(s: Session, who: Shop, status: str, after: int, limit: int) -> dict:
    q = select(Finding).where(Finding.status == status, Finding.id > after).order_by(Finding.id).limit(limit)
    if who.role != "inspector":
        q = q.where(Finding.shop_id == who.id)
    got, t = list(s.scalars(q)), now()
    return dict(items=[view(f, t) for f in got], next=got[-1].id if len(got) == limit else None)


def newest(s: Session) -> str | None:
    return s.scalar(select(func.max(Snapshot.month)))

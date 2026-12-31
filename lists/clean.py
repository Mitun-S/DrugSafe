"""Turn official cells into clean fields. Used for the portal and the PDFs alike."""
import re
from pathlib import Path

import yaml

MON = "jan feb mar apr may jun jul aug sep oct nov dec".split()
REASONS = yaml.safe_load((Path(__file__).parent / "reasons.yaml").read_text(encoding="utf8"))
NO_BATCH = re.compile(r"^(NOT?MENTION(ED)?|NOTAVAILABLE|NOTAPPLICABLE|NOTGIVEN|NOTKNOWN|NA|NIL|NONE|NM|)$")
ADDRESS = re.compile(
    r"\b(plot|khasra|survey|sy\.?|s\.? ?no|k\.? ?no|village|vill|sector|phase|unit|at ?:|regd|"
    r"works|industrial|road|gat|shed|block|f-?\d|e-?\d|a-?\d|b-?\d|c-?\d|d-?\d|sp-?\d)\b", re.I)


def tidy(s):
    return re.sub(r"\s+", " ", s or "").strip(" ,;")


def norm(s):
    return re.sub(r"[^A-Z0-9]", "", (s or "").upper())


def batches(cell):
    """One cell can hold several codes. Line breaks inside a code are joined."""
    s = re.sub(r"\s*\n\s*", "", cell or "")
    s = re.sub(r"part\s*-?\s*[a-z]\s*[:;]", ",", s, flags=re.I)
    s = re.sub(r"^\s*(b\.? ?no\.?|batch ?(no\.?)?)\s*[:.]?\s*", "", s, flags=re.I)
    out = []
    for p in re.split(r"[,;&]|\band\b", s):
        p = tidy(p)
        if not NO_BATCH.match(norm(p)) and p not in out:
            out.append(p)
    return out


def month(s):
    """'Apr-27', 'Apr-2027', '04/2027', '30/04/2027' -> '2027-04'; None when unclear."""
    s = re.sub(r"\s", "", s or "").lower()
    m = re.search(r"([a-z]{3})[a-z]*[-/.,']*(\d{4}|\d{2})$", s)
    if m and m[1] in MON:
        mo, y = MON.index(m[1]) + 1, int(m[2])
    else:
        m = re.search(r"(?:^|[-/.])(\d{1,2})[-/.](\d{4}|\d{2})$", s)
        if not m or not 1 <= int(m[1]) <= 12:
            return None
        mo, y = int(m[1]), int(m[2])
    y += 2000 if y < 100 else 0
    return f"{y}-{mo:02d}" if 2005 <= y <= 2045 else None


def maker(s):
    """Name only, without 'M/s.' and the address."""
    s = re.sub(r"^\s*(m/s\.?|mfd\.? ?by:?|manufactured by:?)\s*", "", tidy(s), flags=re.I)
    head = s.split(",")[0]
    m = ADDRESS.search(head)
    if m and m.start() > 5:
        head = head[: m.start()]
    return head.strip(" .,-(:")[:70]


def maker_key(s):
    words = re.sub(r"[^a-z ]", " ", maker(s).lower()).split()
    return " ".join(w for w in words if w not in {"pvt", "ltd", "private", "limited", "p", "the"})


def reason_group(s):
    t = (s or "").lower()
    for g, words in REASONS.items():
        if any(re.search(r"\b" + re.escape(w), t) for w in words):
            return g
    return "other"

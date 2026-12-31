"""Read a CDSCO alert PDF with two different readers, pdfplumber and Camelot. A row counts only when both read the same batch and expiry.

python -m lists.read_pdf JUN-2025        scores that month against the portal, a separate official copy
Rows that the readers disagree on, or that lack a batch or an expiry, go to a person. None is dropped silently.
"""
import json
import re
import sys
from difflib import SequenceMatcher

import camelot
import pdfplumber

from lists.clean import batches, maker_key, month, norm, tidy
from lists.fetch import RAW

COLS = ["product", "batch", "mfg", "exp", "maker", "reason", "lab"]


def rows(tables):
    """[tables] gives (page, lines of cells). A row that runs over a page break is joined."""
    out = []
    for page, lines in tables:
        for cells in lines:
            cells = [c for c in cells if c is not None]
            if len(cells) >= 8 and re.match(r"^\s*\d+\s*\.?\s*$", cells[0]):
                out.append(dict(zip(COLS, cells[1:8]), page=page, serial=int(re.sub(r"\D", "", cells[0]))))
            elif out and len(cells) == 8 and not cells[0].strip() and any(c.strip() for c in cells):
                for k, c in zip(COLS, cells[1:8]):
                    if c.strip():
                        out[-1][k] += "\n" + c
    return out


def first(path):
    with pdfplumber.open(path) as pdf:
        return rows((n, t) for n, p in enumerate(pdf.pages, 1) for t in p.extract_tables())


def second(path):
    return rows((t.page, t.df.values.tolist()) for t in camelot.read_pdf(str(path), pages="all", flavor="lattice"))


def codes(r):
    return [norm(b) for b in batches(r["batch"])], month(r["exp"])


def agree(r, t):
    """Both readers read the same. A name that is too tall for its cell runs into the batch cell in one of them: when exactly the
    name's last lines are the difference, and nothing else, the batch is the same."""
    if codes(r) == codes(t):
        return True
    if month(r["exp"]) != month(t["exp"]):
        return False
    for a, b in ((r, t), (t, r)):
        name = a["product"].split("\n")
        if any(norm(b["batch"]) == norm(a["batch"] + "".join(name[-n:])) and norm(b["product"]) == norm("".join(name[:-n])) for n in range(1, len(name))):
            return a is r  # the clean cell is the one that is kept
    return False


def read(path):
    """(rows both readers agree on, rows for a person with the reason why)"""
    a, b = first(path), {}
    for r in second(path):
        b.setdefault(r["serial"], []).append(r)
    good, ask = [], []
    for r in a:
        twin = next((x for x in b.get(r["serial"], []) if x["page"] == r["page"]), None) or next(iter(b.get(r["serial"], [])), None)
        why = "no batch" if not batches(r["batch"]) else "no expiry" if not month(r["exp"]) else "no name" if not tidy(r["product"]) else \
            "only one reader saw it" if twin is None else "readers disagree" if not agree(r, twin) else ""
        (ask if why else good).append(dict(r, why=why) if why else r)
    seen = {r["serial"] for r in a}
    ask += [dict(x, why="only one reader saw it") for n, v in b.items() if n not in seen for x in v]
    n = max(seen | set(b), default=0)
    ask += [dict(serial=i, why="serial number missing in the PDF or not read") for i in range(1, n + 1) if i not in seen and i not in b]
    return good, ask


def same(a, b):
    a, b = norm(a), norm(b)
    return a == b or a in b or b in a or SequenceMatcher(None, a, b).ratio() >= .9


def score(m):
    portal = [p for kind in ("nsq", "spurious") for p in json.loads((RAW / f"{kind}_{m}.json").read_text(encoding="utf8"))]
    good, ask = [], []
    for kind in ("state", "cdsco", "spurious"):
        if (RAW / f"{m}_{kind}.pdf").exists():
            g, q = read(RAW / f"{m}_{kind}.pdf")
            good, ask = good + g, ask + q
    pool, hit, field, wrong = list(portal), 0, dict(batch=0, expiry=0, product=0, maker=0), []
    for r in good:
        name = lambda p: p.get("str_product_name") or p.get("product_name_from_dtl") or ""
        close = lambda p: (norm(p["str_batch_no"]) == norm(r["batch"])) * 4 + same(name(p), r["product"]) * 2 + (month(p["dt_expiry_date"]) == month(r["exp"])) + \
            same(p["str_manufactured_by"][:40], tidy(r["maker"])[:40])
        best = max(pool, key=close, default=None)
        if best is None or close(best) < 3:
            wrong.append(["not on the portal", tidy(r["batch"]), tidy(r["product"])[:40]])
            continue
        pool.remove(best)
        hit += 1
        ok = dict(batch=[norm(b) for b in batches(best["str_batch_no"])] == codes(r)[0], expiry=month(best["dt_expiry_date"]) == month(r["exp"]), product=same(name(best), r["product"]),
                  maker=same(maker_key(best["str_manufactured_by"]), maker_key(r["maker"])))
        for k, v in ok.items():
            field[k] += v
            if not v:
                wrong.append([k, tidy(r[{"expiry": "exp"}.get(k, k)])[:60], tidy({"batch": best["str_batch_no"], "expiry": best["dt_expiry_date"], "product": name(best), "maker": best["str_manufactured_by"]}[k])[:60]])
    return dict(month=m, portal_rows=len(portal), both_readers_agree=len(good), for_a_person=len(ask), rows_right=hit, rows_share=round(hit / max(1, len(portal)), 4),
                fields={k: round(v / max(1, hit), 4) for k, v in field.items()}), wrong, ask


if __name__ == "__main__":
    out, wrong, ask = score(sys.argv[1])
    print(json.dumps(out))
    for w in wrong[:12]:
        print("  differs:", " | ".join(w))
    for r in ask[:8]:
        print("  person:", r["why"], "| serial", r["serial"], "|", tidy(r.get("batch"))[:30], "|", tidy(r.get("exp"))[:20])

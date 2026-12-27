"""Score the PDF reader against the portal, which is a separate official copy of the same lists.

python -m ledger.score_pdf MAY-2025
"""
import json
import re
import sys
from difflib import SequenceMatcher

from ledger.clean import batches, maker_key, month, norm, tidy
from ledger.fetch import RAW
from ledger.read_pdf import gaps, read


def same(a, b):
    a, b = norm(a), norm(b)
    return a == b or a in b or b in a or SequenceMatcher(None, a, b).ratio() >= 0.9


def score(m):
    portal = []
    for kind in ("nsq", "spurious"):
        for p in json.loads((RAW / f"{kind}_{m}.json").read_text(encoding="utf8")):
            p["str_product_name"] = p.get("str_product_name") or p.get("product_name_from_dtl") or ""
            portal.append(p)
    rows, bad, missed = [], [], 0
    for kind in ("state", "cdsco", "spurious"):
        if not (RAW / f"{m}_{kind}.pdf").exists():
            continue
        good, check = read(RAW / f"{m}_{kind}.pdf")
        rows += good + check
        bad += check
        missed += len(gaps(good + check))
    pool, hit, field, wrong = list(portal), 0, dict(batch=0, expiry=0, product=0, maker=0), []
    for r in rows:
        def close(p):
            return (norm(p["str_batch_no"]) == norm(r["batch"])) * 4 + same(p["str_product_name"], r["product"]) * 2 \
                + (month(p["dt_expiry_date"]) == month(r["exp"])) + same(p["str_manufactured_by"][:40], tidy(r["maker"])[:40])
        best = max(pool, key=close, default=None)
        if best is None or close(best) < 3:
            wrong.append(("no portal row", tidy(r["batch"]), tidy(r["product"])[:40]))
            continue
        pool.remove(best)
        hit += 1
        ok = dict(batch=[norm(b) for b in batches(best["str_batch_no"])] == [norm(b) for b in batches(r["batch"])],
                  expiry=month(best["dt_expiry_date"]) == month(r["exp"]),
                  product=same(best["str_product_name"], r["product"]),
                  maker=same(maker_key(best["str_manufactured_by"]), maker_key(r["maker"]))
                  or not (batches(best["str_manufactured_by"]) or batches(r["maker"])))
        for k, v in ok.items():
            field[k] += v
            if not v:
                p = {"batch": "str_batch_no", "expiry": "dt_expiry_date", "product": "str_product_name", "maker": "str_manufactured_by"}[k]
                wrong.append((k, tidy(r[{"expiry": "exp"}.get(k, k)])[:60], tidy(best[p])[:60]))
    wrong += [("portal row not read from the PDF", p["str_batch_no"], p["str_product_name"][:50]) for p in pool]
    return dict(month=m, pdf_rows_read=len(rows), serials_missed=missed, rows_to_review=len(bad),
                portal_rows=len(portal), rows_found=round(hit / max(len(rows) + missed, len(portal)), 4),
                fields={k: round(v / hit, 4) for k, v in field.items()}), wrong


if __name__ == "__main__":
    out, wrong = score(sys.argv[1])
    print(json.dumps(out))
    for w in wrong[:14]:
        print("  ", *w, sep=" | ")

"""600 pairs for two people to label apart: one row from a CDSCO PDF, one from the portal.

python -m eval.pairs make                     writes eval/pairs.json and eval/pairs.html
python -m eval.pairs score a.json b.json      agreement (Cohen's kappa), then our matcher on the pairs both agree on

Half are the closest portal row to the PDF row, wording differences first. Half are the next closest, which is usually another batch.
The page does not say which is which.
"""
import json
import random
import subprocess
import sys
from collections import Counter
from pathlib import Path

from ledger.clean import month, norm, tidy
from ledger.fetch import RAW
from ledger.read_pdf import read
from ledger.score_pdf import same

HERE = Path(__file__).parent
MONTHS = ("APR-2025", "MAY-2025", "JUN-2025")


def rows():
    pdf, portal = [], []
    for m in MONTHS:
        for kind in ("state", "cdsco", "spurious"):
            if (RAW / f"{m}_{kind}.pdf").exists():
                pdf += [dict(batch=tidy(r["batch"]), exp=month(r["exp"]) or "", product=tidy(r["product"]), maker=tidy(r["maker"])) for r in read(RAW / f"{m}_{kind}.pdf")[0]]
        for kind in ("nsq", "spurious"):
            portal += [dict(batch=tidy(p["str_batch_no"]), exp=month(p["dt_expiry_date"]) or "", product=tidy(p.get("str_product_name") or p.get("product_name_from_dtl") or ""),
                            maker=tidy(p["str_manufactured_by"])) for p in json.loads((RAW / f"{kind}_{m}.json").read_text(encoding="utf8"))]
    return pdf, portal


def close(a, b):
    from difflib import SequenceMatcher
    x, y = norm(a["batch"]), norm(b["batch"])
    return 5 * SequenceMatcher(None, x, y).ratio() + 3 * (x == y) + (a["exp"] == b["exp"]) + (a["maker"][:12].lower() == b["maker"][:12].lower())


def make():
    rng = random.Random(42)
    pdf, portal = rows()
    first, second = [], []
    for a in pdf:
        near = sorted(portal, key=lambda b: close(a, b) + 2 * (close(a, b) > 5 and same(a["product"], b["product"])), reverse=True)[:2]
        first.append((a, near[0]))
        second.append((a, near[1]))
    rng.shuffle(first)
    first.sort(key=lambda p: p[0] == p[1])  # rows written differently in the two places come first
    second.sort(key=lambda p: close(*p), reverse=True)
    pairs = first[:300] + second[:300]
    rng.shuffle(pairs)
    pairs = [dict(id=i + 1, a=a, b=b) for i, (a, b) in enumerate(pairs)]
    (HERE / "pairs.json").write_text(json.dumps(pairs, ensure_ascii=False, indent=0) + "\n", encoding="utf8", newline="\n")
    page = (HERE / "pairs_page.html").read_text(encoding="utf8").replace("[/*PAIRS*/]", json.dumps(pairs, ensure_ascii=False).replace("<", "\\u003c"))
    (HERE / "pairs.html").write_text(page, encoding="utf8", newline="\n")
    print(len(pdf), "PDF rows,", len(portal), "portal rows,", len(pairs), "pairs,", sum(p["a"] != p["b"] for p in pairs), "written differently")


def kappa(x, y):
    n = len(x)
    seen = sum(a == b for a, b in zip(x, y)) / n
    cx, cy = Counter(x), Counter(y)
    chance = sum(cx[k] * cy[k] for k in cx) / n / n
    return 1.0 if chance == 1 else (seen - chance) / (1 - chance)


def score(one, two):
    x, y = (json.loads(Path(f).read_text(encoding="utf8"))["answers"] for f in (one, two))
    ids = [str(p["id"]) for p in json.loads((HERE / "pairs.json").read_text(encoding="utf8"))]
    missing = [i for i in ids if i not in x or i not in y]
    if missing:
        raise SystemExit(f"{len(missing)} pairs are not labelled by both, first: {missing[:5]}")
    agreed = {i: x[i] for i in ids if x[i] == y[i] and x[i] != "unsure"}
    ours = json.loads(subprocess.run(["node", str(HERE / "pairs.ts")], capture_output=True, text=True, check=True).stdout)
    hit = lambda want, *got: sum(agreed[i] == want and ours[i] in got for i in agreed)
    tp, fp, asked = hit("same", "MATCH"), hit("different", "MATCH"), hit("same", "NEAR")
    total = sum(v == "same" for v in agreed.values())
    out = dict(pairs=len(ids), kappa=round(kappa([x[i] for i in ids], [y[i] for i in ids]), 3), agreed=len(agreed),
               match_precision=round(100 * tp / (tp + fp), 1) if tp + fp else None, recall_match=round(100 * tp / total, 1), recall_match_or_asked=round(100 * (tp + asked) / total, 1))
    (HERE / "pairs_results.json").write_text(json.dumps(out, indent=1) + "\n", encoding="utf8", newline="\n")
    print(json.dumps(out))


if __name__ == "__main__":
    make() if sys.argv[1:2] == ["make"] else score(*sys.argv[2:4])

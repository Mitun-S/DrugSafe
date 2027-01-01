"""Counts what brain/src/test/.../NearTest.kt wrote down: full look against near look.  python proof/near.py said.txt [more.txt ...]"""
import json
import statistics
import sys
from collections import Counter

rows = [json.loads(x) for f in sys.argv[1:] for x in open(f, encoding="utf8") if x.lstrip().startswith('{"n"')]
for how in ("full", "look"):
    e = [(r["kind"], r[how]) for r in rows]
    print(how, len(e), "packs;", dict(sorted(Counter(f"{k} {x['answer']}" for k, x in e).items())), "; batch right", sum(x["batch_right"] for _, x in e),
          "; reading until the answer, middle", statistics.median(x["read_ms"] for _, x in e), "ms, slowest in twenty", sorted(x["read_ms"] for _, x in e)[int(len(e) * .95)], "ms; pictures", sum(x["pictures"] for _, x in e), "near", sum(x["near"] for _, x in e))
worse = [r["n"] for r in rows if r["kind"] == "listed" and r["full"]["answer"] == "MATCH" and r["look"]["answer"] != "MATCH"]
print("match with the full look only:", worse, "; listed called not listed:", [r["n"] for r in rows for h in ("full", "look") if r["kind"] == "listed" and r[h]["answer"] == "NOT_LISTED"])

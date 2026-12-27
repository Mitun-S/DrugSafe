"""Add up the photo results. python -m eval.summary data/raw/packs_tune"""
import glob
import json
import statistics as st
import sys

R = {r["file"]: r for f in glob.glob(sys.argv[1] + "/out_*.json") for r in json.load(open(f, encoding="utf8"))}.values()
for w in (False, True):
    for k in ("listed", "sister"):
        s = [r for r in R if r["worn"] == w and r["want"] == k]
        if s:
            c = lambda key, a: sum(r[key] == a for r in s)
            print("worn " if w else "clear", k, len(s), "| batch read", sum(r["readOk"] for r in s), "| expiry read", sum(r["expRead"] == r["exp"] for r in s),
                  "|", *[f"{key}: " + " ".join(f"{a} {c(key, a)}" for a in ("MATCH", "NEAR", "NOT_LISTED", "UNREAD")) for key in ("plain", "pic")])
print("median ms", st.median(r["ms"] for r in R), "lines", st.median(r["lines"] for r in R))
for r in [r for r in R if not r["readOk"] or r["expRead"] != r["exp"]][:int(sys.argv[2]) if len(sys.argv) > 2 else 8]:
    print(r["file"], r["printed"], "->", r["read"], r["labelled"], r["exp"], "->", r["expRead"], r["pic"], r.get("margin"), "|", r["text"][:120])

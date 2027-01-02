"""Counts what brain/src/test/.../BlindTest.kt wrote down.  python proof/blind.py said.txt [more.txt ...]"""
import json
import statistics
import sys
from collections import Counter


def count(rows):
    listed, other = [r for r in rows if r["kind"] == "listed"], [r for r in rows if r["kind"] != "listed"]
    said = lambda part, *a: sum(r["answer"] in a for r in part)
    ms = sorted(r["ms"] for r in rows if r["ms"] >= 0)
    return dict(packs=len(rows), listed=len(listed), other=len(other), listed_called_not_listed=said(listed, "NOT_LISTED"), others_called_match=said(other, "MATCH"),
                listed_match=said(listed, "MATCH"), listed_near=said(listed, "NEAR"), listed_no_answer=said(listed, "NONE"), other_not_listed=said(other, "NOT_LISTED"), other_near=said(other, "NEAR"), other_no_answer=said(other, "NONE"),
                near_with_a_missing_fact=sum(r["answer"] == "NEAR" and r["fact_missing"] for r in rows), near_before_it_was_asked=sum(r["answer"] == "NEAR" and r["fact_missing"] and r["asked_ms"] < 0 for r in rows),
                pictures_without_a_way_on=sum(r["silent"] for r in rows), batch_right=sum(r["batch_right"] for r in rows), expiry_read=sum(r["exp_read"] for r in rows), expiry_wrong=sum(r["exp_read"] and not r["exp_right"] for r in rows),
                middle_ms=statistics.median(ms), slowest_in_twenty_ms=ms[int(len(ms) * .95)], middle_pictures=statistics.median(r["pictures"] for r in rows), kinds=dict(sorted(Counter(f"{r['kind']} {r['answer']}" for r in rows).items())))


def load(files): return sorted((json.loads(x) for f in files for x in open(f, encoding="utf8") if x.lstrip().startswith('{"n"')), key=lambda r: int(r["n"]))


if __name__ == "__main__":
    print(json.dumps(count(load(sys.argv[1:])), indent=1))

"""Set R, the table: python proof/exam_r.py facts/*.jsonl"""
import json
import sys


def line(rs):
    known = [r for r in rs if r["month"] is not None]
    ms = sorted({(r["photo"], r["ms"]) for r in rs}, key=lambda x: x[1])
    return dict(photos=len({r["photo"] for r in rs}), dates=len(rs), found=round(sum(r["found"] for r in rs) / len(rs), 4), read_without_a_mistake=round(sum(r["wrong"] == 0 for r in rs) / len(rs), 4),
                one_letter_wrong=round(sum(r["wrong"] == 1 for r in rs) / len(rs), 4), letters_wrong=round(sum(min(r["wrong"], r["letters"]) for r in rs) / sum(r["letters"] for r in rs), 4),
                forms_the_app_knows=len(known), month_right_there=round(sum(r["month"] for r in known) / max(1, len(known)), 4), median_ms_on_github=ms[len(ms) // 2][1])


def best(pair):
    """What the live scan has after both looks."""
    a = min(pair, key=lambda r: r["wrong"])
    return dict(a, month=None if a["month"] is None else any(r["month"] for r in pair), found=any(r["found"] for r in pair), ms=sum(r["ms"] for r in pair))


def main(files):
    rows, out = [json.loads(x) for f in files for x in open(f, encoding="utf8")], {}
    for name in sorted({r["reader"] for r in rows}):
        rs = [r for r in rows if r["reader"] == name]
        by = {}
        for r in rs:
            by.setdefault((r["photo"], r.get("k")), []).append(r)
        for look, said in ((1, "first look"), (2, "closer look")):
            some = [r for r in rs if r.get("look", 1) == look]
            if some:
                out[f"{name}, {said}"] = line(some)
        if any(r.get("look") == 2 for r in rs):
            out[f"{name}, both looks"] = line([best(p) for p in by.values()])
    print("{\n" + ",\n".join(f' "{k}": {json.dumps(v)}' for k, v in out.items()) + "\n}")


main(sys.argv[1:])

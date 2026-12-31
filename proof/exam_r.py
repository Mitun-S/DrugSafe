"""Set R, the table: python proof/exam_r.py facts/*.jsonl"""
import json
import sys


def main(files):
    rows = [json.loads(line) for f in files for line in open(f, encoding="utf8")]
    out = {}
    for name in sorted({r["reader"] for r in rows}):
        rs = [r for r in rows if r["reader"] == name]
        known = [r for r in rs if r["month"] is not None]
        ms = sorted({(r["photo"], r["ms"]) for r in rs}, key=lambda x: x[1])
        out[name] = dict(photos=len(ms), dates=len(rs), found=round(sum(r["found"] for r in rs) / len(rs), 4), read_without_a_mistake=round(sum(r["wrong"] == 0 for r in rs) / len(rs), 4), one_letter_wrong=round(sum(r["wrong"] == 1 for r in rs) / len(rs), 4),
                         letters_wrong=round(sum(min(r["wrong"], r["letters"]) for r in rs) / sum(r["letters"] for r in rs), 4), forms_the_app_knows=len(known), month_right_there=round(sum(r["month"] for r in known) / max(1, len(known)), 4),
                         median_ms_on_github=ms[len(ms) // 2][1])
    print(json.dumps(out, indent=1))


main(sys.argv[1:])

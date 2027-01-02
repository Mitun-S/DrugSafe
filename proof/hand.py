"""Collects what the app did with real handwriting (marks: proof/marks_paper.yaml) from the GitHub runs. No number is typed by hand.

    python proof/hand.py 123 456     run of the learning part, run of the blind part (or only the first); needs gh. Writes proof/hand.json and the table in README.md
    python proof/hand.py             only the table in README.md
"""
import json
import re
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

HERE = Path(__file__).resolve().parent
gh = lambda *a: subprocess.run(["gh", *a], capture_output=True, text=True, encoding="utf8", check=True).stdout


def read(run, part):
    jobs = json.loads(gh("api", f"repos/Mitun-S/DrugSafe/actions/runs/{run}/jobs?per_page=100"))["jobs"]
    with ThreadPoolExecutor(8) as pool: logs = list(pool.map(lambda j: gh("api", "--allow-escape-sequences", f"repos/Mitun-S/DrugSafe/actions/jobs/{j['id']}/logs"), jobs))
    shares = []
    for j, log in zip(jobs, logs):
        found = re.findall(part + r": (\{.*\})", log)
        if len(found) != 1: raise SystemExit(f"{j['name']}: {len(found)} results")
        shares.append(json.loads(found[0]))
    if sorted(s["share"] for s in shares) != list(range(8)): raise SystemExit("a share is missing")
    add = lambda k: sum(s[k] for s in shares)
    out = {k: add(k) for k in shares[0] if k not in ("part", "share", "wrong", "page_ms")}
    return dict(run=run, **out, wrong=sorted(w for s in shares for w in s["wrong"]), page_ms=sorted(t for s in shares for t in s["page_ms"]))


def table(parts):
    share = lambda a, b: f"{a} of {b}" + (f" ({a / b:.{2 if 0 < a / b < .001 else 1}%})" if b else "")
    yes = lambda ok: "met" if ok else "**missed**"
    rows = []
    for key, name in (("learn", "Learning part"), ("blind", "Blind part, opened once")):
        p = parts.get(key)
        if not p: continue
        rows += [(f"{name}: handwritten words read right, letter by letter, by the app alone", share(p["read_letter_by_letter"], p["words"]), ""),
                 (f"{name}: words for which the app suggests a name", share(p["got_a_suggestion"], p["words"]), ""),
                 (f"{name}: the right name is among the suggested ones, at least 80%", share(p["right_one_among_them"], p["got_a_suggestion"]), yes(p["got_a_suggestion"] and p["right_one_among_them"] >= .8 * p["got_a_suggestion"])),
                 (f"{name}: words that are not on our list of names, and still get one: at most 5%", share(p["not_on_our_list_but_named"], p["words"] - p["name_on_our_list"]), yes(p["not_on_our_list_but_named"] <= .05 * (p["words"] - p["name_on_our_list"])))]
    p = parts["learn"]; t = p["page_ms"]
    rows += [("Pages put together from these words: lines on them, lines the app cut out", f"{p['lines_on_them']}, {p['lines_cut']}", ""), ("From photo to lines on a GitHub computer, middle and slowest: 8 seconds at most", f"{t[len(t) // 2] / 1000:.1f} s, {t[-1] / 1000:.1f} s", yes(t[-1] <= 8000))]
    return ["| Mark | Result | |", "|---|---|---|"] + [f"| {m} | {r} | {ok} |" for m, r, ok in rows]


def main():
    file = HERE / "hand.json"
    if sys.argv[1:]:
        parts = {k: read(r, k) for k, r in zip(("learn", "blind"), sys.argv[1:])}
        file.write_text(json.dumps(parts, indent=1, ensure_ascii=False) + "\n", encoding="utf8", newline="\n")
    lines = table(json.loads(file.read_text(encoding="utf8"))); print("\n".join(lines))
    page = HERE.parent / "README.md"; text = page.read_text(encoding="utf8"); a, b = "<!-- hand: written by proof/hand.py -->", "<!-- end of hand -->"
    page.write_text(text[:text.index(a) + len(a)] + "\n" + "\n".join(lines) + "\n" + text[text.index(b):], encoding="utf8", newline="\n")


if __name__ == "__main__":
    main()

"""Collects the numbers of the scan and the medicine box (marks: proof/marks_v10.yaml) from the GitHub runs of one commit. No number is typed by hand.

    python proof/box.py      reads the runs named in proof/box_runs.json (needs gh), writes proof/box.json and proof/BOX.md
"""
import json
import re
import subprocess
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO = "Mitun-S/DrugSafe"
gh = lambda *a: subprocess.run(["gh", *a], capture_output=True, text=True, encoding="utf8", check=True).stdout


def logs(one):
    run, attempt = str(one).split("/") if "/" in str(one) else (str(one), "1")
    jobs = [j for p in (1, 2) for j in json.loads(gh("api", f"repos/{REPO}/actions/runs/{run}/attempts/{attempt}/jobs?per_page=100&page={p}"))["jobs"]]
    with ThreadPoolExecutor(6) as pool:
        text = pool.map(lambda j: gh("api", "--allow-escape-sequences", f"repos/{REPO}/actions/jobs/{j['id']}/logs"), jobs)
        return [(j["name"], j["conclusion"] == "success", t) for j, t in zip(jobs, text)]


def numbers(pattern, text):
    m = re.search(pattern, text)
    if not m: raise SystemExit("not found in the logs: " + pattern)
    return [float(x) if "." in x else int(x) for x in m.groups()]


def main():
    runs = json.loads((HERE / "box_runs.json").read_text(encoding="utf8"))
    app, near, things, faults = [[logs(r) for r in runs[k]] for k in ("app", "near", "things", "faults")]
    every = [x for run in app for x in run]
    def job(part): return "\n".join(t for n, _, t in app[-1] if part in n)
    packs, planted, missed, false = numbers(r"boxes 50, packs (\d+), planted (\d+), missed (\d+), false warnings (\d+)", job("BoxTest"))
    new, silent = numbers(r"new list: (\d+) packs, without a warning (\d+)", job("BoxTest"))
    lines, right, marked, wrong = numbers(r"made bills 36, lines (\d+), right (\d+) \(.*?\), with a mark (\d+), wrong without a mark (\d+)", job("BillTest"))
    of, shown, names, strengths, bad, whole, falsely = numbers(r"ingredients (\d+), shown (\d+), wrong names (\d+); strengths shown (\d+), wrong (\d+); called complete (\d+), falsely (\d+)", job("PartsTest"))
    looks, stuck = numbers(r"looks after 8 s without an answer (\d+), without a choice (\d+)", job("SecondTest"))
    asked, early = numbers(r"near matches with a missing fact (\d+), said before it was asked for (\d+)", job("SecondTest"))
    steps, gone = numbers(r"warnings followed through (\d+) steps, gone (\d+)", job("SecondTest"))
    changed, wrongly = numbers(r"orders tried with other ingredients (\d+), named wrongly (\d+)", job("BoxTest"))
    pages, foreign = numbers(r"pages behind the warnings (\d+), not official (\d+)", job("BoxTest"))
    walks = [(n, ok) for n, ok, _ in every if n.startswith("emulator")]
    ends = [int(x) for n, _, t in every if "exam" in n for x in re.findall(r"ends: (\d+) x MATCH", t)]
    rows = [json.loads(m) for run in near for _, _, t in run for m in re.findall(r'(\{"n":.*\})', t)]
    def count(how, kind, answer): return sum(r["kind"] == kind and r[how]["answer"] == answer for r in rows)
    kinds = sorted({r["kind"] for r in rows}); listed = sum(r["kind"] == "listed" for r in rows); other = len(rows) - listed
    same = sum(r["full"]["answer"] == r["look"]["answer"] for r in rows)
    said = [dict((k.strip(), int(v)) for k, v in re.findall(r"([\w ]+)=(\d+)", m)) for run in things for _, _, t in run for m in re.findall(r"learn: \{(.*?)\}", t)]
    shownthings, answered = sum(sum(d.values()) for d in said), sum(v for d in said for k, v in d.items() if not k.endswith("NONE"))
    planted_ = [ok for run in faults for n, ok, _ in run if n != "names"]
    tests = [(n, ok) for n, ok, _ in every if not n.startswith("emulator")]
    share = lambda a, b: f"{a} of {b} ({a / b:.1%})"
    table = [  # mark, result, met
        ("Photos of things that are no medicine, learning part, that get an answer: 0. The blind part is still closed", f"{answered} of {shownthings}", answered == 0),
        ("Near look gives the same answer as the full look, 100 made packs", f"{same} of {len(rows)}", same >= len(rows) - 1),
        ("Listed packs called \"Not listed\", the same packs: 0", f"{count('look', 'listed', 'NOT_LISTED')} of {listed}", count("look", "listed", "NOT_LISTED") == 0),
        ("Other packs called \"Match\", the same packs: 0", f"{sum(count('look', k, 'MATCH') for k in kinds if k != 'listed')} of {other}", all(count("look", k, "MATCH") == 0 for k in kinds if k != "listed")),
        ("Near match said before its missing fact was asked for: 0", f"{early} of {asked}", early == 0),
        ("Pictures later than 8 seconds without an answer that offer no other way: 0", f"{stuck} of {looks}", stuck == 0),
        ("Ingredients shown that are wrong, 120 made packs: at most 1%", share(names, shown) + f"; shown are {shown} of {of}", names <= .01 * shown),
        ("Strengths shown that are wrong, the same packs: at most 1%", share(bad, strengths), bad <= .01 * strengths),
        ("Packs falsely called completely read, so that an order could be named wrongly: 0", f"{falsely} of {whole}", falsely == 0),
        ("Planted dangers missed, 50 made boxes: 0", f"{missed} of {planted}", missed == 0),
        ("False warnings in these boxes: at most 1 in 50 packs", f"{false} in {packs} packs", false <= .02 * packs),
        ("Warnings that go away after a scan, a bill line or an edit of the same pack: 0", f"{gone} in {steps} steps", gone == 0),
        ("An order named for a pack with other ingredients: 0", f"{wrongly} of {changed}", wrongly == 0),
        ("Pages behind the warnings that are not official: 0", f"{foreign} of {pages}", foreign == 0),
        ("Packs of the new list without a warning after the change from October to November: 0", f"{silent} of {new}", silent == 0),
        ("Lines of made bills read right: at least 90%. No real bill was tried", share(right, lines) + f"; {marked} lines carry a mark", right >= .9 * lines),
        ("Wrong lines without a mark: 0", str(wrong), wrong == 0),
        ("200 scans in a row on an emulator that end with \"Match\"", ", ".join(map(str, ends)), all(e == 200 for e in ends)),
        ("Walks through the app on an emulator without a fault, each part twice", f"{sum(ok for _, ok in walks)} of {len(walks)}", all(ok for _, ok in walks)),
        ("Test jobs green", f"{sum(ok for _, ok in tests)} of {len(tests)}", all(ok for _, ok in tests)),
        ("Faults planted on purpose that a test notices", f"{sum(planted_)} of {len(planted_)}" + ("" if all(ok for _, ok in tests) else "; does not count, because a test was red without a fault too"), all(planted_) and all(ok for _, ok in tests)),
    ]
    (HERE / "box.json").write_text(json.dumps(dict(runs=runs, rows=[dict(mark=m, result=r, met=ok) for m, r, ok in table]), indent=1, ensure_ascii=False) + "\n", encoding="utf8", newline="\n")
    text = ["# Scan and medicine box", "", "Written by `proof/box.py` from the runs named in `proof/box_runs.json`. Marks: `proof/marks_v10.yaml`. Packs, boxes and bills are drawn by a program, not real ones. Nothing here was measured on a phone.", "", "| Mark | Result | |", "|---|---|---|"]
    text += [f"| {m} | {r} | {'met' if ok else '**missed**'} |" for m, r, ok in table]
    (HERE / "BOX.md").write_text("\n".join(text) + "\n", encoding="utf8", newline="\n")
    print("\n".join(text))


if __name__ == "__main__":
    main()

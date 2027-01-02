"""Collects the numbers of the scan and the medicine box (marks: proof/marks_v10.yaml) from the GitHub runs of one commit. No number is typed by hand.

    python proof/box.py      reads the runs named in proof/box_runs.json (needs gh), writes proof/box.json, proof/BOX.md and the table in README.md
    python proof/box.py readme   only the table in README.md
"""
import json
import re
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
REPO = "Mitun-S/DrugSafe"
gh = lambda *a: subprocess.run(["gh", *a], capture_output=True, text=True, encoding="utf8", check=True).stdout


def logs(one):
    run, attempt = str(one).split("/") if "/" in str(one) else (str(one), "1")
    jobs = [j for p in (1, 2) for j in json.loads(gh("api", f"repos/{REPO}/actions/runs/{run}/attempts/{attempt}/jobs?per_page=100&page={p}"))["jobs"] if j["conclusion"] != "skipped"]
    with ThreadPoolExecutor(6) as pool:
        text = pool.map(lambda j: gh("api", "--allow-escape-sequences", f"repos/{REPO}/actions/jobs/{j['id']}/logs"), jobs)
        return [(j["name"], j["conclusion"] == "success", t) for j, t in zip(jobs, text)]


def numbers(pattern, text):
    m = re.search(pattern, text)
    if not m: raise SystemExit("not found in the logs: " + pattern)
    return [float(x) if "." in x else int(x) for x in m.groups()]


def main():
    runs = json.loads((HERE / "box_runs.json").read_text(encoding="utf8"))
    app, near, things, faults, closed, made, fresh, last, more, live = [[logs(r) for r in runs[k]] for k in ("app", "near", "things", "faults", "things_blind", "set_t", "set_u", "set_v", "more", "live")]
    every = [x for run in app for x in run]
    def job(part): return "\n".join(t for n, _, t in app[-1] if part in n)
    packs, planted, missed, false = numbers(r"boxes 50, packs (\d+), planted (\d+), missed (\d+), false warnings (\d+)", job("BoxTest"))
    new, silent = numbers(r"new list: (\d+) packs, without a warning (\d+)", job("BoxTest"))
    lines, right, marked, wrong = numbers(r"made bills 36, lines (\d+), right (\d+) \(.*?\), with a mark (\d+), wrong without a mark (\d+)", job("BillTest"))
    of, shown, names, strengths, bad, whole, falsely = numbers(r"ingredients (\d+), shown (\d+), wrong names (\d+); strengths shown (\d+), wrong (\d+); called complete (\d+), falsely (\d+)", job("PartsTest"))
    looks, stuck = numbers(r"looks after 8 s without an answer (\d+), without a choice (\d+)", job("SecondTest"))
    asked, early = numbers(r"near matches with a missing fact (\d+), said before it was asked for (\d+)", job("SecondTest"))
    of_all, all_match, all_near, all_none, all_hidden = numbers(r"all (\d+) listed batches: match (\d+), near (\d+), no batch read (\d+), called not listed (\d+)", job("SecondTest"))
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
    opened = [dict((k.strip(), int(v)) for k, v in re.findall(r"([\w ]+)=(\d+)", m)) for run in closed for _, _, t in run for m in re.findall(r"blind: \{(.*?)\}", t)]
    shownblind, answeredblind = sum(sum(d.values()) for d in opened), sum(v for d in opened for k, v in d.items() if not k.endswith("NONE"))
    food, foodwarned = sum(v for d in opened for k, v in d.items() if k.startswith("product")), sum(v for d in opened for k, v in d.items() if k.startswith("product") and k.endswith(("MATCH", "NEAR")))
    from blind import count as counted
    def twice(run_):
        said = [sorted((json.loads(m) for run in run_ for name, _, t in run if f"({n}, " in name for m in re.findall(r'(\{"n":.*\})', t)), key=lambda r: int(r["n"])) for n in (1, 2)]
        bare = [[{k: v for k, v in r.items() if k != "read_ms"} for r in rows] for rows in said]
        return counted(said[0]), sum(a != b for a, b in zip(*bare)) + abs(len(said[0]) - len(said[1]))
    real = [dict((k.strip(), int(v)) for k, v in re.findall(r"([\w ]+)=(\d+)", m)) for run in more for _, _, t in run for m in re.findall(r"real: \{(.*?)\}", t)][-1]; hit = lambda w: sum(v for k, v in real.items() if k.endswith(" " + w))
    old = {}
    for run in more:
        for n, ok, t in run:
            if n.startswith("android"): old.setdefault(re.search(r"^\S+ Android (\S+)", t, re.M)[1] if re.search(r"^\S+ Android (\S+)", t, re.M) else n, []).append(ok)
    pagejobs = [ok for run in live for _, ok, _ in run]
    planted_ = [ok for run in faults for n, ok, _ in run if n != "names"]
    tests = [(n, ok) for n, ok, _ in every if not n.startswith("emulator")]
    share = lambda a, b: f"{a} of {b} ({a / b:.1%})"
    table = [  # mark, result, met
        ("Photos of things that are no medicine, learning part, that get an answer: 0", f"{answered} of {shownthings}", answered == 0),
        ("The same for the blind part, opened once, before any repair: 0", f"{answeredblind} of {shownblind}", answeredblind == 0),
        ("Photos of products with a printed date, mostly food, called \"Match\" or \"Near match\", blind part: 0", f"{foodwarned} of {food}", foodwarned == 0),
        ("Every listed batch, one by one, printed as the list writes it and read without a mistake, called \"Not listed\": 0", f"{all_hidden} of {of_all}", all_hidden == 0),
        *[row for name, (t, differ) in (("Blind set T, 300 new made packs, opened once, before any repair", twice(made)), ("Set U, 300 other new packs, opened once, after the first repair", twice(fresh)), ("Set V, 300 more new packs, opened once, after the second repair", twice(last))) for row in (
            (f"{name}: listed packs called \"Not listed\": 0", f"{t['listed_called_not_listed']} of {t['listed']}", t["listed_called_not_listed"] == 0),
            (f"{name}: other packs called \"Match\": 0", f"{t['others_called_match']} of {t['other']}", t["others_called_match"] == 0),
            (f"{name}: \"Near match\" before the missing fact was asked for: 0", f"{t['near_before_it_was_asked']} of {t['near_with_a_missing_fact']}", t["near_before_it_was_asked"] == 0),
            (f"{name}: pictures later than 8 seconds without an answer, a question or another way: 0", str(t["pictures_without_a_way_on"]), t["pictures_without_a_way_on"] == 0),
            (f"{name}: listed packs with \"Match\", \"Near match\", no answer within 20 seconds", f"{t['listed_match']}, {t['listed_near']}, {t['listed_no_answer']}", None),
            (f"{name}: other packs with \"Not listed\", \"Near match\", no answer within 20 seconds", f"{t['other_not_listed']}, {t['other_near']}, {t['other_no_answer']}", None),
            (f"{name}: an expiry that was read and is wrong", f"{t['expiry_wrong']} of {t['expiry_read']}", None),
            (f"{name}: the same work again, packs with another result: 0", f"{differ} of {t['packs']}", differ == 0))],
        ("Photos found under the names of medicines on Wikimedia, nearly all without a readable batch. They show only whether a wrong warning comes, not how well real packs are read: \"Match\", \"Near match\", \"Not listed\", no answer", f"{hit('MATCH')}, {hit('NEAR')}, {hit('NOT_LISTED')}, {hit('NONE')}", None),
        *[(f"Walk with the camera on an emulator with Android {v}, twice", f"{sum(o)} of {len(o)}", all(o)) for v, o in sorted(old.items(), key=lambda x: int(re.sub(r"\D.*", "", x[0]) or 0))],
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
        ("Jobs of the live page green: three browsers, three languages, network off", f"{sum(pagejobs)} of {len(pagejobs)}", all(pagejobs)),
        ("Test jobs green", f"{sum(ok for _, ok in tests)} of {len(tests)}", all(ok for _, ok in tests)),
        ("Faults planted on purpose that a test notices", f"{sum(planted_)} of {len(planted_)}" + ("" if all(ok for _, ok in tests) else "; does not count, because a test was red without a fault too"), all(planted_) and all(ok for _, ok in tests)),
    ]
    (HERE / "box.json").write_text(json.dumps(dict(runs=runs, rows=[dict(mark=m, result=r, met=ok) for m, r, ok in table]), indent=1, ensure_ascii=False) + "\n", encoding="utf8", newline="\n")
    text = ["# Scan and medicine box", "", "Written by `proof/box.py` from the runs named in `proof/box_runs.json`. Marks: `proof/marks_v10.yaml`. Packs, boxes and bills are drawn by a program, not real ones. Nothing here was measured on a phone.", "", "| Mark | Result | |", "|---|---|---|"]
    text += [f"| {m} | {r} | {'' if ok is None else 'met' if ok else '**missed**'} |" for m, r, ok in table]
    (HERE / "BOX.md").write_text("\n".join(text) + "\n", encoding="utf8", newline="\n")
    print("\n".join(text))


SHORT = ("The same for the blind part", "Every listed batch", "Blind set T, 300 new made packs, opened once, before any repair: listed packs called", "Set U, 300 other new packs, opened once, after the first repair: listed packs called", "Set V, 300 more new packs, opened once, after the second repair: listed packs called",
         "Blind set T, 300 new made packs, opened once, before any repair: other", "Set U, 300 other new packs, opened once, after the first repair: other", "Set V, 300 more new packs, opened once, after the second repair: other", "Planted dangers missed", "False warnings", "Packs of the new list", "Lines of made bills",
         "200 scans", "Walk with the camera", "Jobs of the live page", "Faults planted")


def readme():
    """Puts the main lines of proof/box.json into README.md."""
    rows = [r for r in json.loads((HERE / "box.json").read_text(encoding="utf8"))["rows"] if r["met"] is not None and r["mark"].startswith(SHORT)]
    page = HERE.parent / "README.md"; text = page.read_text(encoding="utf8"); a, b = "<!-- box: written by proof/box.py -->", "<!-- end of box -->"
    name = lambda m: m.replace("The same for the blind part, opened once, before any repair", "Blind photos of things that are no medicine, opened once, that get an answer")
    lines = ["| Mark | Result | |", "|---|---|---|"] + [f"| {name(r['mark'])} | {r['result']} | {'met' if r['met'] else '**missed**'} |" for r in rows]
    page.write_text(text[:text.index(a) + len(a)] + "\n" + "\n".join(lines) + "\n" + text[text.index(b):], encoding="utf8", newline="\n")


if __name__ == "__main__":
    if sys.argv[1:] != ["readme"]: main()
    readme()

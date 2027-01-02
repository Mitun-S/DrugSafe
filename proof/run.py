"""Collects every number we show into proof/results.json. No number is typed by hand.

    python proof/run.py fetch FOLDER     brings the exam and the logs of the GitHub runs named in proof/runs.json (needs gh)
    python proof/run.py FOLDER           counts, writes proof/results.json and proof/RESULTS.md
"""
import json
import re
import statistics
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
REPO = "Mitun-S/DrugSafe"
gh = lambda *a: subprocess.run(["gh", *a], capture_output=True, text=True, encoding="utf8", check=True).stdout


def fetch(to):
    runs = json.loads((HERE / "runs.json").read_text(encoding="utf8"))
    for kind, ids in runs.items():
        for n, one in enumerate(ids):
            run, attempt = str(one).split("/") if "/" in str(one) else (str(one), "1")
            if kind == "exam":
                if not (to / "exam").exists(): subprocess.run(["gh", "run", "download", run, "-R", REPO, "-D", str(to / "exam")], check=True)
                continue
            jobs = json.loads(gh("api", f"repos/{REPO}/actions/runs/{run}/attempts/{attempt}/jobs?per_page=100"))["jobs"]
            def log(j):
                f = to / kind / f"{n}" / (re.sub(r"\W+", "_", j["name"]) + ".log")
                f.parent.mkdir(parents=True, exist_ok=True)
                if not f.exists():
                    f.write_text(j["conclusion"] + "\n" + gh("api", "--allow-escape-sequences", f"repos/{REPO}/actions/jobs/{j['id']}/logs"), encoding="utf8")
            with ThreadPoolExecutor(3) as p:
                list(p.map(log, jobs))


def exam(folder):
    import score
    out, facts = {}, {}
    for name in ("first", "again"):
        parts = [json.loads(x) for p in sorted((folder / "exam").glob(f"exam-{name}-*/facts.jsonl")) for x in p.read_text(encoding="utf8").splitlines()]
        assert len({f["n"] for f in parts}) == len(parts) == 300, f"{name}: {len(parts)} packs"
        facts[name] = sorted(parts, key=lambda f: f["n"])
    bare = lambda f: json.dumps({k: v for k, v in f.items() if k != "read_ms"}, sort_keys=True)
    out["packs_different_between_two_runs"] = sum(bare(a) != bare(b) for a, b in zip(facts["first"], facts["again"]))
    scored = []
    for name in facts:
        d = folder / f"counted_{name}"
        d.mkdir(exist_ok=True)
        (d / "facts.jsonl").write_text("\n".join(json.dumps(f) for f in facts[name]), encoding="utf8")
        got, numbers = score.score(d)
        scored.append(numbers | dict(live=score.live(got)))
    flat = lambda d, p="": {k2: v2 for k, v in d.items() for k2, v2 in (flat(v, p + k + ".").items() if isinstance(v, dict) else [(p + k, v)])}
    a, b = map(flat, scored)
    out["numbers_different_between_two_runs"] = sum(a.get(k) != b.get(k) for k in a | b)
    return out | scored[0]


def logs(folder, kind):
    return [(p.parent.name, p.stem, p.read_text(encoding="utf8")) for p in sorted((folder / kind).glob("*/*.log"))]


def server(folder):
    load, faults, tests = [], {}, []
    for n, job, text in logs(folder, "cloud"):
        cpu = re.search(r"model name\s*: (.+)", text)
        load += [json.loads(x) | dict(run=n, job=job, processor=cpu[1].strip()) for x in re.findall(r'(\{"users".+\})', text)]
        for name, how in re.findall(r"Z ([a-z0-9-]+) (NOTICED|NOT NOTICED)", text):
            faults.setdefault(n, {})[name] = how
        tests += [int(x) for x in re.findall(r"(\d+) passed", text)]
    last = faults[max(faults)] if faults else {}
    return dict(tests_passed_each_time=tests, planted_faults=len(last), planted_faults_noticed=sum(v == "NOTICED" for v in last.values()), load_runs=load,
                load_worst_p95_ms=max(x["p95_ms"] for x in load), load_errors=sum(x["errors"] for x in load))


def rise(curve):
    """The straight line through the values at scan 20, 40 and so on: how much it rises from scan 0 to the last one."""
    y = [int(x) for x in curve.split(";")[0].split()]
    x = [20 * (i + 1) for i in range(len(y))]
    slope, start = statistics.linear_regression(x, y)
    return round(slope * x[-1] / start, 4)


def phone(folder):
    runs, counts = [], {}
    for n, job, text in logs(folder, "app"):
        counts.setdefault(n, []).append(text.split("\n")[0])
        if job.startswith(("emulator (1", "emulator (2", "emulator (exam")):
            m, s = re.search(r"memory after 20 scans (\d+) MB, after (\d+) scans (\d+) MB", text), re.search(r"main: median (\d+) ms, slowest 1 in 20 (\d+) ms", text)
            runs.append(dict(run=n, job=job, scans_that_end=re.search(r"ends: (.+)", text)[1].strip(), median_ms=int(s[1]), slowest_1_in_20_ms=int(s[2]), memory_mb_after_20=int(m[1]), scans=int(m[2]), memory_mb_at_the_end=int(m[3]), memory_curve=(re.search(r"memory every 20 scans, MB: (.+)", text) or [0, ""])[1].strip(),
                             first_picture_ms=[int(x) for x in re.findall(r"Z first camera picture (\d+) ms", text)]))
    return dict(emulator=runs, jobs={n: dict(green=c.count("success"), all=len(c)) for n, c in counts.items()})


def faults(folder):
    out = {}
    for n, job, text in logs(folder, "faults"):
        if job != "names":
            out.setdefault(n, []).append(text.split("\n")[0] == "success")
    return {n: dict(planted=len(v), noticed=sum(v)) for n, v in out.items()}


def main(folder):
    from set_s import rows
    r = dict(made_with="proof/run.py", listed_rows=len(rows()), listed_in_date=sum(x["exp"] >= "2026-12" for x in rows()), listed_november_2026=sum("2026-11" in x["months"] for x in rows()), runs=json.loads((HERE / "runs.json").read_text(encoding="utf8")), exam=exam(folder), server=server(folder), phone=phone(folder), app_faults=faults(folder),
             real_dates=json.loads((HERE / "exam_r_result.json").read_text(encoding="utf8")), matching=json.loads((HERE / "match_result.json").read_text(encoding="utf8")))
    (HERE / "results.json").write_text(json.dumps(r, indent=1, ensure_ascii=False) + "\n", encoding="utf8", newline="\n")
    e, met = r["exam"], lambda ok: "met" if ok else "**missed**"
    look, p = e["look"], lambda x: f"{x:.1%}"
    line = ["# Results", "", "Written by `proof/run.py` from the runs named in `proof/runs.json`. Marks: `proof/marks_v7.yaml`. Made packs are pictures drawn by a program, not real packs.", "",
            "**These are numbers of the old scan, up to version 9.** What the new scan and the medicine box do stands in `proof/BOX.md`.", "",
            "## The exam: 300 made packs of the November 2026 list, opened once", "", "| Mark | Result | |", "|---|---|---|"]
    hidden = look["listed_called_not_listed"]
    line += [f"| Listed packs called \"Not listed\": at most 1% | {hidden} of {look['listed']} | {met(look['listed_called_not_listed_share'] <= .01)} |",
             f"| Listed packs found at 1% false alerts: at least 95% | {p(look['found_at_1_percent_false_alerts'])} | {met(look['found_at_1_percent_false_alerts'] >= .95)} |",
             f"| \"Look again\" on other, unlisted packs: at most 5% | {look['other_look_again']} of {look['other']} | {met(look['other_look_again_share'] <= .05)} |",
             f"| Batch letters wrong on clear print: at most 3% | {p(e['reader']['batch_letters_wrong_clear_share'])} | {met(e['reader']['batch_letters_wrong_clear_share'] <= .03)} |",
             f"| Batch and expiry read in the first picture alone: 95% | {p(e['reader']['batch_and_expiry_in_first_picture_share'])} | {met(e['reader']['batch_and_expiry_in_first_picture_share'] >= .95)} |",
             f"| Unlisted packs called \"Match\": none | {look['other_match'] + look['neighbour_match']} of {look['other'] + look['neighbour']} | {met(look['other_match'] + look['neighbour_match'] == 0)} |",
             f"| Same work twice: the same numbers | {e['numbers_different_between_two_runs']} numbers differ (inner points of {e['packs_different_between_two_runs']} packs differ after the fourth decimal) | {met(e['numbers_different_between_two_runs'] == 0)} |",
             "", "| Way, on the same pictures | Match | Found at 1% false alerts | Listed called \"Not listed\" | Wrong \"Match\" on unlisted | F1 | PR-AUC |", "|---|---|---|---|---|---|---|"]
    names = dict(exact="Exact code, first picture", fuzzy="RapidFuzz, first picture", one="Our rule, first picture", many="Our rule, several pictures", look="Our rule, and the closer look the app asks for")
    line += [f"| {names[w]} | {p(e[w]['match_share'])} | {p(e[w]['found_at_1_percent_false_alerts'])} | {e[w]['listed_called_not_listed']} | {e[w]['other_match'] + e[w]['neighbour_match']} | {e[w]['f1']} | {e[w]['pr_auc']} |" for w in names]
    em, load, t, d = r["phone"]["emulator"], r["server"]["load_runs"], r["matching"], r["real_dates"]
    first, p95, grew = [x for a in em for x in a["first_picture_ms"]], [x["p95_ms"] for x in load], [a["memory_mb_at_the_end"] / a["memory_mb_after_20"] - 1 for a in em]
    again, lines = t["camera rule, Splink points"], [rise(a["memory_curve"]) for a in em if a["memory_curve"]]
    line += ["", "## Everything else", "", "| Mark | Result | |", "|---|---|---|",
             f"| Scans in a row on an emulator that end with the right answer: all | {', '.join(a['scans_that_end'].split(' SR')[0] for a in em)} | {met(all(a['scans_that_end'].startswith(str(a['scans']) + ' x MATCH') for a in em))} |",
             f"| Opening the app to the first camera picture: 1.5 s | {min(first) / 1000:.1f} to {max(first) / 1000:.1f} s, emulator | {met(max(first) <= 1500)} |",
             f"| Memory grows by at most 10% over the scans | {", ".join(p(g) for g in grew)}, emulator; the last {len(lines)} after a repair, over 200 scans | {met(max(grew) <= .1)} |",
             f"| The same as a straight line through ten values, over 200 scans: at most 10% | {', '.join(p(x) for x in lines)}, emulator | {met(max(lines) <= .1)} |",
             f"| Faults planted on purpose that a test notices, app | {', '.join(str(x['noticed']) + ' of ' + str(x['planted']) for x in r['app_faults'].values())} | {met(all(x['noticed'] == x['planted'] for x in r['app_faults'].values()))} |",
             f"| Faults planted on purpose that a test notices, server | {r['server']['planted_faults_noticed']} of {r['server']['planted_faults']} | {met(r['server']['planted_faults_noticed'] == r['server']['planted_faults'])} |",
             f"| Server, 200 users at once, 95 of 100 answers within 200 ms | {min(p95):.0f} to {max(p95):.0f} ms over {len(p95)} runs, {r['server']['load_errors']} errors; slow on older processors | {met(max(p95) <= 200)} |",
             f"| Matching alone, later months, misread letters added, \"look again\" counted as found: precision 98%, recall 97% | {p(again['precision'])}, {p(again['recall'])} | {met(again['precision'] >= .98 and again['recall'] >= .97)} |",
             f"| Printed dates read whole on {d['tuned, both looks']['photos']} real photos (ExpDate) | {p(d['tuned, both looks']['read_without_a_mistake'])}; before our own tuning {p(d['untouched, both looks']['read_without_a_mistake'])}, so the tuning did not help here | no mark |"]
    (HERE / "RESULTS.md").write_text("\n".join(line) + "\n", encoding="utf8", newline="\n")
    readme = HERE.parent / "README.md"
    a, b = "<!-- results: written by proof/run.py -->", "<!-- end of results -->"
    text = readme.read_text(encoding="utf8")
    readme.write_text(text[:text.index(a) + len(a)] + "\n" + "\n".join(line[4:]).replace("## ", "### ") + "\n" + text[text.index(b):], encoding="utf8", newline="\n")
    print("\n".join(line))


if __name__ == "__main__":
    fetch(Path(sys.argv[2])) if sys.argv[1] == "fetch" else main(Path(sys.argv[1]))

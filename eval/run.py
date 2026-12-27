"""Every number we show, from one command. Writes eval_manifest.json, which the app and the README read.

python -m eval.run

Needs: pip install -r requirements.txt, npm install in web, Splink in .venv (see docs/VALIDATION.md), and the source files from python -m ledger.fetch.
Times change from run to run, so they are kept apart from the scores.
"""
import hashlib
import json
import os
import statistics as st
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from difflib import SequenceMatcher
from pathlib import Path

import yaml

from ledger.clean import norm
from ledger.fetch import RAW
from ledger.score_pdf import score

ROOT = Path(__file__).parents[1]
WORK, PACKS = RAW / "eval", RAW / "packs_tune"
CORE = ["score", "weights", "salts", "verdict", "pack", "picture_check", "fields", "ocr", "stock"]
CODE = [f"web/src/core/{n}.ts" for n in CORE] + ["eval/cases.ts", "eval/measure.ts", "eval/splink_check.py", "eval/photos.ts", "eval/shop.ts", "eval/run.py", "ledger/read_pdf.py", "ledger/score_pdf.py", "ledger/clean.py"]


def sha(paths):
    """One fingerprint for many files. Windows line ends do not change it."""
    h = hashlib.sha256()
    for p in sorted(str(p).replace("\\", "/") for p in paths):
        h.update(p.encode() + b"\0" + (ROOT / p).read_bytes().replace(b"\r\n", b"\n") + b"\0")
    return h.hexdigest()


def run(*cmd, **env):
    done = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True, encoding="utf8", env={**os.environ, **env})
    if done.returncode:
        raise SystemExit(f"{' '.join(map(str, cmd))} failed:\n{done.stderr[-1500:]}")
    return done.stdout


def matching():
    run("node", "eval/measure.ts", "cases")
    venv = ROOT / ".venv" / ("Scripts/python.exe" if os.name == "nt" else "bin/python")
    run(str(venv), "-m", "eval.splink_check")
    return json.loads(run("node", "eval/measure.ts", "score"))


def off(read, printed):
    """Wrong, missing and extra characters."""
    a, b = norm(read), norm(printed)
    return sum(max(i2 - i1, j2 - j1) for tag, i1, i2, j1, j2 in SequenceMatcher(None, a, b, False).get_opcodes() if tag != "equal")


def reading():
    out = WORK / "photos.json"
    run("node", "eval/photos.ts", str(PACKS), OUT=str(out))
    rows = json.loads(out.read_text(encoding="utf8"))
    err = lambda s: round(100 * sum(off(r["read"], r["printed"]) for r in s) / sum(len(norm(r["printed"])) for r in s), 1)
    share = lambda key, want, *a: round(100 * sum(r[key] in a for r in rows if r["want"] == want) / sum(r["want"] == want for r in rows), 1)
    return dict(photos=len(rows), clear=sum(not r["worn"] for r in rows), clear_wrong=err([r for r in rows if not r["worn"]]), worn_wrong=err([r for r in rows if r["worn"]]),
                expiry=round(100 * sum(r["expRead"] == r["exp"] for r in rows) / len(rows), 1),
                with_check=share("pic", "listed", "MATCH"), without_check=share("plain", "listed", "MATCH"), false_match=share("pic", "sister", "MATCH")), \
        dict(photo_read_median_s=round(st.median(r["ms"] for r in rows) / 1000, 2))


def pdfs():
    held, tuned = score("JUN-2025")[0], [score(m)[0] for m in ("APR-2025", "MAY-2025")]
    every = [held, *tuned]
    return dict(held=held, months=every, passing=round(100 * (1 - sum(m["rows_to_review"] for m in every) / sum(m["pdf_rows_read"] for m in every)), 1))


def readme(out):
    """The score table in README.md is written here, never by hand."""
    names = dict(pdf_rows_found="Rows found in the government PDFs (June 2025, held out)", match_or_asked="Listed packs found, or asked about", match="Listed packs matched without a question",
                 match_precision="Matches that were right", unlisted_match="Unlisted packs wrongly called listed", look_alike_match="Codes one character away wrongly called listed",
                 unlisted_asked="Unlisted packs that get an extra question", shop_review="Shop file: lines a person must look at", batch_wrong_clear="Batch characters misread, clear made photos")
    m = out["metrics"]
    rows = [f"| {n} | {m[k]['value']}% | {m[k]['mark']}% | {'met' if m[k]['met'] else '**missed**'} |" for k, n in names.items()]
    methods = [f"| {n} | {v['recall_at_1pct']}% | {v['pr_auc']} | {v['f1']} |" for n, v in out["tables"]["methods"].items()]
    block = "\n".join(["| Measure | We got | Mark | |", "|---|---|---|---|", *rows, "", "| Method, limit set for 1% wrong alerts | Listed packs found | PR-AUC | F1 |", "|---|---|---|---|", *methods])
    p, a, b = ROOT / "README.md", "<!-- scores: written by python -m eval.run -->", "<!-- end of scores -->"
    s = p.read_text(encoding="utf8")
    p.write_text(s[:s.index(a) + len(a)] + "\n" + block + "\n" + s[s.index(b):], encoding="utf8", newline="\n")


def main():
    WORK.mkdir(parents=True, exist_ok=True)
    missing = [str(p) for p in (PACKS / "packs.json", RAW / "nsq_JUN-2025.json", ROOT / "web/node_modules") if not p.exists()]
    if missing:
        raise SystemExit("Missing, see docs/VALIDATION.md: " + ", ".join(missing))
    start = time.time()
    with ThreadPoolExecutor(2) as pool:  # two jobs at most: the laptop runs hot
        first, second = pool.submit(matching), pool.submit(lambda: (pdfs(), reading()))
        m = first.result()
        pdf, (photo, times) = second.result()
    run("node", "eval/shop.ts", "test")  # alone, because it is timed
    shop = json.loads((ROOT / "eval/shop_results.json").read_text(encoding="utf8"))
    gates = yaml.safe_load((ROOT / "eval/gates.yaml").read_text(encoding="utf8"))
    app, ours, held = m["app"], m["methods"]["ours, with our rule"], pdf["held"]
    N, S, P = "made packs, real November 2026 codes", "made-up shop of 1,000 lines", f"{photo['photos']} made pack photos, also used for tuning"
    at_most, at_least = lambda v, x: v <= x, lambda v, x: v >= x
    table = [  # id, value, mark, test, what it was measured on
        ("pdf_rows_found", round(100 * held["rows_found"], 1), 100 * gates["ledger"]["rows_found_min"], at_least, "June 2025 PDFs against the portal, held out"),
        ("pdf_field_accuracy", round(100 * min(held["fields"].values()), 1), 100 * gates["ledger"]["field_accuracy_min"], at_least, "June 2025 PDFs against the portal, lowest field"),
        ("pdf_rows_passing", pdf["passing"], 95, at_least, "April to June 2025 PDFs"),
        ("match_or_asked", app["match_or_asked"], 97, at_least, N),
        ("match", app["match"], 100 * gates["matching"]["recall_min"], at_least, N),
        ("match_precision", app["match_precision"], 98, at_least, N),
        ("unlisted_match", app["unlisted_match"], 100 * gates["matching"]["false_alert_max"], at_most, N),
        ("look_alike_match", app["look_alike_match"], 100 * gates["matching"]["false_alert_max"], at_most, N),
        ("unlisted_asked", app["unlisted_asked"], 100 * gates["matching"]["non_listed_near_max"], at_most, N),
        ("recall_at_1pct", ours["recall_at_1pct"], None, None, N),
        ("pr_auc", ours["pr_auc"], None, None, N),
        ("f1", app["match_or_asked_f1"]["f1"], None, None, N),
        ("macro_f1", app["match_or_asked_f1"]["macro_f1"], None, None, N),
        ("new_makers", m["makers"]["new_in_november"]["match_or_asked"], None, None, f"{m['makers']['new_in_november']['packs']} made packs from makers first listed in November"),
        ("calibration_error", m["calibration"]["ece"], None, None, N),
        ("shop_found", round(100 * shop["listed"]["match"] / sum(shop["listed"].values()), 1), None, None, S),
        ("shop_precision", shop["precision"], 98, at_least, S),
        ("shop_review", shop["review_share"], 10, at_most, S),
        ("batch_wrong_clear", photo["clear_wrong"], 100 * gates["reading"]["batch_char_error_clear_print_max"], at_most, P),
        ("batch_wrong_worn", photo["worn_wrong"], None, None, P),
        ("expiry_read", photo["expiry"], None, None, P),
    ]
    labels = ROOT / "eval/pairs_results.json"
    if labels.exists():
        p = json.loads(labels.read_text(encoding="utf8"))
        table += [("pairs_kappa", p["kappa"], 0.8, at_least, "600 pairs, two people"), ("pairs_precision", p["match_precision"], 98, at_least, "600 pairs, two people")]
    out = dict(
        note="Written by python -m eval.run. Do not edit by hand. Packs, photos and the shop are made up around real listed codes.",
        commit=run("git", "rev-parse", "--short", "HEAD").strip(), seed=42, code_sha256=sha(CODE), code_files=CODE,
        data_sha256=sha(p.relative_to(ROOT) for p in (ROOT / "web/public/ledger").glob("*.json")),
        metrics={i: dict(value=round(v, 3), mark=round(k, 3) if k is not None else None, met=bool(t(v, k)) if t else None, data=d) for i, v, k, t, d in table},
        to_do=["600 pairs labelled by two people", "20 real strip photos, bright and dim", "time on a phone", "10 batches by hand against by scan", "December 2026 list, once"],
        tables=dict(methods=m["methods"], parts=m["parts"], noise=m["noise"], curve=m["curve"], makers=m["makers"], calibration=m["calibration"], packs=m["packs"], tuning_months=m["app_tune"],
                    picture_check=dict(listed_match_with=photo["with_check"], listed_match_without=photo["without_check"], look_alike_match=photo["false_match"], photos=photo["photos"]), pdf=pdf["months"]),
        times=dict(shop_1000_lines_s=shop["seconds"], shop_mark_s=2, **times, note="On one laptop. Not a phone. Changes from run to run."),
    )
    (ROOT / "eval_manifest.json").write_text(json.dumps(out, indent=1, ensure_ascii=False) + "\n", encoding="utf8", newline="\n")
    readme(out)
    for k, v in out["metrics"].items():
        print(f"{k:20} {v['value']:>7}  {'mark ' + str(v['mark']) if v['mark'] is not None else 'reported':12} {'' if v['met'] is None else 'met' if v['met'] else 'MISSED'}")
    print("Picture check:", out["tables"]["picture_check"], "\nTimes:", out["times"], f"\nTook {time.time() - start:.0f} s. Code {out['code_sha256'][:8]}, data {out['data_sha256'][:8]}")


if __name__ == "__main__":
    sys.exit(main())

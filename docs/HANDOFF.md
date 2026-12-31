# Handoff

> **This page describes the older version** (`web/`, `ledger/`, `server/`, `eval/`). For the app of today see the [README](../README.md) and the [results](../proof/RESULTS.md).

For the friend who continues. Read this page, then [PLAN.md](PLAN.md) for the work plan, [ARCHITECTURE.md](ARCHITECTURE.md) and [LIMITATIONS.md](LIMITATIONS.md). Where this page and PLAN differ on what comes next, follow PLAN.

## Start

1. Install Python 3.14 and Node 26.
2. Double-click `START_APP.bat`. The first run takes a few minutes.
3. For tests and measures: `.venv\Scripts\python -m pip install -r requirements-dev.txt`

## Before each commit

```
.venv/Scripts/python -m pytest -q ledger server
npm --prefix web test
npm --prefix web run build
npm --prefix web run e2e
node eval/demo.ts
```

The browser tests use the Chrome on your computer. If you change matching code or a list, `npm test` fails until you run `python -m eval.run` again. That is on purpose: old numbers must not stay in the app.

## Load a new month

1. `python -m ledger.fetch`
2. `python -m ledger.check`. If it names something odd, look at the official page. When it is right, run it again with `--approve`.
3. `python -m ledger.build`. This needs the signing key.
4. `python -m eval.run`, then the tests above.

**The signing key** is `.keys/ed25519.hex` on Mitun's laptop, and it is the only copy. Phones trust only this key. Never commit or send it. Without it, a new key makes every installed app refuse new lists until the app itself is updated. So Mitun loads new months, or hands the file over in person.

When the December 2026 list comes out, **score it once before changing anything**. It is the only blind test left.

## What is left

| | Task | Done when |
|---|---|---|
| F1 | Two people label the 600 pairs in `eval/pairs.html`, alone, then `python -m eval.pairs score a.json b.json` | Agreement is printed |
| F2 | Two Android phones: camera, offline, list by QR, time to an answer. Needs an https link | Median and 95% times written in VALIDATION.md |
| F3 | 20 real strips, 10 in bright and 10 in dim light; 10 batches by hand against by scan | In VALIDATION.md |
| F4 | A second person reads the Tamil; record short Tamil and English clips | Clips play offline |
| F5 | Train the reader on dot-matrix print | Kept only if it beats the present one on F3 |
| F6 | Slides and a 3 to 5 minute video | Sent by 6 PM on 31 December 2026 |
| F7 | Hosting, a dashboard for `/api/metrics` | Only after F1 to F6 |
| F8 | A person reads all rows of `data/fdc_review.csv` | Each row marked |

## GitHub check

`.github/workflows/check.yml` runs all tests and scans after a push. It first ran with the push of 30 December 2026. Look at the Actions page for the result.

## Traps we fell into

- Do not tune on November 2026. We have looked at it five times.
- Never make a batch code match by itself. Short codes such as `12` exist on many packs.
- Semgrep stops with an odd error on Windows if your user name has a space. Set `TMP` and `TEMP` to a folder without one, and `PYTHONUTF8=1`.
- The big reading models must load after the list, or the first page is slow.
- Nothing may be pushed or published without Mitun's yes.

> This page is about the first version (December 2026). Its code is in commit 1e26bc1, in the folders `web/`, `ledger/`, `server/` and `eval/`. It is kept because of its missed marks. The results of today are in [BOX.md](../BOX.md).

# Validation

> **This page describes the older version** (`web/`, `ledger/`, `server/`, `eval/`). For the app of today see the [README](../README.md) and the [results](../proof/RESULTS.md).

## Run every measure

```
python -m venv .venv
.venv/Scripts/python -m pip install "splink==4.0.17" "duckdb==2.0.1"
python -m ledger.fetch
python -m eval.run
```

It takes about a minute and a half and writes `eval_manifest.json`: each number, its pass mark, what it was measured on, and fingerprints of the code and the list. The app's About page and the README read that file. `npm test` fails when the file is older than the code. Speeds are kept apart in `times`, because they change from run to run.

The 60 made photos must also be there: `python eval/make_packs.py tune` makes them.


Pass marks are in `eval/gates.yaml`. They were fixed before the code was written, and a test fails if that file changes.

## PDF reader

Tuned on April and May 2025, scored on June 2025. The answer key is the CDSCO portal, a separate official copy.

| Month | Rows found | Batch | Expiry | Product | Maker |
|---|---|---|---|---|---|
| April (tuning) | 100% | 99.5% | 99.5% | 100% | 100% |
| May (tuning) | 100% | 97.9% | 100% | 100% | 100% |
| **June (held out)** | **99.5%** | **100%** | **100%** | **100%** | **100%** |

- Marks: rows 98%, fields 97%. Met.
- The batch differences in April and May are leading zeros that the portal dropped.
- Product and maker count as agreeing at 90% text similarity or when one contains the other. Batch must agree on every letter and digit, expiry on month and year.
- Before scoring we had looked at the layout of the June files and compared the June state PDF's batches and expiry years with the portal, so June was unscored, not unseen.
- Still to do: 50 rows checked by eye.

## Matching

Weights come from lists up to August 2026, limits from September and October, and the test is November 2026. "Not listed" packs are real November packs checked against the October list, before the update that lists them. "One character away" packs have one character of a listed code changed.

The reading errors are simulated: 3 in 100 characters on 70% of packs and 8 in 100 on the rest, with some missing expiry, maker and product text.

| Mark | Run 1 | Run 2 | Met? |
|---|---|---|---|
| Listed packs given MATCH, 95% | 76.8% | 76.8% | No |
| False MATCH on unlisted packs, at most 1% | 0.0% | 0.0% | Yes |
| MATCH precision, 99% | 100% | 100% | Yes |
| Unlisted packs sent to NEAR, at most 5% | 16.4% | 6.1% | No |

**Run 3, after a rule change.** A new test types every ninth listed code alone. It found listed codes of one or two characters that the app passed over without asking. The rule now is: when the very same code is on the list and no read field speaks against it, the app asks. The list also grew from 2025 to 2019 onward. On November this moved MATCH from 76.8% to 77.1%, MATCH or NEAR from 91.6% to 92.6%, and questions on unlisted packs from 6.1% to 6.4%. False matches stayed at 0.0%, and 0.2% for codes one character away. No weight or limit was set on November, but the test that led to the rule covered the whole list, so this is not a blind score.

**Run 4, short names and rare words.** Two changes: short names on bills (PCM, HCL, Inj) are read as the full word, and a common word such as paracetamol now counts for less than a rare one. Weights come from lists to August 2026. The NEAR limit is set on September and October, just under the 5% mark for extra questions (4.2% there). On the same September and October packs, at the old limit, the changes raised MATCH or NEAR from 92.9% to 94.3%. On November, MATCH or NEAR went from 92.6% to 94.3%, but questions on unlisted packs rose from 6.4% to 7.1%, which misses the 5% mark by more than before. False matches stayed at 0.0%, and 0.2% for codes one character away. November has now been scored four times, so it is not a blind test. The next blind test is the December 2026 list, once.

**Run 5, less credit for two wrong characters.** September and October showed that a new batch often shares its maker, medicine and expiry with an older listed one, so a code two characters away is weaker proof than the points said. We take 4 points off it. On September and October this raised listed packs found or asked from 94.5% to 96.0% at the same share of extra questions, and any cut from 2 to 8 points did about the same. We decided to keep it before looking at November. On the same November packs, found or asked went from 94.0% to 95.4%, and questions on unlisted packs from 6.4% to 6.9%. November has now been scored five times.

**Against other methods.** Each method sets its limit on September and October so that at most 1% of unlisted packs are called listed, then is scored on November (table in the README). The limit does not land on exactly 1% in November: wrong alerts were 1.4% for ours, 0.8% for Splink, 1.9% for Jaro-Winkler and 0.7% for the exact code, so small gaps between methods mean little. Two things to know:

- *Points alone rank badly.* Ours find 44.6% at that limit, less than looking up the exact code (70.0%), because of the older neighbours described above. The match rule (the code must agree, the expiry must not be another one, and other fields must agree) is what fixes it: 82.4%.
- *Splink* gets the same fields and pairs and learns its weights without being told which pairs are true. With the same rule it finds 78.7%, and its PR-AUC is 0.979 against our 0.973. The two are close, which is a fair sign that our weights are not far off. Splink cannot run inside the phone app.

At this limit both also raise about a third (ours) or a fifth (Splink) of the codes one character away. In the app those become questions, not matches: 0.1% are wrongly matched.

**What each part adds.** In `tables.parts` of the results file. The rule adds most, then the medicine name, the rarity of words and the expiry. The maker's name adds nothing at this limit (82.5% without it). We keep it because it lowers wrong alerts on look-alike codes from 40.5% to 31.9%.

**More wrong characters.** With 5, 10 and 15 wrong characters in 100, found or asked is 97.0%, 86.1% and 75.3%. Exact lookup finds 67.9%, 40.9% and 26.0%. These use one draw of 296 packs each, so they move by a few points.

**New makers.** 94.8% of 135 packs from makers never listed before, against 95.8% for known ones.

**Do the points mean what they say?** Turned into a chance with two numbers set on September and October, the average gap is 2.7 points in 100 (ECE 0.027). This holds for a test where half the packs are listed. In a real shop far fewer are, so the app shows points, never a percentage.

**Photos.** 60 made pack photos: 1.9% of batch characters wrong on clear print, 6.2% on worn print. The picture check raises matches on listed packs from 90.0% to 93.3%, with no false match. That is one pack in 30, so it is a small sign and not proof. These photos were also used for tuning. A separate made set is kept for the end.

**600 pairs for two people.** Open `eval/pairs.html`, label alone, save, then run `python -m eval.pairs score labels_a.json labels_b.json`. It prints the agreement (Cohen's kappa) and how our matcher does on the pairs both agree on. Not labelled yet.

**Whole shop.** A made-up shop file of 1,000 lines with 24 listed November batches typed with small changes, 24 codes one character away, and 952 other lines. Scored after the method was fixed on another made-up shop. Found: 24 of 24. False matches: 0. Lines to look at: 2.7% (mark 10%). Time: 0.7 s on a laptop (mark 2 s). Both shops come from the same program, `ledger/demo_shop.py`, so a real shop's file can be harder. Command: `node eval/shop.ts test`.

**Banned combinations.** 189 entries from five CDSCO notices, June 2023 to June 2026, counted against each notice's own numbering. Older bans are not included, because the 2021 consolidated list mixes them with withdrawn bans and court cases. A name counts only when the ingredients, form and strength agree. Of 7,342 listed batches, five carry a name in these notices, and each of the five was checked by eye. An early version took ampicillin for amoxicillin; it is now a test. How many real bans it misses is not measured.

**Why two runs.** In run 1 the loop that sets the NEAR limit stopped at once, so the limit was never set. We fixed it and set the limit on September and October only. Run 2 is therefore not a first look at November. The cost: listed packs caught as MATCH or NEAR fell from 98.5% to 91.6%.

**Why MATCH is low.** When a digit is misread, the code looks the same as a different batch from the same maker. We ask the person instead of guessing. The picture check, which compares the photo with each listed code, is meant to settle these. It is built and settles the six made packs, but this table does not include it, because there is no photo here.

Photo reading, time on a phone and hand-against-scan time are not measured yet.

## Passing the list between phones

The monthly update (80 KB, 20 KB packed) is shown as 43 changing QR codes, 8 a second, then repair codes without end. Each repair code mixes many blocks, so any of them can fill any gap. Tests are in `web/test/relay.test.ts`.

| Check | Result |
|---|---|
| Arrives whole with 0, 30 and 60% of frames lost, 20 tries each | yes |
| Phone starts late, or sees frames twice | yes |
| Real QR pictures, blurred, tilted, noisy, a third missed | yes |
| One changed byte in a frame or in the list | refused |
| An older list, or the same one | refused |
| A month left out between the two lists | refused, because failed batches would be hidden |
| Our own signed ban file sent as a list, junk, a small file that opens into a huge one | refused |
| Two windows of the built app, server off, a third of pictures dropped | 7.7 s, 305 rows |

In the last check the picture went from one window to the other inside the laptop, in place of a camera. **Two real phones have not been tried.** Hand shake, glare and screen refresh can make it slower.

Signing proves who made a list, not that the list has no mistakes. The receiving phone needs the app already, with its first big list.

## Codes on packs

GS1 codes (Data Matrix, QR, Code 128, and GS1 web links) give the batch and expiry when every part follows the rules and the product number's check digit is right. In any other code, a batch is offered only when it has a clear "Batch No:" label, and the person confirms it. Links are shown and never opened. Checked on codes we made, not yet on real packs. A code can be copied onto a fake pack, so it says which batch the pack claims to be, not that the pack is genuine.

## The recall server

Tests are in `server/test_server.py`. The figures below are from one laptop, with SQLite and one server process, on 27 December 2026.

| Check | Result |
|---|---|
| Same finding sent five times at once | one finding |
| Wrong key, no key, wrong job | 401, 401, 403 |
| One shop asks for or decides another shop's finding | not shown, 404 |
| Batch, expiry or answer does not fully agree with the listed row | goes to a person, never confirmed by the server |
| List with a changed byte, wrong seal, or our signed ban file | refused |
| One log line changed, or one removed from the middle | found, with its number |
| Schemathesis, 1,762 made requests with three kinds of key, seed 42 | no server error, all answers fit the published format |
| Locust, 50 users, 40 seconds, 1,924 requests (49 a second) | 95% answered within 33 ms, no errors |
| Server stopped, two steps marked in the app, server started again | app opened, both steps arrived by themselves |

Limits: most of the made requests to `/stock` were refused as not valid, so the fuzz run tests refusals more than saving. Someone who controls the whole database could rewrite the whole log, or cut lines from its end; keep a copy of the last fingerprint elsewhere. The same 25 server tests also pass on PostgreSQL 18, and the Docker stack starts and answers; the load test was run on SQLite only. Request limits are counted in memory, for one process. The five demo shops are made up. No drugs office has used the board.

## The app in a real browser

`npm --prefix web run e2e` opens the built app in Chrome at phone size, waits until the files are kept, cuts the network, and then uses the app. 27 December 2026, one laptop:

| Check, network off | Result |
|---|---|
| All 9 screens open in under 2 seconds and fit a phone, English and Tamil | yes |
| Accessibility faults (axe, WCAG 2.2 A and AA) on every screen, both languages, and with a result, cases and a stock file open | 0 |
| A pack photo is read and matched | yes |
| An answer with the keyboard only | yes |
| Five fast taps on "Set all aside" | each case opens once |
| A broken Excel file | a message, no crash |

The first run found two faults, now fixed: a table heading too pale to read, and state buttons that voice users could not name. The inspector board was checked once with axe: 0 faults. axe finds only part of all accessibility problems. No person with a disability has tried the app.

| Lighthouse 13.9, simulated slow phone, first visit | We got | Mark |
|---|---|---|
| Performance | 86 | 90, **missed** |
| Accessibility | 100 | 90, met |
| Best practices | 100 | none set |
| Main text shown | 4.2 s | none set |
| Page movement while loading | 0 | none set |

Loading the 11 MB reading models after the list cut the time the page is blocked from 170 to about 20 ms, but the main text is no earlier.

## A fresh copy

`START_APP.bat` in a clean copy, in a folder with a space in its name: the app answered after 44 seconds (mark 10 minutes). The npm packages were already in this laptop's cache, so a first download takes longer.

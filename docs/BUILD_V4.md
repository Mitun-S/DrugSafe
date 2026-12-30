# Build guide, version 4

A new product on the core that is already tested. Version 3 is in this repo, works, and is tagged `r2-safe`.

**Dates:** submit by 18:00 on 31 December 2026. The INCURSION site closes at 22:01, the email says 23:59; we use the earlier one. Needed: a 3 to 5 minute video, this repository, and the official 8-slide PPT.

## What changes

| Version 3 | Version 4 | Stage |
|---|---|---|
| Web app, never run on a real phone | Android app and web from the same screens, measured on a phone in airplane mode | 1 |
| Reads one photo | Reads many frames and combines their evidence | 2 |
| General text reader | Second reader trained on dot-matrix batch print, kept only if it wins | 2 |
| Computer-made photos only | Printed labels photographed by phones, and real strips from homes | 2 |
| English and Tamil, phone voice | English, Tamil, Hindi, Marathi, with offline clips | 3 |
| Form-like screens | Opens on the camera; one clear picture as evidence | 3 |
| Shop and inspector | Shop, supplier, inspector and state in one recall, live | 4 |

**Keep:** `ledger/`, `web/src/core/`, `web/public/ledger`, `web/public/data`, `eval/`, all tests, and in `server/`: `audit_log.py`, `clock.py`, the seal check.
**Build new:** screens, Android shell, camera flow, Reader B, server roles and recall tracing, board, photo test.

## The product

**From the government's list to an empty shelf, in every shop, with proof.** We measure how long a failed batch stays on sale and how much of it came back.

| Person | What they get |
|---|---|
| Patient, ASHA worker | Point the phone; a spoken answer in their language, offline |
| Shop, hospital store, Jan Aushadhi | Whole stock checked, and again with each new list; set aside, return note |
| Supplier | Which shops say they got a listed batch from them, and who has not answered |
| Drugs inspector | Cases by lateness, unsure packs to decide, evidence sheet |
| State or national office | Share recalled, hours to clear, places with no reports, states that sent no list |

**One scan, four checks:** failed or spurious batch; expired; named in a ban notice; printed code that disagrees with the printed batch.

**Left out on purpose:** dose and interaction advice (no open Indian brand data we can check), blockchain (seals and a linked log do the job), a chatbot that judges medicines (cannot be audited).

## Architecture

```mermaid
flowchart TD
  L[L1 Lists: portal, PDFs, ban notices] --> M{Month check, then a person signs}
  M --> F[One small signed file]
  F --> A[L2 Android app and web, all offline]
  A -->|QR| A2[Another phone]
  A --> B[L3 Sharp frames, find print]
  B --> R1[Reader A] --> E[Evidence for each listed code]
  B --> R2[Reader B] --> E
  E --> P[Field points, then the rule]
  P --> V[MATCH, NEAR MATCH or NOT LISTED, with reasons]
  V -->|only if the shop agrees| S[L2 Server: findings, clocks, linked log]
  S --> O[Supplier, inspector, state]
  S --> G[L4 Note writer, plain-code checker, person]
```

Checking happens on the phone, so more shops add almost no server work. The list is one file that any web host can serve. The server sees only exceptions.

Folders after Stage 1: `core/` (moved from `web/src/core`), `app/` with `app/android/`, `reader/`, `server/`, `ledger/`, `eval/`, `docs/`. Keep `web/` until Stage 3 passes, then remove it.

## Before you start

1. Fork `Mitun-S/DrugSafe`, clone it, and make a branch `v4`.
2. Install Android Studio with an Android SDK (it brings its own Java), Node 26, Python 3.14 and Docker. For training, use Python 3.12 with CUDA PyTorch if 3.14 has no build.
3. Double-click `START_APP.bat`. Then `.venv\Scripts\python -m pip install -r requirements-dev.txt` and run the checks in `CLAUDE.md`. All must pass before you change anything.
4. Turn on developer mode and USB debugging on the phone.

Pull requests go to `main` at three checkpoints: 30 December 16:00, 31 December 01:00 and 31 December 14:00. A stage that misses its gate is not merged.

**Lanes.** With up to three Claude sessions, give each its own git worktree: A `app/`, B `reader/` and `core/burst.ts`, C `server/`. Stage 1 moves `core/`, so B and C start after that move is merged. With one session, do Stages 1, 2, 3, 6, then 4, then 5.

---

## Stage 1. A real phone first (30 December, 12:30 to 15:30)

> Read CLAUDE.md and docs/BUILD_V4.md. Do Stage 1 only. Stop at its gate and show the results.

1. Move `web/src/core` to `core/` with `git mv`. Fix imports in `web/`, `eval/`, `server/services.py` (it reads `key.ts`), `eval/run.py` (its list of code files) and the Dockerfile. Run `python -m eval.run`. The scores must not change.
2. Make `app/` with Vite, React, TypeScript and Capacitor, then `npx cap add android`. Bundle the lists, models and fonts inside the app. Ask for the camera permission only on the Scan screen.
3. Smallest path: open the camera, read with the present reader, show the answer, in airplane mode, on the phone.
4. Time 30 scans on the phone. The web view may give the reader one thread only.
5. **Decide by the measurement.** Median 3 s or less: keep it. Slower: write `app/android/.../ReaderPlugin.kt` with `onnxruntime-android` and XNNPACK, porting `core/ocr.ts`. Return lines **with letter probabilities**, because `picture_check.ts` needs them. Test that Kotlin and TypeScript agree on 60 saved photos.

ML Kit is for comparison and backup only: its Capacitor plugin does not document letter-by-letter probabilities.

**Gate:** APK installs; airplane-mode scan works; median and slowest-5% times saved with the phone's model; all old tests green with the same scores.

## Stage 2. A better reader (30 December, 15:30 to 23:00, training overnight)

> Read CLAUDE.md and docs/BUILD_V4.md. Do Stage 2 only. Write the marks for the photo test before any code. Stop at the gate.

1. **`core/burst.ts`.** Take 5 to 8 frames. Drop poor ones with `quality()` from `ocr.ts`. For each close listed code, **average** `margin()` over the frames. Do not add: frames of one pack are not independent. Stop early when the answer is settled. Test: five copies of one frame must give the same answer as one frame.
2. **`reader/make_lines.py`.** Batch and expiry lines in dot-matrix, inkjet and embossed print, on foil and carton, with glare, blur, bends and missing dots. Keep some fonts only for testing. Start from `eval/make_packs.py`.
3. **`reader/train.py`.** Reader B: a small CNN and sequence model with CTC, for batch and expiry lines only. Use the letter table in `core/letters.ts` so `picture_check.ts` works unchanged. Export to ONNX, under 5 MB.
4. **Two readers.** Average their evidence for each listed code. Reader B stays only if it wins on photos it never saw.
5. **Camera help.** Outline, torch, "move closer", "tilt to lose the glare", vibration when settled. No shutter needed.
6. **`reader/bench/`.** Split by pack.

| Set | What | Use |
|---|---|---|
| S | 2,000 made packs, 5 frames each, unseen fonts in the test half | Tuning half, test half |
| P | 60 printed labels, 24 listed and 36 not, on strips and bottles, 2 phones, bright and dim | Main result, scored **once** |
| H | 20 or more strips from homes | Real print, false alerts |
| O | The organisers' common set, if it arrives | FH-2 result, scored **once** |

`reader/bench/sheet.py` makes the label sheets for set P as a PDF, with an answer key kept apart. Mark each label "TEST LABEL, NOT A MEDICINE". Photos of set H stay out of the repo unless the owner agrees, and never show a name or prescription.

**Gate:** on set P, at 1% false alerts, the share of listed packs found with its likely range, beside exact lookup, ML Kit, and the reader of version 3. With 36 unlisted packs, one false alert is already 2.8%, so say how small the set is.

## Stage 3. New design and app (30 December, 17:00 to 01:00)

> Read CLAUDE.md and docs/BUILD_V4.md. Use the frontend-design skill. Do Stage 3 only. Show me Scan and Answer first, then wait.

**One idea: the two lines.** The batch as printed on the pack, and under it the batch on the official list, letter below letter, each difference marked. Reuse `differing()` from `core/score.ts`.

- **The red line.** Prescription strips in India carry a red vertical line. Ours appears only when a pack is listed. Red means nothing else. Amber only means "look again". Never green.
- **Colours:** paper `#FFFFFF`, foil `#E3E7EC`, ink `#0E1726`, action `#3730A3`, listed `#C4121A`, ask `#F2A900` with ink text.
- **Type:** the Anek family for every script, Doto for codes, all inside the app.
- **Opens on the camera.** Three places: Scan, My shelf, Recalls. The rest is under More.

| Screen | Must do |
|---|---|
| Scan | Live and hands-free; says what to fix; typing and pack codes too |
| Answer | Two lines, reason in plain words, what to do now, speak, all points on request |
| My shelf | CSV, Excel, or a photo of a bill where the person corrects each line |
| Recalls | One batch, one clock, the next step as the only big button, return note |
| New list | How many new entries, and how many are on this shelf, with nothing typed |
| Pass it on | List by moving QR, from `core/relay.ts` |
| Radar | Months, reasons, states that sent nothing |

**Languages:** English, Tamil, Hindi, Marathi. The safety sentences need a speaker's check. Until then the language is marked "draft" on screen.
**Voice:** 12 clips a language, offline. Record Tamil and English. For Hindi and Marathi use a speaker, or a generated voice whose licence allows it.

**Gate:** network off, every screen opens in under 2 s; 0 axe faults; Lighthouse 90 or more; right at 360, 768 and 1280 px; two people who never saw it finish a scan without help.

## Stage 4. The recall network (30 December, 20:00 to 02:00, or 31 December from 07:00)

> Read CLAUDE.md and docs/BUILD_V4.md. Do Stage 4 only. Write the access tests first. Stop at the gate.

- **New tables**, migration `0002`: `org`, `device`, `supply`, `notice`, `job`. Keep `finding`, `action`, `audit`. Test the move from `0001` with data in it.
- **Recall reach** for each batch: found, set aside, returned, destroyed. Main numbers: share returned, and median hours from list to set aside. Always say "of what shops reported".
- **Supplier:** sees findings that name them, and answers or disputes. Never another supplier's.
- **Late cases** go from shop to inspector to state through the `job` table with `SKIP LOCKED`, retries and a failed list. Safe to run twice. On SQLite, one worker.
- **Live board** with server-sent events. State tiles, not a drawn map.
- **Access:** one-time joining code; one key for each phone, which can be switched off; owner and role checked in the service layer; PostgreSQL row rules as a second lock; an app code for inspectors.
- **Addresses:** `/api/orgs/join`, `/api/devices/{id}/off`, `/api/supply`, `/api/recalls/{batch}/reach`, `/api/notices`, `/api/live`.
- **Country-size test, simulated:** 36 states and union territories, 10,000 made-up shops, one new list. Then 200 users at once on PostgreSQL. Show `EXPLAIN` for the three slowest queries.

**Gate:** the 25 old server tests, and: supplier A cannot see supplier B; a switched-off phone gets 401; a killed worker loses no job; Schemathesis finds no server error; p95 under 200 ms.

## Stage 5. Agents and proof (31 December, 07:00 to 12:00)

> Read CLAUDE.md and docs/BUILD_V4.md. Do Stage 5 only. Write the 100 cases before the checker. Stop at the gate.

- **List watcher:** looks for a new month, runs `ledger.check`, explains what is odd, then stops. Mitun signs.
- **Note writer:** return note and inspector note from a template; optional wording by a local model. **Checker:** plain code compares batch, month, maker and quantity with the database. Two tries, then the template. Every step is logged. Nothing for an unconfirmed match.
- **MCP server, read-only:** `find_batch`, `explain_match`, `list_month`, `open_cases`.
- **By hand against by scan:** 10 batches, two people, a stopwatch.

**Gate:** none of 100 bad notes passes the checker, including hostile text inside a medicine name.

### Numbers to show

| Measure | Version 3 | Mark |
|---|---|---|
| PDF rows found; field accuracy, held-out month | 99.5%; 100% | 98%; 97% |
| Listed packs found at 1% false alerts | 82.4%, simulated text | 95% |
| Matched with no question | 75.5%, simulated text | 95% |
| Unlisted packs that get a question | 6.9%, simulated text | 5% |
| MATCH answers that are right | 100%, simulated text | 99% |
| Batch letters misread, clear and worn | 1.9% and 6.2%, made photos | 3%, report |
| F1, macro-F1, PR-AUC, calibration error | 0.942, 0.94, 0.973, 0.027 | report |
| Time to an answer on a phone, median and slowest 5% | not measured | 3 s, 5 s |
| 10 batches by hand against by scan | not measured | report |
| Shop file of 1,000 lines | 0.7 s, 2.7% to look at | 2 s, 10% |
| Bill photo, batch letters misread | not built | 3% |
| Server p95; errors | 33 ms at 50 users, SQLite | 200 ms at 200 users; 0 |
| Lighthouse; axe faults | 86; 0 | 90; 0 |
| Cost of 1,000 checks | not written | report |

## Stage 6. Freeze, film, submit (31 December, 12:00 to 18:00)

> Read CLAUDE.md and docs/BUILD_V4.md. Do Stage 6 only. Fix faults, add nothing.

| Time | Do |
|---|---|
| 12:00 | Submit a first version, if Unstop allows changes later |
| 14:00 | Feature freeze |
| 14:00 | All tests; gitleaks, Semgrep, Bandit, pip-audit, npm audit, Trivy; parts list (SBOM); fresh copy on another laptop |
| 15:00 | Record, then edit from 16:30 |
| 17:15 | README, 8 slides, APK in a release, each after a yes |
| 18:00 | Submit |

**Video, about 4:30, no gap over 2 seconds**

| From | Show |
|---|---|
| 0:00 | A real strip and the long government PDF: is this batch in there? |
| 0:25 | Airplane mode on. Five packs in one take: two listed, three not, each answer and time |
| 1:30 | The two lines: a worn code, and a code one letter away that is not accused |
| 2:00 | Spoken answers in Tamil and Hindi |
| 2:20 | A whole shop file, then a new list arriving |
| 2:55 | The list passed phone to phone with no internet |
| 3:15 | "Set aside" on the phone, the board changes live, the supplier answers |
| 3:50 | Results, misses included; by hand against by scan |
| 4:15 | What is real, what is made up, and the next step |

**Slides:** the official template, one sentence and one picture a slide, numbers only from `eval_manifest.json`. Correct every Round 1 claim that changed.

## If time runs short

Cut in this order: bill photo, local-model wording, MCP server, state view, Marathi, supplier view, Reader B.
Never cut: the real phone run, the five-pack demo, many-frame reading, the new Scan and Answer screens, honest results, the video.

## After the hackathon

CDSCO's permission to reuse its lists; a pilot with ten shops and one drugs office; native speakers for each language; links to billing software; an outside security review before real shop data.

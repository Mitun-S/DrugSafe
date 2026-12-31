# DrugSafe-Link v5: the one plan for today, 31 December 2026

INCURSION 2027, Round 2, FH-2. Built in one day on top of version 3, which is tagged `r2-safe`. The marks are in [gates_v5.yaml](../eval/gates_v5.yaml).

## Architecture

```
LISTS    CDSCO PDFs + portal + ban notices > clean > month check > Mitun signs (Ed25519) > one small file
PHONE    Android app and web, same screens, offline
         camera > drop blurred frames > find print once > read batch lines on 3 to 6 frames
         > average evidence per listed code > field points > rule > MATCH | NEAR | NOT LISTED
         > if NEAR: next best look > merge second side > answer again
SHELF    stock file > all batches checked > checked again when a new list arrives
SERVER   findings only, only if the shop agrees > shop, supplier, inspector > clocks > live board > linked log
AGENTS   note writer > plain-code checker > person sends.  Read-only MCP server
PROOF    marks fixed first > GitHub runs the tests > eval_manifest.json > app, README, slides, video
```

**Never broken:** works with no network. A code alone never gives MATCH. Never says "safe", no green tick. Photos stay on the phone. The server can lower a claim, never raise it. No AI model decides an answer.

## How each sub-stage runs

**Build, Break, Show.** Write the marks, build, plant one fault that must turn a test red, repair, then show the result. No sub-stage gets more than 45 minutes of trying; after that it gives way. **No mark is lowered after a result is seen. A miss is printed as large as a success.**

---

## Stage 0. Ground, until 11:45

| | Work | Mark |
|---|---|---|
| **0.1 Marks** | `eval/gates_v5.yaml`: every mark below, committed before any code. Branch `v4` made from `main`. This plan replaces `docs/BUILD_V4.md`; lane lines in `CLAUDE.md` updated | File's commit is older than all v5 code |
| **0.2 Android shell** | Capacitor 9 in `web/` (Node 24+, Android 8 or newer), `web/android/`, camera permission, lists, models and fonts inside the app, no service worker inside the app | `npm run build` and all 93 old tests green |
| **0.3 GitHub builds it** | `.github/workflows/android.yml`: Java 21, `gradlew assembleDebug`, APK as artifact. Debug key kept in the build cache so updates install over each other | APK under 60 MB |

## Stage 1. On the real phone, until 12:45

| | Work | Mark |
|---|---|---|
| **1.1 First run** | Mitun installs the APK, airplane mode on, scans one demo pack from the laptop screen | Opens, camera works, answer appears |
| **1.2 What a WebView lacks** | Browser speech, downloads and printing may not work inside an Android app. Small own plugin for Android's voice; Capacitor Share and Filesystem for notes and CSV | Speak, save and share work on the phone |
| **1.3 Speed** | Self-timer in the app: 30 reads, median and slowest 5%, phone model saved | Median 3 s, slowest 5% 5 s |
| **1.4 Faster, only if 1.3 misses** | First: find the print once, then read only the batch lines on later frames. Then, if the median is still above 5 s: `ReaderPlugin.kt` with `onnxruntime-android`, giving the same letter table as `core/ocr.ts` | Same letters as the web reader on 60 saved photos |

**Gate 1: an APK that scans in airplane mode.** Nothing else starts before this works. If it fails by 13:30, the web app installed on the phone's home screen takes its place, and the slides say so.

## Stage 2. The reader, until 14:45

| | Work | Mark |
|---|---|---|
| **2.1 Many frames** | New `web/src/core/burst.ts`. Uses `quality()` to drop poor frames and `margin()` for evidence. **Average, not sum:** frames of one pack are not independent. Batch and expiry by weighted vote; if expiry votes disagree, it counts as unread. Stops early when settled | Five copies of one frame give exactly the answer of one frame |
| **2.2 Next best look** | New `web/src/core/ask.ts`. For the leading listed row, uses the field points in `weights.ts` to pick the missing field (expiry, maker, product) that can change the answer most. Second view is merged; if its batch disagrees, it is a different pack and the scan starts again | Never asks when no field could change the answer; never merges two packs |
| **2.3 Hands-free camera** | No shutter. Outline, "move closer", "tilt to lose the glare", torch when the phone allows it, vibration when settled | Works with one hand |
| **2.4 Made photo test (set S)** | Extend `eval/make_packs.py`: 400 packs (160 listed, 240 not), 5 frames each, dot-matrix, blur, glare, foil. Split by pack into tuning and test halves. Runs on GitHub, split into parallel jobs | Same numbers twice |
| **2.5 Phone camera test (set C)** | Laptop shows 60 new packs (24 listed, 36 not), each with a small QR number beside it. A test screen in the app sees the number, takes the frames, answers, times it, and saves one file. **Scored once** | 60 of 60 taken, about 10 minutes of Mitun's time |

**The table that answers FH-2** (same photos, every row at 1% false alerts, with likely range):

| Method | Listed packs found | Matched with no question | Unlisted packs that got a question |
|---|---|---|---|
| Read, then exact lookup | | | |
| Read, then fuzzy lookup | | | |
| Closed list, one frame (v3) | | | |
| Closed list, many frames | | | |
| **Many frames and next best look** | mark 95% | mark 95% | mark 5% |

**Gate 2:** the table is filled for sets S and C. With only 36 unlisted packs, one false alert on set C is already 2.8%, and the text beside it says so. The new method stays only if it beats v3.

## Stage 3. New design, until 16:45

Every screen in `web/src/screens/` is rebuilt; the logic below it stays. Uses the `frontend-design` skill. **I show Scan and Answer first; Mitun says yes before the rest.**

- **Look:** foil grey `#E3E7EC`, paper white, ink `#0E1726`, one action colour `#3730A3`. The red vertical line known from Indian prescription strips appears **only** when a pack is listed. Amber means only "look again". Never green.
- **Type:** the Anek family for all scripts, Doto for codes, both inside the app.
- **Three places:** Scan (opens first), My shelf, Recalls. The rest under More.

| | Screen | Must do |
|---|---|---|
| **3.1** | Scan, Answer | Live camera; the two lines; why; what to do now; speak; all points on request |
| **3.2** | My shelf, New list | Stock file in; listed, ask and clear groups; "313 new entries, 2 on your shelf" |
| **3.3** | Recalls | One batch, one clock, the next step as the only big button, return note |
| **3.4** | Languages | English, Tamil, Hindi, Marathi. Hindi, Marathi and Tamil carry a visible "draft" mark until a speaker has read the safety sentences |
| **3.5** | Pass it on, Radar, Record, How it works | Same functions, new look; How it works shows the results table from the manifest |

**Marks:** network off, every screen under 2 s; 0 axe faults; Lighthouse 90; right at 360, 768 and 1280 px; no text cut in any language.

**Insurance at 16:45:** a rough 3-minute screen recording. If Unstop allows changes later, Mitun submits it now.

## Stage 4. The recall network, until 18:00

Extends `server/` with migration `0002`. Old tables and all 25 old tests stay.

| | Work | Mark |
|---|---|---|
| **4.1 Supplier** | New role. Sees only findings that name them, answers "stopping sale" or "not ours" | Supplier A gets 404 for supplier B's findings |
| **4.2 Reach** | `GET /api/recalls/{batch}/reach`: found, set aside, returned, destroyed; share returned; median hours to set aside. Always worded "of what shops reported" | Matches a hand-counted example |
| **4.3 Live board** | `GET /api/live` (server-sent events). New `server/board`: cases by lateness, states as tiles, reach bar | Change on screen under 1 s |
| **4.4 Back to the phone** | Inspector's decision and supplier's answer show under Recalls. Lost key can be switched off | Switched-off key gets 401 |
| **4.5 Phone to laptop** | For the demo build only: plain HTTP allowed to one address, the laptop's own hotspot. If it does not work: phone-size window beside the board on the laptop | Finding from the phone moves the board |
| **4.6 Load, on GitHub** | PostgreSQL; 200 users at once; 10,000 made-up shops in 36 states and union territories, marked as simulated; `EXPLAIN` of the slowest queries | p95 under 200 ms, 0 errors, log chain unbroken |

## Stage 5. Agents and proof, until 18:45

| | Work | Mark |
|---|---|---|
| **5.1 Note checker** | Return note and inspector note from a template. Plain code compares batch, month, maker and quantity with the database. 100 bad notes, including "ignore your rules" inside a medicine name | 0 of 100 pass |
| **5.2 MCP server** | Read-only, `find_batch`, `explain_match`, `list_month`, `open_cases` | No tool can write |
| **5.3 All numbers** | `python -m eval.run` twice; manifest; README, `MODEL_CARD.md`, `VALIDATION.md`, `LIMITATIONS.md` from it | Identical twice |
| **5.4 Scans** | gitleaks, Semgrep, Bandit, pip-audit, npm audit, Trivy, Schemathesis, parts list, Playwright offline tests, all on GitHub | All green |

**18:45: freeze. After this only faults are repaired.**

## Stage 6. Film, slides, submit, until 21:15

| Clock | I do | Mitun does |
|---|---|---|
| 18:45 | Exact shot list with spoken words; set up the demo data | Records 10 batches by hand in the PDF against by scan, with a stopwatch |
| 19:00 | 8 slides in the official template, numbers from the manifest, Round 1 claims corrected | Records the phone and laptop scenes |
| 20:00 | Final check of repo and README; asks for merge, release and live link | Edits in Clipchamp, cuts every pause over 2 seconds |
| 20:45 | Opens the live link and the repo as a stranger would | Uploads the video, checks that it plays when signed out |
| **21:15** | | **Submits on Unstop**, 45 minutes before the site closes |

**Video, about 4:20**

| From | Show |
|---|---|
| 0:00 | The government's long PDF and one strip: is this batch in there? |
| 0:20 | Airplane mode visibly on. **Five packs in one take:** two listed, three not, answer and seconds each |
| 1:20 | The two lines on a worn code; a code one letter away that is **not** accused |
| 1:45 | Next best look: "show the expiry date", and the answer settles |
| 2:10 | Spoken answer in Tamil and Hindi |
| 2:25 | A whole shop file, then a new list arriving: 2 on your shelf |
| 2:55 | List passed on by QR with no internet |
| 3:10 | "Set aside" on the phone, the board changes, the supplier answers |
| 3:40 | The FH-2 table, misses included; by hand against by scan |
| 4:05 | What is real, what is made up, next step: a pilot |

---

## Every number we show

| Measure | v3 today | Mark | Made in |
|---|---|---|---|
| PDF rows found; fields right, held-out month | 99.5%; 100% | 98%; 97% | kept, rerun |
| Listed packs found at 1% false alerts | 82.4%, simulated text | 95% | 2.4, 2.5 |
| Matched with no question | 75.5%, simulated text | 95% | 2.4, 2.5 |
| Unlisted packs that get a question | 6.9%, simulated text | 5% | 2.4, 2.5 |
| MATCH answers that are right | 100%, simulated text | 99% | 2.4, 2.5 |
| Batch letters misread, clear and worn | 1.9%, 6.2%, made photos | 3%, report | 2.4, 2.5 |
| F1, macro-F1, PR-AUC, calibration error | 0.942, 0.94, 0.973, 0.027 | report | 5.3 |
| Against Splink | 0.973 to 0.979 | report | kept, rerun |
| Time on a phone, median; slowest 5% | not measured | 3 s; 5 s | 1.3, 2.5 |
| 10 batches, by hand against by scan | not measured | report | 6 |
| Shop file of 1,000 lines; share to look at | 0.7 s; 2.7% | 2 s; 10% | kept, rerun |
| Server p95; errors | 33 ms at 50 users, SQLite | 200 ms at 200 users; 0 | 4.6 |
| Bad notes that pass the checker | not measured | 0 of 100 | 5.1 |
| Lighthouse; axe faults | 86; 0 | 90; 0 | 3 |
| Cost of 1,000 checks | not written | report | 5.3 |

November 2026 was scored five times, so it is not a blind test and is not used for tuning. The organisers' common photo set is scored once if it arrives; until then the README says that it is missing.

## If time runs short

**Gives way first, in this order:** 5.2 MCP, 4.6 the 10,000 shops, Marathi, 4.1 supplier, 3.5 new look of the small screens, 4.4.
**Never gives way:** 1.1 real phone, 2.1 many frames, 2.4 and 2.5 tests, 3.1 Scan and Answer, five-pack scene, honest table, video.

| At | Question | If not |
|---|---|---|
| 13:30 | Does the APK scan on the phone? | Home-screen web app |
| 15:00 | Is the FH-2 table filled for set S? | Stop tuning, keep what beats v3 |
| 17:00 | Are Scan, Answer and My shelf finished? | Stage 4 shrinks to 4.2 and 4.3 |
| 18:45 | Is anything red? | Undo it, do not repair after 19:15 |

At any moment the tag `r2-safe` can be submitted.

## Tools from the roadmap and dossiers

**Used:** React, TypeScript, Vite, Capacitor, Kotlin, ONNX Runtime, WebAssembly, IndexedDB, Web Workers, FastAPI, Pydantic, SQLAlchemy, Alembic, PostgreSQL, SQLite, server-sent events, Prometheus-style metrics, Ed25519, Fellegi-Sunter, Splink, CTC, GS1, MCP, pytest, Vitest, Playwright, axe, Lighthouse, Schemathesis, Docker, GitHub Actions, Semgrep, Bandit, gitleaks, Trivy, SBOM.
**Left out:** Kafka, Redis, Kubernetes, Terraform (nothing here needs them); a chatbot or an AI that judges medicines (cannot be checked); dose advice (no open Indian brand data).
**ML Kit** was promised in Round 1. We do not use it because its plugin does not document letter probabilities, which the closed-list check needs. The slides say this openly.

## Checking the whole

1. `python -m pytest -q ledger server`, `npm test`, `npm run build`, `npm run e2e` in `web`; GitHub's `check` and `android` runs green on `v4`.
2. `python -m eval.run` twice, same numbers; no number in README, app or slides that is not in `eval_manifest.json`.
3. On the phone, airplane mode: five packs, next best look, shop file, new list, QR transfer, Tamil and Hindi voice.
4. Phone or phone-size window next to the board: finding, set aside, supplier answer, reach changes.
5. Fresh copy from GitHub starts with `START_APP.bat`; live link opens signed out; video plays signed out.

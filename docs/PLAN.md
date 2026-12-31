# DrugSafe v6: a new app from scratch, 31 December 2026

INCURSION 2027, Round 2, problem FH-2. Replaces v5. Built like SwingTwin: small sub-stages, marks fixed before code, every part attacked, a list of what gives way.

## Context

**Why again.** On Mitun's phone the scan hung and the speed test never finished. The app also looked weak. Decisions: everything new, hand in tonight.

**Why it hung** (from reading the code; I have no log from the phone). The old app is a web page inside an Android shell. It looks for print and then reads up to 40 lines, some of them twice, one after another on **one processor thread**, with **no time limit**. The speed test did that 31 times. Better styling cannot repair this. A native reader can.

**What others already have.** I read summaries of five public projects. StripCheck is a native Android app that checks batches offline. DawaShield, Nazar, MedCheck and MedicineWatch check batches too. So "offline" and "native" are no longer special. None of those summaries mentions the five points below. I check their full pages again before a slide claims it.

**Deadline.** INCURSION site: 10:01 PM. Unstop: 11:59 PM. We hand in at **21:15**: video of 3 to 5 minutes, GitHub repo, official 8-slide PPT.

## The idea, in one line

**Point the phone at a medicine. In 3 seconds, without internet, know if the government has listed that batch as failed, and what to do now, even if you already took it.**

| # | What makes it ours | Why it helps |
|---|---|---|
| 1 | **"I already took it."** One tap shows danger signs for that kind of fault, the right number to call, and a card to show a doctor | The moment that saves lives. A list alone does not help a mother at night |
| 2 | **Next best look.** If unsure, it asks for the one thing that settles it: "Show the expiry date" | An answer instead of "maybe" |
| 3 | **Tested on photos, misses shown.** The table that FH-2 asks for | The other projects state no photo accuracy, or a handful of photos |
| 4 | **From list to empty shelf.** Shop, supplier and drug inspector see one recall and how much came back | A warning becomes a removal |
| 5 | **List passed from phone to phone** by moving QR, sealed, with no internet | Villages and camps |

**For everyone.** Home: scan, and My medicines are checked again when a new list arrives. Shop: the whole stock file at once.

## Safety advice: like a careful doctor, never pretending to be one

All advice lives in one file, `app/care/care.yaml`. **A line without an official source, link and reading date fails the build.** Plain code picks it. No AI writes or chooses it.

| Situation | Shown | Source |
|---|---|---|
| Listed syrup, poisonous solvent (DEG or EG) | Do not use. Danger signs: vomiting, belly pain, **no urine**, confusion. Get medical help now | WHO alert 5/2025 |
| Swollen lips or throat, hard to breathe after any medicine | Call 112. Lie down. Do not walk | NHS; 112: Home Ministry |
| Swallowed something dangerous | National Poison Information Centre, 1800 116 117 | AIIMS |
| Side effect to report | 1800 180 3024, working days 9:00 to 17:30, with the report already filled in | Indian Pharmacopoeia Commission |
| Two medicines with the same ingredient, first paracetamol | "Both contain paracetamol. Ask before taking both" | NHS, HSE |
| Medicine taken every day is listed | Ask a doctor or pharmacist for a replacement before stopping | **Source still to be found. None found: not shown** |

**Never:** a dose, a diagnosis, "safe", a green tick. 108 is left out because I could not confirm it on an official page. The app only opens the dialler; the person presses call. No doctor has read these texts yet, and README and video say so.

## Design: quiet, fast, nothing to learn

| Taken from | What we take |
|---|---|
| Yuka | Camera is the first screen; one large verdict; history on its own |
| Payment apps | No shutter; it catches the code itself and vibrates; a sheet slides up |
| Google Lens | Marks on the print it is reading, so waiting is visible |

- **Three places:** Scan, My medicines, Recalls. Settings behind one icon. No welcome tour, no login.
- **Answer sheet:** verdict word, medicine and batch, one action. Below: pack print above, official list below, letters aligned, differences marked. Reason and source on a tap.
- **Look:** full-screen camera; white sheet; ink `#0E1726`; one action blue `#1F3FBF`; the red line known from Indian strips (`#C4121A`) **only** when listed; amber `#F2A900` only for "look again"; grey for not listed; never green. Anek typeface for English, Tamil and Hindi.
- **Comfort:** big targets, thumb reach, one hand, large text up to 200%, screen reader, light and dark. The red answer stays calm: no flashing, no siren.
- **Words:** at most 12 per sentence. No explaining paragraphs, no slogans, no numbers about ourselves in the app. A test counts words and refuses banned ones.

## Architecture

```
lists/   CDSCO PDFs, portal, ban notices > read > check > link > Mitun signs (Ed25519) > one small file
reader/  Kotlin: camera frame > find print > read lines, all with ONNX Runtime 1.32 on several threads
         HARD STOP at 3 s: an answer, or one instruction. It can never hang
brain/   Kotlin, no Android in it: batch, expiry > closed-list check over many frames > points > rule
         > MATCH | NEAR MATCH | NOT LISTED > next best look > care card
app/     Kotlin, Jetpack Compose, CameraX, zxing-cpp for QR and GS1, Room, WorkManager
cloud/   FastAPI on Granian, PostgreSQL: shop, supplier, inspector > clocks > live board > linked log
proof/   marks > the same reader and brain on GitHub > results.json > README, slides, video
```

**One reader, two places.** `reader/` and `brain/` are plain Kotlin. ONNX Runtime has the same version for Android and for servers, so GitHub tests exactly the code the phone runs.

**Why not Google ML Kit:** it sends usage data to Google, and it gives one confidence per letter, not the chances of every letter that our closed-list check needs.

**Versions (checked today):** Kotlin 2.5.0, Android Gradle Plugin 9.5, Gradle 9.6, Compose BOM 2026.12.00, CameraX 1.7.0, Room 2.8.5, WorkManager 2.12.0, zxing-cpp 3.2.3, Roborazzi 1.85.0, Robolectric 4.18.1. Android 8 and newer.

**"Everything new" means** all code in the six folders above is written new. Only these stay, because they are facts and not code: the government PDFs in `data/raw`, the two open reading models, the signing key, the hand-checked answers, the frozen marks. The old `web/`, `ledger/`, `server/`, `eval/` are removed **only when the new part passes its gate**; `r2-safe` keeps them forever.

## Rules that never break

Works with no network. A batch code alone never gives MATCH. Three answers only. Photos never leave the phone. The server may lower a claim, never raise it. No AI decides. Lists need the right seal and must be newer.

## How each sub-stage runs

**Build, Break, Blind.** Build the simplest version. Plant at least one fault that must turn a test red. Then run it on cases it has not seen. At most 40 minutes of trying, then it gives way. What failed goes into `proof/LAB.md`. **No mark is lowered. A miss is printed as large as a success.**

---

## Stage 0. Ground, 12:25 to 12:45

| | Work | Mark |
|---|---|---|
| **0.1** | `proof/marks_v6.yaml`, committed before any new code. Marks of v5 stay; speed becomes stricter | Older than all v6 code |
| **0.2** | New Gradle project; workflow builds the APK, tests, and **pictures of every screen** (Roborazzi) | Empty app builds, under 60 MB |
| **0.3** | `CLAUDE.md` of the project: new folders, same safety rules | |

## Stage 1. The scan on your phone, 12:45 to 14:00

| | Work | Mark |
|---|---|---|
| **1.1 Reader** | Find print on a small picture, read only the lines most likely to hold batch and expiry, several at once, on up to 4 threads | Same letters as the known answers on 60 saved photos |
| **1.2 Time limit** | Every step has a share of 3 s. When it is used up: best answer so far, or one instruction | **100% of 200 test scans end within 3 s**, also with black, blurred and empty pictures |
| **1.3 Camera** | Opens by itself; drops old frames; marks on the print; torch; vibration | Camera visible within 1 s |
| **1.4 Phone report** | Hidden test page (long press on the version): 20 scans, each limited; time of every step, phone model, errors. **Always finishes**, shares text only | Finishes on your phone |

**Gate 1, 14:00: on your phone, in airplane mode, median 2 s, slowest one in twenty 3 s.** If missed, the step times show where the time goes: smaller picture, fewer lines, smaller number format, in this order. How fast your phone will be is not known until you try.

## Stage 2. Lists and brain, 14:00 to 15:10

| | Work | Mark |
|---|---|---|
| **2.1 Lists** | New PDF reader (pdfplumber, Camelot as second reader), portal reader, checks per row, maker names, banned combinations | 98% of rows found, 97% of fields right, on a month kept aside |
| **2.2 Weights** | Splink 4 on DuckDB learns the points from months before the test months; saved as `weights.json` for the phone | Better than exact and RapidFuzz lookup |
| **2.3 Rule** | Kotlin: closed-list check, many frames averaged, next best look, expiry, GS1 | 0 of 20,000 unlisted codes give MATCH; five copies of a frame give the same answer as one |
| **2.4 Seal** | Ed25519, only newer lists; **Mitun runs the one signing command** | Changed, old and foreign files refused, 12 kinds |

## Stage 3. The app, 15:10 to 16:40

**15:20: I show you pictures of Scan and Answer. Nothing else is drawn before you say yes.**

| | Screen | Must do |
|---|---|---|
| **3.1** | Scan, Answer | As above. Also type a batch by hand, or choose a photo |
| **3.2** | My medicines | Added after a scan; expiry; same ingredient twice; checked again with each new list, with a notice |
| **3.3** | Already took it | Danger signs, call, doctor card with batch, reason and official source |
| **3.4** | Shop and Recalls | Stock file in; listed, look again; one clock and one next step per batch; return note |
| **3.5** | Pass the list, languages, voice | Moving QR; English, Tamil, Hindi with a visible "draft" mark; the phone reads the answer aloud |

**Marks:** opening to camera 1.5 s; scan to answer without a tap; nothing cut at 320 dp width and 200% text; contrast 4.5 to 1; targets 48 dp; 0 faults from the accessibility checks; memory flat over 100 scans.
**Insurance, 16:40:** a rough 3-minute recording.

## Stage 4. Recall network, 16:40 to 17:50

| | Work | Mark |
|---|---|---|
| **4.1** | New server: roles shop, supplier, inspector; findings, decisions, deadlines, linked log | Supplier A gets 404 for B's findings; a changed log row is found |
| **4.2** | Reach: found, set aside, returned, destroyed, median hours, "of what shops reported" | Equals an example counted by hand |
| **4.3** | Live board | Changes in under 1 s |
| **4.4** | Phone to board over the laptop's hotspot, demo build only; otherwise a recorded sequence, named as such | Finding from the phone moves the board |
| **4.5** | Load test on GitHub with PostgreSQL | 200 users, p95 under 200 ms, 0 errors |

**The old server stays in the repo if the new one has not passed 4.1 by 17:50.** Then we say so.

## Stage 5. Proof and security, 17:50 to 18:45

| | Work | Mark |
|---|---|---|
| **5.1 Set S** | 400 made packs, 5 frames each, split by pack; built from 14:00, runs on GitHub beside the other work | Same numbers twice |
| **5.2 Set C** | 60 packs on the laptop screen, scanned by you, about 10 minutes, **scored once** | 60 of 60 taken |
| **5.3 Attack day** | Each threat below is tried; each protection is removed once and a test must notice | All noticed |
| **5.4 Scans** | gitleaks, Semgrep, Bandit, pip-audit, Trivy, Android Lint, Schemathesis, parts list | All green |
| **5.5 Papers** | README, limits, model card, all numbers from `results.json` | No number typed by hand |

| Threat | Protection |
|---|---|
| Forged or old list | Seal, only newer, checked again at every start |
| Medicine name with a hidden order in it | Shown as text only; notes are filled templates, checked against the database; 0 of 100 bad notes pass |
| Shop pretends to be another | Own key per shop, can be switched off, 401 |
| Photos or shop data leak | Photos live only in memory; sharing is off until switched on; no phone backup; only HTTPS outside the demo build |
| Broken or giant file | Size limits, time limits, clear refusal |
| Wrong accusation of a maker or shop | "This batch is on the official list", with month and page; never "this seller is bad" |

**18:45: freeze.**

## Stage 6. Film and hand in, 18:45 to 21:15

| Clock | I do | Mitun does |
|---|---|---|
| 18:45 | Shot list with every spoken word | 10 batches by hand in the PDF, then by scan, with a stopwatch |
| 19:00 | 8 slides in the official template | Records phone and board |
| 20:00 | Last check; asks for merge and release | Edits in Clipchamp, cuts pauses over 2 s |
| 20:45 | Opens the repo as a stranger; installs from nothing | Uploads; checks the video signed out |
| **21:15** | | **Submits** |

**Video, 4:20:** the government's long PDF (0:00); airplane mode and five packs in one take (0:20); two lines and a code one letter away that is **not** accused (1:20); next best look (1:50); "I already took it" and the doctor card (2:10); My medicines after a new list, Tamil and Hindi voice (2:40); shop file (3:05); set aside on the phone, board moves (3:20); FH-2 table with misses (3:45); limits and next step (4:05).

---

## The table that answers FH-2

Same photos, each row at 1% false alerts, with likely range, for sets S and C:
read and exact lookup | read and fuzzy lookup | closed list, one frame | closed list, many frames | **many frames and next best look**.
The new way stays only if it beats "closed list, one frame".

## Every measure

| Measure | Old app | Mark |
|---|---|---|
| Time on the phone, median; slowest 1 in 20 | hung | 2 s; 3 s |
| Scans that end in time | not measured | 100% |
| Listed packs found; matched with no question | 82.4%; 75.5% (made text) | 95%; 95% |
| Unlisted packs that get a question | 6.9% (made text) | 5% |
| MATCH answers that are right (precision) | 100% (made text) | 99% |
| Batch letters misread, clear; worn | 1.9%; 6.2% | 3%; reported |
| Recall, F1, macro-F1, PR-AUC, calibration | see `eval_manifest.json` | reported, against exact, RapidFuzz and Splink |
| PDF rows; fields | 99.5%; 100% | 98%; 97% |
| Shop file of 1,000 lines | 0.96 s on a laptop | 2 s on the phone |
| Care lines without an official source | none existed | 0 |
| Server p95 at 200 users | 33 ms at 50 | 200 ms |
| By hand against by scan | not measured | reported |
| Silhouette | | Not applicable: this is matching, not grouping. The Master dossier says the same |

November 2026 was already looked at five times, so it is not a blind test. The organisers' photo set is scored once if it comes.

## SIH measures

SIH names these points and publishes no weights that I could find. The scores are **my own judgement**, not a jury's.

| Point | Old app | What must be shown tonight |
|---|---|---|
| Novelty | 3 of 5 | "Already took it", next best look, the measured table |
| Complexity | 4 | One reader on phone and server, learned weights, sealed lists |
| Clarity | 2 | Three places, one verdict, 8 plain slides |
| Feasibility | 2, it hung | Five packs in airplane mode in one take |
| Practicability | 3 | By hand against by scan; whole stock file |
| Sustainability | 3 | Free lists, no server needed to scan, cost of 1,000 checks |
| Scale of impact | 3 | Lists for all of India; QR passing; load test, marked as simulated |
| User experience | 1 | Your yes at 15:20; no tap from opening to answer |
| Future | 3 | Pilot plan: 5 shops, 1 inspector, 30 days; doctor's review; iPhone |

## Tools from your four files

- **Used:** Kotlin, Compose, ONNX Runtime, PP-OCR models, Splink 4, DuckDB, RapidFuzz, pdfplumber, Camelot, FastAPI, Granian, PostgreSQL, SQLite (Room), Ed25519, Docker, pytest, Hypothesis, Schemathesis, gitleaks, Semgrep, Trivy, GitHub Actions, seed 42, split by month and by pack.
- **Your files disagree** on some parts (SvelteKit or PWA; FastAPI or Litestar). A web app is what hung, so Kotlin replaces it. FastAPI is in your full dossier and is kept.
- **Left out, with reason:** scispaCy (the Master dossier itself warns that it breaks on Windows; a checked salt table does the job), Kafka, Redis, Kubernetes, cloud accounts (nothing needs them), a chatbot that judges medicines (cannot be checked).
- **After tonight:** read-only MCP server, Marathi, SMS and phone-call access, iPhone.

## If time runs short

**Goes first:** 4.5 load test, 3.5 QR passing, 4.4, shop file, whole new server (old one stays), Hindi.
**Never goes:** 1.1 to 1.4, 2.3, Scan, Answer, "Already took it", set S, set C, the honest table, the video.

| At | Question | If not |
|---|---|---|
| 14:00 | Does it scan on your phone within 3 s? | Repair only this until 14:45. Everything else waits |
| 15:30 | Is set S running with the new brain? | Stop adding, take what beats one frame |
| 16:40 | Is the path from opening to doctor card complete? | Server work is dropped, the old server is shown |
| 18:45 | Anything red? | Undo it |

**What nobody can promise:** a win, or zero faults. Rewriting everything in one afternoon is very tight. Speed on your phone is unknown until 14:00. At any moment the version on GitHub (`r2-safe`) can be handed in.

## Checking the whole

1. GitHub green on `v4`: Kotlin tests, `pytest` for `lists` and `cloud`, screen pictures, scans, APK under 60 MB.
2. `python -m proof.run` twice, same numbers; every number in README and slides is in `results.json`.
3. Phone, airplane mode: five packs, look-alike code, next best look, already took it, new list, Tamil and Hindi voice, 100 scans without a hang.
4. Phone beside the board: finding, set aside, supplier answer.
5. A fresh phone with only the release APK: open, scan, answer.

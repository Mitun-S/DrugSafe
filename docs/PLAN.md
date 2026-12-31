# DrugSafe v7: from the working scan to the whole product, 31 December 2026, done by 21:30

INCURSION 2027, Round 2, problem FH-2. Replaces v6. Same way of working as SwingTwin: small sub-stages, marks fixed before code, a simple rival, planted faults, blind checks, and a list of what gives way.

## Context

| Our test phone, OPPO CPH1933, Coldrif demo pack, 20 scans | Result | Mark | |
|---|---|---|---|
| Scans that end by themselves | 20 of 20, slowest 3.04 s | all within 3 s, 0.2 s allowed for stopping | met |
| Median time | 3.03 s | 2 s | **missed** |
| Answer MATCH | 0 of 20 | not fixed before | **bad** |
| Answer "Near match" (expiry not read in time) | 16 of 20 | | |
| **Answer "Not listed" for a listed pack** | **4 of 20** | | **dangerous** |

**Why, from the step times.** One picture needs about 0.65 s to find the print and more than 2 s to read the lines. So only one picture is read before time is up, often without its expiry line. One misread letter (SR-73, N-25) then became "Not listed", because one single picture was enough for that answer.

**Repaired already (13:06, on branch `v4`, after that test):** a price is no longer read as a date, and one wrong date no longer hides a listed batch. On the emulator the moving pack now gives "Near match, show the expiry date".

## The idea

**Point the phone at a medicine. In seconds, without internet, know if the government has listed that batch as failed, and what to do now, even if you already took it.**

| # | Our own points | Helps |
|---|---|---|
| 1 | **"I already took it":** danger signs for that kind of fault, right number to call, card for the doctor | The moment that saves lives |
| 2 | **Next best look:** asks for the one thing that settles the answer | An answer instead of "maybe" |
| 3 | **It never says "Not listed" from one unsure picture** | Found by our own test, few apps test this |
| 4 | **My medicines:** checked again with every new list; expiry; same ingredient twice | Families, older people |
| 5 | **From list to empty shelf:** shop, supplier, inspector see one recall and what came back | A warning becomes a removal |
| 6 | **List passed from phone to phone** by moving QR, sealed, no internet | Villages, camps |
| 7 | **Code against print:** if the code on the pack names another batch than the print, it says "look again" | A copied or wrong label shows |
| 8 | **An app that cannot send anything:** the home version has no internet permission | Privacy anyone can check |

Before a slide says "only we", I read the full pages of StripCheck, MedCheck, DawaShield, Nazar and MedicineWatch.

## Real data

| Data | Size | Licence | Used for |
|---|---|---|---|
| CDSCO and state lists, April 2019 to November 2026 | 5,137 rows, plus 305 for November | Public government notices | The lists. Split by month |
| **ExpDate, "Products-Real"** (Seker and Ahn 2022) | 1,767 real photos with printed dates, medicine packs included; 1,102 to learn, **665 for the exam** | Project page: CC BY 4.0. Copy on Hugging Face: AFL-3.0. Both named | **Set R, blind:** can we read real printed dates? Opened once |
| Made packs, seed 42 | 400 packs, 5 pictures each | Own | **Set S:** 100 to tune, 300 for the exam |
| 60 made packs on the laptop screen, scanned by hand | 60 | Own | **Set C:** once |
| **Real packs from a home** | 15 photos, 9 packs; 3 with a batch | Own, not published | **Set H:** used to repair the app, so shown as "seen while building", never as a blind score |
| New photos of the same packs, batch side | about 9 | Own | **Set H2:** taken after the freeze, scanned once. Small, and we say so |
| Medicine names: rows of the official lists, and the government's Jan Aushadhi list (2,110 medicines) | names only | Public notices. Licence text of the Jan Aushadhi list not found yet; without it, only our own list rows are used | Finding the name in the print, same ingredient twice |
| Wikimedia Commons | 1 Indian tablet photo found | CC BY 3.0, author named | Slide picture at most |
| PP-OCRv6 tiny, PP-OCRv5 reader | 1.8 + 4.5 MB, 7.8 MB | Apache 2.0 | Reading |

A set of 1,716 pharmacy photos exists on Roboflow, but the page I read states no licence, so it is **not used**. I found no open set of Indian strips with batch text. The slides say so.

**"All medicines":** no free set of photos of all Indian medicines exists, and copying shop websites is not allowed. The app does not need it: it reads print, it does not recognise pictures. Any medicine works whose batch can be read, and the answer covers every batch on the official lists we hold.

**Preparing the data:** each set gets a page in `docs/DATA.md`: source, licence, date, count, doubles removed by fingerprint, what was cut, how it was split, what it cannot show.

## How each sub-stage runs

**Mark, Build, Break, Fix, Blind.** New marks go into `proof/marks_v7.yaml` before the code. At most 40 minutes, then it gives way. Two equal runs close it. No mark is lowered. A miss is printed as large as a success.

---

## Stage 1. The scan becomes fast and safe, 14:50 to 16:15

| | Work | Rival | Mark |
|---|---|---|---|
| **1.1 See the cause** | Test page also shows: letters read per line, focus, seconds per line, first and second picture apart | | Every scan explains itself |
| **1.2 Two readers** (result at 14:50: the small one was better alone, so the second was left out) | **Tiny** PP-OCRv6 finds and reads all lines. The **stronger** PP-OCRv5 then reads only batch and expiry again. The paper: tiny is 2.8 times faster with ONNX Runtime on a server processor; on the phone we measure | Today's single reader | Batch letters wrong at most 3% on clear print, and faster |
| **1.3 Right order** | Short small print first (batch, dates), long text last. Second picture reads only the lines already known | Reading top to bottom | Batch and expiry in the first picture in 95% of set S (tune part) |
| **1.4 Sharp picture** | Focus on the frame, skip blurred pictures, fast processor cores | Newest picture | No blurred picture is read when a sharp one came in the last 0.3 s |
| **1.5 Guard on "Not listed"** | Only after two pictures agree letter for letter. A near code with the same medicine or maker always asks | One picture is enough | **0 of 20 on the phone. At most 1% on set S** |
| **1.6 Real packs** | Sideways print tried in both directions; label paired with the value beside it; expired packs named; "Open the flap", "Turn the pack". Made packs get sideways print and split labels too | Today's app on the same photos | The 3 batch photos read right; **0 of the other 12 called "Not listed"** |
| **1.7 Codes** | zxing-cpp (Apache 2.0) reads QR, DataMatrix and bar code beside the text. Links are never opened. A code alone is never enough for MATCH | Text only | 3 of the 4 codes; made codes with batch and expiry 100 of 100; adds at most 0.1 s |
| **1.8 Tuning** | Search on GitHub, 8 jobs side by side: picture size, lines, threads, when to read again, limits. Tune part only | Hand-set values | Best on speed among those that keep every safety mark |

**Gate 1, 16:15, on the phone, 5 minutes:** median 2 s, slowest one in twenty 3 s, Coldrif MATCH in at least 19 of 20, never "Not listed". Then three real packs. **If missed at 16:45:** the best version stays, the real time is printed, and we go on.

## Stage 2. Lists and brain, 15:15 to 17:00 (beside Stage 1 while GitHub works)

| | Work | Mark |
|---|---|---|
| **2.1 Lists** | New `lists/`: pdfplumber, Camelot as second reader, portal, checks per row, rejected rows in a queue | 98% of rows, 97% of fields, on a month kept aside |
| **2.2 Clean names** | One spelling for makers, strengths, forms, salts | 200 rows checked against the PDF, every change listed |
| **2.3 Weights** | Splink 4 on DuckDB, months before September 2026. Rivals: exact, RapidFuzz | Precision 0.98, recall 0.97 on later months |
| **2.4 Seal** | The team lead signs by hand. Only newer lists; 12 kinds of bad files refused | 12 of 12 |
| **2.5 Fine-tune the tiny reader** | On 1,102 real photos and made strip print, 8 settings side by side on GitHub, at most 90 minutes in the background | Goes in only if better than the untouched one on data kept aside, and not slower. **First to give way** |
| **2.6 Exam R** | 665 real photos, opened once at 18:45 | Reported, whatever it is |

## Stage 3. The app, 16:15 to 18:30

**16:30: pictures of Scan and Answer first, checked before any other screen is drawn.**

| | Screen | Must do |
|---|---|---|
| **3.1** | Scan, Answer | Full-screen camera, marks on the print, answer sheet: one word, one action, pack line above list line, differences marked. Also type a batch or choose a photo |
| **3.2** | Already took it | Danger signs, call, doctor card. Each line has an official source or the build fails |
| **3.3** | My medicines | Saved after a scan, encrypted on the phone; expiry; same ingredient twice; checked again with a new list |
| **3.4** | Recalls, Shop | Stock file of 1,000 lines; listed or look again; return note |
| **3.5** | Languages, voice | English, Tamil, Hindi, marked "draft"; the phone reads the answer aloud |
| **3.6** | Pass the list | Moving QR, seal checked on arrival |

**Look:** camera first; three places: Scan, My medicines, Recalls. White sheet, ink `#0E1726`, one blue `#1F3FBF`, red `#C4121A` only when listed, amber `#F2A900` only for "look again", grey for not listed, never green. Anek typeface. At most 12 words in a sentence, checked by a test. No tour, no login, no slogans, no numbers about us.

**Marks:** open to camera 1.5 s; no tap before the answer; nothing cut at 320 dp and 200% text; contrast 4.5 to 1; targets 48 dp; 100 scans without growing memory. Pictures of every screen come from GitHub (Roborazzi).

**17:30, insurance:** you record three rough minutes. From then on there is always something to hand in.

## Stage 4. New server, 17:45 to 19:00

New folder `cloud/`: FastAPI on Granian, PostgreSQL 18 in Docker on this laptop for the demo, on GitHub for tests. Board in Svelte 5.

| | Work | Mark |
|---|---|---|
| **4.1 Tables, keys** | `alert`, `stock`, `match`, `finding`, `decision`, `log`; roles shop, supplier, inspector | Supplier A gets 404 for B's data |
| **4.2 Calls** | `POST /alerts/ingest`, `POST /stock/upload`, `GET /matches`, `POST /matches/{a}/{s}/decision` | 1,000 random broken requests, no crash |
| **4.3 Recall** | Clock, next step, set aside, returned, destroyed, "of what shops reported" | Equal to an example counted by hand |
| **4.4 Note** | Filled from the database, checker compares batch, month, medicine; a person sends | 0 of 100 false notes pass |
| **4.5 Board** | Review with evidence per field, recall map of steps, live | Change visible in 1 s |
| **4.6 Load** | GitHub, 200 users, PostgreSQL | p95 under 200 ms, 0 errors |

**If 4.1 to 4.3 are not green at 19:00, the old tested server is shown, and we say so.**

## Stage 5. Proof and security, 18:45 to 19:45, then freeze

| | Work | Mark |
|---|---|---|
| **5.1 Set S** | 300 packs, 5 pictures each, GitHub | Same numbers twice |
| **5.2 Set C** | You scan 60 packs from the screen, 10 minutes, once | 60 of 60 recorded |
| **5.3 Attack day** | Every threat below tried; each protection removed once | Every removal noticed |
| **5.4 Scans** | gitleaks, Semgrep, Bandit, pip-audit, Trivy, Android Lint, Schemathesis, parts list | Green, or named |
| **5.5 Regression** | Everything twice; every planted fault again (10 now) | 0 numbers changed |

| Threat | Protection |
|---|---|
| Forged or old list | Ed25519 seal, only newer, checked at every start |
| The home app leaks data | **No internet permission**; photos only in memory; no phone backup; saved medicines encrypted by the phone |
| Harmful link in a QR code | Shown as text at most, never opened |
| Hidden order in a medicine name or PDF | Shown as text only; notes are filled forms, checked |
| Shop pretends to be another | Own key, stored only as a hash, can be switched off; limits per minute |
| Broken or giant file | Size, time and row limits, plain refusal |
| Changed log | Each row carries the fingerprint of the one before |
| Wrong accusation | "This batch is on the official list", month and page; never "bad seller" |

**Two versions from one code:** *Home* without internet, *Shop* with it, only to the server you type in.

## Stage 6. Papers, film, hand in, 19:00 to 21:30

| Clock | I do | You do |
|---|---|---|
| 19:00 | Shot list with every spoken word; 8 slides in the official template | Set C, then film in pieces |
| 19:45 | Freeze. Numbers from `results.json` into README, slides, script | Film the board; 10 batches by hand in the PDF with a stopwatch |
| 20:15 | Two papers like SwingTwin 1 and 4: "explained simply" and "technical and tests" | Edit; no pause over 2 s |
| 20:45 | Open the repo as a stranger; ask for merge and release | Say yes or no; upload |
| **21:15** | Last check of every link, signed out | **Submit. 21:30 is the last minute** |

**Video, 4:20:** the government's long PDF; airplane mode, five packs in one take, real packs among them; code one letter away that is **not** accused; next best look; "I already took it" and doctor card; My medicines after a new list; Tamil and Hindi voice; shop file; set aside on the phone, board moves; table with misses; limits.

---

## The metrics, in SwingTwin's four groups

| Group | Measured | Mark |
|---|---|---|
| **A. Right?** | Listed packs found at 1% false alerts, set S and C | 95% |
| | Precision, recall, F1, macro-F1, PR-AUC against exact, RapidFuzz, Splink | 0.98 and 0.97, rest reported |
| | Batch letters wrong, clear and worn | 3%, reported |
| | Real printed dates read right, set R | reported |
| **B. Honest?** | "Look again" on unlisted packs | 5% |
| | Do the points mean what they say (ECE) | reported |
| **C. Safe?** | **Listed pack called "Not listed"** | **1%, 0 of 20 on the phone** |
| | Unlisted code called MATCH | 0 of 20,000 |
| | Care lines without an official source | 0 |
| **D. Every time?** | Time on the phone, median and slowest 1 in 20 | 2 s and 3 s |
| | Scans that end; crashes in 100 scans | 100%; 0 |
| | Numbers changed between two runs; server p95 | 0; 200 ms |

**FH-2 table,** same pictures in every row: exact lookup, fuzzy lookup, closed list with one picture, with many pictures, **with next best look**.

## If time runs short

**Goes first, in this order:** 2.5, 4.6, 3.6, the second paper, 3.4 Shop, Hindi, 4.5 live, the new server (the old one is shown).
**Never goes:** Stage 1, 2.4, Scan, Answer, Already took it, My medicines, set S, set C, the honest table, the video.

| At | Question | If not |
|---|---|---|
| 16:45 | Fast and safe on the phone? | Best version stays, real time printed |
| 17:30 | Open, scan, answer, doctor card complete? | Server waits until it is |
| 19:00 | New server green? | Old server is shown |
| 19:45 | Anything red? | Undo it. Nothing new |

## Files

- Change: `reader/src/main/kotlin/drugsafe/reader/Reader.kt` (two readers, order), `brain/.../Scan.kt` (guard, second look), `Rule.kt`, `app/.../Camera.kt`, `ScanScreen.kt`, `TestScreen.kt`, `.github/workflows/app.yml`, `faults.yml`, `proof/faults.py`.
- New: `proof/marks_v7.yaml`, `proof/run.py` with `results.json`, `lists/`, `cloud/`, `app/care/care.yaml`, screens in `app/`, `docs/DATA.md`, `docs/PLAN.md` replaced by this text.
- Reused as facts or known-good answers: `data/raw`, `web/src/core/` rules already carried over into `brain/`, `ledger/fetch.py` for the portal's address and format, `eval/make_packs.py` for drawing made packs.

## Checking the whole

1. GitHub green on `v4`: `:reader:test`, `:brain:test`, planted faults, `pytest` for `lists` and `cloud`, screen pictures, scans, APK under 60 MB, emulator reads the Coldrif pack with no "Not listed".
2. `python -m proof.run` twice, same numbers; every number in README, slides and papers is in `results.json`.
3. The 15 real photos through the same reader on this laptop (Java 27 is here): 3 read right, 12 with an instruction.
4. The phone, airplane mode: five packs, code one letter away, already took it, new list, voice, 100 scans.
5. Shop version beside the board: finding, set aside, supplier answers, board moves.
6. Only the release APK on a fresh phone: open, scan, answer.

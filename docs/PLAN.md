# DrugSafe v8: the last 28 hours, from a finished build to a proven product anyone can try

INCURSION 2027, Round 2, FH-2. Replaces v7. Written 31 December 2026, fitted again on **Friday, 1 January 2027, 19:50**.

## Context

**What changed since yesterday.** The app on the laptop was closed before you could answer, so nothing of this plan was built on Friday. You confirmed: the deadline is 2 January, and all of it must be done by 22:10. About 16 working hours are left: tonight to 22:30, and Saturday from 08:00. All parts stay in. A complete version is ready at 13:30 on Saturday, so a late problem cannot cost us the round.

**Why a new plan.** Unstop and the organisers' site both show Round 2 ending on **2 January 2027, 23:59** (checked at 19:51 on 1 January). Judging starts on 3 January.

**What judges get.** From 3 to 5 January they judge from links, without us in the room. The form asks for: title, **film link** (Google Drive, public), **GitHub link**, description, technology stack, key features, **live link**, README link. They score functionality, innovation, technical implementation, scalability, feasibility and impact. The best 50 teams go to Pune.

**Your answers, and what they change:**

| You said | So the plan does |
|---|---|
| Real strips from open sources, companies and their descriptions | Stage 2: real photos whose licence allows it, tested blind |
| Live link: newcomers can do everything, with the film as their guide | Stage 3: a guided page that scans in the browser |
| Only you | No doctor and no native speaker checks the texts. That limit stays written. Your part is about 6 hours, most of it the film |
| Newest APK not tried | Your phone comes first. If the scan fails there, everything else waits |

**Where we stand:**

| Strong | Weak | Repaired in |
|---|---|---|
| Exam: 0 of 150 listed packs called "Not listed", 0 of 150 others called "Match" | All of them pictures drawn by a program | Stage 2 |
| 600 of 600 test scans right on emulators | The newest app was never on a real phone | Tonight, Stage 1 |
| Planted faults noticed: app 32 of 32, server 32 of 32 | First camera picture after 2.9 to 6.2 s, mark 1.5 s | 1.2 |
| No internet permission, sealed lists | Batch and expiry in the first picture 92.7%, mark 95% | 2.5 |
| Care page, doctor card, My medicines, list by QR | Server 15 to 853 ms with 200 users, mark 200 ms | Stage 4 |
| README, slides, shot list done | **No live link, no film, no papers, and `main` still shows the old app** | Stages 3 and 6 |

## The idea in one line

**Anyone with a phone can check, without internet, if the government listed this batch as failed, and what to do now. A judge can try it in a browser, without installing anything.**

New strong points: the page runs **the app's own code**, not a copy; **real photos of real packs** as a blind test; **every shot of the film can be repeated by the viewer**.

## How the work runs

Every sub-stage: **mark, build, break, fix, blind check**. New marks go into `proof/marks_v8.yaml` before the code. No old mark is lowered. Two equal runs close a sub-stage. A miss is shown as large as a success. Tests run side by side on GitHub, the laptop stays near 20%, no night runs.

---

## First, tonight (you: 15 minutes)

1. **You:** install `DrugSafe.apk` and tap "List of November 2026" at the top of the scan screen. That opens the test page. Show it `data/film/1.jpg` on the laptop, press Start (20 scans), send me the text at the end.
2. **You:** close the app fully, open it again, count the seconds until you see the camera. Three times.
3. **You:** scan five packs from home. Tell me only "right", "wrong" or "it stuck", no names.
4. **Me, meanwhile:** the v8 marks file, this plan as `docs/PLAN.md`, my notes, then 1.2 and 2.1.

**Mark (unchanged):** 0 of 20 "Not listed", at least 19 of 20 "Match", median 2 s, slowest one in twenty 3 s.

---

## Stage 1. The phone tells the truth. Tonight 20:00 to 22:00

**1.1 Repair what your test shows.** First of all, whatever it is. Each fault becomes a test and a planted fault, then it is repaired, then the same failing case runs again. If the scan sticks, the test page shows where: camera, finding, reading or rule.

**1.2 Open faster (mark: 1.5 s to the first camera picture).** Seen in the code: `App.onCreate` loads the lists and the reader while the camera opens, and the reader's trial run uses up to four threads. They compete for the same processor. The app also has no start-up profile, which tells Android what to translate beforehand. Both are suspects until measured.

| Step | What | File |
|---|---|---|
| a | Log six moments: process, app, screen, camera asked, camera open, first picture | `App.kt`, `Camera.kt` |
| b | Camera first: the reader's trial run waits for the first camera picture | `App.kt` |
| c | Start-up profile, made on GitHub's emulator, packed into the APK | `app/build.gradle.kts`, `app.yml` |
| d | Lists: measure seal and reading apart. The seal stays checked at every start | `Lists.kt` |

Each step alone, five starts each. A step that gains nothing is taken out again. Emulator and phone are shown as two numbers.

**1.3 Memory.** The curve goes up and down, and the part outside Java stays at 116 to 117 MB. A better measure beside the old one: the straight line through ten values over 200 scans rises by at most 10%. The old mark and its miss stay in the table.

**1.4 Spoken hints (Saturday morning).** "Turn the pack to its batch number" can be read aloud, not only the answer. Helps people who see badly. Same three languages, no new texts.

**1.5 Shelf round, for shops (Saturday morning).** Scan pack after pack; the app keeps the list of this round: listed, look again, not listed. At the end one return note. Built on `Live.kt`, `Stock.kt` and the note that exists. *First to give way.*

**Gate 1, tonight 21:45, your phone, 10 minutes:** 20 scans on the test page, five packs in a row, three starts.

---

## Stage 2. Real strips. Tonight from 20:00 beside Stage 1, and Saturday 08:00 to 11:00

**2.1 Collect, licence first.** A photo is used only if its licence is written on its own page. Address, licence, author, date and fingerprint go into `data/real/SOURCES.csv`. The photos stay in `data/raw/real/`, out of Git, unless the licence allows showing them.

| Source | What it could give | State now |
|---|---|---|
| WHO medical product alerts | Photos of falsified packs with batch and expiry | Licence differs by page. Checked one by one |
| US FDA recall notices | Labels with lot and expiry | FDA's own content is generally public domain, photos from companies may not be. One by one |
| UK and Australian medicine alerts | Pack photos | Licence not read yet |
| Wikimedia Commons | Strips and boxes | Licence on every page. One Indian strip found earlier |
| Zenodo, Mendeley Data, Hugging Face | Sets of strips | First search found **no** open Indian set with batch text. Searched again tonight |
| Kaggle, Roboflow | One set each, Roboflow with 1,716 photos | I have found no licence for them. Without one **not used** |
| ExpDate, 1,102 learning photos | Real printed dates | CC BY 4.0, already used |
| Medicine companies and web shops | What is printed where on a label | **Their pictures are not copied.** I read them to draw better made packs, and note the pages |

**My guess, not a promise:** 30 to 80 usable photos, most of them not Indian. With fewer than 20 there is no score; we say "too few" and show them as examples.

**2.2 Label.** Batch, expiry, name and maker as printed. The AI assistant reads each photo twice, tonight and on Saturday morning. Where the two differ, you decide. The file says who labelled, and that this is weaker than two people.

**2.3 Split before any result is seen.** By pack and source: one third to learn from, two thirds blind. Fixed by fingerprint, seed 42.

**2.4 Test the whole chain.** Foreign packs are not on India's lists. So every photo is judged three times, each time with another test copy of the list:

| The test copy holds | Right answer | Mark, blind part |
|---|---|---|
| this pack's own row | Match or Near match | found in 90%; **"Not listed": 0** |
| a row one letter away | never Match | 0 |
| nothing like it | never Match | 0 |

Beside it: batch and expiry read whole, time, and the simple rivals (exact search, RapidFuzz) on the same photos. The test copies are never in the app and never sealed with the real key.

**2.5 Learn.** Errors of the learning third are counted by cause: not found, wrong line, wrong letters, label paired with the wrong value. Only the largest cause is repaired, in `Fields.kt` or `Reader.kt`. New looks go into `proof/set_s.py`: embossed batch, print over foil dimples, print on the sealed edge, label in a box, round bottle, two languages. 100 new tuning packs are drawn with them. The network is not trained again: last time it did not help on real photos.

**2.6 New exam, set T.** 300 packs with the new looks, from November rows that set S did not use. If too few are left, the set is smaller and says so. Drawn on Saturday morning, **opened once** after the last code change. Set S is not judged again.

**Gate 2, Saturday 11:00:** list of sources with licences, error table, all old tests green, tuning packs not worse.

---

## Stage 3. The live page. Tonight 20:30 to Saturday 14:00

**What:** `mitun-s.github.io/DrugSafe` on GitHub Pages. No new account, no server, no cost. Online only after your yes.

**3.1 The app's own code in the browser.** I counted all 19 logic files (my first count in chat, 13 of 18, was wrong):

| Files | State | Work |
|---|---|---|
| `ClosedList`, `Compare`, `PackCode`, `Search`, `Shelf`, `Boxes` | no Java | none |
| `Live`, `Scan`, `Still`, `Stock`, `Picture`, `Fields` | one small Java call each: clock, sorting, copying, number format | a few lines |
| `Care`, `Codes`, `Rule` | only load a file the Java way | loader passed in |
| `Lists` | seal check from a Java library | browser's own check, same test cases |
| `Reader` | runs the networks with Java threads | split: arithmetic shared, running apart |
| `Relay`, `Vault` | QR film, encrypted store | not in the page; it saves nothing |

The new module `live/` compiles **the same files** to JavaScript. The two networks (2.3 and 1.8 MB) and the sealed lists (1.4 MB) are the app's own files. ONNX Runtime Web (MIT) runs the networks.

**Marks:** same answer as the app on 100 of 100 tuning packs; sample pack answered within 5 s in Chrome on GitHub's computer; **0 requests** after loading; works with the network off once loaded; whole page at most 25 MB.
**Known risk, speed:** ONNX Runtime Web uses several processor cores only in a special browser mode ("cross-origin isolated"), and GitHub Pages offers no setting for it. So it may be slower than the app. The page says so.

**3.2 The guided tour,** for someone who has never heard of batch numbers. One step at a time, big "Next", progress on top. Each step has three lines: **Do this. You should see. In the film at 0:55.**

| Step | The visitor | Learns |
|---|---|---|
| 1 | watches the film, or skips it | what it is about |
| 2 | finds the batch on a drawn pack by tapping it | what a batch number is |
| 3 | scans sample pack 1, or points the camera at an own medicine | Match |
| 4 | scans the pack with one letter changed | it does not accuse |
| 5 | scans an unlisted pack | "Not listed" does not mean safe |
| 6 | taps "I already took it" | what to do, card for the doctor |
| 7 | types a batch, searches the lists | works without a camera |
| 8 | drops in the sample stock file of 1,000 lines | for shops |
| 9 | sets a batch aside on the demo board | from list to empty shelf |
| 10 | installs the app by QR code, with pictures for "Install unknown apps" | the real product |
| 11 | reads results, misses and limits | why to trust the numbers |

"Just let me scan" skips the tour. Every step has its own address, so film, README and slides can point to it.

**3.3 Demo board in the page.** The same Svelte board (`cloud/board`), its data exported from `python -m cloud demo`. A line on top: "Demo without a server. The shops are made up." *Gives way second; step 9 then shows that part of the film.*

**3.4 Look and use.** Same ink, red, amber, blue and Anek typeface as the app, no green. From 320 px wide to large screens. Keyboard, screen reader, text at 200%, reduced motion. English; Tamil and Hindi for scan and care, marked as drafts. **Your yes to pictures of steps 1, 3 and 6 on Saturday 09:30, before the rest is polished.**

**3.5 Safety.** Camera pictures never leave the page. Strict content policy, no outside scripts, no counters, no cookies. Codes and file contents are shown as text only.

**Test:** Playwright on GitHub walks all 11 steps, small and large screen, in Chromium, Firefox and WebKit, twice, with a made camera picture where the browser allows one. Lighthouse: access at least 95, speed at least 80.

**Gate 3, Saturday 14:00:** every step green, and you walk through it on your phone and laptop.

---

## Stage 4. The server under load. Saturday 11:00 to 12:00, while GitHub works

**Seen in the logs:** on the older processor (EPYC 7763) all kinds of calls get slow together. So something shared is probably full, not one bad call.

1. **Measure first.** The load program runs on the same computer as server and database. Its own processor use is logged. If it takes more than a quarter, that is written beside the number.
2. **Find the dearest questions** with `pg_stat_statements` and `explain analyze`.
3. **One repair at a time:** missing index, rows read again and again, the log step that wakes ten times a second even when nothing waits (`make_app.tie` in `cloud/app.py`). Three runs each, compared by processor.
4. **Show the scale:** 50, 100, 200, 400 users as one curve, with the point where it ends.

**Mark unchanged:** 95 of 100 answers within 200 ms and 0 errors with 200 users, on every processor GitHub gives. After one hour the curve is shown as it is.

---

## Stage 5. Freeze, then proof. Saturday 14:30 to 16:30

**Code freeze at 14:30.** The blind sets are opened after it. If one shows a danger, it is repaired, and the result says "repaired after the exam, not judged again".

| | Work | Mark |
|---|---|---|
| **5.1 Set C** | You scan 60 packs from the screen with the final APK, once, 10 minutes | 60 recorded; 0 listed called "Not listed" |
| **5.2 Real photos** | Blind part, once | table in 2.4 |
| **5.3 Set T** | 300 new made packs, once, counted twice | same marks as set S |
| **5.4 Attack day 2** | The page: hostile file, hostile code, changed list, script in a medicine name, page inside another page | nothing runs, nothing leaves |
| **5.5 Planted faults** | All old ones, new ones for start, shelf round and page | every one noticed |
| **5.6 Everything twice** | App, server, page, scans for holes and secrets | 0 answers changed |
| **5.7 Android versions** | The same APK on emulators with Android 8, 11, 14 and the newest that runs | opens, scans, no crash |

`proof/run.py` writes all numbers into `results.json`, README, slides and page.

---

## Stage 6. Film, papers, hand in

**6.1 Safe version.** Tonight at 22:00, after your yes: `main` merged and a release with the APK that passed on your phone. The texts for the form are ready too. On Saturday at 13:30 a first cut of the film makes it complete. **Please check on the form tonight if a submission can be changed later.** If yes, we hand in at 13:30 already and replace it in the evening. If no, we hand in once, by 21:00.

**6.2 The film, 4:20.** The [shot list](docs/SHOT_LIST.md) stays, with two changes: the real photos in the results shot, and a new last shot: "Try it yourself, now, in your browser". **Film times and tour steps are matched.** English subtitles from the script. No pause over 2 s, never over 5:00. Your real packs only if you want them seen.

**6.3 Texts for the form,** ready to paste: description, technology stack, key features. Every number from `results.json`.

**6.4 Two papers,** like SwingTwin 1 and 4:

| Paper | For | Inside |
|---|---|---|
| **Technical and Tests**, first | Technical judges | Data and licences, from picture to answer, the rule with one worked example, all marks met and missed, real photos, load curve, threats, what is not proven |
| **Explained Simply** | Everyone | The Coldrif story, one scan in pictures, three answers, what to do, questions people ask |

**6.5 Tidy the repo.** The answer file that `cloud/test_cloud.py` and `StockTest.kt` still read moves from `eval/` to `demo/`. Then `web/`, `ledger/`, `server/`, `eval/`, their workflows and root files, and the three pages about the old version go. Git's history keeps them. The project's `CLAUDE.md` gets the new checks.

**6.6 Slides.** New numbers, real photos and live link go into the 8 slides. The form does not ask for them, the organisers' site does: they go into the release and the README.

**6.7 Last check as a stranger.** Signed out: every link, the APK from the release on your phone, the film without a login, the README's steps in a fresh copy.

---

## The clock

| When | I do | You do |
|---|---|---|
| **Fri 20:00** | Marks, plan, start-up log, collect photos | Phone test, 15 min. Look at the form, 5 min |
| **Fri 20:30** | Repairs 1.1, 1.2; browser module begins | |
| **Fri 21:45** | New APK | **Gate 1**, 10 min |
| **Fri 22:00** | Form texts; merge and release after your yes | Yes or no. 22:30 stop |
| **Sat 08:00** | Browser module, second photo reading, error table, spoken hints, shelf round | |
| **Sat 09:30** | Pictures of the page | **Yes or no to the look**, 5 min. Doubtful photos, 20 min |
| **Sat 10:00** | Tour and demo board; server hour from 11:00 | Film the app and the board, 2 h |
| **Sat 12:30** | Everything from the morning on GitHub, twice | First cut of the film. **Complete version 13:30** |
| **Sat 14:00** | Last repairs, **code freeze 14:30** | **Gate 3:** walk the tour, 15 min |
| **Sat 14:30** | Blind sets, attack day 2 | Set C, 10 min. Film the page and the shelf round |
| **Sat 16:30** | Numbers everywhere, both papers, slides, subtitles | Final edit, 2 h |
| **Sat 19:00** | Final merge and release, page online, each after your yes | Upload the film |
| **Sat 20:00** | Stranger check | **Final hand-in by 21:00** |
| **22:10** | | **Last moment for any repair.** The form closes at 23:59 |

**If time runs short, this goes, in this order:** shelf round, demo board, the simple paper, Tamil and Hindi on the page, the server hour, looks beyond the three commonest in 2.5, set T.
**This never goes:** your phone test, real photos with clear licences, browser scan with steps 1 to 6, blind checks, the film, the honest table.

| At | Question | If not |
|---|---|---|
| Fri 21:45 | Does the scan work on your phone? | Everything else waits. No release tonight |
| Sat 10:30 | Does the browser give the same answers as the app? | The page becomes film, guide, sample packs with recorded answers (marked as recorded) and APK |
| Sat 16:00 | Anything red? | Back to the last green state |

---

## All measures in four groups

| Group | Measured | On |
|---|---|---|
| **Right?** | Found at 1% false alerts, precision, recall, F1, PR-AUC, batch and expiry read whole, letters wrong | set T, set C, **real photos**, rivals beside it |
| **Honest?** | "Look again" on unlisted packs, wrong Match on neighbours, who labelled, licences | same |
| **Safe?** | **Listed called "Not listed"**, Match from a code alone, care lines without a source, requests from page or app | all sets, attack days |
| **Every time?** | Seconds on your phone, start, 200 scans, four Android versions, three browsers, server curve, same answers twice | phone, emulators, GitHub |

## Files

- **Change:** `app/src/main/kotlin/in/codersnextdoor/drugsafe/` (`App`, `Camera`, `ScanScreen`, `Home`); `reader/.../Reader.kt`; the `brain/` files named in 3.1; `cloud/app.py`, `cloud/db.py`, `cloud/load.py`; `proof/set_s.py`, `proof/run.py`, `proof/faults.py`; workflows `app.yml`, `cloud.yml`, `security.yml`; `docs/`, `README.md`.
- **New:** `proof/marks_v8.yaml`, `proof/real.py`, `data/real/SOURCES.csv`, `live/` (module, page, tests), `.github/workflows/live.yml`, `docs/papers/`, `demo/`.
- **Reused:** `Live`, `Still`, `Stock`, `Search`, `Care` in the page; `cloud/board` and `cloud demo` for the demo board and the film; `proof/set_c.py`; `proof/emulator.sh`; `docs/SHOT_LIST.md`; the film packs in `data/film/`.

## Checking the whole

1. GitHub green twice on the frozen commit: app, brain, reader, planted faults, server, page, security scans.
2. Your phone in airplane mode: five packs in one take, one letter away, already took it, voice, three cold starts.
3. The tour from step 1 to 11 on phone and laptop, signed out.
4. Every number in film, slides, papers, page and form is in `results.json`.
5. A fresh copy of the repo, following only the README.

## What your approval covers

- **Yes to:** pushes to branch **`v4`** of **Mitun-S/DrugSafe** (public) as Mitun-S, project files only, each after the check for secrets and for your home packs. Downloading photos from the sources in 2.1 and the libraries named here. PostgreSQL in Docker on this laptop.
- **Yes to removing the old version** (6.5) from `v4`, although two new parts still miss a mark: list reading 96.8% of 98%, and server load. The earlier approval did not cover that.
- **Yes to updating the checks in the project's `CLAUDE.md`.** "Never break these" stays word for word.
- **I ask again, one by one, before:** each merge into `main`, each release, switching on GitHub Pages. You film, upload and submit. I send no messages and create no accounts.
- Your home packs, their names and batches never go to GitHub.


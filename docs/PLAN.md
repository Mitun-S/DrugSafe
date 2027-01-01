# DrugSafe v9: a scan that is quick, calm and stays

INCURSION 2027, Round 2, FH-2. Replaces v8. Written **Friday, 1 January 2027, 21:45**. Deadline unchanged: everything done **Saturday, 2 January, 22:10**.

## Context

You tested the app on your OPPO. It showed that the reading works and the live scan does not yet deserve to be shown.

| Your phone | Result | Mark |
|---|---|---|
| 20 test scans of the Coldrif pack | 20 of 20 Match, no "Not listed" | met |
| Time of these scans | middle 1.1 s, slowest one in twenty 2.0 s | met (2 s and 3 s) |
| Live scans of other packs, five answers | after 2.3, 3.1, 4.8, 11.1 and **28.4 s** | **missed** (3 s) |
| First camera picture | 3.5 s | **missed** (1.5 s) |
| Batch and expiry right on your own packs | not checked | open |

The live clock starts when the memory is cleared, so these times also hold the time for picking up and aiming. But 43 pictures for one answer is a fault, not aiming.

**What you asked for:** no white lines, a look like Google Lens, no rescanning by itself, quick and quiet checking in the background, clear choices for the person (take it or not, scan again, review, edit), a better architecture, nothing made up.

**Order of this plan:** the scan first, then what the person can do, then proof and film. Everything in v8 that does not help this moves back or goes.

## Why it sticks: found in the code

| You see | Cause | Where |
|---|---|---|
| The answer disappears and it scans again | When a few pictures do not fit, for example because the phone is lowered, the answer is taken away and the memory cleared | `Live.hold()`, `Live.forget()` |
| It is slow | Every picture is searched and read completely: 360 ms to find, 558 ms to read. The next picture starts from zero | `Reader.read()` |
| It never finishes | "Not listed" needs the same code twice, letter for letter. One letter that flickers starts the wait again, without an end | `Scan.known()` |
| Small print is missed | Only a fixed strip is read, 92% by 42% of the view, and there is no zoom | `Guide` in `Camera.kt` |
| White lines | Drawn under every line of print, and four corners | `Marks()` in `ScanScreen.kt` |

I do not know yet which of these cost the 28 seconds. Step A1 makes the app write that down.

---

## Stage A. The new scan. Tonight and Saturday to 10:30

### The new architecture: four parts, each with one job

```
 camera --> 1 WATCH --> 2 READ --> 3 WEIGH --> 4 ANSWER --> the person decides
            is print     only the    letter by   stays until
            there,       batch and   letter,     you tap
            sharp?       date lines  many pictures
                ^______________________|
                  quiet loop until it is sure
```

| Part | Does | Target per picture, your phone |
|---|---|---|
| **1 Watch** | Looks at the whole view: is print there, sharp, large enough? | whole view at most 400 ms |
| **2 Read** | After the first full look it cuts out only the area of batch and expiry and reads that again. It looks at everything again only when that area is lost | near look at most **200 ms** (now 350 to 680) |
| **3 Weigh** | Adds up the chance of each letter over all pictures. A flickering 8 or B is settled by several pictures instead of starting again | under 10 ms |
| **4 Answer** | Shows the answer once, on a still picture of this pack, and keeps it | at once |

These are targets, not results.

### Steps

| | Step | File | Done when |
|---|---|---|---|
| **A1** | **Scan diary.** Every scan writes why it waited: no print, blurred, no label, letter undecided, other pack. Only counts and times, no names or codes. You see it on the test page | `Live.kt`, `TestScreen.kt` | the next test explains every slow scan |
| **A2** | **The answer stays.** After an answer nothing takes it away except a tap. The camera picture freezes | `Live.kt`, `ScanScreen.kt` | 0 of 200 answers disappear |
| **A3** | **Quiet check.** For at most 2 s after the answer the loop goes on with the same pack. It may only make a warning stronger: Not listed to Near match, Near match to Match. Never weaker, never cleared. Then the camera rests and the phone stays cool | `Live.kt` | tests for each direction |
| **A4** | **Near look.** Only the area of batch and expiry is found and read again | `Reading.kt`, `Reader.kt`, `Live.kt` | same answers as before on the 100 tuning packs, and faster |
| **A5** | **Letter by letter.** Replaces "the same code twice". Still at least two pictures for "Not listed", each letter clear, and no listed code that fits almost as well | `Scan.kt` (`Frames`), using `ClosedList.fit` | tuning packs: 0 listed called "Not listed" |
| **A6** | **Whole view, zoom, focus.** The whole camera view is read. When the letters are too small, the camera zooms in by itself, up to 2 times. A tap sets the focus | `Camera.kt` | small print on the emulator and on your phone |
| **A7** | **An end, always.** After 3 s one clear instruction. After 8 s without a batch three choices: keep trying, take one photo, type it | `Live.kt`, `ScanScreen.kt` | no scan runs without an end |

**Old safety stays:** a batch alone never gives Match; "Not listed" never comes from one unsure picture; if print and square code name different batches, the app says so.

**Shops** can switch on "Pack after pack": there the next pack is noticed without a tap, as today. It is off for everyone else.

### The look: like Google Lens (your choice)

- The camera fills the screen. **No lines, no corners, no frame.** When the batch is read, a soft blue glow lies on it and the letters appear in a small pill beside it.
- One quiet line of text below: "Show the batch number", "Reading", "Checking". A text stays at least 1.2 s, so nothing flickers.
- Round button: takes one sharp picture when you want to force a result. Left of it a photo from the phone, right of it typing.
- The answer slides up over the still picture in 250 ms, with one short vibration. People who switched off motion see no movement.

**Marks for the scan, fixed in `proof/marks_v9.yaml` before the code:**

| Mark | Value |
|---|---|
| From batch in view to answer, your phone | middle 1.5 s, slowest one in twenty 3 s |
| First letters on the screen | 0.8 s |
| Answers that disappear or change to a weaker one without a tap | 0 of 200 |
| Scans without answer, instruction or choice after 8 s | 0 |
| Listed called "Not listed"; others called "Match" | 0 and 0 |

**Gate A, Saturday 10:30, your phone, 10 minutes:** 20 test scans, then ten packs from home. For each pack you compare batch and expiry with the print and tell me only right, wrong or stuck.
**If the new scan is not better by 12:30:** the old reading stays, with A1, A2, A7 and the new look. These alone end the rescanning.

---

## Stage B. What the person can do. Saturday 10:30 to 13:00

### After every answer

| Answer | Take it or not | Buttons |
|---|---|---|
| **Match** | **Do not take it.** Keep the pack, show it to the shop | I already took it, Review, Scan again, Next pack |
| **Near match** | **Do not take it until this is settled.** Names the one missing fact | Show the missing fact, Review, Next pack |
| **Not listed** | **The app cannot say that it is good.** Short check before you take it: seal, expiry, name as prescribed, look and smell. If in doubt, ask a pharmacist | Review, Keep in My medicines, Scan again, Next pack |
| **Expired**, with any answer | **Do not take it** | as above |
| **Not readable** | No answer about this pack | Try again, Take a photo, Type it |

The app never says "you can take it". That would be a guess, and it is against rule 2 of this project. Each line of the short check needs an official page as its source; a line without one does not go in.

### New pages

| | What | Built on |
|---|---|---|
| **B1 Review and edit** | The cut-out print, large. Below it the letters as tiles, doubtful ones marked. Tap a tile to choose another letter, change expiry or name, check again | `Letters()` in `Answer.kt`, `TypeView` |
| | **Safety:** if the camera read a listed batch and somebody changes it, the warning stays on top: "The camera read SR-13. It is listed." An edit never turns a warning into "Not listed" | `Rule.decide` |
| **B2 Show the shop** | One page or shared text: batch, list, month, reason. The person sends it | return note in `ShopScreen.kt` |
| **B3 Last scans** | The last 20 on this phone, encrypted, can be deleted or switched off | `Vault`, `MineScreen.kt` |
| **B4 Spoken hints** | Instructions read aloud too, can be switched off | `Listen()` |
| **B5 All screens once more** | Every screen in three languages, normal and 200% letters, looked at one by one; anything unneeded goes | `CheckScreens.kt` |

Already there and kept: already took it, emergency numbers, card for the doctor, My medicines, same ingredient twice, recalls and search, stock file, list by QR from phone to phone, three languages.

**B6 The live page gets the same scan.** It runs the same `Live.kt`, so the repair arrives by itself. `Stage.svelte` loses its marks and gets the same buttons. Marks from v8 stay: same answer as the app on 100 of 100 packs, 0 requests after loading, 12 of 12 browser walks.

**Gate B, Saturday 13:00:** you go through each answer and button once, 10 minutes, and say yes or no to the look.

---

## Stage C. Proof, nothing made up. Saturday 08:00 to 16:30

| | Work | Mark |
|---|---|---|
| **C1 Real photos** | From 08:00, while I build: about 30 candidates with a free licence on their own page. Source list with fingerprint, labels read twice, one third to learn, two thirds blind. The test is written (`RealTest.kt`) | fewer than 20 usable: shown as examples, **no score** |
| **C2 New exam, set T** | Up to 300 new made packs of November that set S did not use. **Needed now**, because the scan changes and the old exam describes the old one | same as set S |
| **C3 Set C** | You scan 60 packs from the screen once, with the final app | 0 listed called "Not listed" |
| **C4 Planted faults** | All old ones, new ones for every step of A and B | every one noticed |
| **C5 Attack** | Live page and edit page: hostile text, file, code, changed list, page inside a page | nothing runs, nothing leaves |
| **C6 Everything twice** | App, page, server, security, Android 8, 11, 14 and the newest that runs | same numbers twice |

**Rules against made-up results:** every number comes from `proof/results.json`, written by a program. Old exam numbers are marked "old scan" until set T is opened. Made packs, sample shops and emulator times are called that, next to the number. Missed marks stay in the table. Blind sets are opened once, after the code freeze at **15:00**.

---

## Stage D. Film and hand-in. Saturday 14:30 to 21:00

- **Film, about 4:20**, now after the new scan, so the film shows the real app. Shot list and tour times are matched to it. Your real packs only if you want them seen.
- **One paper, "Technical and Tests"**: data and licences, the four parts of the scan, the rule with one example, all marks met and missed, what is not proven.
- **Form texts** ([docs/FORM.md](FORM.md)), slides and README with the new numbers.
- **Tidy the repo:** old folders `web/`, `ledger/`, `server/`, `eval/` go from `v4`, after the answer file the tests still need has moved to `demo/`.
- **Last check signed out:** every link, the APK from the release, the film without a login.

---

## What goes, so that the scan gets its time

| Out of the plan | What you see instead |
|---|---|
| Server load hour | The missed mark (15 to 853 ms) stays in the table |
| Real demo board in the page | The simple step 9 that is built |
| Second, simple paper | The README and the page explain it |
| Shelf round as its own page | The switch "Pack after pack" |
| More ways to start faster | Four were tried, none clearly better. The miss stays in the table |

**If time still runs short, in this order:** B3 last scans, B2 shop page, slides, tidying the repo.
**Never goes:** A1, A2, A5, A7, the new look, Review and edit, your phone tests, the blind checks, the film, the honest table.

## The clock

| When | I do | You do |
|---|---|---|
| **Fri 21:50 to 22:30** | Marks v9, plan into the repo, A1 and A2. Then stop, no night run | |
| **Sat 08:00** | A3 to A7, the look; photos C1 in between | |
| **Sat 10:30** | New APK, then Stage B | **Gate A**, 10 min |
| **Sat 12:30** | Live page; all on GitHub | |
| **Sat 13:00** | Second APK, repairs | **Gate B**, 10 min |
| **Sat 14:30** | Last repairs, **code freeze 15:00**, set T drawn | Film the app, 2 h |
| **Sat 15:00** | Blind sets, attack, everything twice | Set C, 10 min; film the page |
| **Sat 16:30** | Numbers, paper, slides, README, repo | Cut the film |
| **Sat 19:00** | Merge, release, page online, **each after your yes** | Upload the film |
| **Sat 20:00** | Check as a stranger | **Hand in by 21:00** |
| **22:10** | | Last moment for any repair |

**The laptop:** Builds, tests and browsers run only on GitHub, one small command at a time here, and every finished step is pushed at once.

## Files

- **Scan:** `brain/src/main/kotlin/drugsafe/brain/` `Live.kt` (rewritten), `Scan.kt`; `reader/src/main/kotlin/drugsafe/reader/` `Reading.kt`, `Reader.kt`
- **App:** `ScanScreen.kt`, `Camera.kt`, `Home.kt`, `Answer.kt`, `TestScreen.kt`, new `ReviewScreen.kt`, texts in three languages
- **Page:** `live/src/Page.kt`, `live/page/Stage.svelte`, `Answer.svelte`, `live/test/`
- **Proof:** new `proof/marks_v9.yaml`; `proof/faults.py`, `proof/set_s.py`, `proof/run.py`; `LiveTest.kt`, `SetS.kt`, `RealTest.kt`
- **Reused:** `ClosedList.fit`, `Compare.lines`, `Still`, `Stock`, `Vault`, `Care`, `proof/set_c.py`, `proof/emulator.sh`

## How it is checked

1. `LiveTest.kt`: pack leaves the view, phone is lowered, second pack appears, one letter flickers, no batch at all. Each was a fault you met or could meet.
2. 100 tuning packs: same or better answers than now, then time per picture.
3. Emulator on GitHub: 200 scans twice, and the whole path from answer to review, edit, scan again, next.
4. Your phone in airplane mode: Gates A and B.
5. Live page: 12 browser walks with the network off.
6. Frozen version: everything twice, then the blind sets once.

## What your approval covers

- **Yes to:** pushes to branch **`v4`** of **Mitun-S/DrugSafe** (public) as Mitun-S, project files only, after the check for secrets and your home packs; downloading the real photos and their licences; removing the old folders from `v4`; updating the checks in the project's `CLAUDE.md` ("Never break these" stays word for word).
- **I ask again, one by one, before:** the merge into `main`, each release, switching on GitHub Pages.
- You film, upload and submit. I send no messages and create no accounts. Your home packs, their names and batches never go to GitHub.

## What I cannot promise

A win, or an app without any fault. That your phone reaches 1.5 s: the near look should help most, but only your phone shows it. That enough real photos are usable. No doctor and no native speaker has checked the care texts and the Tamil and Hindi, so they stay marked as drafts.

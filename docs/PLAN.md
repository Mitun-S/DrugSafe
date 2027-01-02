# DrugSafe v10: the guard for the family medicine box

INCURSION 2027, Round 2, FH-2. Replaces v9. Written in the night to **Saturday, 2 January 2027**. Everything done **Saturday 22:10**, hand-in planned by 21:00.

## Context

You said three things, and all three are right:

1. **"Anyone can inspect it."** An app that only says Match, Near match or Expired helps too little.
2. **"It shows Near match for any object."** This is a real fault. I found the cause, see below.
3. **"I could not install the APK all the time."** So there is **one APK, after all building stages are finished**.

**Your choices:** family medicine box as the main use; official orders plus about ten dangerous pairs; no real bills to test with.

## The new idea in one sentence

**Show your medicines once. DrugSafe finds the dangers no eye can see, tells you what to do with each pack, and checks the whole box again with every new official list.**

An eye can read an expiry date. An eye cannot do this:

| Hidden danger | Why people cannot see it | What the app knows |
|---|---|---|
| **1. The batch failed in a government lab** | The pack looks normal. The November list alone has 305 rows, in PDF files | 5,442 listed rows, already in the app |
| **2. The combination was banned** | The names stand only in government orders | 189 entries from orders of 2023, 2024 and 2026, already in the project ([data/fdc_review.csv](../data/fdc_review.csv)), not yet in the app |
| **3. The same ingredient twice** | Two brand names, one ingredient, for example paracetamol in a tablet and in a cold syrup | Works in the app, only for medicines saved by hand |
| **4. Not for small children** | The warning is small, or missing on old packs | Government advice of October 2025 on cough syrup, and the order on one cold combination under 4 years |
| **5. Dangerous together** | Needs a pharmacist | About ten well-known pairs, each with its official page |
| **6. It fails later** | Nobody looks again months after buying | The box is checked again with every new list |

**The failed-batch check stays**, because problem FH-2 asks for exactly that. But it now works in the background, as one of six. Match and Near match are no longer the main thing on the screen. The main thing is **what to do**.

I searched for apps like this. I found reminder apps, maker apps and apps that explain a strip with AI. I found none that checks a whole box against the failed-batch lists and keeps watching it. That is a search, not proof that none exists.

## How a person uses it

```
 open --> show packs one after another  \
          or one photo of the bill       >--> MY MEDICINE BOX --> one short list: what to do
          or a photo, or typing         /            ^
                                                     |
                              every new official list checks the box again
```

**The round.** Hold up one pack after another. Each one is caught with a short vibration and a small counter: "5 packs". No answer interrupts you. If a fact is missing, one line asks for it: "Turn the pack, show the expiry".

**The result.** One page, most urgent first:

| Group | Example | Button |
|---|---|---|
| **Do not take** | On the failed list; expired | Show the shop, I already took it, How to throw it away |
| **Ask first** | Same ingredient twice; banned combination; small child; pair; not certain | Card for the pharmacist |
| **Nothing found** | With the line: "This does not prove that it is good" | Read aloud, Edit |

**Each pack can be read aloud, large, in Tamil, Hindi or English:** ingredient, strength, batch, expiry, with the button that exists. That helps people who cannot read the tiny print.

---

## Stage 1. A scan that knows what a medicine is. Saturday 08:00 to 10:30

**Cause of the false Near match, in the code:** when no batch label is read, `Pick.fields` takes every word with two digits as a possible batch. 5,442 listed codes are so many that one often fits almost. `Live.show` then says Near match after 0.7 seconds. Nothing asks whether a medicine is in view.

| | Step | Files | Done when |
|---|---|---|---|
| **1.1** | **Is it a medicine?** An answer needs a batch beside its label **and** a sign of a medicine: a known ingredient, "tablets", "I.P.", a strength, a making licence. A food pack has a batch and expiry too, so these alone are not enough | `Fields.kt`, new `Medicine.kt` | everyday photos: **0 answers** |
| **1.2** | **Near match is not an end any more.** The app asks for the one missing fact. Only if the person cannot show it, the pack goes to "Ask first" | `Live.kt`, `Scan.kt` | one letter that flickers gives no answer |
| **1.3** | **Near look.** After the first full look only the area of batch and expiry is read again | `Reading.kt`, `Reader.kt` | same answers on the 100 tuning packs, and faster |
| **1.4** | **Letter by letter** over several pictures, instead of "the same code twice" | `Scan.kt`, with `ClosedList.fit` | no listed pack called "Not listed" |
| **1.5** | **Whole view, zoom up to 2 times, tap to focus** | `Camera.kt` | small print on the emulator |
| **1.6** | **Always an end.** 3 s: one instruction. 8 s: keep trying, take a photo, or type it. No medicine in view: "Show a medicine pack", nothing else | `Live.kt`, `ScanScreen.kt` | no scan without an end |
| **1.7** | **Look like Google Lens.** Full camera, no lines, no corners, soft glow on the batch, small pill with the letters, one quiet line of text | `ScanScreen.kt` | drawn screens looked at one by one |

Built last night and kept: the answer stays until a tap, the quiet check, the scan diary.

**New test "everyday things":** up to 500 free photos with print on them: books, signs, bottles, food packs, screens. 200 to learn, the rest blind. Each is shown as several slightly moved pictures, like a hand does. I check the licence of each source first.

## Stage 2. The medicine box. Saturday 10:30 to 12:45

| | Step | Built on |
|---|---|---|
| **2.1** | **The round:** pack after pack, counter, the same pack is not counted twice | `Live(stay = false)`, `Scanner` |
| **2.2** | **Ingredient and strength** from "Each tablet contains". Names in Tamil and Hindi from Wikidata (free licence CC0). Nothing found: "not read", never a guess | `Shelf.ingredients`, `Names.same` |
| **2.3** | **The six checks** in one place. Every warning carries its official page and date | new `Dangers.kt`, `Rule.decide`, `Shelf.twice`, `Care.kt` |
| **2.4** | **Banned combination** only when all ingredients are the same as in the order. Text: "Order S.O. ... names this combination. Ask a pharmacist." Courts have stopped some bans, so the app does not say "illegal" | new `bans.json`, made by a program from `data/fdc_review.csv` |
| **2.5** | **Children:** one question for the box: "Is a child under 5 at home?" Changed on 2 January to **under 16**: the NHS pages name ages up to 16, and "no" had silenced them | new lines in `care.json` |
| **2.6** | **About ten pairs** from official labels or NHS pages. A pair without a page does not go in. Each ends with: "Do not stop a medicine by yourself. Ask a doctor or pharmacist" | new `pairs.json` |
| **2.7** | **Result page** and **Review and edit.** An edit never removes a warning that the camera gave | `MineScreen.kt`, new `BoxScreen.kt`, `Vault` |

The box is stored encrypted on the phone and nowhere else. The app keeps having **no permission to use the internet**.

## Stage 3. Less work for people. Saturday 12:45 to 14:15

| | Step | Done when |
|---|---|---|
| **3.1** | **Pharmacy bill.** One photo adds every line that has name, batch and expiry. You see the lines and confirm them. This helps with cut strips whose batch is gone. `Stock.kt` already knows how billing programs name their columns | made bills: at least 90% of lines right, **0 wrong lines taken without a mark** |
| **3.2** | **New list, box checked again.** The list comes by QR from another phone (exists) or as a file. Once a month the phone reminds you. What changed stands on top: "New: 1 of your packs is on the November list" | box with the October list, then November: the right pack warns |
| **3.3** | **Card for the pharmacist** and **page for the shop:** facts, list, reason, ready to show or share. The person sends it | every line comes from the list or the pack |
| **3.4** | **How to throw it away:** bring it to a take-back place, as the guide of the drug regulator CDSCO says | text checked against the guide |
| **3.5** | **Shops:** stock file and round use the same checks | exists, connected |

**About bills:** you have none, so the app and the table say **"tried only with made bills"**. If you buy any one strip at a shop on Saturday and ask for a bill, we have one real test.

## Stage 4. Live page and all screens. Saturday 14:15 to 15:15

- Live page: same scan, the round, the box, one made bill to try, and the step "October list to November list". Nothing leaves the browser.
- Tour of the page follows the film, so newcomers can copy each step.
- Every screen in three languages, normal and 200% letters, looked at one by one. Words that nobody needs go.
- **Code freeze 15:15.**

## Stage 5. Proof, nothing made up. Saturday 15:15 to 16:15, on GitHub

| Mark, fixed in `proof/marks_v10.yaml` before the code | Value |
|---|---|
| Everyday photos, blind part, that get any answer | **0** |
| Food packs called Match or Near match | **0** |
| Listed pack called "Not listed"; other pack called "Match" (new blind set T, up to 300 made packs) | **0 and 0** |
| Batch in view to answer on your phone | middle 1.5 s, slowest one in twenty 3 s |
| Answers that disappear or get weaker without a tap | 0 of 200 |
| Ingredients shown that are wrong | at most 1 in 100 |
| Warnings without an official page | 0 |
| 50 made boxes with planted dangers: dangers missed; false warnings | 0; at most 1 in 50 packs |
| Every planted fault in the code | noticed |

Also: real photos with free licences (fewer than 20 usable: only examples, no score), attack on photo, bill, list file and edit page, everything twice, Android 8, 11, 14 and the newest that runs. Numbers from v9 and before are marked "old scan". Missed marks stay in the table.

## Stage 6. Your phone once, then film and hand-in. Saturday 16:15 to 21:00

- **16:15: you install the one APK.** 25 minutes: point it at ten things that are no medicine, make one round with your packs, photograph a made bill from the screen, run the test page.
- A second APK comes **only** if your phone shows a fault that must be repaired.
- **Film, about 4:20.** The story: a family's medicine box, one round, hidden dangers, the card for the pharmacist, then the new list arrives and the box warns by itself. Airplane mode is on the whole time.
- **One fair comparison for the film:** you look up three batches by hand in the official PDF files and we note the time. Then the app does the same three.
- One paper "Technical and Tests", form texts, slides, README, tidy repo. Last check signed out.

## The clock

| Saturday | I do | You do |
|---|---|---|
| **08:00** | Marks v10, then Stage 1 | nothing |
| **10:30** | Stage 2 | nothing |
| **12:45** | Stage 3 | If you can: buy one strip, ask for a bill |
| **14:15** | Stage 4, freeze 15:15 | nothing |
| **15:15** | Stage 5 | Look up three batches by hand, 15 min |
| **16:15** | Read your test, repair | **Install once, test 25 min** |
| **17:00** | Numbers, paper, slides, README | Film, 2 h |
| **19:00** | Merge, release, page online, **each after your yes** | Cut and upload the film |
| **20:15** | Check as a stranger | **Hand in by 21:00** |
| **22:10** | | Last moment |

**If time runs short, this goes first, in this order:** bill on the live page, throw-away page, monthly reminder, slides, tidying the repo, pairs.
**If the faster reading (1.3, 1.4) is not better by 10:30:** the old reading stays, with the medicine check.
**Never goes:** 1.1, 1.2, 1.6, the round, the box with failed batches, banned combinations and same ingredient, the phone test, the blind checks, the film, the honest table.

**Out of the plan:** the marks for 60 packs scanned by you, last 20 scans (the box replaces it), server load hour, a second paper.

## Files

- **Rule and scan:** `brain/src/main/kotlin/drugsafe/brain/` `Live.kt`, `Scan.kt`, `Fields.kt`, `Shelf.kt`, `Care.kt`, `Vault.kt`, new `Medicine.kt`, `Dangers.kt`, `Bill.kt`; `reader/src/main/kotlin/drugsafe/reader/` `Reader.kt`, `Reading.kt`
- **App:** `ScanScreen.kt`, `Camera.kt`, `Home.kt`, `MineScreen.kt`, `Answer.kt`, new `BoxScreen.kt`, `BillScreen.kt`, texts in three languages
- **Page:** `live/src/Page.kt`, `live/page/*.svelte`, `live/test/`
- **Data, made by programs, with source and licence per line:** `bans.json`, `pairs.json`, `medicines.json`, `care.json`
- **Proof:** new `proof/marks_v10.yaml`, everyday photos, made boxes, made bills; `proof/faults.py`, `set_s.py`, `run.py`, `emulator.sh`

## How it is checked

1. Everyday photos first against the **old** code. They must show your fault there, otherwise the test is worth nothing. Then against the new code.
2. Tests for each step; 100 tuning packs: same or better answers, then time per picture.
3. Emulator on GitHub: a round of ten packs, box, edit, new list, warning. Twice.
4. Live page: all browser walks with the network off.
5. Blind sets once, after the freeze. Then your phone in airplane mode.

## What your approval covers

- **Yes to:** pushes to branch **`v4`** of **Mitun-S/DrugSafe** (public) as Mitun-S, project files only, after the check for secrets and your home packs; downloading free photos and open medicine names with their licences; removing the old folders from `v4`; working through Stages 1 to 5 without stopping at each gate, because you want one install at the end; updating the checks in the project's `CLAUDE.md` ("Never break these" stays word for word).
- **I ask again, one by one, before:** the merge into `main`, each release, switching on GitHub Pages.
- You film, upload and submit. I send no messages and create no accounts. Your packs, names, batches and bills never go to GitHub. Builds and tests run on GitHub, not on your laptop.

## What I cannot promise

- A win, or an app without faults.
- **One late install is a risk:** scan time and camera on your phone show up only at 16:15. Then about 45 minutes remain for repairs before the film.
- That a worn pack is always read. With the stricter check the app will sometimes say "type the batch" where it guessed before. That is the better fault.
- No doctor and no native speaker has checked the warnings and the Tamil and Hindi texts. The app and the table say so.

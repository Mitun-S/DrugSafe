# Lab notes, v6

What was tried, what failed, what was changed. Newest at the bottom.

## 31 December 2026

- **Old app hung on a real phone.** The scan was stuck and the speed test never ended. From the code: a web page on one processor thread, up to 40 lines read one after another, no time limit. No log from the phone exists, so this is a reading of the code, not a proof. The old app is replaced, not repaired.
- **First build failed** on a Kotlin syntax error and on an Android version that was too low (37.0, the libraries need 37.1).
- **The APK was 96 MB**, over our own 60 MB mark. Packing the reading library and removing unused code brought it to 41 MB.
- **The camera library asked for internet access.** Taken out. A build that asks for it now fails.
- **Planted faults: the first count was worthless.** The tests did turn red, but the script could not name the test that noticed, so it refused to count any. It now reads the result files, and tells a failed test from a broken build.
- **60 saved photos, same reader as on the phone, on GitHub's computer:** see the `app` run. These photos are made by us and were used while building the old app, so they are a check of the code, not a result to show.
- **Seven of eight planted faults were caught, one was not.** Adding up the evidence of many pictures, where it must be averaged, changed no final answer on 20 photos, so the test saw nothing. The test now compares the evidence itself.
- **The secret scan went red.** It had found the public key that every phone needs to check a list. No private key, demo key or `.env` value is in the history (searched for each). That one public value is now allowed by name, everything else is still refused.
- **XNNPACK crashed the whole app** on the Android emulator, inside its own native code, while several lines were read at once. No code of ours can catch that. It is out. The main reader never used it, only a comparison in the phone test did. The phone test now saves each line of its result at once.
- **Second emulator run:** the app opens, the camera shows, the phone test finishes, no crash, no scan over its limit, in airplane mode. No pack was in view: the walk to the picture on the wall did not start (wrong path). So reading a pack through an Android camera was not shown by this run.
- **All eight planted faults are caught**, each by the test that was written for it.
- **Dangerous fault, found on the emulator before any person relied on it.** Third run, now with the Coldrif demo pack in view: 20 of 20 scans in the phone test gave MATCH. But the first scan, while the camera was still moving, answered **"Not listed"** for this listed syrup. It had read the price "Rs.309.18" as an expiry of 2018-09. Two changes: prices are never dates and nothing expires before it is made; and when batch and medicine (or maker) agree but the date differs, the app asks for the date and no longer says "not listed". This can raise the number of questions. How much is to be measured on set S.

## 14:40 to 15:10, repair after the first test on a real phone

The 12:57 build on an OPPO CPH1933 (Android 11): 20 of 20 scans ended, but the median was 3.03 s (mark 2 s), 0 of 20 said MATCH for a
listed pack, and **4 of 20 said "Not listed"**. That is the worst fault this app can have. Marks for the repair: `marks_v7.yaml`, written first.

What was wrong, and what was tried:

1. Reading the lines took the time, not finding them. Seven pairs of finder and reader were compared on the 60 saved photos.
   PP-OCRv6 tiny (one small reader) was 5.8 times faster at reading than PP-OCRv5 mobile and made fewer mistakes on clear print
   (2 of 317 letters wrong, against 8). The plan had a second, stronger reader for the batch. It was worse, so it was left out.
2. The tiny model knows 6,906 letters. The app needs 438. Cutting the rest halved it (`reader/small_model.py`).
3. One unsure picture was enough for "Not listed". Now two pictures must show the same batch beside its label. If a letter is unsure and
   the listed letter is still possible, the app asks.
4. 15 photos of real packs from a home (they are not published) showed what made packs never did: print that runs sideways, labels on the
   left with the values stamped lower on the right, "Refer on flap", foil that tears a line into pieces. The old reader got 1 of 3 batches,
   the new one 2 of 3 with batch and expiry; 12 photos without a batch give an instruction and never an answer. These photos were used
   for the repair, so this is not a score.
5. A new test found that a batch beginning with "RS" was taken for a price in rupees and dropped. Fixed.

## 15:10 to 15:35, set S and what it found

Set S are made packs (`proof/set_s.py`), five pictures each, with a new angle, light and distance every time. Every picture says "TEST PRINT, NOT A
MEDICINE". Only the 100 tuning packs were used here (50 listed, 25 one letter away from a listed batch, 25 others). The 300 exam packs are still closed.
Numbers: `python proof/score.py`. The time per picture (0.7 s) is assumed, not measured, so no time from set S is a result.

1. **A listed pack was called "Not listed".** The label "B.NO." was read as "B.MO." and stuck to the batch. Now misread labels are known, and a listed batch
   that stands inside a longer code is asked about.
2. **Zeros with a dot in them are read as eights**, in "84/2027" and "09/2827" too. No month is 84 and no year 2827, so dates are put right. In a batch
   nobody can know, so the app asks. This made print has dotted zeros everywhere, real packs do not. The set stays as it is.
3. **After the repair, one listed pack was lost in the closer look:** a scrap of print ("7A") was taken for a new pack and wiped out the warning. Now another pack
   is believed only when its batch is read surely, or twice.
4. Five settings of the finder gave almost the same result (640, 512 and 800 dots wide, wider boxes, lower limits). 640 stays. The phone test shows
   the time of 512 and 768 beside it.
5. **Still missed on the tuning packs:** batch and expiry in the first picture, 75% (mark 95%), and letters wrong on clear print, 4.5% (mark 3%). Both before
   the last repair, which does not touch them. More pictures make up for it: the scan uses up to five.

Two tests had become blind, because the reader is faster now: the planted fault "scan never ends" was not noticed (the limit of five pictures ended the scan
before the clock did), and the time limit test finished before its limits. Both use a slow case now. That showed a real gap: preparing a very large picture
did not look at the clock. It does now.

Lists: two PDF readers (pdfplumber, Camelot) must agree on batch and expiry. On April, May and June 2025, 192 of 196, 181 of 188 and 182 of 188 rows pass by
themselves, the others go to a person. The new build gives the same 7,342 batches as the sealed lists, except one leading zero, so the seal was not renewed.

## 15:44 to 16:05, foil, zeros, and attack day

1. **Foil breaks labels.** The dimples of a strip can break "B.No." into "NO.", and then the batch was never read. Taking the mean of the pixels, in the finder or in the line reader,
   did not help and cost time: both taken out again. What helped: reading on from the pieces of the label.
2. **Zeros read as eights: a repair that was not good enough.** A small network was taught on 1,438 letters from made prints in five typefaces (four of five packs to learn, one
   to check, each letter also shifted a little). On 1,595 looks kept aside it was right in 96.7%, but it called 42 eights a zero. The reader alone did that in none of the 319
   letters behind them. A wrong zero could end in a wrong MATCH, so the network was thrown away. In doubt the app keeps asking.
3. **Attack day found a hole.** Every list file is sealed, but not the table of contents. With the large file left out, 305 rows opened and almost every listed pack would have been
   "Not listed". Now a missing month, too few rows, or a list older or shorter than the one in use is refused. Two new planted faults watch this.
4. **A check that could never fail.** The build was meant to stop if the app asks for internet, but the line was written so that it never stopped. Repaired.
5. Also tried: a stranger's seal, damaged and nested files, 3,025 strange square codes (links, orders, invisible letters, noise), orders printed on the pack, eight strange pictures.
   No crash, no MATCH from a square code alone, every scan ended in time.
6. The app's data is now kept out of cloud copies and out of the copy to a new phone.

## 16:38 to 17:00, one live scan instead of a new scan every three seconds

A person tried the app and said: it sticks, it forgets, it asks again for what it has read. All three were true, and all in the scan loop, not in the reading.

1. After every answer the camera loop stood still until a tap. After every three seconds without a batch, all that was read was thrown away, the expiry too.
   Now `Live.kt` holds one memory for the pack in view. What was read stays while the pack turns, shakes or leaves the view for up to eight seconds.
2. "Near match" asked for the medicine's name although the name was read, because half of all ingredient words were wanted as well. The short name is enough now.
3. A memory that lasts brings new dangers, and tests found each of them: "Not listed" of the last pack stood beside the next one for up to four seconds; the expiry of the last pack
   could have hidden a listed one; two packs of one maker with almost equal batches were mixed. "Not listed" now goes at the first sign of another pack.
   A match stays until the person goes on.
4. Two more ways to stick were closed: checks for square codes could pile up on a slow phone, and one broken picture ended the camera.
5. Four new planted faults watch the memory.
6. 100 tuning packs held up one after the other in one live scan (`python proof/score.py`, first line): listed pack 94 stayed behind the warning of the pack before it.
   First repair: after one glimpse of another batch every picture was held back. That was a real fault, but not this one: the same 100 packs gave the same result again.
   A trace of every picture then showed the cause: the label "B. No" was read in one picture and lost in the next, and each kind of picture started the other's count anew.
   Packs 6, 48 and 94 had it. A batch seen once with its label and once without now counts as seen twice. Both repairs have a test and a planted fault.
7. On the emulator an unlisted pack was exchanged for a listed one and nobody touched the screen: "Not listed", then "Match".

## 17:35 to 17:55, lists, names and points (Stage 2.1 to 2.4)

1. **Lists.** Two PDF readers against the government portal, month June 2025 kept aside: 96.8% of rows found, mark 98% **missed**. Fields: batch, expiry and product 100%, maker 99.45%,
   mark 97% met. No batch and no expiry was wrong. Six rows go to a person. Cause of most misses: a tall cell whose text runs into the batch cell. June has been seen now, so it cannot judge again.
2. **Clean names.** 3,352 ways of writing makers become 2,156 makers. Reading the list by eye showed two mistakes of the first version: "Medicure" and "Medicate" were taken for "Medicare",
   and "Vitamin D3" lost its 3. Both repaired, both have a test. Then 200 rows were read beside the government's PDF by the AI assistant, not by a second person: no two makers joined by mistake.
   The official text on the phone stays as it is. The clean names serve the matching of stock files.
3. **Points from Splink 4.** The first run made a long equal batch look weak: 1,500 true pairs had been counted as chance. Repaired by learning chance from other rows only.
   Packs from rows of September to November 2026, reading errors simulated (`proof/match_result.json`):
   on typed lines RapidFuzz is as good as our rule or better; on one camera picture the points in use find 94.9% and the Splink points 92.0%.
   A missed failed batch is the worse mistake, so **the Splink points were not taken**. The points in use had their limits set on September and October in an older version, so for them this is no blind test.
   Marks: precision 0.98 **missed** when "look again" counts as an alarm (0.94 to 0.95), met when only MATCH counts (1.0). Recall 0.97 met on typed lines, **missed** on one single picture. The live scan reads many.
4. **Seal.** 12 of 12 damaged lists refused, tested on every build.

## 17:55 to 18:20, real dates, a closer look, tuning the reader (Stage 2.5 and 2.6)

1. **Dry run on 200 real photos kept aside** (ExpDate, training part, never learned from; not the exam). The first look read 52.8% of the printed dates without a mistake.
   A test of the finder showed why: the date was found in 99.5 to 100% of the photos, but only the 24 clearest lines were read, so on packs with much print the small date was left out.
2. **Repair: a closer look.** When a picture is full of print and shows no batch, the next one is read at 960 instead of 640 and with up to 60 lines; every second picture stays a fast one.
   The same 200 photos again: first look 52.8%, closer look 73.4%, at least one of the two 78.5%. Month right on the forms the app knows: 48.3%, 71.8% and 78.5%.
   "At least one of the two" is counted with the right date in hand; the app does not know which look was the right one. Test and planted fault added.
3. **Tuning, eight settings.** 3,033 real cut lines and 33,995 made ones to learn, 233 and 2,999 kept aside. Untouched reader: 95.7% of real dates whole, 9.8% of made batch letters wrong.
   Made print alone (setting f) harms real dates: 73 to 75% whole. Learning only the last layers (d) brings real dates to 94.4%. A small step size with real lines mixed in (c) is the best of those finished:
   97.0% of real dates whole, 3.2% of made batch letters wrong, names 0.3% wrong. The marks were fixed before the first step.
   Last mark, 100 made tuning packs, untouched against tuned (c): batch letters wrong on clear print 4.5% and 2.3% (mark 3%, now met), worn 5.5% and 0.5%; batch and expiry in the first picture 75 and 96 of 100
   (mark 95, now met); live scan "Match" for 43 and 49 of 50 listed packs, 0 "Not listed" in both, 0 wrong "Match" in both. Nearly all of the gain is one thing: a zero with a stroke that was read as 8.
   **Careful:** the made training print uses free typefaces of the same families as these made packs, so this gain is partly home advantage. On 60 older saved photos it is mixed: clear print 1 and 3 of 317 letters wrong,
   worn print 4 and 0 of 127. On the few real packs we have at home both readers do the same. Real print is judged by exam R.
   **Chosen before the exam was opened: setting c.** Setting g was still training at 18:18 and was not waited for; it ended at 94.9% of real dates whole, so it would not have been chosen.
4. **Stock file of a shop** (3.4). 1,000 made-up lines with real listed codes, typed with changes: 24 of 24 listed lines found, 22 of 24 codes one letter away and 9 of 952 others say "look again",
   nobody is called listed by mistake. About 1.5 seconds on this laptop. The file is read inside the phone. The return note names matches only, and a person sends it. Excel files are not read yet, only CSV.
5. **Tamil, Hindi, voice** (3.5). Written by the AI assistant and marked "draft" in the app. Nobody who speaks the language as a mother tongue and no doctor has checked them.
   On the page for people who already took it, the English original stands below each sentence. Only voices stored in the phone are used.

## 18:22, exam R, opened once (Stage 2.6)

665 real photos of the evaluation part of ExpDate, GitHub run 52967470527, numbers in `proof/exam_r_result.json`. Whole photos as people took them, nothing cut out by hand.

| Printed date read without a mistake | first look | closer look | at least one of the two |
|---|---|---|---|
| untouched reader | 59.1% | 72.6% | 79.1% |
| tuned reader (in the app) | 59.9% | 69.8% | 78.5% |

1. **The closer look helps on real photos:** 59 to 79%. The date is found in 99% of the photos; what remains is reading it.
2. **The tuning does not help on real photos.** With both looks 45 dates are read only by the tuned reader and 49 only by the untouched one, which is what chance gives (p = 0.76).
   In the closer look alone it is a little worse (53 against 72, p = 0.11). The month is right in 77.3% against 74.5% of the 423 dates in forms the app knows. The gain on 233 cut lines kept aside (95.7 to 97.0%) was too small to carry over.
3. **It stays in the app all the same,** because the marks for that were fixed before and were met: zeros with a stroke on batch print are read far better on made packs. We do not say that tuning made reading of real packs better. Nothing showed that.
4. "At least one of the two" is counted with the right date in hand, so it is an upper limit for two pictures. These are 665 products of all kinds, not Indian medicine strips, and the exam asks for dates, not batches.
5. This set is used up. It cannot judge a later version.

## 18:32 to 19:30, the rest of Stage 3: type a batch, choose a photo, pass the list on

Marks written before the code: `stage_3_screens`, `one_photo` and `pass_the_list` in `marks_v7.yaml`.

1. **Type a batch** (3.1). The same rule decides as for a scan. A batch typed alone never gives "Match", it asks to compare name and expiry.
2. **Choose a photo** (3.1). One photo is looked at up to three times, each time finer. Three looks at one photo repeat its mistakes, so "Not listed" needs every letter read without doubt.
   60 saved photos: 30 of 30 listed packs "Match", none called "Not listed", none of the other 30 called "Match". Of those 30, 29 say "Near match": their codes were made one letter away from a listed one on purpose.
   **Fault found on photos of real packs at home, before anyone used it:** a scrap of print without a label, read with 53% certainty, was taken for a batch on a pack that showed none, and the answer was "Near match".
   Now a code without a label must be read without doubt, else the app asks for the pack itself. Test and planted fault added; the same photo was tried again and is right.
3. **Pass the list on** (3.6). The monthly additions (21 KB packed) as 53 moving QR codes, plain parts first, then mixed ones, so any that arrive fill any that were lost.
   200 runs with three of ten codes lost at random and any starting point: all arrived byte for byte, 1.48 codes shown for each part in the middle run. 209 damaged or foreign packets: none taken, the list in use unchanged.
   A list with a month left out is refused, because it would say "Not listed" too often. A damaged saved list does not stop the app, it falls back to the lists it came with.
   Two real phones have not passed a list to each other yet.
4. **Checks that were wrong themselves.** (a) The first version of the "nothing is cut off" check called nearly every text cut, because Compose compares with the widest room a text may take. Now the lines are measured.
   It would also have missed a word broken inside a Tamil letter that ends in a mark; seen on a picture ("choose photo" in Tamil), words shortened. The check now has its own test with five things wrong on purpose.
   (b) The first planted fault for the scrap of print was not noticed: the made-up scrap could not be taken for a batch at all. With another one the test turns red.
   (c) Writing the codes as pictures for the emulator built every picture again for every dot and did not end; 13 minutes lost. Now 5 seconds.
   (d) After the labels were centred, the "cut off" check was wrong a second time: centred words are handed back in a wider box. Now each line's own width counts, and a centred word is part of the check's own test.

**Emulator, runs 52976798716 and 52979622927** (2 processor cores, so slower than most phones, and the picture hangs on a wall):

| Mark | Result | |
|---|---|---|
| Batch typed alone is never "Match" | "Near match"; with name and expiry "Match" | met |
| Chosen photo of the listed pack | "Match" | met |
| Take the list through the camera | codes read from the wall, "This phone already has this list" after 78 s | works; a new list between two real phones is not tried |
| 100 scans in a row | twice 100 times MATCH SR-13, middle 788 and 860 ms, slowest 1 in 20 1,143 and 1,109 ms | met |
| Memory after 100 scans at most 10% above 20 scans | 169 to 185 MB (9.5%), then 129 to 160 MB (24%); a run before fell from 178 to 55 | **missed** in one of three; a leak is neither shown nor ruled out |
| First camera picture in 1,500 ms | 3,023 to 6,446 ms, before the repair 6,700 to 8,000 | **missed** |

The camera library had been looking for a front camera, which the app never uses. Now it only opens the one on the back. The rest of the wait is the emulator's own start. The phone shows its own time on the test page.

## 19:26 to 20:00, Stage 4: the new server

Marks written before the code: `stage_4_server` in `marks_v7.yaml`. PostgreSQL 18, FastAPI on Granian, board in Svelte 5. All shops and suppliers are made up, the listed batches are real.

| Mark | Result | |
|---|---|---|
| Supplier A sees nothing of B, same words for "not yours" and "not there" | 0 seen | met |
| 1,000 random broken requests, none ends in a crash | 0 | met |
| Recall counts equal to the example counted by hand (65 held, 60 set aside, 38 back, 38 destroyed) | equal | met |
| The same file twice changes nothing | 0 changes | met |
| 1,000 stock lines, never a stronger answer than the phone | all 1,000 the same | met |
| 100 notes with a false fact, 100 true ones | 0 false pass, 100 true pass | met |
| A change is seen on another open board | board drawn again 21 to 27 ms after the server's answer; since the log was changed (point 7) the notice alone arrives after 42 to 49 ms, on this laptop | met |
| 200 people at once on GitHub, p95 under 200 ms, 0 errors | last version, six runs: 17, 25, 40 ms on newer processors; 114, 577, 853 ms on an AMD EPYC 7763; 0 errors in all | **missed**, the worst run counts |

**What went wrong on the way:**

1. A new pack count for a line that was already there reached no board, and could make "held" smaller than "set aside". Found by the test for live changes.
2. The first planted faults: "another expiry is still a match" was **not noticed**. A test over all listed rows was added.
3. 747 of the first 1,000 broken requests were turned away at the door for a wrong method and tested nothing of ours. Now 606 of 1,000 reach our own checks.
4. Totals had looked right, but line by line the server was silent on 7 lines where the phone asks. It now follows the phone: one letter and one digit of the date away, same medicine and maker, means "look again".
5. One shared ingredient counted as the same medicine. Now half of the listed words or the whole brand name must agree, as on the phone.

6. The first load run was good (27.5 ms) and I nearly stopped there. The second gave 199.6 ms, and then two of three gave more than 1,200 ms.
   Two guesses were wrong and were ruled out by measuring: a bad search plan in PostgreSQL (8.6 against 6.1 ms) and the time to check one file (8 ms).
7. A real fault was found on the way: everyone who saved stood in line for the log until the disk had confirmed. With a disk slowed to 20 ms on purpose, a look at the board took 1,169 ms.
   Now each saves its line at once and one thread ties the lines into the chain. The same look takes 27 to 39 ms. Test and planted fault added.
8. That did not settle the load runs. They depend on the processor GitHub hands out. The load test, PostgreSQL and the server share its four cores, and the older processor is full.
   Checking a file was made twice as fast. How much of the rest is the load test itself is not measured; that needs a second computer.

All 25 planted server faults are noticed. In the first round two were not.

**Known and left visible:** The number of requests a minute is counted in each process by itself. Someone who controls the whole database could write the log anew; its last fingerprint must be kept elsewhere to notice that. The app itself sends nothing yet: a shop brings its stock file to the board.

## 20:05, Stage 5: before the exam was opened

The exam packs (rows first listed in November 2026) had never been drawn. Checking only their count showed that the drawing never ended: a few old batches are one digit long, every such code is listed, and the search for an unlisted one ran forever.
Now another row is taken after 1,000 tries. The 100 tuning packs are the same as before (fingerprint 0c92e7a53e81), the exam packs are the same in two runs (a93e4a7ab900) and share no row with the tuning packs. No exam picture was drawn or read before this point.

### 5.1 The exam, GitHub run 52983341865

300 made packs, 5 pictures each, drawn by a program. They are not real packs. The full table is in [RESULTS.md](RESULTS.md), every number in [results.json](results.json).

- Listed packs called "Not listed": 0 of 150. With so few packs the true share can still be up to 2.5%. Mark 1%, met.
- Listed packs found at 1% false alerts: 99.3% (range 96.3% to 99.9%). Mark 95%, met. The simple exact search on the same pictures: 94.0%, and it hides 8 listed packs.
- RapidFuzz calls 20 of 75 packs a match whose code is one letter beside a listed one. Our rule calls none a match and asks to look again at 72.
- Batch letters wrong: clear print 1.8%, worn print 3.4%. Batch and expiry right in the first picture: 92.7%.
- One live scan over all 300 packs without a tap: 144 of 150 listed packs "Match", never "Not listed"; in 4 pictures the answer of the pack before was still on the screen; 5 packs got no answer.
- **The closer look the app asks for changed nothing here:** 144 matches with it and 144 without it. It must not be sold as the reason for the result.
- Twice the same work: all numbers the same. The inner points of 3 packs differ after the fourth decimal, no answer does.

What it does not prove: how well real strips, hands and lights go. The time per picture (0.7 s) is assumed.

### 5.3 Attack day

| Threat | Tried by | What came out |
|---|---|---|
| Forged, old or cut list | `AttackTest`, `RelayTest`, `test_lists_need_our_seal`, `test_a_month_cannot_be_replaced_even_with_the_right_seal` | refused |
| The app sends data out | the APK job reads the permissions of the finished app | no internet permission |
| Copied file of saved medicines | `KeepTest` | nothing readable; a changed file does not open |
| Harmful link in a square code | `AttackTest`, 3,000 strange codes | stays text, never decides alone |
| Orders hidden in a medicine name | `AttackTest`, `test_words_in_a_file_give_no_orders` | shown as text, no match, nothing in the note |
| Shop pretends to be another, lost key | `test_every_door_is_locked` (every call, 5 wrong keys), `test_a_role_cannot_do_the_work_of_another`, `test_a_key_that_was_switched_off_opens_nothing` | refused; the key itself is stored nowhere |
| Giant or broken request | `test_a_giant_request_is_refused_quickly`, `test_1000_broken_requests`, Schemathesis with three kinds of key | refused, no crash |
| Changed log | `test_the_log_shows_every_change`, `test_the_log_cannot_be_emptied` | **hole found:** one command could empty the whole log. Closed |
| Another website reads the board | `test_every_answer_is_safe_in_a_browser` | not allowed |
| Wrong accusation | `test_notes` | 0 of 100 false notes pass |

Known limit: who owns the database can take the protection away first and write the log anew. The last fingerprint has to be kept somewhere else.
Each protection was also taken out once: 32 planted faults in the app and 32 in the server.

### 5.4 Scans, and what they found

1. **Android Lint: the app would have crashed on Android 8 when the camera opens.** Six places used a call that came with Android 9. No test had seen it, because the emulator is newer. Repaired.
2. Guava 33.3.1, brought in by the camera library, has a known hole (GHSA-xxph-c9ww-hj94). Replaced by 33.7.2.
3. Pillow 13.0.0 has a hole without a repair so far (CVE-2026-137940, dividing in ImageMath). We do not use ImageMath, and Pillow is neither in the app nor on the server. Left out of the scan, by name.
4. Three hints were looked at and answered beside the line. One answer I wrote first was wrong: another app can open our test page, though nothing else.
5. **Memory.** In two runs of 100 scans the app grew from 129 to 160 and from 116 to 172 MB, mark 10%, missed. Copied pictures are now given back at once. Then 200 scans on two emulators, GitHub run 52985780335:
   155 to 174 MB, and 167 to 120 MB. Weighed every 20 scans it goes up and down between 109 and 186 MB, and the part outside Java stays at 116 to 117 MB. That looks like the cleaner of Java, not like a leak.
   One of the two still ends 12% higher, so the mark stays missed. Weighing at two single moments was a poor way to measure; the curve is better.
6. gitleaks over the whole history, Trivy and Schemathesis: nothing found.

## 6. Prescriptions, 2 January 2027

The marks were written first (`proof/marks_paper.yaml`). The numbers are in `proof/hand.json` and in the README, written by `proof/hand.py`.

1. **Our reader cannot read handwriting.** It learned print. On the learning part it read about one word in ten right. So the app does not read the prescription. It cuts out the lines, the person reads, and the app helps with names and short words.
2. **When may it suggest a name?** Five settings were tried on the learning part. Short words and two wrong letters gave more suggestions, and many of them were wrong. Chosen: seven letters or more, clearly read, one letter off at most. It speaks seldom.
3. **Specks of ink became lines.** Found by looking at the page with real handwriting: eight lines instead of four. Repaired, with a test and a planted fault.
4. **One line became two** when two words stood a little higher and lower. A test found it. Repaired before the blind part was opened.
5. **The button said "Read this prescription"**, and below it stood that the app does not read handwriting. It now says "Show the lines".

6. **The blind part proves nothing about the suggestions.** It was opened once, GitHub run 53321483544. The app suggested no name at all, and hardly any word of that part is an ingredient on our list. So the mark is not met, and it stays that way in the table. What helps the person is the large line, the typing help and the card, not the guess.
7. **A walk on the emulator failed.** The pack on the wall was scanned before the walk reached the menu, so "Match" stood in front of it. The mistake was in the walk, not in the app.

Not solved: the names offered for the first letters come from the whole list of ingredients. For "par" the third one is "paraoxon", which hardly anybody will find on a prescription.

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

# DrugSafe-Link

**Point the phone at a medicine pack. In seconds, without internet, know if the government has listed that batch as failed, and what to do now.**

Team codersnextDoor, SKCET Coimbatore. INCURSION 2027, problem FH-2, Last-Mile Recall.

Every month government laboratories in India name batches that failed their tests. The names sit in long PDF tables. A family or a small shop has no easy way to compare them with the pack in its hand. This app does it on the phone, at no cost for each check.

![Scanning, Match, Near match, Not listed](docs/img/answers.png)

There are three answers, never a fourth:

| Answer | When | It does not mean |
|---|---|---|
| **Match** | Batch, expiry and name or maker agree with a line on an official list | that this shop did something wrong |
| **Near match** | Something is close but not sure, for example one letter | that the pack is listed |
| **Not listed** | The batch is on no list we hold | **that the medicine is safe.** Most medicines are never tested |

## Try it

1. Android 8 or newer. Take `DrugSafe.apk` from the newest green run of [the app workflow](https://github.com/Mitun-S/DrugSafe/actions/workflows/app.yml), or from [Releases](https://github.com/Mitun-S/DrugSafe/releases) once there is one.
2. Open it and allow the camera. Turn on airplane mode if you like, it makes no difference.
3. Show it `demo/1_listed_coldrif.jpg` on another screen. It is a made picture around the real listed batch SR-13. Then show `demo/6_one_character_away.jpg`.

## What it does

- **Scans by itself.** No button. What was read stays while the pack turns. It asks for the one thing still missing: "Now show the expiry date".
- **"I already took it".** Danger signs for that kind of fault, a button to call 112, the poison centre, and a card for the doctor. Each line has an official source.
- **My medicines.** Kept encrypted on the phone, checked again with each new list. Warns about expiry and about the same ingredient twice.
- **Whole shop.** Checks a stock file (CSV) and writes a return note.
- **List from phone to phone.** A moving code brings the newest list to the next phone. A changed or older list is refused.
- **English, and drafts in Tamil and Hindi**, read aloud by the phone's own voice.
- **It cannot send anything.** The app has no internet permission. Pictures stay in memory and are not saved.

![Already took it, card for the doctor, My medicines, list from phone to phone](docs/img/after.png)

## The recall board (optional)

The app never needs it. A shop brings its stock file to the board, sets listed batches aside, and the supplier and inspector see what is held, set aside, returned and destroyed. The shops in this picture are made up, the batches are real.

![Inspector board](docs/img/board.png)

```
docker run -d --name drugsafe-pg -e POSTGRES_PASSWORD=local -p 127.0.0.1:5433:5432 postgres:18
docker exec drugsafe-pg createdb -U postgres drugsafe
python -m pip install -r cloud/requirements.txt
npm --prefix cloud/board ci && npm --prefix cloud/board run build
python -m cloud demo
python -m cloud serve
```

Then open http://127.0.0.1:8080. The keys of the made-up shops are in `.keys/cloud_demo.json`.

## Results

The marks were fixed before the code they judge. Missed marks stay in the table. **The packs are pictures drawn by a program around real listed batches. Only a few real packs and one real phone have been tried so far.** Nothing here is typed by hand: `proof/run.py` writes it from the logs of the runs named in `proof/runs.json`.

<!-- results: written by proof/run.py -->
**These are numbers of the old scan, up to version 9.** What the new scan and the medicine box do stands in `proof/BOX.md`.

### The exam: 300 made packs of the November 2026 list, opened once

| Mark | Result | |
|---|---|---|
| Listed packs called "Not listed": at most 1% | 0 of 150 | met |
| Listed packs found at 1% false alerts: at least 95% | 99.3% | met |
| "Look again" on other, unlisted packs: at most 5% | 0 of 75 | met |
| Batch letters wrong on clear print: at most 3% | 1.8% | met |
| Batch and expiry read in the first picture alone: 95% | 92.7% | **missed** |
| Unlisted packs called "Match": none | 0 of 150 | met |
| Same work twice: the same numbers | 0 numbers differ (inner points of 3 packs differ after the fourth decimal) | met |

| Way, on the same pictures | Match | Found at 1% false alerts | Listed called "Not listed" | Wrong "Match" on unlisted | F1 | PR-AUC |
|---|---|---|---|---|---|---|
| Exact code, first picture | 94.0% | 94.0% | 8 | 0 | 0.9691 | 0.94 |
| RapidFuzz, first picture | 89.3% | 98.7% | 15 | 20 | 0.8816 | 0.9594 |
| Our rule, first picture | 94.0% | 98.0% | 2 | 0 | 0.9691 | 0.9458 |
| Our rule, several pictures | 96.0% | 99.3% | 0 | 0 | 0.9796 | 0.9609 |
| Our rule, and the closer look the app asks for | 96.0% | 99.3% | 0 | 0 | 0.9796 | 0.9623 |

### Everything else

| Mark | Result | |
|---|---|---|
| Scans in a row on an emulator that end with the right answer: all | 100 x MATCH, 100 x MATCH, 200 x MATCH, 200 x MATCH, 200 x MATCH, 200 x MATCH | met |
| Opening the app to the first camera picture: 1.5 s | 2.4 to 7.1 s, emulator | **missed** |
| Memory grows by at most 10% over the scans | 24.0%, 48.3%, 12.3%, -28.1%, 9.5%, 5.8%, emulator; the last 4 after a repair, over 200 scans | **missed** |
| The same as a straight line through ten values, over 200 scans: at most 10% | 8.0%, -15.8%, 22.3%, 0.8%, emulator | **missed** |
| Faults planted on purpose that a test notices, app | 32 of 32, 32 of 32 | met |
| Faults planted on purpose that a test notices, server | 32 of 32 | met |
| Server, 200 users at once, 95 of 100 answers within 200 ms | 15 to 853 ms over 18 runs, 0 errors; slow on older processors | **missed** |
| Matching alone, later months, misread letters added, "look again" counted as found: precision 98%, recall 97% | 96.2%, 92.0% | **missed** |
| Printed dates read whole on 665 real photos (ExpDate) | 78.5%; before our own tuning 79.1%, so the tuning did not help here | no mark |
<!-- end of results -->

The [lab log](proof/LAB.md) tells what went wrong on the way and how it was repaired.

## Where things are

| Folder | What |
|---|---|
| `reader/` | Finds and reads the print, with two small networks |
| `brain/` | Lists, rule, scan memory, care words. No Android in it, so it is tested on any computer |
| `app/` | The Android app |
| `lists/` | From government PDFs to one sealed list |
| `cloud/` | The recall board |
| `proof/` | Marks, made packs, planted faults, results, lab log |
| `demo/` | Six made packs and a made stock file |
| `web/`, `ledger/`, `server/`, `eval/` | **The older version.** Some tests still use its data. Not part of the new app |

Read more: [how it works](docs/ARCHITECTURE.md), [limits](docs/LIMITATIONS.md), [data and licences](docs/DATA.md), [threats](docs/THREAT_MODEL.md), [the plan](docs/PLAN.md).

## Licence and help

Our code is under the [MIT licence](LICENSE). Other parts keep their own, see [DATA](docs/DATA.md). An AI coding assistant (Claude) helped to write the code, the tests and these pages.

# DrugSafe-Link

**Show your medicines once. The app finds dangers that no eye can see, tells you what to do with each pack, and checks the whole box again with every new official list. Without internet.**

Team codersnextDoor, SKCET Coimbatore. INCURSION 2027, problem FH-2, Last-Mile Recall.

**[Try it in your browser](https://mitun-s.github.io/DrugSafe/)** | [Android app](https://github.com/Mitun-S/DrugSafe/releases/latest) | [Technical and Tests (PDF)](docs/TECHNICAL_AND_TESTS.pdf) | [All results](proof/BOX.md)

Every month government laboratories in India name batches that failed their tests. The names sit in long PDF tables. A family or a small shop has no easy way to compare them with the packs in the drawer. In October 2025 the World Health Organization warned about the cough syrup Coldrif, batch SR-13, after children had died. That batch stood on a public list.

![Pack after pack, My medicines, Ask first, Card for the pharmacist](docs/img/box.png)

## What an eye cannot see

| Hidden danger | What the app knows | It says |
|---|---|---|
| The batch failed in a government laboratory | 5,433 listed batches, sealed, inside the phone | Do not take |
| The expiry date is over | the printed date | Do not take |
| Almost the same as a failed batch | which letter differs | Ask first |
| The combination is named in a government order | 185 combinations | Ask first |
| The same ingredient twice | ingredients read from the packs | Ask first |
| Two medicines that need a question first | 23 pairs, each with its official page | Ask first |
| Not for a small child | 5 rules, each with its official page | Ask first |

If nothing is found, it says "Nothing found" and that this is no proof. **It never says that a medicine is safe**, because most medicines are never tested.

## Try it

**In the browser.** Open [the live page](https://mitun-s.github.io/DrugSafe/). It leads through each step in the order of the film, with sample packs, or with your own camera. Everything runs in your browser and nothing is sent.

**On a phone.** Android 8 or newer. Install `DrugSafe.apk` from [Releases](https://github.com/Mitun-S/DrugSafe/releases/latest), allow the camera, and turn on airplane mode: it makes no difference. Then show it the pictures in [`demo/box`](demo/box) on another screen. They are made pictures, some around real listed batches. **[Every step on the phone](docs/USE.md)**

## What it does

- **Pack after pack, no button.** Each one is caught with a short buzz and counted. If a fact is missing, the app asks for that one thing.
- **One list for the whole box.** Do not take, Ask first, Nothing found. Each warning names its official page.
- **The next list arrives, and the box is checked again.** Nobody has to scan again. A list passes from phone to phone as a moving code, without internet. A changed or older list is refused.
- **Photo of a bill,** for strips whose batch was cut off. You confirm each line.
- **"I already took it".** Danger signs, buttons for the Indian help numbers (112, ambulance 108, AIIMS poison centre, side effect helpline), and a card for the doctor.
- **Card for the pharmacist,** and a page for the shop.
- **English, and drafts in Tamil and Hindi,** read aloud by the phone's own voice.
- **Shops** check a whole stock file (CSV) and get a return note.
- **It cannot send anything.** The app has no internet permission. Pictures are not saved. The box is kept encrypted on the phone.

One pack alone gets one of three answers:

![Scanning, Match, Near match, Not listed](docs/img/answers.png)

| Answer | When | It does not mean |
|---|---|---|
| **Match** | Batch, expiry and name or maker agree with a line on an official list | that this shop did something wrong |
| **Near match** | Something is close but not sure, for example one letter | that the pack is listed |
| **Not listed** | The batch is on no list we hold | **that the medicine is safe** |

![Already took it, card for the doctor, photo of a bill, list from phone to phone](docs/img/after.png)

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

The marks were fixed before the code they judge. **Missed marks stay in the table. The packs, boxes and bills are drawn by a program around real listed batches. They are not photos of real packs, and nothing in this table was measured on a phone.** No number is typed by hand: `proof/box.py` takes them from the logs of the GitHub runs named in `proof/box_runs.json`.

<!-- box: written by proof/box.py -->
| Mark | Result | |
|---|---|---|
| Blind photos of things that are no medicine, opened once, that get an answer: 0 | 0 of 300 | met |
| Every listed batch, one by one, printed as the list writes it and read without a mistake, called "Not listed": 0 | 0 of 5433 | met |
| Blind set T, 300 new made packs, opened once, before any repair: listed packs called "Not listed": 0 | 1 of 150 | **missed** |
| Blind set T, 300 new made packs, opened once, before any repair: other packs called "Match": 0 | 0 of 150 | met |
| Set U, 300 other new packs, opened once, after the first repair: listed packs called "Not listed": 0 | 3 of 150 | **missed** |
| Set U, 300 other new packs, opened once, after the first repair: other packs called "Match": 0 | 0 of 150 | met |
| Set V, 300 more new packs, opened once, after the second repair: listed packs called "Not listed": 0 | 0 of 150 | met |
| Set V, 300 more new packs, opened once, after the second repair: other packs called "Match": 0 | 0 of 150 | met |
| Walk with the camera on an emulator with Android 8.0.0, twice | 2 of 2 | met |
| Walk with the camera on an emulator with Android 11, twice | 2 of 2 | met |
| Walk with the camera on an emulator with Android 16, twice | 2 of 2 | met |
| Planted dangers missed, 50 made boxes: 0 | 0 of 106 | met |
| False warnings in these boxes: at most 1 in 50 packs | 0 in 390 packs | met |
| Packs of the new list without a warning after the change from October to November: 0 | 0 of 251 | met |
| Lines of made bills read right: at least 90%. No real bill was tried | 213 of 217 (98.2%); 5 lines carry a mark | met |
| 200 scans in a row on an emulator that end with "Match" | 200, 200 | met |
| Jobs of the live page green: three browsers, three languages, network off | 48 of 48 | met |
| Faults planted on purpose that a test notices | 85 of 85 | met |
<!-- end of box -->

These are the main lines. [The whole table](proof/BOX.md) has every one. The marks of the first version, met and missed, are in [the results of the old scan](proof/RESULTS.md). [What we missed, why, and what is not proven](docs/LIMITATIONS.md) is a page of its own, and the [lab log](proof/LAB.md) tells what went wrong on the way.

## Where things are

| Folder | What |
|---|---|
| `reader/` | Finds and reads the print, with two small networks |
| `brain/` | Lists, rule, scan memory, medicine box, care words. No Android in it, so it is tested on any computer |
| `app/` | The Android app |
| `live/` | The page for the browser, made from the same `brain/` and `reader/` |
| `lists/` | From government PDFs to one sealed list |
| `cloud/` | The recall board |
| `proof/` | Marks, made packs, planted faults, results, lab log |
| `demo/` | Made packs, a made bill and a made stock file |

The first version, a web app, is in commit `1e26bc1`. Its marks and misses are kept in [`proof/old/`](proof/old).

Read more: [how it works](docs/ARCHITECTURE.md), [limits](docs/LIMITATIONS.md), [data and licences](docs/DATA.md), [threats](docs/THREAT_MODEL.md), [the plan](docs/PLAN.md).

## Licence and help

Our code is under the [MIT licence](LICENSE). Other parts keep their own, see [DATA](docs/DATA.md). An AI coding assistant (Claude) helped to write the code, the tests and these pages.

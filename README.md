# DrugSafe-Link: the guard for the family medicine box

**Show your medicines to the phone once. It finds dangers that no eye can see, tells you what to do with each pack, and checks the whole box again with every new official list. Without internet.**

[![app](https://github.com/Mitun-S/DrugSafe/actions/workflows/app.yml/badge.svg?branch=main)](https://github.com/Mitun-S/DrugSafe/actions/workflows/app.yml) [![live page](https://github.com/Mitun-S/DrugSafe/actions/workflows/pages.yml/badge.svg?branch=main)](https://github.com/Mitun-S/DrugSafe/actions/workflows/pages.yml) [![security](https://github.com/Mitun-S/DrugSafe/actions/workflows/security.yml/badge.svg?branch=main)](https://github.com/Mitun-S/DrugSafe/actions/workflows/security.yml) [![check](https://github.com/Mitun-S/DrugSafe/actions/workflows/check.yml/badge.svg?branch=main)](https://github.com/Mitun-S/DrugSafe/actions/workflows/check.yml) [![licence MIT](https://img.shields.io/badge/licence-MIT-blue)](LICENSE)

**[Try it in your browser](https://mitun-s.github.io/DrugSafe/)** | **[Android app](https://github.com/Mitun-S/DrugSafe/releases/latest)** | **[Every step on the phone](docs/USE.md)** | [Technical and Tests (PDF)](docs/TECHNICAL_AND_TESTS.pdf) | [All results](proof/BOX.md) | [What is not proven](docs/LIMITATIONS.md)

Team codersnextDoor, SKCET Coimbatore. INCURSION 2027, problem FH-2, Last-Mile Recall: offline batch check for substandard medicines.

![Four screens: pack after pack is counted, the list My medicines with Do not take and Ask first, and the card for the pharmacist](docs/img/box.png)

## The problem

- Every month government laboratories in India name medicine batches that failed their tests. The list of November 2026 alone has 305.
- The names sit in long PDF tables. Nobody at home or behind a counter can compare a drawer of packs with them.
- In October 2025 the World Health Organization [warned](https://www.who.int/news/item/13-10-2025-medical-product-alert-n-5-2025--substandard-(contaminated)-oral-liquid-medicines) about the cough syrup Coldrif, batch SR-13, after children had died. That batch stood on a public list.
- A failed pack looks the same as a good one. Only the printed batch tells them apart.

## Try it in one minute

1. Open [the live page](https://mitun-s.github.io/DrugSafe/). No account, nothing to install, nothing is sent. Read the short guide, then press **Dive in**: the same menu as in the app, and samples to try.
2. Under **Show my medicines**, show the seven sample packs. You get one list: what not to take, and where to ask first.
3. Under **Guide**, then **Step by step**, take the November list. One pack that was quiet before now warns by itself.

Then use your own camera, or install the app. It needs Android 8 or newer: [every step on the phone](docs/USE.md). To test it, show it the pictures in [`demo/box`](demo/box) on another screen. They are made pictures, some around real listed batches.

## What it finds

| Hidden danger | What the app knows | It says |
|---|---|---|
| The batch failed in a government laboratory | 5,433 listed batches, sealed, inside the phone | **Do not take** |
| The expiry date is over | the printed date | **Do not take** |
| Almost the same as a failed batch | which letter differs | **Ask first** |
| The combination is named in a government order | 185 combinations | **Ask first** |
| The same ingredient twice | ingredients read from the packs | **Ask first** |
| Two medicines that need a question first | 23 pairs, each with its official page | **Ask first** |
| Not for a small child | 5 rules, each with its official page | **Ask first** |

If nothing is found, it says "Nothing found" and that this is no proof. **It never says that a medicine is safe**, because most medicines are never tested.

## Use it, step by step

### 1. Show the whole box

Hold up one pack after another and press nothing. Each one is caught with a short buzz and counted. If a fact is missing, the app asks for that one thing, for example "Now show the expiry date".

### 2. Do what the list says

The most urgent pack stands on top. Each warning names the official page it comes from. One card for the pharmacist holds all packs. Every line can be read aloud, for people who cannot read the small print.

### 3. Or check one pack

![Scanning, then the three answers Match, Near match and Not listed](docs/img/answers.png)

| Answer | When | It does not mean |
|---|---|---|
| **Match** | Batch, expiry and name or maker agree with a line on an official list | that this shop did something wrong |
| **Near match** | Something is close but not sure, for example one letter | that the pack is listed |
| **Not listed** | The batch is on no list we hold | **that the medicine is safe** |

### 4. If somebody already took it

![Already took it, with the Indian help numbers, the card for the doctor, and the same page in Tamil](docs/img/help.png)

The page shows the danger signs, a card for the doctor and the help numbers of India. A tap opens the dialler, it never calls by itself.

| Number | Who answers | Official page |
|---|---|---|
| **112** | The one emergency number for all of India | [Ministry of Home Affairs](https://www.mha.gov.in/emergency-response-support-system-erss) |
| **108** | Ambulance, in most states | [National Health Mission](https://nhm.gov.in/index1.php?lang=1&level=2&sublinkid=1217&lid=189) |
| **1800 116 117** | AIIMS poison centre, free, day and night | [AIIMS](https://www.aiims.edu/index.php/en/npic_intro) |
| **1800 180 3024** | Report a side effect, on working days | [Indian Pharmacopoeia Commission](https://www.ipc.gov.in/PvPI/adr.html) |

No doctor has checked this page yet, and the app says so itself.

### 5. Check a prescription

The live page has this. The app has it from version 7.1 on, version 7.0 does not.

Many people cannot read what the doctor wrote. Take a photo. The app cuts out each line and shows it large. **You read it, the app helps:** type the first letters and tap the name, or press "I cannot read it". Then it tells you

- what 1-0-1, BD or TDS usually means,
- which other medicine has almost the same name,
- whether you already have it at home, in the same or another strength,
- what to ask before you take it with your other medicines.

All questions stand on one card for the pharmacist. **The app does not claim to read handwriting.** The results below show why. It never fills in a name by itself and never says a dose.

### 6. Bills, new lists, shops, languages

![Photo of a bill, passing the list on as a moving code, a shop's stock file, and My medicines in Tamil](docs/img/more.png)

- **Menu** holds every feature in its own section: check a medicine, from the doctor, medicines at home, help now, lists and shops.
- **Photo of a bill,** for strips whose batch was cut off. You confirm each line. Tried with made bills only.
- **The next list** passes from phone to phone as a moving code, without internet. The box is checked again by itself. A changed or older list is refused.
- **Shops** check a whole stock file (CSV) and get a return note.
- **English, and drafts in Tamil and Hindi.**

## How it works

```mermaid
flowchart LR
  P[Government PDFs] --> T[Two table readers must agree] --> S[List with Ed25519 seal]
  S --> A[Phone, no internet]
  A -->|moving code| B[Next phone]
  C[Camera] --> R[Two small networks read the print] --> Q[Fixed rule]
  A --> Q --> W[Do not take, Ask first, Nothing found]
  A -->|new list| W
```

- **The networks only read letters. They never decide.** A fixed rule gives the answer, and the same print gives the same answer each time.
- **A batch number alone never gives a Match.** Expiry and name or maker must agree too.
- **One brain for both.** The app and the live page are made from the same Kotlin code. A test compares them on the same 100 packs.
- **It cannot send anything.** The app has no internet permission. Pictures are not saved. The box is kept encrypted on the phone.

Read more: [how it fits together](docs/ARCHITECTURE.md), [threats](docs/THREAT_MODEL.md), [data and licences](docs/DATA.md).

### Other ways, and where they stop

| Way | What it can do | Where it stops |
|---|---|---|
| Looking at the pack | See an expiry date | Cannot know 5,433 failed batches |
| Searching the PDF lists | Find one batch, if you know where | One pack at a time, every month again |
| Square code on the pack | Open what the maker stored | On most packs it does not hold the batch |
| Camera search or a chatbot | Say what a medicine looks like | A failed batch looks like a good one |
| **DrugSafe-Link** | Check the whole box, offline, and again with each list | Knows only tested and listed batches, and the rules inside it |

## Does it work?

The marks were fixed before the code they judge. **Missed marks stay in the table. The packs, boxes and bills are drawn by a program around real listed batches. They are not photos of real packs, and nothing in this table was measured on a phone.** No number in it is typed by hand: `proof/box.py` takes them from the logs of the GitHub runs named in `proof/box_runs.json`.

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

**Real handwriting.** Words cut from real prescriptions in Bangladesh ([RxHandBD](https://zenodo.org/records/18478741), MIT). We found no free set from India. The marks are in `proof/marks_paper.yaml`, the numbers come from `proof/hand.py`.

<!-- hand: written by proof/hand.py -->
| Mark | Result | |
|---|---|---|
| Learning part: handwritten words read right, letter by letter, by the app alone | 477 of 4463 (10.7%) |  |
| Learning part: words for which the app suggests a name | 47 of 4463 (1.1%) |  |
| Learning part: the right name is among the suggested ones, at least 80% | 44 of 47 (93.6%) | met |
| Learning part: words that are not on our list of names, and still get one: at most 5% | 2 of 4177 (0.05%) | met |
| Blind part, opened once: handwritten words read right, letter by letter, by the app alone | 85 of 1115 (7.6%) |  |
| Blind part, opened once: words for which the app suggests a name | 0 of 1115 (0.0%) |  |
| Blind part, opened once: the right name is among the suggested ones, at least 80% | 0 of 0 | **missed** |
| Blind part, opened once: words that are not on our list of names, and still get one: at most 5% | 0 of 1113 (0.0%) | met |
| Pages put together from these words: lines on them, lines the app cut out | 512, 512 |  |
| From photo to lines on a GitHub computer, middle and slowest: 8 seconds at most | 0.1 s, 0.2 s | met |
<!-- end of hand -->

These are the main lines. [The whole table](proof/BOX.md) has every one. The marks of the first version, met and missed, are in [the results of the old scan](proof/RESULTS.md).

**What we missed.** In the first two new sets a few listed packs were called "Not listed". That is the worst mistake this app can make. We found both causes, repaired them and opened a third set. The misses stay. The recall board below also missed its speed mark in one of our last runs. [Causes, and all that is not proven](docs/LIMITATIONS.md), have a page of their own. The [lab log](proof/LAB.md) tells what went wrong on the way.

## For the jury: where to look

| You want to judge | Look here |
|---|---|
| Does it work? | [Live page](https://mitun-s.github.io/DrugSafe/), then the app in airplane mode |
| What is new? | The whole box is checked together, and again with each new list |
| Technical depth | [Technical and Tests, 5 pages](docs/TECHNICAL_AND_TESTS.pdf), the rule in [`Rule.kt`](brain/src/main/kotlin/drugsafe/brain/Rule.kt), the [runs on GitHub](https://github.com/Mitun-S/DrugSafe/actions) |
| Can it grow? | A check costs no server and no data. A list passes by code or file, sealed |
| Can it be done? | The lists are public and come every month. Before a pilot we must ask CDSCO for permission to use them |
| Whom does it help? | Families, small shops, and with the board also suppliers and inspectors |

## The recall board (optional)

The app never needs it. A shop brings its stock file to the board and sets listed batches aside. The supplier and the inspector see what is held, set aside, returned and destroyed. The shops in this picture are made up, the batches are real.

![Inspector board](docs/img/board.png)

<details><summary>Run the board on your computer</summary>

```
docker run -d --name drugsafe-pg -e POSTGRES_PASSWORD=local -p 127.0.0.1:5433:5432 postgres:18
docker exec drugsafe-pg createdb -U postgres drugsafe
python -m pip install -r cloud/requirements.txt
npm --prefix cloud/board ci && npm --prefix cloud/board run build
python -m cloud demo
python -m cloud serve
```

Then open http://127.0.0.1:8080. The keys of the made-up shops are in `.keys/cloud_demo.json`.

</details>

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

GitHub builds and tests all of it, see [how to work on it](CONTRIBUTING.md). Found a hole? See [SECURITY](SECURITY.md). [The plan](docs/PLAN.md) is public too. The first version, a web app, is in commit `1e26bc1`, its marks and misses are in [`proof/old/`](proof/old).

## Licence and help

Our code is under the [MIT licence](LICENSE). Other parts keep their own, see [DATA](docs/DATA.md). An AI coding assistant (Claude) helped to write the code, the tests and these pages.

DrugSafe-Link does not replace a doctor or a pharmacist. Do not stop a medicine by yourself.

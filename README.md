# DrugSafe-Link

Reads the batch on a medicine pack and checks it, offline, against India's official failed-batch lists.
Team codersnextDoor, SKCET Coimbatore. INCURSION 2027, problem FH-2 (Last-Mile Recall).

Every month government laboratories name batches that failed. A small shop has no easy way to compare those long tables with its shelf. This app does it on a phone, without internet, at no cost per check.

It gives three answers: **MATCH**, **NEAR MATCH** and **NOT LISTED**. NOT LISTED only means the batch is not on the lists we hold. It never means the medicine is good.

| Scan a pack | Recall clock | Inspector board |
|---|---|---|
| ![Answer for a listed pack](docs/img/match.png) | ![Recall cases](docs/img/recalls.png) | ![Inspector board with made-up shops](docs/img/board.png) |

## Start

Install Python 3.14 and Node 26, then double-click `START_APP.bat`. It opens http://localhost:8000. The inspector board is at http://localhost:8000/board, with keys for made-up shops in `.keys/demo_keys.txt`.

With Docker and PostgreSQL: copy `.env.example` to `.env`, set a password, and run `docker compose up --build`.

## What it does

- Reads a pack from the camera, a photo, a GS1 code or typed text, and shows the points for and against.
- Checks a whole stock file (CSV or Excel).
- Names medicines that appear in five ban notices, 2023 to 2026.
- Opens a recall case with 24 and 72 hour clocks, and a record for the supplier and inspector.
- Passes the newest list to another phone as moving QR codes, or as a file. Changed, older or incomplete lists are refused.
- Works in English and Tamil.

## The lists

7,642 official entries, January 2019 to November 2026, become 7,342 separate batches. The phone keeps the 5,433 that matter now. 37 entries name no batch and are left out. Every list file is signed; change one byte and it is refused.

## Results

Everything below comes from one command, `python -m eval.run`, which writes [eval_manifest.json](eval_manifest.json). A test fails when that file does not fit the code. The packs, photos and shop are **made up around real listed codes**. No real pack or phone has been tested.

<!-- scores: written by python -m eval.run -->
| Measure | We got | Mark | |
|---|---|---|---|
| Rows found in the government PDFs (June 2025, held out) | 99.5% | 98.0% | met |
| Listed packs found, or asked about | 95.4% | 97% | **missed** |
| Listed packs matched without a question | 75.5% | 95.0% | **missed** |
| Matches that were right | 100% | 98% | met |
| Unlisted packs wrongly called listed | 0% | 1.0% | met |
| Codes one character away wrongly called listed | 0.1% | 1.0% | met |
| Unlisted packs that get an extra question | 6.9% | 5.0% | **missed** |
| Shop file: lines a person must look at | 2.7% | 10% | met |
| Batch characters misread, clear made photos | 1.9% | 3.0% | met |

| Method, limit set for 1% wrong alerts | Listed packs found | PR-AUC | F1 |
|---|---|---|---|
| exact batch code | 70% | 0.693 | 0.821 |
| Jaro-Winkler on the batch code | 74.4% | 0.913 | 0.861 |
| Splink, points alone | 29.8% | 0.941 | 0.928 |
| Splink, with our rule | 78.7% | 0.979 | 0.929 |
| ours, points alone | 44.6% | 0.96 | 0.942 |
| ours, with our rule | 82.4% | 0.973 | 0.942 |
<!-- end of scores -->

Three marks are missed. Splink, a free record-matching tool that learned its own weights, does slightly better than ours on PR-AUC. How each number was made is in [docs/VALIDATION.md](docs/VALIDATION.md).

## The recall server (optional)

The app never needs it. When a shop turns sharing on, its recall cases, and saved packs close to a listed batch, go to the server: batch, expiry, listed row, quantity, supplier and step times. Photos and other stock stay on the phone. An inspector sees each case with its 24 and 72 hour clocks and answers the unsure ones.

Keys for the made-up shops are written to `.keys/demo_keys.txt`. Make a real key with `python -m server key NAME shop PLACE`. The server listens on this computer only unless `DS_HOST` is set; put it behind https before anyone else uses it.

## Read more

| | |
|---|---|
| [ARCHITECTURE](docs/ARCHITECTURE.md) | How the parts fit and why |
| [VALIDATION](docs/VALIDATION.md) | Every test and number |
| [LIMITATIONS](docs/LIMITATIONS.md) | What is missing or not tested |
| [MODEL_CARD](docs/MODEL_CARD.md) | The reader and the matcher |
| [THREAT_MODEL](docs/THREAT_MODEL.md) | Attacks, defences and scan results |
| [HANDOFF](docs/HANDOFF.md) | How to continue the work |
| [PLAN](docs/PLAN.md) | The build plan, stage by stage, with its marks |

## Data, licences and help

Facts come from the Central Drugs Standard Control Organisation (CDSCO), [cdsco.gov.in](https://cdsco.gov.in) and [cdscoonline.gov.in](https://cdscoonline.gov.in/CDSCO/viewPublicNSQDrug). Each row keeps the month of its list. The PDFs are not copied here. CDSCO's site asks for permission before its contents are reproduced, and we will ask before any real pilot.

Main parts: PaddleOCR models (Apache 2.0), ONNX Runtime Web, React, zxing-wasm, @noble/ed25519, Vite (MIT), Lucide icons (ISC), Catamaran and Doto fonts (OFL), FastAPI, SQLAlchemy, pdfplumber (MIT), PyNaCl (Apache 2.0). An AI coding assistant (Claude) helped write the code.

Our own code is under the [MIT licence](LICENSE). The parts above keep their own licences, and the government's lists are not ours to license.

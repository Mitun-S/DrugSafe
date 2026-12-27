# DrugSafe-Link

Reads the batch on a medicine pack and checks it, offline, against India's official failed-batch lists.
Team codersnextDoor, SKCET Coimbatore. INCURSION 2027, problem FH-2 (Last-Mile Recall).

It gives three answers: **MATCH**, **NEAR MATCH** and **NOT LISTED**. NOT LISTED only means the batch is not on the lists we hold. It never means the medicine is good.

## Status (27 December 2026)

| Part | State |
|---|---|
| Official ledger, January 2025 to November 2026, signed | Done |
| Matching on batch, expiry, maker and product | Done |
| Phone app with camera, voice, shelf memory and recall record | Next |
| Photo accuracy | Not measured yet |

## The ledger

- 4,474 official entries become 4,335 separate batches after merging repeats. 12 entries name no batch and are left out.
- Sources: the CDSCO portal for every month, and the CDSCO monthly PDFs for April to June 2025.
- The two sources check each other. The portal drops leading zeros (`0431` becomes `431`); 5 codes were repaired from the PDFs. One June 2025 PDF row is missing from the portal.
- Every list file is signed with Ed25519. Change one byte and it is refused.

## Results so far

Everything below comes from one command, `python -m eval.run`, which writes [eval_manifest.json](eval_manifest.json). A test fails when that file does not fit the code. The packs, photos and shop are **made up around real listed codes**. No real pack has been tested yet, and November 2026 has been scored before, so this is not a blind test.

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

Three marks are missed. Splink, a free record-matching tool that learned its own weights, does slightly better than ours on PR-AUC. How each number was made, and what is not measured, is in [docs/VALIDATION.md](docs/VALIDATION.md).

## Without internet

- The whole app works offline after the first visit.
- One phone can give the newest list to another as moving QR codes, or as a file. The receiving phone checks the seal itself and refuses changed, older or incomplete lists.
- The scan screen also reads GS1 codes printed on packs.

## The recall server (optional)

The app never needs it. When a shop turns sharing on, its recall cases, and saved packs close to a listed batch, go to the server: batch, expiry, listed row, quantity, supplier and step times. Photos and other stock stay on the phone. An inspector sees each case with its 24 and 72 hour clocks and answers the unsure ones.

```
.venv/Scripts/python -m pip install -r server/requirements.txt
.venv/Scripts/python -m server --demo
```

Open http://localhost:8000 for the app and http://localhost:8000/board for the inspector board. Keys for the made-up shops are written to `.keys/demo_keys.txt`. Make a real key with `python -m server key NAME shop PLACE`. The server listens on this computer only unless `DS_HOST` is set; put it behind https before anyone else uses it.

## Run it

Needs Python 3.14 and Node 26 (the versions we use).

```
pip install -r requirements.txt
python -m ledger.fetch                  # download the official lists
python -m ledger.build                  # clean, merge, sign
python -m ledger.score_pdf JUN-2025     # PDF reader score
python -m pytest -q ledger
cd web && npm install && npm test && cd ..
node eval/match.ts test                 # the table above
```

The first build on a new computer makes its own signing key in `.keys/`, which is never committed.

## Data and tools

Facts come from the Central Drugs Standard Control Organisation (CDSCO), [cdsco.gov.in](https://cdsco.gov.in) and [cdscoonline.gov.in](https://cdscoonline.gov.in/CDSCO/viewPublicNSQDrug). Each row keeps the month of its list. The PDFs are not copied here. CDSCO's site asks for permission before its contents are reproduced, and we will ask before any real pilot.

Libraries: pdfplumber, PyNaCl, PyYAML, pytest, @noble/ed25519, Vitest, TypeScript. An AI coding assistant (Claude) helped write the code.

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

PDF reader, held-out month June 2025, scored against the portal: 188 of 189 rows found (99.5%); batch, expiry, product and maker agreed on all 188.

Matching, held-out month November 2026. The codes are real, **the reading errors are simulated, and this is not a photo test**:

| Method | Listed, MATCH | Listed, MATCH or NEAR | Not listed, false MATCH | One character away, false MATCH |
|---|---|---|---|---|
| Exact lookup | 71.2% | 71.2% | 0.6% | 0.2% |
| One-character fuzzy | 96.8% | 96.8% | 15.9% | 82.7% |
| Ours | 76.8% | 91.6% | 0.0% | 0.2% |

Two pass marks are missed: MATCH on listed packs (76.8%, mark 95%) and unlisted packs sent to NEAR (6.1%, mark 5%). Details, including a tuning bug and a second run, are in [docs/VALIDATION.md](docs/VALIDATION.md).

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

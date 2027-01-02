# Data and licences

## Data

| Data | Size | Licence | Used for | What it cannot show |
|---|---|---|---|---|
| Lists of failed batches, CDSCO and states, [cdsco.gov.in](https://cdsco.gov.in), [cdscoonline.gov.in](https://cdscoonline.gov.in/CDSCO/viewPublicNSQDrug) | 5,433 batches in the app: 5,137 rows up to October 2026 and 305 rows of November 2026, 9 of them in both | Public notices. The website asks for permission before its contents are reproduced, and we will ask before a pilot. The PDFs are not in this repository | The lists. November 2026 was kept aside for the exam | Medicines nobody tested |
| ExpDate, "Products-Real" (Seker and Ahn 2022) | 1,767 photos of real products with printed dates: 1,102 to learn from, 665 for one exam | CC BY 4.0 on the project page, AFL 3.0 on the copy at Hugging Face | Teaching the reader and one blind check on real dates | Batches, and Indian strips |
| The same photos, other question: does a dated food pack get an answer? | 130 to learn from, 190 opened once | CC BY 4.0 | Blind check of the new scan | Medicines |
| Open Images V7, validation part: books, signs, bottles, screens | 70 to learn from, 110 opened once | Photos CC BY, licence and author stand in the official table | The same | Medicines |
| Photos under the names of medicines on Wikimedia Commons | 263 | Free licences, each with its author in `proof/real_packs.csv` | Whether a wrong warning comes | How well a batch is read: hardly any shows one |
| Government orders on combinations, listed by CDSCO | 185 combinations | Public orders of the Gazette | The warning "Order ... names this combination" | Whether a court has stopped an order |
| Pages of NHS, WHO, FDA and Indian government offices | 20 pages behind the warnings, 7 behind the care page | Facts in our own words, each with its link and the day it was read | Pairs, children, same ingredient, care page | Every danger there is |
| Names of ingredients, Wikidata | names in English, Tamil and Hindi | CC0 | Reading the composition | Names that nobody has entered |
| Made packs (`proof/set_s.py`, seed 42) | 100 to tune; 300 for the exam of the old scan; sets T, U and V with 300 each, opened once | Ours, MIT | Tuning and the exams | How real foil, wear and light look |
| Made boxes and made bills | 50 boxes, 36 bills | Ours, MIT | Dangers and bill reading | Real homes and real bills |
| [RxHandBD](https://zenodo.org/records/18478741) by Md. Masudul Islam, handwritten words from prescriptions in Bangladesh | 4,463 words to learn from, 1,115 opened once | MIT | How well the app helps with handwriting, and the sample prescription of the live page (four words, put together by `proof/demo_paper.py`) | Whole prescriptions, and India |
| NHS page on abbreviations | 9 short words used | Facts in our own words | What BD or TDS means | 1-0-1, SOS and HS |
| Photos of a few packs at home | a few | Private, not in this repository | Repairing the app | Never used as a score |

The photos of things are fetched on GitHub for a test and are not in this repository.

We found no open set of Indian strips with their batch text. A set of pharmacy photos on Roboflow stated no licence, so it was not used. Pictures of web shops were not copied.

**How a list is made** (`lists/`): two table readers, pdfplumber and Camelot, must agree on batch and expiry. A row that does not pass its checks goes to a person. The list is sealed with an Ed25519 key that is not in this repository.

## Parts made by others

| Part | Licence |
|---|---|
| PP-OCRv6 tiny (PaddlePaddle), changed as told in [MODELS.md](../reader/MODELS.md) | Apache 2.0 |
| ONNX Runtime | MIT |
| Kotlin, Jetpack Compose, CameraX | Apache 2.0 |
| zxing-cpp, square and bar codes | Apache 2.0 |
| zxing-wasm, ONNX Runtime Web, @noble/curves (live page) | MIT |
| Anek typeface, [licence text](licences/Anek_OFL.txt) | OFL 1.1 |
| FastAPI, pydantic | MIT |
| Granian | BSD 3-Clause |
| psycopg | LGPL 3.0 |
| PyNaCl | Apache 2.0 |
| PostgreSQL | PostgreSQL Licence |
| Svelte, Vite | MIT |
| pdfplumber, Camelot, DuckDB, Splink, RapidFuzz (only on the computer that makes lists and tests) | MIT |

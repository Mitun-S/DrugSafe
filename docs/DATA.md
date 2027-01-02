# Data and licences

## Data

| Data | Size | Licence | Used for | What it cannot show |
|---|---|---|---|---|
| Lists of failed batches, CDSCO and states, [cdsco.gov.in](https://cdsco.gov.in), [cdscoonline.gov.in](https://cdscoonline.gov.in/CDSCO/viewPublicNSQDrug) | 5,433 batches in the app: 5,137 rows up to October 2026 and 305 rows of November 2026, 9 of them in both | Public notices. The website asks for permission before its contents are reproduced, and we will ask before a pilot. The PDFs are not in this repository | The lists. November 2026 was kept aside for the exam | Medicines nobody tested |
| ExpDate, "Products-Real" (Seker and Ahn 2022) | 1,767 photos of real products with printed dates: 1,102 to learn from, 665 for one exam | CC BY 4.0 on the project page, AFL 3.0 on the copy at Hugging Face | Teaching the reader and one blind check on real dates | Batches, and Indian strips |
| Made packs (`proof/set_s.py`, seed 42) | 100 to tune, 300 for the exam, 60 to scan from a screen | Ours, MIT | Tuning and the exam | How real foil, wear and light look |
| Photos of a few packs at home | a few | Private, not in this repository | Repairing the app | Never used as a score |

We found no open set of Indian strips with their batch text. A set of pharmacy photos on Roboflow stated no licence, so it was not used. Pictures of web shops were not copied.

**How a list is made** (`lists/`): two table readers, pdfplumber and Camelot, must agree on batch and expiry. A row that does not pass its checks goes to a person. The list is sealed with an Ed25519 key that is not in this repository.

## Parts made by others

| Part | Licence |
|---|---|
| PP-OCRv6 tiny (PaddlePaddle), changed as told in [MODELS.md](../reader/MODELS.md) | Apache 2.0 |
| ONNX Runtime | MIT |
| Kotlin, Jetpack Compose, CameraX | Apache 2.0 |
| zxing-cpp, square and bar codes | Apache 2.0 |
| Anek typeface, [licence text](licences/Anek_OFL.txt) | OFL 1.1 |
| FastAPI, pydantic | MIT |
| Granian | BSD 3-Clause |
| psycopg | LGPL 3.0 |
| PyNaCl | Apache 2.0 |
| PostgreSQL | PostgreSQL Licence |
| Svelte, Vite | MIT |
| pdfplumber, Camelot, DuckDB, Splink, RapidFuzz (only on the computer that makes lists and tests) | MIT |

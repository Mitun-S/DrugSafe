# Architecture

## The idea in one paragraph

Every month the government names medicine batches that failed tests. The names sit in long tables that a small shop never opens. DrugSafe-Link turns those tables into one small signed file, puts it on the phone, and compares it with the batch printed on a pack. The phone does all of this alone. A server is optional and only helps after a failed batch is found.

```mermaid
flowchart TD
  P[CDSCO portal and PDFs] --> C[Clean and merge]
  C --> K{Month check}
  K -->|looks odd| H[A person looks]
  H --> S
  K -->|fine| S[Sign the list]
  S --> A[App on the phone]
  A -->|QR or file| A2[Another phone]
  I[Photo, pack code, typed text or stock file] --> A
  A --> M[Match]
  A --> N[Near match, asks the person]
  A --> L[Not listed]
  M --> R[Recall case, 24 and 72 hour clocks]
  R -->|only if the shop agrees| V[Recall server]
  V --> B[Inspector board]
```

## The parts

| Part | Where | What it does |
|---|---|---|
| Lists | `ledger/` | Downloads, cleans, merges, checks and signs the monthly lists |
| Matching | `web/src/core/score.ts` | Gives points for and against each field, then applies the match rule |
| Reading | `web/src/worker.ts`, `web/src/core/` | Finds and reads text in a photo, inside the phone |
| Whole shop | `web/src/core/stock.ts` | Checks a CSV or Excel stock file |
| Banned combinations | `web/src/core/bans.ts`, `ledger/fdc.py` | Names medicines in five ban notices |
| Phone to phone | `web/src/core/relay.ts` | Sends the newest list as moving QR codes |
| Pack codes | `web/src/core/gs1.ts` | Reads batch and expiry from GS1 codes |
| Offline copy | `web/src/sw.js` | Keeps every file of the app on the phone |
| Server | `server/` | Shares findings, runs the clocks, keeps the log, shows the board |
| Proof | `eval/`, `eval_manifest.json` | Runs every measure and stores each number with fingerprints |

## Rules that always hold

1. The phone works with the server off.
2. A batch code alone never gives a match. At least one more field must agree.
3. The app never calls a medicine safe. "Not listed" means only that our lists do not name it.
4. Photos never leave the phone.
5. The server can lower a claim from match to "a person must look". It never raises one.
6. A list with one changed byte, an older list, or one that skips a month is refused.
7. Saving twice changes nothing: five fast taps make one case, and five sends make one finding.

## Why it is built this way

| Choice | Reason | What we gave up |
|---|---|---|
| Installable web page, not an app store app | One link works on any phone and computer, and costs nothing to publish | Weaker camera control |
| Reading inside the phone | Works offline, costs nothing per check, keeps photos private | 12.7 MB of models to download once |
| Points for each field, not a trained black box | Each answer can be explained line by line | A trained model might find a few more |
| Signed files, not only a secure site | A list passed from phone to phone can still be trusted | One key must be guarded |
| SQLite by default, PostgreSQL if named | One laptop needs no setup | Two databases to test |

## The server's addresses

`POST /api/lists/ingest`, `POST /api/stock`, `GET /api/matches`, `POST /api/matches/{id}/decision`, `GET /api/cases`, `GET /api/me`, `GET /api/log/check`, `GET /api/health`, `GET /api/metrics`. The full description is at `/api/docs` when the server runs. Errors follow RFC 7807.

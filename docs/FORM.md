# Texts for the form

Copy each part into its field. Links marked "later" do not exist yet.

## Project Title

DrugSafe-Link: check a medicine pack against India's failed batches, without internet

## Prototype Demo Video Link

later: public Google Drive link. Test it in a private window before you paste it.

## GitHub Repository Link

https://github.com/Mitun-S/DrugSafe

## Live Deployed Link

later: https://mitun-s.github.io/DrugSafe/

## README / Documentation Link

https://github.com/Mitun-S/DrugSafe#readme

## Project Description

Every month India's drug regulator publishes the medicine batches that failed its tests. The November 2026 list alone names 305. The lists are long PDF files. The person who holds the medicine, at home or behind a counter, has no practical way to check a pack against them.

DrugSafe-Link closes this last mile. Hold the pack in front of the phone. The app finds the print, reads batch, expiry and name, and compares them with 5,433 listed batches that are stored in the phone. It works without internet and has no permission to use it.

It gives three answers only. Match: this batch is on the list, do not use it. Near match: one letter or one fact is different or missing, look again. Not listed: no failed batch like this is on the lists. It never says that a medicine is safe, and there is no green tick, because nobody tested this pack.

If somebody already took a listed medicine, one tap shows what to do now, the danger signs, the numbers to call and a card for the doctor. Every line names its official page. Shops can check a whole stock file, and a small server tells shop, supplier and inspector when a listed batch is set aside.

We fixed our marks before we wrote the code and opened the exam once. Of 150 listed packs, 0 were called "Not listed". Of 150 other packs, 0 were called "Match". These packs were drawn by a program around real batches, they are not photos of real packs. The README also shows the marks we missed.

## Technology Stack Used

Phone: Kotlin, Jetpack Compose, CameraX, ONNX Runtime, PP-OCRv6 tiny (detection, and recognition tuned by us), zxing-cpp for QR, DataMatrix and bar codes, Ed25519 seals on all lists, Android Keystore with AES-GCM for saved medicines.

Live page: the same Kotlin code compiled to JavaScript, ONNX Runtime Web, zxing-wasm, Svelte 5, Vite, in a Web Worker. No server.

Server: Python, FastAPI, Granian, PostgreSQL 18, live updates by server-sent events, Svelte board.

Data: official CDSCO and state lists, read from PDF with pdfplumber and Camelot, which must agree; points of the rule learned with Splink.

Tests: Kotlin tests, pytest, Schemathesis, Playwright in three browsers, Android emulators, planted faults, load runs with 200 users, Semgrep, Bandit, Trivy and Gitleaks, all on GitHub Actions.

## Key Features Implemented

- Live scan without a button: it keeps what it has read and notices the next pack by itself
- Works in airplane mode, pictures never leave the phone
- Match, Near match, Not listed. A batch number alone never gives a Match
- The differing letter is marked, and the app asks for the one fact that would settle it
- "I already took it": what to do, danger signs, emergency numbers, card for the doctor
- Answers read aloud in English, Tamil and Hindi (Tamil and Hindi are drafts)
- My medicines: saved encrypted, checked again with each new list, warns about the same ingredient twice
- Stock check for shops from a CSV file, with a note for the return
- New lists pass from phone to phone by QR code, without internet, and only with the right seal
- Board for shop, supplier and inspector, updated live
- A page where anyone can try all of it in a browser

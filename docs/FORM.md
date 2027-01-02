# Texts for the form

Copy each part into its field. Links marked "later" do not exist yet.

## Project Title

DrugSafe-Link: the guard for the family medicine box, without internet

## Prototype Demo Video Link

later: public Google Drive link. Test it in a private window before you paste it.

## GitHub Repository Link

https://github.com/Mitun-S/DrugSafe

## Live Deployed Link

https://mitun-s.github.io/DrugSafe/

## README / Documentation Link

https://github.com/Mitun-S/DrugSafe#readme

## Project Description

Every month India's drug regulator publishes the medicine batches that failed its tests. The November 2026 list alone names 305. The lists are long PDF files. The person who holds the medicine, at home or behind a counter, has no practical way to check a pack against them.

DrugSafe-Link closes this last mile. Show your medicines to the phone, one pack after the other, without pressing a button. The app reads batch, expiry and ingredients and checks the whole box together, offline. It looks for a batch on the failed lists (5,433 batches are inside the phone), a date that is over, a combination named in a government order, the same ingredient twice, medicines that need a question before they are taken together, and medicines that are not for small children. The result is one short list: Do not take, Ask first, Nothing found. Each warning names its official page.

When the next official list arrives, the box is checked again by itself. A friend's phone can pass the list on as a moving code, without internet. A prescription can be checked line by line, with a card of questions for the pharmacist. If somebody already took a listed medicine, one tap shows what to do now, a button for 112 and a card for the doctor.

It never says that a medicine is safe, because nobody tested that pack. The app has no permission to use the internet, so nothing can leave the phone.

We fixed our marks before we wrote the code. Three new sets of 300 packs each were opened once. The first two showed a mistake: 1 of 150 and 3 of 150 listed packs were called "Not listed". We found both causes and repaired them. In the third set it was 0 of 150. In 50 made boxes with 106 planted dangers none was missed. All packs, boxes and bills in these tests were drawn by a program, they are not photos of real packs. The misses stay in our table.

## Technology Stack Used

Phone: Kotlin, Jetpack Compose, CameraX, ONNX Runtime, PP-OCRv6 tiny (finds and reads the print on the phone), zxing-cpp for QR, DataMatrix and bar codes, Ed25519 seals on all lists, Android Keystore with AES-GCM for the saved box.

Live page: the same Kotlin code compiled to JavaScript, ONNX Runtime Web in a Web Worker, Svelte 5, Vite. No server, nothing is sent.

Recall board (optional): Python, FastAPI, Granian, PostgreSQL 18, live updates by server-sent events, Svelte.

Data: official CDSCO and state lists, read from PDF with pdfplumber and Camelot, which must agree; government orders on combinations; pages of NHS, WHO and FDA; ingredient names from Wikidata; points of the rule learned with Splink.

Tests: Kotlin tests, pytest, Schemathesis, Playwright in three browsers, Android emulators (8, 11, 14, 16), 94 planted faults (one was not noticed by any test, see `docs/LIMITATIONS.md`), load runs with 200 users, Semgrep, Bandit, Trivy and Gitleaks, all on GitHub Actions.

## Key Features Implemented

- Whole box in one round: pack after pack, no button, counted once each, and the app asks for the one fact that is missing
- Six kinds of hidden danger in one list: Do not take, Ask first, Nothing found. Each warning with its official page
- The box is checked again with every new official list, nobody scans again
- Works in airplane mode, no internet permission, pictures are not saved, the box is kept encrypted
- Match, Near match, Not listed for one pack. A batch number alone never gives a Match, and the letter that differs is marked
- "I already took it": danger signs, buttons for the Indian help numbers (112, ambulance 108, AIIMS poison centre), card for the doctor
- Card for the pharmacist and a page for the shop
- Check a prescription: each handwritten line large, names by their first letters, 1-0-1 and BD in plain words, almost equal names, comparison with the medicines at home, and a card with the questions. The person reads, the app never fills in a name. In the live page, and in the app from version 7.1 on
- Every feature in its own section of one menu
- Photo of a bill for strips whose batch was cut off, each line confirmed by the person (tried with made bills only)
- New lists pass from phone to phone by moving QR code, without internet, and only with the right seal
- English, Tamil and Hindi, read aloud (Tamil and Hindi are drafts)
- Stock check for shops from a CSV file, and a live recall board for shop, supplier and inspector
- A page where anyone can try all of it in a browser, step by step with the film

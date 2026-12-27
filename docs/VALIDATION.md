# Validation

Pass marks are in `eval/gates.yaml`. They were fixed before the code was written, and a test fails if that file changes.

## PDF reader

Tuned on April and May 2025, scored on June 2025. The answer key is the CDSCO portal, a separate official copy.

| Month | Rows found | Batch | Expiry | Product | Maker |
|---|---|---|---|---|---|
| April (tuning) | 100% | 99.5% | 99.5% | 100% | 100% |
| May (tuning) | 100% | 97.9% | 100% | 100% | 100% |
| **June (held out)** | **99.5%** | **100%** | **100%** | **100%** | **100%** |

- Marks: rows 98%, fields 97%. Met.
- The batch differences in April and May are leading zeros that the portal dropped.
- Product and maker count as agreeing at 90% text similarity or when one contains the other. Batch must agree on every letter and digit, expiry on month and year.
- Before scoring we had looked at the layout of the June files and compared the June state PDF's batches and expiry years with the portal, so June was unscored, not unseen.
- Still to do: 50 rows checked by eye.

## Matching

Weights come from lists up to August 2026, limits from September and October, and the test is November 2026. "Not listed" packs are real November packs checked against the October list, before the update that lists them. "One character away" packs have one character of a listed code changed.

The reading errors are simulated: 3 in 100 characters on 70% of packs and 8 in 100 on the rest, with some missing expiry, maker and product text.

| Mark | Run 1 | Run 2 | Met? |
|---|---|---|---|
| Listed packs given MATCH, 95% | 76.8% | 76.8% | No |
| False MATCH on unlisted packs, at most 1% | 0.0% | 0.0% | Yes |
| MATCH precision, 99% | 100% | 100% | Yes |
| Unlisted packs sent to NEAR, at most 5% | 16.4% | 6.1% | No |

**Run 3, after a rule change.** A new test types every ninth listed code alone. It found listed codes of one or two characters that the app passed over without asking. The rule now is: when the very same code is on the list and no read field speaks against it, the app asks. The list also grew from 2025 to 2019 onward. On November this moved MATCH from 76.8% to 77.1%, MATCH or NEAR from 91.6% to 92.6%, and questions on unlisted packs from 6.1% to 6.4%. False matches stayed at 0.0%, and 0.2% for codes one character away. No weight or limit was set on November, but the test that led to the rule covered the whole list, so this is not a blind score.

**Run 4, short names and rare words.** Two changes: short names on bills (PCM, HCL, Inj) are read as the full word, and a common word such as paracetamol now counts for less than a rare one. Weights come from lists to August 2026. The NEAR limit is set on September and October, just under the 5% mark for extra questions (4.2% there). On the same September and October packs, at the old limit, the changes raised MATCH or NEAR from 92.9% to 94.3%. On November, MATCH or NEAR went from 92.6% to 94.3%, but questions on unlisted packs rose from 6.4% to 7.1%, which misses the 5% mark by more than before. False matches stayed at 0.0%, and 0.2% for codes one character away. November has now been scored four times, so it is not a blind test. The next blind test is the December 2026 list, once.

**Whole shop.** A made-up shop file of 1,000 lines with 24 listed November batches typed with small changes, 24 codes one character away, and 952 other lines. Scored after the method was fixed on another made-up shop. Found: 24 of 24. False matches: 0. Lines to look at: 2.7% (mark 10%). Time: 0.7 s on a laptop (mark 2 s). Both shops come from the same program, `ledger/demo_shop.py`, so a real shop's file can be harder. Command: `node eval/shop.ts test`.

**Banned combinations.** 189 entries from five CDSCO notices, June 2023 to June 2026, counted against each notice's own numbering. Older bans are not included, because the 2021 consolidated list mixes them with withdrawn bans and court cases. A name counts only when the ingredients, form and strength agree. Of 7,342 listed batches, five carry a name in these notices, and each of the five was checked by eye. An early version took ampicillin for amoxicillin; it is now a test. How many real bans it misses is not measured.

**Why two runs.** In run 1 the loop that sets the NEAR limit stopped at once, so the limit was never set. We fixed it and set the limit on September and October only. Run 2 is therefore not a first look at November. The cost: listed packs caught as MATCH or NEAR fell from 98.5% to 91.6%.

**Why MATCH is low.** When a digit is misread, the code looks the same as a different batch from the same maker. We ask the person instead of guessing. The picture check, which compares the photo with each listed code, is meant to settle these. It is built and settles the six made packs, but this table does not include it, because there is no photo here.

Photo reading, time on a phone and hand-against-scan time are not measured yet.

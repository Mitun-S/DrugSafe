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

**Why two runs.** In run 1 the loop that sets the NEAR limit stopped at once, so the limit was never set. We fixed it and set the limit on September and October only. Run 2 is therefore not a first look at November. The cost: listed packs caught as MATCH or NEAR fell from 98.5% to 91.6%.

**Why MATCH is low.** When a digit is misread, the code looks the same as a different batch from the same maker. We ask the person instead of guessing. The picture check, which compares the photo with each listed code, is meant to settle these. It is not built yet.

Photo reading, time on a phone and hand-against-scan time are not measured yet.

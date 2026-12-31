# Model card

> **This page describes the older version** (`web/`, `ledger/`, `server/`, `eval/`). For the app of today see the [README](../README.md) and the [results](../proof/RESULTS.md).

## Text reader

Two small PaddleOCR networks (Apache 2.0), used as they are: one finds lines of text, one reads them. They run in the browser through ONNX Runtime Web. We did not train them.

- **Good at:** clear printed text. 1.9% of batch characters wrong on 60 photos we made.
- **Worse at:** worn print, 6.2% wrong. Dot-matrix print on shiny foil is the hard case, and we have **no real pack photos** to measure it.
- **Same photos used for tuning**, so expect worse on new ones.

## Matcher

Not a neural network. It adds points when batch, expiry, medicine and maker agree, and takes points away when they do not (Fellegi-Sunter method). A rule then decides: match, near match, or not listed.

- **Learned from:** official lists up to August 2026, with reading errors we simulated.
- **Limits set on:** September and October 2026.
- **Tested on:** November 2026. We have looked at this month five times, so it is no longer a blind test. The December 2026 list is the next blind test and should be run once.

| Measured on made packs, November | We got | Mark |
|---|---|---|
| Listed packs found, or asked about | 95.4% | 97%, missed |
| Listed packs matched with no question | 75.5% | 95%, missed |
| Unlisted packs that get an extra question | 6.9% | 5%, missed |
| Matches that were right | 100% | 98%, met |
| Unlisted packs wrongly called listed | 0% | 1%, met |

About 1 listed pack in 20 is passed over in this test. That is why "not listed" is never shown as good news.

## Use it for

Finding packs that need a closer look, and setting them aside.

## Do not use it for

Deciding that a medicine is genuine or good. Accusing a shop or a maker without a person checking the pack. Medical advice.

## Points are not a percentage

The app shows points for and against. In a real shop far fewer packs are listed than in our test, so a percentage would mislead.

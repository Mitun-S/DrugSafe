# Results

Written by `proof/run.py` from the runs named in `proof/runs.json`. Marks: `proof/marks_v7.yaml`. Made packs are pictures drawn by a program, not real packs.

**These are numbers of the old scan, up to version 9.** What the new scan and the medicine box do stands in `proof/BOX.md`.

## The exam: 300 made packs of the November 2026 list, opened once

| Mark | Result | |
|---|---|---|
| Listed packs called "Not listed": at most 1% | 0 of 150 | met |
| Listed packs found at 1% false alerts: at least 95% | 99.3% | met |
| "Look again" on other, unlisted packs: at most 5% | 0 of 75 | met |
| Batch letters wrong on clear print: at most 3% | 1.8% | met |
| Batch and expiry read in the first picture alone: 95% | 92.7% | **missed** |
| Unlisted packs called "Match": none | 0 of 150 | met |
| Same work twice: the same numbers | 0 numbers differ (inner points of 3 packs differ after the fourth decimal) | met |

| Way, on the same pictures | Match | Found at 1% false alerts | Listed called "Not listed" | Wrong "Match" on unlisted | F1 | PR-AUC |
|---|---|---|---|---|---|---|
| Exact code, first picture | 94.0% | 94.0% | 8 | 0 | 0.9691 | 0.94 |
| RapidFuzz, first picture | 89.3% | 98.7% | 15 | 20 | 0.8816 | 0.9594 |
| Our rule, first picture | 94.0% | 98.0% | 2 | 0 | 0.9691 | 0.9458 |
| Our rule, several pictures | 96.0% | 99.3% | 0 | 0 | 0.9796 | 0.9609 |
| Our rule, and the closer look the app asks for | 96.0% | 99.3% | 0 | 0 | 0.9796 | 0.9623 |

## Everything else

| Mark | Result | |
|---|---|---|
| Scans in a row on an emulator that end with the right answer: all | 100 x MATCH, 100 x MATCH, 200 x MATCH, 200 x MATCH, 200 x MATCH, 200 x MATCH | met |
| Opening the app to the first camera picture: 1.5 s | 2.4 to 7.1 s, emulator | **missed** |
| Memory grows by at most 10% over the scans | 24.0%, 48.3%, 12.3%, -28.1%, 9.5%, 5.8%, emulator; the last 4 after a repair, over 200 scans | **missed** |
| The same as a straight line through ten values, over 200 scans: at most 10% | 8.0%, -15.8%, 22.3%, 0.8%, emulator | **missed** |
| Faults planted on purpose that a test notices, app | 32 of 32, 32 of 32 | met |
| Faults planted on purpose that a test notices, server | 32 of 32 | met |
| Server, 200 users at once, 95 of 100 answers within 200 ms | 15 to 853 ms over 18 runs, 0 errors; slow on older processors | **missed** |
| Matching alone, later months, misread letters added, "look again" counted as found: precision 98%, recall 97% | 96.2%, 92.0% | **missed** |
| Printed dates read whole on 665 real photos (ExpDate) | 78.5%; before our own tuning 79.1%, so the tuning did not help here | no mark |

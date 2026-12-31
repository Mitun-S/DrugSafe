# Results

Written by `proof/run.py` from the runs named in `proof/runs.json`. Marks: `proof/marks_v7.yaml`. Made packs are pictures drawn by a program, not real packs.

## The exam: 300 made packs of the November 2026 list, opened once

| Mark | Result | |
|---|---|---|
| Listed packs called "Not listed": at most 1% | 0 of 150 | met |
| Listed packs found at 1% false alerts: at least 95% | 99.3% | met |
| "Look again" on other, unlisted packs: at most 5% | 0 of 75 | met |
| Batch letters wrong on clear print: at most 3% | 1.8% | met |
| Unlisted packs called "Match": none | 0 of 150 | met |
| Same work twice: the same numbers | 0 numbers differ (inner points of 3 packs differ after the fourth decimal) | met |

| Way, on the same pictures | Match | Found at 1% false alerts | Listed called "Not listed" | Wrong "Match" on unlisted | F1 | PR-AUC |
|---|---|---|---|---|---|---|
| Exact code, first picture | 94.0% | 94.0% | 8 | 0 | 0.9691 | 0.94 |
| RapidFuzz, first picture | 89.3% | 98.7% | 15 | 20 | 0.8816 | 0.9594 |
| Our rule, first picture | 94.0% | 98.0% | 2 | 0 | 0.9691 | 0.9458 |
| Our rule, several pictures | 96.0% | 99.3% | 0 | 0 | 0.9796 | 0.9609 |
| Our rule, and the closer look the app asks for | 96.0% | 99.3% | 0 | 0 | 0.9796 | 0.9623 |

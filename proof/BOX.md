# Scan and medicine box

Written by `proof/box.py` from the runs named in `proof/box_runs.json`. Marks: `proof/marks_v10.yaml`. Packs, boxes and bills are drawn by a program, not real ones. Nothing here was measured on a phone.

| Mark | Result | |
|---|---|---|
| Photos of things that are no medicine, learning part, that get an answer: 0. The blind part is still closed | 0 of 200 | met |
| Near look gives the same answer as the full look, 100 made packs | 100 of 100 | met |
| Listed packs called "Not listed", the same packs: 0 | 0 of 50 | met |
| Other packs called "Match", the same packs: 0 | 0 of 50 | met |
| Ingredients shown that are wrong, 120 made packs: at most 1% | 0 of 275 (0.0%); shown are 275 of 275 | met |
| Strengths shown that are wrong, the same packs: at most 1% | 0 of 273 (0.0%) | met |
| Packs falsely called completely read, so that an order could be named wrongly: 0 | 0 of 75 | met |
| Planted dangers missed, 50 made boxes: 0 | 0 of 106 | met |
| False warnings in these boxes: at most 1 in 50 packs | 0 in 390 packs | met |
| Packs of the new list without a warning after the change from October to November: 0 | 0 of 251 | met |
| Lines of made bills read right: at least 90%. No real bill was tried | 213 of 217 (98.2%); 5 lines carry a mark | met |
| Wrong lines without a mark: 0 | 0 | met |
| 200 scans in a row on an emulator that end with "Match" | 200, 200 | met |
| Walks through the app on an emulator without a fault, each part twice | 10 of 10 | met |
| Test jobs green | 22 of 22 | met |
| Faults planted on purpose that a test notices | 71 of 71 | met |

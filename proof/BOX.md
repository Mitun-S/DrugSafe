# Scan and medicine box

Written by `proof/box.py` from the runs named in `proof/box_runs.json`. Marks: `proof/marks_v10.yaml`. Packs, boxes and bills are drawn by a program, not real ones. Nothing here was measured on a phone.

| Mark | Result | |
|---|---|---|
| Photos of things that are no medicine, learning part, that get an answer: 0 | 0 of 200 | met |
| The same for the blind part, opened once, before any repair: 0 | 0 of 300 | met |
| Photos of products with a printed date, mostly food, called "Match" or "Near match", blind part: 0 | 0 of 190 | met |
| Every listed batch, one by one, printed as the list writes it and read without a mistake, called "Not listed": 0 | 0 of 5433 | met |
| Blind set T, 300 new made packs, opened once, before any repair: listed packs called "Not listed": 0 | 1 of 150 | **missed** |
| Blind set T, 300 new made packs, opened once, before any repair: other packs called "Match": 0 | 0 of 150 | met |
| Blind set T, 300 new made packs, opened once, before any repair: "Near match" before the missing fact was asked for: 0 | 0 of 71 | met |
| Blind set T, 300 new made packs, opened once, before any repair: pictures later than 8 seconds without an answer, a question or another way: 0 | 0 | met |
| Blind set T, 300 new made packs, opened once, before any repair: listed packs with "Match", "Near match", no answer within 20 seconds | 145, 2, 2 |  |
| Blind set T, 300 new made packs, opened once, before any repair: other packs with "Not listed", "Near match", no answer within 20 seconds | 81, 69, 0 |  |
| Blind set T, 300 new made packs, opened once, before any repair: an expiry that was read and is wrong | 2 of 293 |  |
| Blind set T, 300 new made packs, opened once, before any repair: the same work again, packs with another result: 0 | 0 of 300 | met |
| Set U, 300 other new packs, opened once, after the first repair: listed packs called "Not listed": 0 | 3 of 150 | **missed** |
| Set U, 300 other new packs, opened once, after the first repair: other packs called "Match": 0 | 0 of 150 | met |
| Set U, 300 other new packs, opened once, after the first repair: "Near match" before the missing fact was asked for: 0 | 0 of 67 | met |
| Set U, 300 other new packs, opened once, after the first repair: pictures later than 8 seconds without an answer, a question or another way: 0 | 0 | met |
| Set U, 300 other new packs, opened once, after the first repair: listed packs with "Match", "Near match", no answer within 20 seconds | 144, 1, 2 |  |
| Set U, 300 other new packs, opened once, after the first repair: other packs with "Not listed", "Near match", no answer within 20 seconds | 82, 66, 2 |  |
| Set U, 300 other new packs, opened once, after the first repair: an expiry that was read and is wrong | 2 of 298 |  |
| Set U, 300 other new packs, opened once, after the first repair: the same work again, packs with another result: 0 | 0 of 300 | met |
| Set V, 300 more new packs, opened once, after the second repair: listed packs called "Not listed": 0 | 0 of 150 | met |
| Set V, 300 more new packs, opened once, after the second repair: other packs called "Match": 0 | 0 of 150 | met |
| Set V, 300 more new packs, opened once, after the second repair: "Near match" before the missing fact was asked for: 0 | 0 of 74 | met |
| Set V, 300 more new packs, opened once, after the second repair: pictures later than 8 seconds without an answer, a question or another way: 0 | 0 | met |
| Set V, 300 more new packs, opened once, after the second repair: listed packs with "Match", "Near match", no answer within 20 seconds | 145, 5, 0 |  |
| Set V, 300 more new packs, opened once, after the second repair: other packs with "Not listed", "Near match", no answer within 20 seconds | 80, 69, 1 |  |
| Set V, 300 more new packs, opened once, after the second repair: an expiry that was read and is wrong | 0 of 298 |  |
| Set V, 300 more new packs, opened once, after the second repair: the same work again, packs with another result: 0 | 0 of 300 | met |
| Photos found under the names of medicines on Wikimedia, nearly all without a readable batch. They show only whether a wrong warning comes, not how well real packs are read: "Match", "Near match", "Not listed", no answer | 0, 0, 0, 263 |  |
| Walk with the camera on an emulator with Android 8.0.0, twice | 2 of 2 | met |
| Walk with the camera on an emulator with Android 11, twice | 2 of 2 | met |
| Walk with the camera on an emulator with Android 16, twice | 2 of 2 | met |
| Near look gives the same answer as the full look, 100 made packs | 100 of 100 | met |
| Listed packs called "Not listed", the same packs: 0 | 0 of 50 | met |
| Other packs called "Match", the same packs: 0 | 0 of 50 | met |
| Near match said before its missing fact was asked for: 0 | 0 of 148 | met |
| Pictures later than 8 seconds without an answer that offer no other way: 0 | 0 of 1500 | met |
| Ingredients shown that are wrong, 120 made packs: at most 1% | 0 of 275 (0.0%); shown are 275 of 275 | met |
| Strengths shown that are wrong, the same packs: at most 1% | 0 of 273 (0.0%) | met |
| Packs falsely called completely read, so that an order could be named wrongly: 0 | 0 of 75 | met |
| Planted dangers missed, 50 made boxes: 0 | 0 of 106 | met |
| False warnings in these boxes: at most 1 in 50 packs | 0 in 390 packs | met |
| Warnings that go away after a scan, a bill line or an edit of the same pack: 0 | 0 in 750 steps | met |
| An order named for a pack with other ingredients: 0 | 0 of 370 | met |
| Pages behind the warnings that are not official: 0 | 0 of 21 | met |
| Packs of the new list without a warning after the change from October to November: 0 | 0 of 251 | met |
| Lines of made bills read right: at least 90%. No real bill was tried | 213 of 217 (98.2%); 5 lines carry a mark | met |
| Wrong lines without a mark: 0 | 0 | met |
| 200 scans in a row on an emulator that end with "Match" | 200, 200 | met |
| Walks through the app on an emulator without a fault, each part twice | 10 of 10 | met |
| Jobs of the live page green: three browsers, three languages, network off | 48 of 48 | met |
| Test jobs green | 23 of 23 | met |
| Faults planted on purpose that a test notices | 85 of 85 | met |

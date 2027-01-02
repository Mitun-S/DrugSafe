# How it works

```mermaid
flowchart LR
  P[Government PDFs] --> T[Two table readers] --> C{Do they agree?}
  C -->|no| H[A person looks] --> S
  C -->|yes| S[Sealed list, Ed25519]
  S --> A[App]
  A -->|moving code| A2[Next phone]
  K[Camera] --> R[Find and read print] --> M[Memory of this pack] --> Q[Closed list and rule]
  A --> Q --> X[Match, Near match, Not listed]
  M --> N[Ingredients and strength]
  X --> BX[Medicine box: eight kinds of warning]
  N --> BX
  L[Photo of a bill] --> BX
  A -->|new list| BX
  RX[Photo of a prescription] -->|person reads each line| PP[Prescription check]
  BX --> PP
  PP --> C2[Card for the pharmacist]
  BX --> W[Do not take, Ask first, Nothing found]
  F[Stock file of a shop] --> B[Recall board] --> D[Set aside, returned, destroyed]
```

The live page is made from the same `brain/` and `reader/` code, compiled to JavaScript. It reads in a worker of the browser and sends nothing. A test compares both on the same 100 packs.

The app and the board share the sealed lists and the same rule. They do not talk to each other: the app has no internet permission.

| Part | Where | What it decides |
|---|---|---|
| Reader | `reader/` | Which letters are printed where. Two networks, 640 dots wide, on the phone's processor |
| Print to fields | `brain/src/main/kotlin/drugsafe/brain/Fields.kt` | Which of the letters are batch, expiry, name and maker |
| Memory | `brain/src/main/kotlin/drugsafe/brain/Live.kt` | What was read of the pack in view. Another pack clears it |
| Rule | `brain/src/main/kotlin/drugsafe/brain/Rule.kt` | The answer. Fixed rules, no network |
| Round | `brain/src/main/kotlin/drugsafe/brain/Round.kt` | Pack after pack. Which pack is a new one, and which was shown before |
| Ingredients | `brain/src/main/kotlin/drugsafe/brain/Contents.kt` | Names and strengths from the composition. An unknown word means "not complete", and then no order is named |
| Medicine box | `brain/src/main/kotlin/drugsafe/brain/Dangers.kt` | The warnings. Each has its official page in `dangers.json` or `bans.json` |
| Prescription | `brain/src/main/kotlin/drugsafe/brain/Paper.kt` | Cuts out the lines, offers names by their first letters, explains short words, compares with the box. Never fills in a name |
| Bill | `brain/src/main/kotlin/drugsafe/brain/Bill.kt` | The lines of a pharmacy bill. Read twice, and a line is marked when the two differ |
| Cards | `brain/src/main/kotlin/drugsafe/brain/Note.kt` | Text for the shop and the pharmacist, only from the pack and the lists |
| Care page | `brain/src/main/resources/care.json` | What to do. The build stops if a line has no official source |
| Live page | `live/` | Nothing of its own. It shows what the shared code decides |
| Board | `cloud/` | Who holds a listed batch, and what became of it. A chained log keeps each step |

## Rules that never bend

1. A batch code alone never gives "Match". Expiry and name or maker must agree too.
2. "Not listed" needs two pictures that agree letter for letter. For one chosen photo, every letter must have been read without doubt. Otherwise the app asks.
3. The server may make a claim weaker, never stronger. A person confirms near matches.
4. A list is used only when its seal is right and it is newer than the one on the phone.
5. No network and no AI model decides an answer. The networks only read letters.

6. An edit in the medicine box never takes a warning away that the camera gave.
7. A banned combination is named only when all ingredients are the same as in the order, none more and none less.

## Why not a shop's camera search or a chatbot

They recognise what a medicine looks like. A failed batch looks the same as a good one. Only the printed batch tells them apart, and only an official list says which one failed.

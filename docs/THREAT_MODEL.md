# Threats

What could go wrong on purpose, what we tried, and what came out. Tried on 31 December 2026. Each protection was also taken out once, to see that a test notices.

| Threat | Tried by | What came out |
|---|---|---|
| Forged, old or cut list | `AttackTest`, `RelayTest`, `test_lists_need_our_seal`, `test_a_month_cannot_be_replaced_even_with_the_right_seal` | refused |
| The app sends data out | the APK job reads the permissions of the finished app | no internet permission |
| Copied file of saved medicines | `KeepTest` | nothing readable; a changed file does not open |
| Harmful link in a square code | `AttackTest`, 3,000 strange codes | stays text, never decides alone |
| Orders hidden in a medicine name | `AttackTest`, `test_words_in_a_file_give_no_orders` | shown as text, no match, nothing in the note |
| Shop pretends to be another, lost key | `test_every_door_is_locked` (every call, 5 wrong keys), `test_a_role_cannot_do_the_work_of_another`, `test_a_key_that_was_switched_off_opens_nothing` | refused; the key itself is stored nowhere |
| Giant or broken request | `test_a_giant_request_is_refused_quickly`, `test_1000_broken_requests`, Schemathesis with three kinds of key | refused, no crash |
| Changed log | `test_the_log_shows_every_change`, `test_the_log_cannot_be_emptied` | **hole found:** one command could empty the whole log. Closed |
| Another website reads the board | `test_every_answer_is_safe_in_a_browser` | not allowed |
| Wrong accusation | `test_notes` | 0 of 100 false notes pass |

## What is left

- Who holds the signing key can sign any list. It is one file, not in this repository.
- Who owns the board's database can take the protection of the log away first and write it anew. Keep the last fingerprint somewhere else.
- The board speaks plain http and listens on its own computer only. It needs https before anyone else uses it.
- A fake pack with a code that is not listed is not found. The app never says that a pack is genuine.
- A phone that never gets a new list knows nothing new.

## Scans

gitleaks (whole history), Semgrep, Bandit, pip-audit, Trivy, Android Lint, a check of every library in the app against known holes, and Schemathesis with three kinds of key run on GitHub: [security.yml](../.github/workflows/security.yml). All are green. What they found, and the one exception with its reason, is in the [lab log](../proof/LAB.md), section 5.4.

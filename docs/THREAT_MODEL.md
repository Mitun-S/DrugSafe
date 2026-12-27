# Threat model

What could go wrong on purpose, and what stops it. Grouped by the STRIDE letters.

| Threat | What stops it | What is left |
|---|---|---|
| **Spoofing.** A false list is passed to a phone | Ed25519 signature checked on the receiving phone | Whoever holds the signing key can sign anything. It is one file, `.keys/ed25519.hex` |
| Someone pretends to be a shop or inspector | Keys of 32 random bytes; only a fingerprint is stored; 20 wrong keys a minute, then a wait | A key that is written down can be used until it is turned off by hand in the database |
| A fake pack carries a copied code | The app says which batch the pack claims, never that it is genuine | Fakes with an unlisted batch are not caught |
| **Tampering.** A list is changed, or an old one is sent to hide new failures | Changed, older and gap lists are refused | A phone that never gets a new list. The app warns after 45 days |
| Server records are changed | Each log line holds the fingerprint of the one before | A person with full database access can rewrite all of it. Keep the last fingerprint elsewhere |
| **Repudiation.** "I never said that" | Each decision is logged with the name of its key | Shared keys hide who it was |
| **Information leak.** Shop stock or photos get out | Sharing is off at first; photos and other stock are never sent; a shop sees only its own cases | The server owner sees shop names and suppliers. It needs https |
| **Denial of service.** Huge files or many requests | 5 MB and 50,000 line limits for stock files, 8 MB for requests, 240 requests a minute for each key | Limits are in memory, for one process. Use a web server in front |
| **Elevation.** A shop acts as an inspector | Job checked on every address; tests for each | None known |
| Harmful text in a list or stock file | Shown as text only, with a strict content policy; formula cells are made harmless in exported files | |

## Scans, 27 December 2026

| Scan | Result |
|---|---|
| Semgrep, 5 rule sets, 87 files | One hit, in a test file that uses fixed table names |
| Bandit, Python | No high findings. Two medium: a table built from fixed column names, and downloads from fixed government addresses. Both are fine |
| `npm audit` | 0 |
| `pip-audit`, packages the server uses | 0 |
| `pip-audit`, tools on the developer's laptop | Pillow 13.0.0 has a crash bug with no fix yet (CVE-2026-137940), in a function we do not call. `mcp` and `wcmatch` come with Semgrep. `pip` itself is old |
| Signing key and common token shapes, whole git history | None found |
| gitleaks, whole git history | No leaks |
| Trivy, the Docker image, high and critical | First run found one fixable fault in `setuptools`. The image no longer holds pip or setuptools. What is left are faults in Debian's own parts with no fix yet |

An outside security test has not been done.

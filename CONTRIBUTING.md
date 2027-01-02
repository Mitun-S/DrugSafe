# Working on DrugSafe-Link

1. Work on a branch. `main` holds only what has passed its tests.
2. Write the mark before the code it judges, in a new file `proof/marks_*.yaml`. Files of old marks are never changed.
3. Check before a commit:

```
python -m pip install -r requirements.txt
python -m pytest -q lists
python proof/box.py readme
```

4. Push. GitHub does the rest:

| Run | What it does |
|---|---|
| `app` | Kotlin tests, the APK, walks on Android emulators |
| `live` | The page in three browsers and three languages, network off |
| `faults` | Plants faults on purpose. Each one must be noticed by a test |
| `things` | Photos of things that are no medicine. None may get an answer |
| `cloud` | The recall board: tests, attacks, load |
| `security` | Semgrep, Bandit, pip-audit, Trivy, Gitleaks, Android Lint |
| `check` | List tests, secrets, and that the numbers in the README come from the runs |

## Rules that never bend

- The app works without internet.
- It never says that a medicine is safe.
- A batch number alone never gives a Match.
- No number is typed by hand, and a missed mark stays in the table.
- No secrets, no shop data and no photos of anybody's own medicines in this repository.

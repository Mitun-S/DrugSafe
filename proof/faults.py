"""Plant one fault at a time. A test must turn red, or the test is too weak.
python proof/faults.py list        names, for the GitHub job
python proof/faults.py <name>      plants it, runs the tests, puts the file back; exit 1 if nobody noticed
"""
import json
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
READER, BRAIN = "reader/src/main/kotlin/drugsafe/reader/", "brain/src/main/kotlin/drugsafe/brain/"
FAULTS = {
    "no-time-limit": ("reader", READER + "Reader.kt", "if (!closed) run.setTerminate(true)", "if (closed) run.setTerminate(true)"),
    "upside-down-ignored": ("reader", READER + "Reader.kt", "if (a.sure >= 0.72f ||", "if (a.sure >= 0f ||"),
    "code-alone-matches": ("brain", BRAIN + "Rule.kt", 'return agree >= if (size(s.row.fold) == "short") 2 else 1', "return agree >= 0"),
    "other-expiry-matches": ("brain", BRAIN + "Rule.kt", "if (s.exp == Date.DIFFERENT) return false", ""),
    "seal-not-checked": ("brain", BRAIN + "Lists.kt", 'if (!sealed(bytes, f.text("sig"), key)) throw BadList("seal")', ""),
    "evidence-added-up": ("brain", BRAIN + "Scan.kt", "ClosedList.fit(it, code) }) } / s.size", "ClosedList.fit(it, code) }) }"),
    "scan-never-ends": ("brain", BRAIN + "Scan.kt", "private val limitMs: Long = LIMIT", "private val limitMs: Long = LIMIT * 3"),
    "votes-by-luck": ("brain", BRAIN + "Scan.kt", "v[1].value * 2 > v[0].value", "v[1].value > v[0].value"),
}

if __name__ == "__main__":
    name = sys.argv[1]
    if name == "list":
        print(json.dumps(list(FAULTS)))
        sys.exit()
    module, file, old, new = FAULTS[name]
    path = ROOT / file
    good = path.read_text(encoding="utf8")
    assert good.count(old) == 1, f"{name}: the line to change is not there once"
    path.write_text(good.replace(old, new), encoding="utf8", newline="\n")
    try:
        run = subprocess.run(["./gradlew", "--no-daemon", "-q", f":{module}:test"], cwd=ROOT, capture_output=True, text=True, timeout=900)
    finally:
        path.write_text(good, encoding="utf8", newline="\n")
    text = run.stdout + run.stderr
    assert "\ne: " not in "\n" + text, "the fault does not even compile:\n" + text[-1500:]
    failed = [x.strip() for x in text.splitlines() if x.rstrip().endswith("FAILED")]
    print(name, "NOTICED by" if run.returncode else "NOT NOTICED", *failed, sep="\n  ")
    sys.exit(0 if run.returncode and failed else 1)

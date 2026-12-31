"""Plant one fault at a time in the server. A test must turn red, or the test is too weak.
python proof/faults_cloud.py [PART OF]     for example 0 3: every third fault, starting with the first"""
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
APP, RULES, DB = "cloud/app.py", "cloud/rules.py", "cloud/db.py"
FAULTS = {
    "supplier-sees-all": (APP, '"s.supplier = %(me)s and m.state = \'confirmed\'"', '"m.state = \'confirmed\'"'),
    "supplier-hears-before-decision": (APP, '"s.supplier = %(me)s and m.state = \'confirmed\'"', '"s.supplier = %(me)s"'),
    "shop-sees-other-shops": (APP, '"s.shop = %(me)s"', '"(s.shop = %(me)s or true)"'),
    "seal-not-checked": (APP, "public_key().verify(raw, bytes.fromhex(sig))", "pass"),
    "shop-reports-return": (APP, 'if (body.step == "aside") != (who["role"] == "shop"):', "if False:"),
    "more-back-than-aside": (APP, "if body.quantity > before:", "if False:"),
    "step-before-decision": (APP, 'if m["state"] != "confirmed":\n                raise Problem(409, "Not confirmed yet", "A person must confirm the batch first.")\n            if old', "if old"),
    "decided-twice": (APP, 'if m["state"] != "review":', "if False:"),
    "near-is-confirmed": (APP, '"confirmed" if answer == "MATCH" else "review"', '"confirmed"'),
    "count-changes-in-recall": (APP, ' and not old["begun"]', ""),
    "keys-not-slowed": (APP, 'limit.wait("wrong " + address, WRONG_KEYS)\n', "pass\n"),
    "board-hears-everyone": (APP, 'org["id"] in (what["shop"], what["supplier"])', "True"),
    "code-alone-matches": (RULES, 'exp != "different" and agree >= 2', "agree >= 0"),
    "other-expiry-matches": (RULES, 'if batch != "one letter" and exp != "different" and agree', 'if batch != "one letter" and agree'),
    "one-letter-is-a-match": (RULES, 'if batch != "one letter" and exp', "if exp"),
    "note-other-batch-passes": (RULES, 'wrong += [f"Not in the database: {x}" for x in sorted(codes(flat) - allowed)]', "pass"),
    "note-accuses": (RULES, r"(fraud\w*|", "("),
    "silent-beside-a-misread-date": (RULES, "or (digit and name and maker)", ""),
    "note-other-month-passes": (RULES, "for x in sorted(dates(flat) - dates(own))", "for x in ()"),
    "one-ingredient-is-enough": (RULES, "len(seen & listed) * 2 >= len(listed)", "len(seen & listed) > 0"),
    "two-letters-ignored": (RULES, "edits(code, r[\"fold\"]) == 2", "False"),
    "readers-wait-with-writers": (APP, "read, building = store.readers(url), ", "read, building = pool, "),
    "writers-wait-in-line": (DB, '    c.execute("insert into log_new', '    c.execute("select pg_advisory_xact_lock(724001)")\n    c.execute("insert into log_new'),
    "lost-key-still-opens": (APP, "key_hash = %s and active", "key_hash = %s"),
    "giant-request-taken": (APP, "if size > MOST:", "if False:"),
    "no-safe-headers": (APP, "*self.HEADERS, ", ""),
    "month-can-be-replaced": (APP, 'if old["sha256"] != digest:', "if False:"),
    "log-can-be-emptied": ("cloud/schema.sql", "before truncate on log for each statement", "after truncate on log for each statement when (false)"),
    "wrong-job-enters": (APP, 'if who["role"] not in allowed:', "if False:"),
    "busy-key-not-slowed": (APP, 'if w := limit.wait(f"key {who[\'id\']}", per_minute):', "if False:"),
    "clock-stands": (RULES, "overdue=bool(due and now > due)", "overdue=False"),
    "log-change-hidden": (DB, 'or r["hash"] != seal(prev, r["at"], r["who"], r["what"], r["body"])', ""),
}

if __name__ == "__main__":
    part, of = (int(x) for x in sys.argv[1:3]) if len(sys.argv) > 2 else (0, 1)
    missed = []
    for name in list(FAULTS)[part::of]:
        file, old, new = FAULTS[name]
        path = ROOT / file
        good = path.read_text(encoding="utf8")
        assert good.count(old) == 1, f"{name}: the text to change is there {good.count(old)} times"
        path.write_text(good.replace(old, new), encoding="utf8", newline="\n")
        try:
            run = subprocess.run([sys.executable, "-m", "pytest", "-q", "cloud"], cwd=ROOT, capture_output=True, text=True, timeout=180)
        finally:
            path.write_text(good, encoding="utf8", newline="\n")
        failed = re.findall(r"^FAILED \S+::(\w+)", run.stdout, re.M)
        print(name, "NOTICED by " + ", ".join(failed) if failed else "NOT NOTICED\n" + run.stdout[-600:], flush=True)
        missed += [] if failed else [name]
    sys.exit(f"not noticed: {missed}" if missed else 0)

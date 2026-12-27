"""Stop a bad month before it is signed. Writes data/check_report.json; exit code 1 means a person must look.

python -m ledger.check            compare with the lists signed last time
python -m ledger.check --approve  a person has read the report and accepts it
"""
import json
import sys
from collections import Counter

from ledger.build import ROOT, entries, iso
from ledger.clean import batches, month
from ledger.fetch import RAW

REPORT, SEEN = ROOT / "data" / "check_report.json", ROOT / "data" / "approved_counts.json"


def main():
    counts, odd = {}, []
    old = json.loads(SEEN.read_text()) if SEEN.exists() else {}
    for f in sorted(RAW.glob("nsq_*.json")):
        rows = json.loads(f.read_text(encoding="utf8"))
        m = iso(f.stem.split("_")[1])
        counts[m] = len(rows)
        if len(rows) >= 20 and old.get(m) != len(rows):  # months a person has already accepted are not asked again
            for name, ok in (("no batch", lambda r: batches(r["str_batch_no"])), ("no readable expiry", lambda r: month(r["dt_expiry_date"]))):
                bad = sum(not ok(r) for r in rows)
                if bad / len(rows) > 0.15:
                    odd.append(f"{m}: {bad} of {len(rows)} rows have {name}")
            late = sum((month(r["dt_manufacturing_date"]) or "") > m for r in rows)
            if late / len(rows) > 0.05:
                odd.append(f"{m}: {late} rows were made after the month that lists them")
        twins = [k for k, n in Counter((r["str_batch_no"], r["str_product_name"], r["str_manufactured_by"], r["str_reported_by_lab_or_state"]) for r in rows).items() if n > 1]
        if len(twins) > max(3, len(rows) * 0.05):
            odd.append(f"{m}: {len(twins)} rows appear twice")
    odd += [f"{m}: had {n} rows when approved, now {counts.get(m, 0)}" for m, n in old.items() if counts.get(m, 0) < n]
    newest = sorted(counts)[-1]
    usual = sorted(counts[m] for m in sorted(counts)[-13:-1])[6]
    if not usual / 3 <= counts[newest] <= usual * 3:
        odd.append(f"{newest}: {counts[newest]} rows, but a usual month has about {usual}")
    REPORT.write_text(json.dumps(dict(newest=newest, months=len(counts), rows=sum(counts.values()), odd=odd), indent=1), newline="\n")
    if "--approve" in sys.argv:
        SEEN.write_text(json.dumps(counts, indent=1), newline="\n")
    print(f"{len(counts)} months, {sum(counts.values())} rows, {len(odd)} things to look at")
    print("\n".join(odd[:12]))
    return bool(odd) and "--approve" not in sys.argv


if __name__ == "__main__":
    sys.exit(main())

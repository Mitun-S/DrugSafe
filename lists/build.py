"""Join every official list into one table, and write the files for the phone. They have no seal yet: only Mitun can seal them.

python -m lists.build        writes data/out/ and prints what a person must look at
python -m lists.seal         checks them, seals them with the key, and puts them into the app
"""
import csv
import hashlib
import json
import sqlite3
from collections import Counter

import yaml

from lists.clean import NO_BATCH, batches, maker, maker_key, month, norm, reason_group, tidy
from lists.fetch import MON, PDFS, RAW
from lists.makers import state
from lists.read_pdf import read

ROOT = RAW.parent.parent
OUT = ROOT / "data" / "out"
COLS = ["id", "batch", "product", "brand", "maker", "mfg", "exp", "reason", "group", "kind", "months", "lab", "state"]
KEEP = 24  # months after expiry that a batch stays on the phone; the whole history stays in data/


def iso(m):
    return f"{m[4:]}-{MON.index(m[:3]) + 1:02d}"


def number(ym):
    return int(ym[:4]) * 12 + int(ym[5:])


def entries():
    """Every listed code with its source: portal first, then PDF rows that both readers agree on, then the urgent lane."""
    for kind in ("nsq", "spurious"):
        for f in sorted(RAW.glob(f"{kind}_*.json")):
            for r in json.loads(f.read_text(encoding="utf8")):
                yield dict(batch=r["str_batch_no"], product=r.get("str_product_name") or r.get("product_name_from_dtl"), brand=r.get("str_brand_name"), maker=r["str_manufactured_by"],
                           mfg=r["dt_manufacturing_date"], exp=r["dt_expiry_date"], reason=r["str_nsq_result"], lab=r["str_reported_by_lab_or_state"], kind="S" if kind == "spurious" else "N",
                           month=iso(f.stem.split("_")[1]), src="portal")
    for name in PDFS:
        m, kind = name.split("_")
        for r in read(RAW / f"{name}.pdf")[0]:
            yield dict(r, brand="", kind="S" if kind == "spurious" else "N", month=iso(m), src="pdf")
    for r in yaml.safe_load((ROOT / "lists" / "urgent.yaml").read_text(encoding="utf8")) or []:
        if len(set(r["checked_by"])) < 2:
            raise SystemExit(f"urgent entry {r['batch']} needs two different people")
        yield dict(r, brand="", kind="U", lab=r["source"], src="urgent")


def merge(rows):
    out, by_code, stats = {}, {}, dict(listed=0, no_batch=0, pdf_only=0, zeros_repaired=0)
    for r in rows:
        codes = batches(r["batch"])
        stats["listed"] += r["src"] == "portal"
        stats["no_batch"] += r["src"] == "portal" and not codes
        for code in codes:
            exp = month(r["exp"]) or ""
            key = (norm(code).lstrip("0"), (maker_key(r["maker"]).split() or [""])[0][:6], exp)
            if r["src"] == "pdf":  # the portal drops leading zeros (0431 becomes 431); the PDF keeps them
                for k in by_code.get(key[0], []):
                    if k[2] == exp and len(norm(code)) > len(norm(out[k]["batch"])):
                        out[k]["batch"] = code
                        stats["zeros_repaired"] += 1
            if key in out:
                old = out[key]
                old["months"] = sorted({*old["months"], r["month"]})
                old["kind"] = "S" if r["kind"] == "S" else old["kind"]
                continue
            if r["src"] == "pdf" and key[0] in by_code:
                continue  # the same code is there already, with another spelling of the maker or the date
            stats["pdf_only"] += r["src"] == "pdf"
            by_code.setdefault(key[0], []).append(key)
            brand = tidy(r["brand"])
            out[key] = dict(id=hashlib.sha256("|".join(key).encode()).hexdigest()[:10], batch=code, product=tidy(r["product"])[:140], brand="" if NO_BATCH.match(norm(brand)) else brand[:60],
                            maker=maker(r["maker"]), mfg=month(r["mfg"]) or "", exp=exp, reason=tidy(r["reason"])[:220], group="fake" if r["kind"] == "S" else reason_group(r["reason"]),
                            kind=r["kind"], months=[r["month"]], lab=tidy(r["lab"])[:60], state=state(r["maker"]))
    return sorted(out.values(), key=lambda r: (r["months"][0], r["id"])), stats


def on_phone(r, newest):
    """Old batches that nobody can still hold in date are left out of the phone's list."""
    return number(r["exp"]) + KEEP >= number(newest) if r["exp"] else number(r["months"][-1]) + 36 >= number(newest)


def look(raw):
    """What is strange in the newest months. A person reads this before sealing."""
    odd, counts = [], {iso(f.stem.split("_")[1]): json.loads(f.read_text(encoding="utf8")) for f in sorted(raw.glob("nsq_*.json"))}
    newest = max(counts)
    usual = sorted(len(counts[m]) for m in sorted(counts)[-13:-1])[6]
    if not usual / 3 <= len(counts[newest]) <= usual * 3:
        odd.append(f"{newest}: {len(counts[newest])} rows, a usual month has about {usual}")
    for m, rows in counts.items():
        if m >= f"{int(newest[:4]) - 1}{newest[4:]}" and rows:
            for name, bad in (("no batch", sum(not batches(r["str_batch_no"]) for r in rows)), ("no readable expiry", sum(not month(r["dt_expiry_date"]) for r in rows)),
                              ("a making date after the list", sum((month(r["dt_manufacturing_date"]) or "") > m for r in rows))):
                if bad > max(2, len(rows) * .1):
                    odd.append(f"{m}: {bad} of {len(rows)} rows have {name}")
            twins = sum(n > 1 for n in Counter((r["str_batch_no"], r["str_product_name"], r["str_manufactured_by"]) for r in rows).values())
            if twins > max(3, len(rows) * .05):
                odd.append(f"{m}: {twins} rows appear twice")
    return odd


def pack(rows, missing, newest, before):
    """The base file, and the small file of the newest month."""
    keep = [r for r in rows if on_phone(r, newest)]
    old = [dict(r, months=[m for m in r["months"] if m < newest]) for r in keep if r["months"][0] < newest]
    new = [r for r in keep if newest in r["months"]]
    for name, m, rs in ((f"base-{before}.json", before, old), (f"update-{newest}.json", newest, new)):
        yield name, json.dumps(dict(v=1, month=m, cols=COLS, missing={m: missing.get(m, [])}, rows=[[r[c] for c in COLS] for r in rs]), ensure_ascii=False, separators=(",", ":")).encode()


def main():
    rows, stats = merge(entries())
    names = {"Orissa": "Odisha", "Chhattishgarh": "Chhattisgarh"}
    missing = {iso(f.stem.split("_")[1]): [names.get(s, s) for s in sorted(tidy(s["initcap"]).title() for s in json.loads(f.read_text(encoding="utf8")))] for f in RAW.glob("pending_*.json")}
    months = sorted({m for r in rows for m in r["months"]})
    OUT.mkdir(parents=True, exist_ok=True)
    for name, raw in pack(rows, missing, months[-1], months[-2]):
        (OUT / name).write_bytes(raw)
        print(name, len(raw), "bytes")
    flat = [[" ".join(r[c]) if c == "months" else r[c] for c in COLS] for r in rows]
    with open(ROOT / "data" / "ledger.csv", "w", encoding="utf8", newline="") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(COLS)
        w.writerows(flat)
    db = ROOT / "data" / "ledger.sqlite"
    db.unlink(missing_ok=True)
    with sqlite3.connect(db) as con:
        con.execute(f"create table ledger ({', '.join(f'[{c}]' for c in COLS)})")  # nosec B608: our own column names
        con.executemany(f"insert into ledger values ({','.join('?' * len(COLS))})", flat)  # nosec B608: only question marks
    stats.update(unique=len(rows), on_phone=sum(on_phone(r, months[-1]) for r in rows), newest=months[-1], spurious=sum(r["kind"] == "S" for r in rows),
                 no_expiry=sum(not r["exp"] for r in rows), reason_other=sum(r["group"] == "other" for r in rows))
    (ROOT / "data" / "ledger_stats.json").write_text(json.dumps(stats, indent=1), newline="\n")
    print(json.dumps(stats))
    print("\n".join(["Look at these before sealing:"] + look(RAW)))


if __name__ == "__main__":
    main()

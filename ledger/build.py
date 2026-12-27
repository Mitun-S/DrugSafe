"""Build the ledger (SQLite), the signed base pack and the signed update for the newest month.

python -m ledger.build            stops when the month check finds something odd
python -m ledger.build --draft    builds anyway, for work on this computer only
"""
import csv
import hashlib
import json
import sqlite3
import sys

import yaml

from ledger.clean import batches, maker, maker_key, month, norm, reason_group, tidy
from ledger.fetch import MON, PDFS, RAW
from ledger.makers import state
from ledger.read_pdf import read
from ledger.sign import public, sign

ROOT = RAW.parent.parent
OUT = ROOT / "web" / "public" / "ledger"
COLS = ["id", "batch", "product", "brand", "maker", "mfg", "exp", "reason", "group", "kind", "months", "lab", "state"]
KEEP = 24  # months after expiry that a batch stays on the phone; the full history is in data/


def iso(m):
    return f"{m[4:]}-{MON.index(m[:3]) + 1:02d}"


def entries():
    """Every listed code with its source: portal first, then PDF rows, then the urgent lane."""
    for kind in ("nsq", "spurious"):
        for f in RAW.glob(f"{kind}_*.json"):
            for r in json.loads(f.read_text(encoding="utf8")):
                yield dict(batch=r["str_batch_no"], product=r.get("str_product_name") or r.get("product_name_from_dtl"),
                           brand=r.get("str_brand_name"), maker=r["str_manufactured_by"], mfg=r["dt_manufacturing_date"],
                           exp=r["dt_expiry_date"], reason=r["str_nsq_result"], lab=r["str_reported_by_lab_or_state"],
                           kind="S" if kind == "spurious" else "N", month=iso(f.stem.split("_")[1]), src="portal")
    for name in PDFS:
        m, kind = name.split("_")
        for r in read(RAW / f"{name}.pdf")[0]:
            yield dict(r, brand="", kind="S" if kind == "spurious" else "N", month=iso(m), src="pdf")
    for r in yaml.safe_load((ROOT / "ledger" / "urgent.yaml").read_text(encoding="utf8")) or []:
        if len(r["checked_by"]) < 2:
            raise SystemExit(f"urgent entry {r['batch']} needs two checkers")
        yield dict(r, brand="", kind="U", lab=r["source"], src="urgent")


def merge(rows):
    out, by_code, stats = {}, {}, dict(listed=0, no_batch=0, pdf_only=0, zeros_repaired=0)
    for r in rows:
        codes = batches(r["batch"])
        stats["listed"] += r["src"] == "portal"
        if not codes:
            stats["no_batch"] += r["src"] == "portal"
            continue
        for code in codes:
            exp = month(r["exp"]) or ""
            key = (norm(code).lstrip("0"), (maker_key(r["maker"]).split() or [""])[0][:6], exp)
            if r["src"] == "pdf":  # the portal drops leading zeros (0431 becomes 431); the PDF keeps them
                for k in by_code.get(key[0], []):
                    v = out[k]
                    if k[2] == exp and len(norm(code)) > len(norm(v["batch"])):
                        v["batch"] = code
                        stats["zeros_repaired"] += 1
            if key in out:
                if r["month"] not in out[key]["months"]:
                    out[key]["months"].append(r["month"])
                if r["kind"] == "S":
                    out[key]["kind"] = "S"
                continue
            if r["src"] == "pdf" and key[0] in by_code:
                continue  # same code already there with a slightly different maker or date spelling
            stats["pdf_only"] += r["src"] == "pdf"
            by_code.setdefault(key[0], []).append(key)
            brand = tidy(r["brand"])
            out[key] = dict(id=hashlib.sha256("|".join(key).encode()).hexdigest()[:10], batch=code,
                            product=tidy(r["product"])[:140], brand="" if brand.upper() in ("NA", "N/A") else brand[:60],
                            maker=maker(r["maker"]), mfg=month(r["mfg"]) or "", exp=exp, reason=tidy(r["reason"])[:220],
                            group="fake" if r["kind"] == "S" else reason_group(r["reason"]), kind=r["kind"],
                            months=[r["month"]], lab=tidy(r["lab"])[:60], state=state(r["maker"]))
    for r in out.values():
        r["months"].sort()
    return sorted(out.values(), key=lambda r: (r["months"][0], r["id"])), stats


def number(ym):
    return int(ym[:4]) * 12 + int(ym[5:])


def on_phone(r, newest):
    """Old batches that nobody can still hold in date are left out of the phone's list."""
    return number(r["exp"]) + KEEP >= number(newest) if r["exp"] else number(r["months"][-1]) + 36 >= number(newest)


def write(name, body):
    raw = json.dumps(body, ensure_ascii=False, separators=(",", ":")).encode()
    (OUT / name).write_bytes(raw)
    return dict(file=name, sha256=hashlib.sha256(raw).hexdigest(), sig=sign(raw), month=body["month"], rows=len(body["rows"]))


def main():
    from ledger.check import main as check
    if check() and "--draft" not in sys.argv:
        raise SystemExit("Not built. Read data/check_report.json, then: python -m ledger.check --approve")
    rows, stats = merge(entries())
    missing = {iso(f.stem.split("_")[1]): sorted(tidy(s["initcap"]).title() for s in json.loads(f.read_text(encoding="utf8")))
               for f in RAW.glob("pending_*.json")}
    missing = {m: [{"Orissa": "Odisha", "Chhattishgarh": "Chhattisgarh"}.get(s, s) for s in v] for m, v in missing.items()}
    newest = max(r["months"][-1] for r in rows)
    before = max(m for r in rows for m in r["months"] if m < newest)
    OUT.mkdir(parents=True, exist_ok=True)
    old, new = [], []
    for r in (r for r in rows if on_phone(r, newest)):
        if r["months"][0] < newest:
            old.append(dict(r, months=[m for m in r["months"] if m < newest]))
        if newest in r["months"]:
            new.append(r)
    pack = lambda m, rs: dict(v=1, month=m, cols=COLS, missing={m: missing.get(m, [])}, rows=[[r[c] for c in COLS] for r in rs])
    files = [write(f"base-{before}.json", pack(before, old)), write(f"update-{newest}.json", pack(newest, new))]
    (OUT / "manifest.json").write_text(json.dumps(dict(v=1, files=files), indent=1), newline="\n")
    (ROOT / "web" / "src" / "core").mkdir(parents=True, exist_ok=True)
    (ROOT / "web" / "src" / "core" / "key.ts").write_text(f"export const PUBLIC_KEY = '{public()}'\n", newline="\n")
    db = ROOT / "data" / "ledger.sqlite"
    db.unlink(missing_ok=True)
    with sqlite3.connect(db) as con:
        con.execute(f"create table ledger ({', '.join(f'[{c}]' for c in COLS)})")
        con.executemany(f"insert into ledger values ({','.join('?' * len(COLS))})",
                        [[",".join(r[c]) if c == "months" else r[c] for c in COLS] for r in rows])
    with open(ROOT / "data" / "ledger.csv", "w", encoding="utf8", newline="") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(COLS)
        w.writerows([[" ".join(r[c]) if c == "months" else r[c] for c in COLS] for r in rows])
    stats.update(unique=len(rows), on_phone=sum(on_phone(r, newest) for r in rows), newest=newest, spurious=sum(r["kind"] == "S" for r in rows),
                 no_expiry=sum(not r["exp"] for r in rows), reason_other=sum(r["group"] == "other" for r in rows))
    (ROOT / "data" / "ledger_stats.json").write_text(json.dumps(stats, indent=1), newline="\n")
    print(json.dumps(stats), [(f["file"], f["rows"], (OUT / f["file"]).stat().st_size) for f in files])


if __name__ == "__main__":
    main()

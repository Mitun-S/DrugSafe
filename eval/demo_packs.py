"""Five demo packs plus one sister pack, in demo/. All are marked as test prints.

python -m eval.demo_packs
"""
import csv
import random

from eval.make_packs import ROOT, draw

rows = {r["batch"]: r for r in csv.DictReader(open(ROOT / "data" / "ledger.csv", encoding="utf8"))}
made_up = lambda brand, product, maker, mfg, exp: dict(brand=brand, product=product, maker=maker, mfg=mfg, exp=exp)
PACKS = [
    ("1_listed_coldrif", rows["SR-13"], "SR-13", False, 3),
    ("2_listed_worn", rows["ZNS-001"], "ZNS-001", True, 11),
    ("3_not_listed", made_up("Demo Cetirizine", "Cetirizine Tablets IP 10 mg", "Example Remedies", "2026-02", "2029-01"), "XCT60217", False, 5),
    ("4_not_listed", made_up("Demo Pantoprazole", "Pantoprazole Gastro-resistant Tablets IP 40 mg", "Example Labs", "2025-12", "2027-11"), "QPN51288", False, 8),
    ("5_not_listed", made_up("Demo ORS", "Oral Rehydration Salts IP", "Example Healthcare", "2026-05", "2028-04"), "JR264417", False, 21),
    ("6_one_character_away", rows["SBT-3483"], "SBT-3488", False, 9),
]
if __name__ == "__main__":
    out = ROOT / "demo"
    out.mkdir(exist_ok=True)
    for name, row, code, worn, seed in PACKS:
        draw(row, code, worn, random.Random(seed)).save(out / f"{name}.jpg", quality=90)
        print(name, code, row["exp"], row["months"] if "months" in row else "")

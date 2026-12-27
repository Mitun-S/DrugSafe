"""A made-up pharmacy stock file with planted listed batches, for tests and the demo.

python -m ledger.demo_shop tune    September and October batches, for setting limits
python -m ledger.demo_shop test    November batches, for the score
"""
import csv
import json
import random
import re
import shutil
import sys

from ledger.build import ROOT

SHORT = [("Tablets", "TAB"), ("Capsules", "CAP"), ("Injection", "INJ"), ("Suspension", "SUSP"), ("Syrup", "SYP"), ("Paracetamol", "PCM"), ("Hydrochloride", "HCL"), ("Sodium", "SOD"), (" and ", "+"), (" & ", "+"), ("IP", ""), ("I.P.", "")]
MON = "Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec".split()
LOOK = {"O": "0", "0": "O", "I": "1", "1": "I", "S": "5", "5": "S", "B": "8", "8": "B"}


def short(name, rng):
    name = re.sub(r"\(.*?\)", "", name)
    if rng.random() < 0.7:
        for a, b in SHORT:
            name = re.sub(re.escape(a), b, name, flags=re.I) if a.strip().isalpha() and len(a) > 3 else name.replace(a, b)
    return re.sub(r"\s+", " ", name).strip()[:rng.choice([24, 32, 45])].upper()


def when(ym, style):
    if not ym:
        return ""
    y, m = ym.split("-")
    return [f"{m}/{y[2:]}", f"{MON[int(m) - 1]}-{y[2:]}", f"{m}/{y}", f"30/{m}/{y}" if m != "02" else f"28/{m}/{y}"][style]


def shuffle_code(code, rng):
    """A code in the same style as a real one, with its digits changed."""
    return re.sub(r"\d", lambda _: str(rng.randint(0, 9)), code)


def main(name):
    months = {"tune": ("2026-09", "2026-10"), "test": ("2026-11",)}[name]
    rows = list(csv.DictReader(open(ROOT / "data" / "ledger.csv", encoding="utf8")))
    rng = random.Random("shop " + name)
    norm = lambda s: re.sub(r"[^A-Z0-9]", "", s.upper()).lstrip("0")
    taken = {norm(r["batch"]) for r in rows}
    fresh = [r for r in rows if r["months"].split()[0] in months and r["exp"] and r["kind"] == "N" and len(norm(r["batch"])) >= 4]
    rng.shuffle(fresh)
    style, lines, truth = rng.randrange(4), [], []

    def add(r, code, kind):
        lines.append([short(r["brand"] or r["product"], rng), code, when(r["exp"], style if rng.random() < 0.9 else rng.randrange(4)), rng.randint(1, 60),
                      f"{rng.uniform(12, 480):.2f}", r["maker"][:rng.choice([5, 10, 18, 30])].upper(), rng.choice(["SRI BALAJI AGENCIES", "KOVAI PHARMA DIST", "ANNAI MEDICALS", "METRO DRUG HOUSE"])])
        truth.append([kind, r["id"] if kind == "listed" else ""])
    for i, r in enumerate(fresh[:24]):
        code = r["batch"]
        if i % 3 == 1:  # typed by hand: a look-alike character
            spots = [j for j, c in enumerate(code) if c.upper() in LOOK]
            if spots:
                j = rng.choice(spots)
                code = code[:j] + LOOK[code[j].upper()] + code[j + 1:]
        elif i % 3 == 2:  # dashes, spaces and leading zeros lost in the billing software
            code = re.sub(r"[-/ ]", "", code).lstrip("0")
        add(r, code, "listed")
    n = 24
    for r in fresh[24:]:  # one character away from a listed batch, same product and maker
        spots = [j for j, c in enumerate(r["batch"]) if c.isdigit()][-3:]
        if not spots or n >= 48:
            continue
        j = rng.choice(spots)
        code = r["batch"][:j] + str((int(r["batch"][j]) + rng.randint(1, 9)) % 10) + r["batch"][j + 1:]
        if norm(code) not in taken:
            add(r, code, "sister")
            n += 1
    pool = [r for r in rows if r["exp"] > "2026-12" and len(norm(r["batch"])) >= 4]
    while len(lines) < 1000:
        r = rng.choice(pool)
        code = shuffle_code(r["batch"], rng)
        if norm(code) not in taken:
            y = int(r["exp"][:4]) + rng.choice([0, 0, 1])
            add(dict(r, exp=f"{y}-{rng.randint(1, 12):02d}"), code, "other")
    order = list(range(1000))
    rng.shuffle(order)
    out = ROOT / "demo" / f"shop_{name}.csv"
    with open(out, "w", encoding="utf8", newline="") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(["Item Name", "Batch No", "Expiry", "Qty", "MRP", "Mfr", "Supplier"])
        w.writerows(lines[i] for i in order)
    if name == "test":  # the app offers this one to try
        (ROOT / "web" / "public" / "demo").mkdir(exist_ok=True)
        shutil.copyfile(out, ROOT / "web" / "public" / "demo" / "shop.csv")
    (ROOT / "eval" / f"shop_{name}_answers.json").write_text(json.dumps([truth[i] for i in order]), newline="\n")
    print(out.name, {k: sum(t[0] == k for t in truth) for k in ("listed", "sister", "other")}, lines[0], lines[1], lines[60])


if __name__ == "__main__":
    main(sys.argv[1])

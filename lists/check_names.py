"""200 rows of the clean names beside the government's own PDF. A person reads them; the computer only counts.

python -m lists.check_names        needs data/raw; writes data/out/names_check.csv
"""
import csv
import json
import random
import re

from lists.build import OUT, RAW
from lists.clean import batches, month, norm, tidy
from lists.names import form, key, salts, strength
from lists.read_pdf import read


def main():
    rng, pairs = random.Random(42), []
    for m in ("APR-2025", "MAY-2025", "JUN-2025"):
        for kind, portal in (("state", "nsq"), ("cdsco", "nsq")):
            pdf = {}
            for r in read(RAW / f"{m}_{kind}.pdf")[0]:
                for b in batches(r["batch"]):
                    pdf.setdefault((norm(b), month(r["exp"])), []).append(r)
            for r in json.loads((RAW / f"{portal}_{m}.json").read_text(encoding="utf8")):
                for b in batches(r["str_batch_no"])[:1]:
                    for p in pdf.get((norm(b), month(r["dt_expiry_date"])), [])[:1]:
                        pairs.append((m, b, p, r))
    rng.shuffle(pairs)
    out = []
    for m, b, p, r in pairs[:200]:
        name = tidy(r.get("str_product_name"))
        printed = tidy(p["product"])
        numbers = set(re.findall(r"\d+(?:\.\d+)?", printed))
        ok = all(n.split(" ")[0] in numbers or n.split(" ")[0] + ".0" in numbers or n.split(" ")[0] + "0" in numbers for n in strength(name).split("; ") if n)
        out.append(dict(month=m, batch=b, pdf_maker=tidy(p["maker"])[:90], one_maker=key(r["str_manufactured_by"]), same_maker=key(p["maker"]) == key(r["str_manufactured_by"]), pdf_product=printed, form=form(name), strength=strength(name), salts=salts(name), numbers_in_pdf=ok, same_form=form(printed) == form(name)))
    with open(OUT / "names_check.csv", "w", encoding="utf8", newline="") as f:
        w = csv.DictWriter(f, list(out[0]), lineterminator="\n")
        w.writeheader()
        w.writerows(out)
    print(len(pairs), "pairs,", len(out), "taken;", {k: sum(r[k] for r in out) for k in ("same_maker", "numbers_in_pdf", "same_form")})


if __name__ == "__main__":
    main()

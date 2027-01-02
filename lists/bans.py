"""Banned combinations for the app, from the words of the orders (data/fdc_review.csv, read from the gazettes by ledger/fdc.py of commit 1e26bc1).

python -m lists.bans        writes brain/src/main/resources/bans.json and prints what was left out

A combination counts only when all its ingredients are named. Strengths and forms that an order names are kept, because then the order is only about these.
"""
import csv
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "brain/src/main/resources/bans.json"
AMOUNT = re.compile(r"(\d+(?:\.\d+)?)\s*(mg|%)\s*(?:w/w)?", re.I)
# Words of an order that name the form. An order for an injection says nothing about a tablet.
FORMS = [("injection", r"\binjection\b"), ("dispersible", r"\bdispersible tablets?\b"), ("eye", r"\beye ointment\b"), ("soap", r"\bsoap(?: noodles)?$"), ("spray", r"\b(?:topical )?spray\b"),
         ("liquid", r"\b(?:oral liquid|syrup)\b"), ("tablet", r"\btablets?\b")]
NOT_A_PART = re.compile(r"\((?:as enteric[^)]*|msm|methylsulphonyl methane|with[^)]*)\)|\b(?:i\.?p|u\.?s\.?p|b\.?p)\b|\beq\.?\s*to\b.*|\bfrom an organic source.*|^combikit of\b|\bper 5\s?ml\b", re.I)
LEFT_OUT = {"SO3432-2024", "SO3434-2024"}  # the gazette text breaks inside the names, so the ingredients are not sure


def read(row):
    text = re.sub(r"\s+", " ", row["text"]).strip()
    body = re.sub(r"\((?:as enteric|with)[^)]*\)", " ", text, flags=re.I); many = None
    tail = re.search(r"\((\d[^)]*\+[^)]*)\)(.*)$", body)  # one list of strengths after the names
    if tail:
        many = [[float(n) for n, _ in AMOUNT.findall(g)] for g in re.findall(r"\(([^)]*)\)", tail.group(0))]
        body = body[:tail.start()] + re.sub(r"\([^)]*\)|[,&]", " ", tail.group(0))
    form = next((name for name, p in FORMS if re.search(p, body, re.I)), None)
    for name, p in FORMS:
        if name == form:
            body = re.sub(p, " ", body, flags=re.I)
    parts, mg = [], []
    for raw in re.split(r"\s*\+\s*(?![)])", re.sub(r"S\(\+\)", "S", body)):
        found = AMOUNT.findall(raw)
        name = re.sub(r"\((Etofylline)\)", "", re.sub(r"^Hydroxyethyltheophylline \(Etofylline\)", "Etofylline", raw.strip()))
        name = re.sub(r"\s+", " ", NOT_A_PART.sub(" ", AMOUNT.sub(" ", name))).strip(" ,.&")
        if name:
            parts.append(name); mg.append(float(found[0][0]) if found else None)
    if many:
        strengths = many
    else:
        strengths = [mg] if all(x is not None for x in mg) else []
    return {"order": row["notice"], "date": row["date"], "text": text, "parts": parts, **({"form": form} if form else {}), **({"strengths": strengths} if strengths else {})}


def main():
    with open(ROOT / "data/fdc_review.csv", encoding="utf-8-sig", newline="") as f:
        rows = list(csv.DictReader(f))
    bans = [read(r) for r in rows if r["kind"] == "banned" and r["id"] not in LEFT_OUT]
    bad = [b for b in bans if len(b["parts"]) < 2 or any(len(s) != len(b["parts"]) for s in b.get("strengths", []))]
    assert not bad, bad
    page = "https://cdsco.gov.in/opencms/opencms/en/Notifications/Gazette-Notifications/"
    OUT.write_text(json.dumps({"source": {"name": "Gazette orders of the Ministry of Health, listed by CDSCO", "url": page}, "bans": bans}, ensure_ascii=False, indent=0) + "\n", encoding="utf8", newline="\n")
    print(len(rows), "entries read,", len(bans), "used. Left out: limited, not banned", sum(r["kind"] != "banned" for r in rows), "; names not sure", sorted(LEFT_OUT))
    return bans


if __name__ == "__main__":
    main()

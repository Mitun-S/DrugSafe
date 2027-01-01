"""Finds photos of real medicine packs on Wikimedia Commons, with licence and author from each file's own page.

python proof/real_fetch.py find D:/folder      lists candidates and small pictures to look through
python proof/real_fetch.py get data/real/SOURCES.csv data/raw/real      fetches the chosen ones in full and checks their fingerprint
"""
import csv
import hashlib
import html
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

API = "https://commons.wikimedia.org/w/api.php"
WHO = {"User-Agent": "MedicinePackPhotoCollector/1.0 (student project, few requests)"}
FREE = re.compile(r"^(CC BY(-SA)? \d|CC0|Public domain|CC BY(-SA)?$|OGL|Attribution|GFDL)", re.I)
CATS = ["Blister packs (pharmaceutical products)", "Drug packaging", "Medicine packaging", "Medicine bottles", "Medication packaging", "Packaging of pharmaceutical drugs", "Pharmaceutical packaging",
        "Drugs in blister packs", "Medicines of India", "Pharmaceutical products of India", "Tablets (pharmacy)", "Expiration dates", "Ampoules", "Vials", "Eye drops", "Medical syrup", "Ointments", "Falsified medicines", "Counterfeit drugs"]
ASKS = ["medicine strip batch expiry", "tablet strip India", "medicine pack India", "blister pack EXP LOT", "medicine box expiry date", "tablets blister back foil", "medicine bottle label batch", "syrup bottle label India", "ointment tube medicine",
        "drug package lot number", "paracetamol blister", "ibuprofen pack", "antibiotic capsules box", "expired medicine", "medicine foil back side", "Arzneimittel Blister", "Tablettenpackung", "médicament boîte", "vaccine vial label lot", "eye drops bottle label", "amoxicillin", "omeprazole capsules blister", "cetirizine", "azithromycin tablets", "metformin tablets"]


def web(url, wait):
    """Opens only https addresses, never a file of this computer."""
    if not url.startswith("https://"):
        raise ValueError(f"not an https address: {url}")
    return urllib.request.urlopen(urllib.request.Request(url, headers=WHO), timeout=wait)  # nosec B310: checked above


def ask(**q):
    """One question at a time, with a pause. When the site says "too many", it is left alone for as long as it asks."""
    for _ in range(4):
        time.sleep(4)
        try:
            with web(API + "?" + urllib.parse.urlencode(q | dict(format="json", formatversion=2, maxlag=5)), 20) as r:
                return json.load(r)
        except urllib.error.HTTPError as e:
            if e.code != 429:
                raise
            time.sleep(min(120, int(e.headers.get("Retry-After") or 30)))
    raise OSError("too many requests")


def plain(s):
    return " ".join(html.unescape(re.sub(r"<[^>]+>", " ", s or "")).split())


def details(**q):
    for p in ask(action="query", prop="imageinfo", iiprop="url|size|extmetadata|sha1|mime", iiurlwidth=420, **q).get("query", {}).get("pages", []):
        i = p.get("imageinfo", [{}])[0]; m = i.get("extmetadata", {}); got = lambda k: plain(m.get(k, {}).get("value"))
        if i.get("mime") in ("image/jpeg", "image/png") and min(i["width"], i["height"]) >= 700 and FREE.match(got("LicenseShortName")):
            yield dict(title=p["title"], page=i["descriptionurl"], file=i["url"], small=i.get("thumburl"), wide=i["width"], tall=i["height"], licence=got("LicenseShortName"), author=got("Artist")[:120], date=got("DateTimeOriginal")[:20], about=got("ImageDescription")[:160], sha1=i["sha1"])


def find(to: Path):
    to.mkdir(parents=True, exist_ok=True); out = to / "found.json"; done = to / "asked.txt"
    all_ = {p["title"]: p for p in json.loads(out.read_text(encoding="utf8"))} if out.exists() else {}
    asked = set(done.read_text(encoding="utf8").splitlines()) if done.exists() else set()
    for via in CATS + ASKS:
        if via in asked:
            continue
        q = dict(generator="categorymembers", gcmtitle="Category:" + via, gcmtype="file", gcmlimit=50) if via in CATS else dict(generator="search", gsrsearch=via + " filetype:bitmap", gsrnamespace=6, gsrlimit=50)
        for p in details(**q):
            all_.setdefault(p["title"], p | dict(via=via))
        asked.add(via); done.write_text("\n".join(asked), encoding="utf8"); out.write_text(json.dumps(list(all_.values()), ensure_ascii=False, indent=1), encoding="utf8")
        print(via, len(all_), flush=True)


def get(table: Path, to: Path):
    to.mkdir(parents=True, exist_ok=True)
    for r in csv.DictReader(table.open(encoding="utf8")):
        f = to / r["name"]
        if not f.exists():
            time.sleep(1)
            with web(r["file"], 60) as a:
                f.write_bytes(a.read())
        if hashlib.sha256(f.read_bytes()).hexdigest() != r["sha256"]:
            sys.exit(f"{r['name']} is not the file that was labelled")


if __name__ == "__main__":
    find(Path(sys.argv[2])) if sys.argv[1] == "find" else get(Path(sys.argv[2]), Path(sys.argv[3]))

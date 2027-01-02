"""Photos found under the names of medicines on Wikimedia Commons, in front of the same live scan as the everyday things. Licence and author of each stand in proof/real_packs.csv.
Nearly all show pills, bottles or the front of a pack, without a readable batch. So they show whether a wrong warning comes, not how well real packs are read.

    python proof/real_packs.py OUT      fetches them, gently, and writes OUT/things.json for ThingsTest (PART=real)
"""
import csv
import json
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

WHO = {"User-Agent": "MedicinePackPhotoCollector/1.0 (student project, few requests)"}
out = Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)
found = []
for n, r in enumerate(csv.DictReader(open(Path(__file__).with_suffix(".csv"), encoding="utf8"))):
    if not r["picture"].startswith(("https://thumb.wikimedia.org/", "https://upload.wikimedia.org/")):
        raise ValueError(r["picture"])
    f = out / f"m_{n:03d}.jpg"
    for wait in (1, 20, 60):
        try:
            if not f.exists():
                time.sleep(1)
                with urllib.request.urlopen(urllib.request.Request(r["picture"], headers=WHO), timeout=40) as a:  # nosec B310 (only these https addresses, checked above)
                    f.write_bytes(a.read())
            found.append(dict(name=f.name, kind="medicine", what=r["page"], part="real", licence=r["licence"], author=r["author"], page=r["page"]))
            break
        except urllib.error.HTTPError as e:
            print(e.code, r["page"], flush=True)
            if e.code != 429:
                break
            time.sleep(wait)
(out / "things.json").write_text(json.dumps(found, indent=0))
print(len(found), "photos")

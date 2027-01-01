"""Photos of things that are no medicine, to see whether the scan keeps quiet. They are fetched on GitHub and never come into the repository.

    python proof/things.py OUT Products-Real.zip

everyday: Open Images V7, validation part. Each photo has its licence and author in the official table, and only CC BY is taken.
product:  ExpDate "Products-Real" (Seker and Ahn 2022, CC BY 4.0): packs with printed dates and lot numbers, mostly food. Its learning part is used to learn,
          its exam part is the blind part. The exam part was opened once before, for reading dates. This is another question.
"""
import csv
import io
import json
import random
import sys
import urllib.request
import zipfile
from pathlib import Path

TABLE = "https://storage.googleapis.com/openimages/2018_04/validation/validation-images-with-rotation.csv"
BOXES = "https://storage.googleapis.com/openimages/v5/validation-annotations-bbox.csv"
PHOTO = "https://open-images-dataset.s3.amazonaws.com/validation/{}.jpg"
WANT = {"/m/0bt_c3": "book", "/m/04dr76w": "bottle", "/m/01n5jq": "poster", "/m/02jnhm": "tin can", "/m/025dyy": "box", "/m/01mqdt": "traffic sign", "/m/050k8": "mobile phone",
        "/m/01m2v": "keyboard", "/m/02522": "monitor", "/m/01knjb": "billboard", "/m/024d2": "calculator", "/m/01jfm_": "number plate", "/m/0qjjc": "remote control", "/m/02d9qx": "whiteboard"}
LEARN, BLIND = 70, 110
PRODUCT_LEARN, PRODUCT_BLIND = 130, 190


def web(url):
    if not url.startswith("https://"):
        raise ValueError(url)
    with urllib.request.urlopen(url, timeout=120) as r:  # nosec B310 (only https, checked above)
        return r.read()


def everyday(out, rnd):
    kinds = {}
    for r in csv.DictReader(io.StringIO(web(BOXES).decode())):
        if r["LabelName"] in WANT and r["IsDepiction"] == "0" and (float(r["XMax"]) - float(r["XMin"])) * (float(r["YMax"]) - float(r["YMin"])) > .15:
            kinds.setdefault(r["ImageID"], WANT[r["LabelName"]])
    table = {r["ImageID"]: r for r in csv.DictReader(io.StringIO(web(TABLE).decode("utf8"))) if r["ImageID"] in kinds and "creativecommons.org/licenses/by/" in r["License"]}
    by = {}
    for i in sorted(table):
        by.setdefault(kinds[i], []).append(i)
    for v in by.values():
        rnd.shuffle(v)
    found = []
    while len(found) < LEARN + BLIND and any(by.values()):  # one of each kind in turn
        for k in sorted(by):
            if by[k] and len(found) < LEARN + BLIND:
                i = by[k].pop()
                try:
                    (out / f"e_{i}.jpg").write_bytes(web(PHOTO.format(i)))
                except OSError:
                    continue
                r = table[i]
                found.append(dict(name=f"e_{i}.jpg", kind="everyday", what=k, licence=r["License"], author=r["Author"], page=r["OriginalLandingURL"]))
    rnd.shuffle(found)
    for n, f in enumerate(found):
        f["part"] = "learn" if n < LEARN else "blind"
    return found


def products(out, rnd, path):
    z = zipfile.ZipFile(path)
    found = []
    for folder, part, n in (("train", "learn", PRODUCT_LEARN), ("evaluation", "blind", PRODUCT_BLIND)):
        names = sorted(x for x in z.namelist() if f"/{folder}/images/" in x and x.lower().endswith((".jpg", ".jpeg", ".png")))
        for x in rnd.sample(names, min(n, len(names))):
            name = f"p_{folder}_{Path(x).name}"
            (out / name).write_bytes(z.read(x))
            found.append(dict(name=name, kind="product", what="product with a date", part=part, licence="CC BY 4.0", author="Seker and Ahn 2022", page="https://felizang.github.io/expdate/"))
    return found


if __name__ == "__main__":
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    rnd = random.Random(42)
    z = zipfile.ZipFile(sys.argv[2])
    print(sorted({"/".join(x.split("/")[:3]) for x in z.namelist()})[:20])
    all_ = everyday(out, rnd) + products(out, rnd, sys.argv[2])
    (out / "things.json").write_text(json.dumps(all_, indent=0))
    print({(a["kind"], a["part"]): sum(1 for b in all_ if (b["kind"], b["part"]) == (a["kind"], a["part"])) for a in all_})

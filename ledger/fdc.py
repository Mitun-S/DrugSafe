"""Official ban notices for medicine combinations (Drugs and Cosmetics Act, Section 26A).

python -m ledger.fdc fetch    save the notices CDSCO lists on its FDC page
python -m ledger.fdc          read them into data/fdc_review.csv and the signed web/public/data/fdc.json

The consolidated list up to 2021 is saved but not used: it mixes bans in force with withdrawn ones and court cases.
"""
import csv
import hashlib
import html
import json
import re
import sys
import time
import urllib.parse

from ledger.build import ROOT
from ledger.fetch import get
from ledger.sign import sign

RAW = ROOT / "data" / "raw" / "fdc"
PAGE = "https://cdsco.gov.in/opencms/opencms/en/Drugs/FDC/"
WANT = {"2026_16": "List of 16 FDCs banned", "2024_156": "List of Prohibited FDC drugs 156", "2024_2": "List of 02 Restricted FDC",
        "2023_14": "List of Prohibited FDC drugs 14", "2024_1": "Prohibited FDC S(+) Etodolac", "all_2021": "LIST OF DRUGS PROHIBITED FOR MANUFACTURE AND SALE"}


def fetch():
    RAW.mkdir(parents=True, exist_ok=True)
    page = get(PAGE).decode("utf8", "replace")
    for row in re.findall(r"<tr.*?</tr>", page, flags=re.S):
        title = re.sub(r"\s+", " ", html.unescape(re.sub("<[^>]+>", " ", row)))
        name = next((n for n, start in WANT.items() if start in title), None)
        link = re.search(r"(/opencms/[^'\" >]*download_file_division\.jsp\?num_id=[\w=%]+)", row)
        if not name or not link or (RAW / f"{name}.pdf").exists():
            continue
        src = re.search(rb"src='([^']+)'", get("https://cdsco.gov.in" + link[1]))
        raw = get("https://cdsco.gov.in" + urllib.parse.quote(src[1].decode()))
        if raw[:4] != b"%PDF":
            raise SystemExit(f"{name}: the site did not send a PDF")
        (RAW / f"{name}.pdf").write_bytes(raw)
        print(name, len(raw), hashlib.sha256(raw).hexdigest()[:12])
        time.sleep(1)


# notice files that are used, how many entries each must hold, and what the notice does
USE = {"2023_14": (14, "banned"), "2024_156": (156, "banned"), "2024_2": (2, "restricted"), "2024_1": (1, "banned"), "2026_16": (16, "banned")}
# the 2024 PDF prints a stray space inside the first word of some entries: "Cetir izine", but not in "Aloe vera"
SPLIT = re.compile(r"^(?!Silver|Sodium)([A-Z][a-z]{2,5}) (?!(?:acid|vera|oil|biloba)\b)([a-z]{3,})")

def entries(name):
    import pdfplumber
    out = []
    with pdfplumber.open(RAW / f"{name}.pdf") as pdf:
        for page in pdf.pages:
            for table in page.extract_tables():
                for row in table:
                    no, text, notice = [re.sub(r"\s+", " ", c or "").strip() for c in (row + ["", "", ""])[:3]]
                    if "Drugs Name" in text:
                        continue
                    if re.fullmatch(r"\d+\.?", no):
                        out.append([int(no.strip(".")), text, notice])
                    elif out and (text or notice):  # a row that runs over to the next page
                        out[-1][1] += " " + text
                        out[-1][2] += " " + notice
    return out


def main():
    rows = []
    for name, (expected, kind) in USE.items():
        found = entries(name)
        if [n for n, _, _ in found] != list(range(1, expected + 1)):
            raise SystemExit(f"{name}: {len(found)} entries read, {expected} expected. Stopped.")
        for n, text, notice in found:
            so = re.search(r"S\.?\s*O\.?\s*(\d+)\s*\(E\)", notice)
            day = re.search(r"(\d\d)\.(\d\d)\.(20\d\d)", notice)
            if not so or not day:
                raise SystemExit(f"{name} {n}: notice number or date not read: {notice}")
            text = SPLIT.sub(r"\1\2", text).strip(" ,")
            rows.append(dict(id=f"SO{so[1]}-{day[3]}", text=text, notice=f"S.O. {so[1]}(E)", date=f"{day[3]}-{day[2]}-{day[1]}", kind=kind))
    if len({r["id"] for r in rows}) != len(rows):
        raise SystemExit("the same notice number was read twice")
    with open(ROOT / "data" / "fdc_review.csv", "w", encoding="utf-8-sig", newline="") as f:
        w = csv.DictWriter(f, ["id", "date", "kind", "notice", "text"], lineterminator="\n")
        w.writeheader()
        w.writerows(rows)
    files = {n: hashlib.sha256((RAW / f"{n}.pdf").read_bytes()).hexdigest() for n in USE}
    raw = json.dumps(dict(v=1, source=PAGE, files=files, rows=rows), ensure_ascii=False, separators=(",", ":")).encode()
    out = ROOT / "web" / "public" / "data"
    (out / "fdc.json").write_bytes(raw)
    (out / "fdc.sig").write_text(sign(raw), newline="\n")
    print(len(rows), "combinations,", len(raw), "bytes")


if __name__ == "__main__":
    fetch() if sys.argv[1:] == ["fetch"] else main()

"""Download the official lists into data/raw. Skips files already there.

python -m lists.fetch            all months from JAN-2019 to the newest
"""
import datetime as dt
import json
import re
import sys
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

RAW = Path(__file__).resolve().parent.parent / "data" / "raw"
PORTAL = "https://cdscoonline.gov.in/CDSCO/"
PDF = ("https://cdsco.gov.in/opencms/opencms/system/modules/CDSCO.WEB/elements/"
       "download_file_division.jsp?num_id=")
PDFS = {
    "JUN-2025_state": "MTI5MjY=", "JUN-2025_cdsco": "MTI5Mjc=", "JUN-2025_spurious": "MTI5NTk=",
    "MAY-2025_state": "MTI4NDY=", "MAY-2025_cdsco": "MTI4NDc=", "MAY-2025_spurious": "MTI4NDU=",
    "APR-2025_state": "MTI3Mzk=", "APR-2025_cdsco": "MTI3Mzg=",
}
MON = "JAN FEB MAR APR MAY JUN JUL AUG SEP OCT NOV DEC".split()


def get(url):
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    return urllib.request.urlopen(req, timeout=90).read()  # nosec B310: only the https addresses in this file


def decode(raw):
    """The portal mixes UTF-8 and Windows text, and sometimes wraps JSON in a string."""
    try:
        text = raw.decode("utf-8")
    except UnicodeDecodeError:
        text = raw.decode("cp1252", "replace")
    out = json.loads(text, strict=False)
    return json.loads(out, strict=False) if isinstance(out, str) else out


def months(start=(2019, 1), today=None):
    today = today or dt.date.today()
    y, m = start
    while (y, m) < (today.year, today.month):
        yield f"{MON[m - 1]}-{y}"
        y, m = (y, m + 1) if m < 12 else (y + 1, 1)


def job(item):
    name, url, is_json = item
    path = RAW / name
    if path.exists():
        return f"have {name}"
    try:
        raw = get(url)
        if is_json:
            raw = json.dumps(decode(raw).get("aaData", []), ensure_ascii=False).encode()
        elif not raw.startswith(b"%PDF"):  # the link opens a page that frames the PDF
            src = re.search(rb"src='([^']+\.pdf)'", raw, re.I)
            if src:
                raw = get("https://cdsco.gov.in" + urllib.parse.quote(src[1].decode()))
        if not is_json and not raw.startswith(b"%PDF"):
            return f"FAILED {name}: not a PDF"
        path.write_bytes(raw)
        return f"got {name} {len(raw)}"
    except Exception as e:
        return f"FAILED {name}: {e}"


def main():
    RAW.mkdir(parents=True, exist_ok=True)
    jobs = []
    for m in months():
        # source=All on purpose: the portal's State filter leaves rows out
        q = urllib.parse.urlencode({"month": m, "source": "All"})
        jobs += [(f"nsq_{m}.json", f"{PORTAL}filteredNsqDrugTable?{q}&tab=nsq", True),
                 (f"spurious_{m}.json", f"{PORTAL}filteredSpuriousDrugTable?{q}&tab=spurious", True)]
        if int(m[4:]) >= 2025:  # the portal tracks which states reported only from 2025
            jobs.append((f"pending_{m}.json", f"{PORTAL}statesPendingSubmission?month={m}", True))
    jobs += [(f"{k}.pdf", PDF + v, False) for k, v in PDFS.items()]
    with ThreadPoolExecutor(3) as ex:
        done = list(ex.map(job, jobs))
    bad = [d for d in done if d.startswith("FAILED")]
    print(f"{len(done) - len(bad)} of {len(done)} files ready")
    print("\n".join(bad))
    return bool(bad)


if __name__ == "__main__":
    sys.exit(main())

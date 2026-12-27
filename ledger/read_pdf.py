"""Read a CDSCO alert PDF into rows. Rows that fail a check are returned apart, never dropped."""
import re

import pdfplumber

from ledger.clean import batches, month, tidy

NSQ = ["product", "batch", "mfg", "exp", "maker", "reason", "lab"]


def read(path):
    rows = []
    with pdfplumber.open(path) as pdf:
        for no, page in enumerate(pdf.pages, 1):
            for table in page.extract_tables():
                for cells in table:
                    cells = [c for c in cells if c is not None]
                    if not cells:
                        continue
                    if re.match(r"^\s*\d+\s*\.?\s*$", cells[0]) and len(cells) >= 8:
                        rows.append(dict(zip(NSQ, cells[1:8]), page=no, serial=int(re.sub(r"\D", "", cells[0]))))
                    elif rows and not cells[0].strip() and len(cells) == 8 and any(c.strip() for c in cells):
                        for k, c in zip(NSQ, cells[1:8]):  # row carried over a page break
                            if c.strip():
                                rows[-1][k] += "\n" + c
    good, check = [], []
    for r in rows:
        ok = tidy(r["product"]) and batches(r["batch"]) and month(r["exp"])
        (good if ok else check).append(r)
    return good, check


def gaps(rows):
    """Serial numbers the reader did not see."""
    seen = {r["serial"] for r in rows}
    return [n for n in range(1, max(seen, default=0) + 1) if n not in seen]

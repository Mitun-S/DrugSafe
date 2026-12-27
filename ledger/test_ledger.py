import hashlib
import json
from pathlib import Path

import pytest
from nacl.exceptions import BadSignatureError
from nacl.signing import VerifyKey

from ledger.build import merge
from ledger.clean import batches, maker, month, reason_group

ROOT = Path(__file__).resolve().parent.parent
LISTS = ROOT / "web" / "public" / "ledger"


@pytest.mark.parametrize("cell,want", [
    ("NOT MENTIONED", []), ("Not applicable", []), ("-", []), ("AB12,", ["AB12"]), ("KA/017, KA/018", ["KA/017", "KA/018"]),
    ("BBT240\n427A", ["BBT240427A"]), ("B.No. SR-13", ["SR-13"]), ("NM123", ["NM123"])])
def test_batches(cell, want):
    assert batches(cell) == want


@pytest.mark.parametrize("cell,want", [
    ("Apr-27", "2027-04"), ("Apr-2027", "2027-04"), ("04/2027", "2027-04"), ("30/04/2027", "2027-04"),
    ("05-2027", "2027-05"), ("13/2027", None), ("Use before 24 Months", None), (None, None)])
def test_month(cell, want):
    assert month(cell) == want


def test_maker_drops_address():
    assert maker("M/s. Akme Biotec, Plot No. 24, Sector-5") == "Akme Biotec"


def test_reason():
    assert reason_group("Adulterated") == "contaminated"
    assert reason_group("Assay of Dextrose") == "wrong_strength"


def test_merge_keeps_repeats_and_zeros():
    r = dict(batch="431", product="P", brand="", maker="Acme", mfg="", exp="Apr-2027", reason="Assay", lab="", kind="N", month="2026-01", src="portal")
    rows, stats = merge([r, dict(r, month="2026-02"), dict(r, batch="0431", src="pdf")])
    assert len(rows) == 1 and rows[0]["months"] == ["2026-01", "2026-02"] and rows[0]["batch"] == "0431"


def test_pass_marks_unchanged():
    want = (ROOT / "eval" / "FROZEN.sha256").read_text().split()[0]
    assert hashlib.sha256((ROOT / "eval" / "gates.yaml").read_bytes()).hexdigest() == want


def test_every_list_is_signed():
    key = VerifyKey(bytes.fromhex((ROOT / "web/src/core/key.ts").read_text().split("'")[1]))
    for f in json.loads((LISTS / "manifest.json").read_text())["files"]:
        raw = (LISTS / f["file"]).read_bytes()
        key.verify(raw, bytes.fromhex(f["sig"]))
        with pytest.raises(BadSignatureError):
            key.verify(raw[:-1] + b" ", bytes.fromhex(f["sig"]))

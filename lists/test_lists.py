"""Lists: cells, joining, sealing. Keys here are thrown away after each test."""
import json

import pytest
from nacl.encoding import HexEncoder
from nacl.exceptions import BadSignatureError
from nacl.signing import SigningKey

from lists.build import merge, on_phone
from lists.clean import batches, maker, month, reason_group
from lists.makers import key, state
from lists.read_pdf import agree, rows
from lists.names import folded, form, key, makers, salts, strength, whole
from lists.seal import APP, check, public, seal


@pytest.mark.parametrize("cell,want", [("NOT MENTIONED", []), ("Not applicable", []), ("-", []), ("AB12,", ["AB12"]), ("KA/017, KA/018", ["KA/017", "KA/018"]), ("BBT240\n427A", ["BBT240427A"]),
                                       ("B.No. SR-13", ["SR-13"]), ("NM123", ["NM123"])])
def test_batches(cell, want):
    assert batches(cell) == want


@pytest.mark.parametrize("cell,want", [("Apr-27", "2027-04"), ("Apr-2027", "2027-04"), ("04/2027", "2027-04"), ("30/04/2027", "2027-04"), ("05-2027", "2027-05"), ("13/2027", None),
                                       ("Use before 24 Months", None), (None, None)])
def test_month(cell, want):
    assert month(cell) == want


def test_names_and_reasons():
    assert maker("M/s. Akme Biotec, Plot No. 24, Sector-5") == "Akme Biotec"
    assert key("M/s. Zee Laboratories Ltd, Paonta") == key("ZEE LABORATORIES LIMITED") != key("Zen Labs")
    assert reason_group("Adulterated") == "contaminated" and reason_group("Assay of Dextrose") == "wrong_strength"


@pytest.mark.parametrize("address,want", [("M/s X, Delhi Rohtak Road, Bahadurgarh, Haryana", "Haryana"), ("Y Labs, Baddi, Dist. Solan (H.P.)", "Himachal Pradesh"), ("Trichy, 620007", "Tamil Nadu"),
                                          ("Foshan city, China.", "Outside India"), ("Poonia Brothers Pvt Ltd", "")])
def test_state(address, want):
    assert state(address) == want


def test_a_row_over_a_page_break_is_joined():
    got = rows([(1, [["1.", "Para", "AB\n1", "01/2025", "12/2026", "Acme", "Assay", "CDL"]]), (2, [["", "cetamol", "", "", "", "", "", ""]])])
    assert len(got) == 1 and got[0]["product"] == "Para\ncetamol"


def test_a_name_that_runs_into_the_batch_cell():
    a = dict(product="Norfloxacin Tablets\nI.P.400mg,", batch="0004", exp="Jul-26")
    assert agree(a, dict(product="Norfloxacin Tablets", batch="0004 \nI.P.400mg,", exp="Jul-26"))
    assert not agree(a, dict(product="Norfloxacin Tablets", batch="0005 \nI.P.400mg,", exp="Jul-26"))  # another batch
    assert not agree(a, dict(product="Norfloxacin Tablets", batch="0004 \nI.P.400mg,", exp="Jun-26"))  # another date
    assert not agree(a, dict(product="Norfloxacin Tablets\nI.P.400mg,", batch="0004A", exp="Jul-26"))  # a letter more, unexplained
    assert not agree(dict(product="Norfloxacin Tablets", batch="0004 \nI.P.400mg,", exp="Jul-26"), a)  # the unclean cell is never taken


def test_merge_keeps_repeats_and_zeros():
    r = dict(batch="431", product="P", brand="", maker="Acme", mfg="", exp="Apr-2027", reason="Assay", lab="", kind="N", month="2026-01", src="portal")
    got, _ = merge([r, dict(r, month="2026-02"), dict(r, batch="0431", src="pdf")])
    assert len(got) == 1 and got[0]["months"] == ["2026-01", "2026-02"] and got[0]["batch"] == "0431"
    assert on_phone(got[0], "2029-04") and not on_phone(got[0], "2029-05")


def test_the_lists_in_the_app_carry_our_seal():
    assert check(APP, public()) >= "2026-11"


@pytest.fixture
def made(tmp_path):
    signer = SigningKey.generate()
    out, app = tmp_path / "out", tmp_path / "app"
    out.mkdir()
    for name, m in (("base-2026-10", "2026-10"), ("update-2026-11", "2026-11")):
        (out / f"{name}.json").write_text(json.dumps(dict(v=1, month=m, cols=["id"], rows=[["a"]])))
    pub = signer.verify_key.encode(HexEncoder).decode()
    seal(out, app, signer, pub)
    return signer, pub, out, app


BAD = {
    "one letter changed": lambda a, m, s: (a / "base-2026-10.json").write_bytes((a / "base-2026-10.json").read_bytes().replace(b'"a"', b'"b"')),
    "cut short": lambda a, m, s: (a / "base-2026-10.json").write_bytes((a / "base-2026-10.json").read_bytes()[:-1]),
    "one space more": lambda a, m, s: (a / "base-2026-10.json").write_bytes((a / "base-2026-10.json").read_bytes() + b" "),
    "empty": lambda a, m, s: (a / "base-2026-10.json").write_bytes(b""),
    "missing": lambda a, m, s: (a / "base-2026-10.json").unlink(),
    "files exchanged": lambda a, m, s: (a / "base-2026-10.json").write_bytes((a / "update-2026-11.json").read_bytes()),
    "seal of the other file": lambda a, m, s: m["files"][0].update(sig=m["files"][1]["sig"]),
    "seal by another key": lambda a, m, s: m["files"][0].update(sig=SigningKey.generate().sign((a / "base-2026-10.json").read_bytes()).signature.hex()),
    "seal of zeros": lambda a, m, s: m["files"][0].update(sig="00" * 64),
    "seal cut short": lambda a, m, s: m["files"][0].update(sig=m["files"][0]["sig"][:-2]),
    "no letters in the seal": lambda a, m, s: m["files"][0].update(sig=""),
    "month in the manifest changed": lambda a, m, s: m["files"][1].update(month="2027-11"),
}


@pytest.mark.parametrize("how", BAD)
def test_bad_files_are_refused(made, how):
    signer, pub, _, app = made
    check(app, pub)
    m = json.loads((app / "manifest.json").read_text())
    BAD[how](app, m, signer)
    (app / "manifest.json").write_text(json.dumps(m))
    with pytest.raises((BadSignatureError, ValueError, FileNotFoundError, TypeError)):
        check(app, pub)


def test_older_lists_and_other_keys_are_refused(made, tmp_path):
    signer, pub, out, app = made
    with pytest.raises(SystemExit, match="not the key"):
        seal(out, app, SigningKey.generate(), pub)
    (out / "update-2026-11.json").unlink()
    with pytest.raises(SystemExit, match="newer list"):
        seal(out, app, signer, pub)


def test_makers_get_one_spelling_and_names_stay_apart():
    same = [("Astonea Labs Pvt. Ltd", "ASTONEA LABORATORIES LIMITED"), ("Medisky Pharmacetuicals", "Medisky Pharmaceuticals Pvt.Ltd"), ("Ridley Life Science", "Ridley Lifesciences"), ("Laborate Pharmaceuticals India Ltd. # 31", "Laborate pharmaceuticals India Ltd")]
    apart = [("Medicure Pharma", "Medicare Pharma"), ("Medley Pharmaceuticals", "Medline Pharmaceuticals"), ("JM Laboratories", "JMM Laboratories"), ("Alpa Pharma", "Alpa Pharmaceuticals"), ("Unit Labs", "United Labs")]
    assert all(key(a) == key(b) for a, b in same)
    assert all(key(a) != key(b) and folded(key(a)) != folded(key(b)) for a, b in apart)


def test_one_doubled_letter_needs_the_same_state():
    rows = [dict(maker="Stallion Laboratories", state="Gujarat"), dict(maker="Stallion Laboratories", state="Gujarat"), dict(maker="Stalion Laboratories", state="Gujarat"), dict(maker="Stalion Labs", state="Kerala")]
    assert makers(rows[:3])["Stalion Laboratories"] == "Stallion Laboratories"
    assert makers([rows[0], rows[3]])["Stalion Labs"] == "Stalion Labs"


def test_strength_form_and_salts():
    assert strength("Paracetamol Tablets IP 500mg.") == "500 mg" and strength("Levosulpiride 2.50 mg/ 5ml") == "2.5 mg in 5 ml" and strength("Batch 500") == ""
    assert strength("Calcium and Vitamin D3 (500 mg +250 iu)") == "500 mg; 250 IU"
    assert form("Tab. Atenolol") == "tablet" and form("Aceclofenac Tablets for suspension") == "tablet" and form("Cotton wool") == ""
    assert salts("Ambroxol HCl Syrup IP") == salts("Ambroxol Hydrochloride Syrup I.P.") and "d3" in salts("Vitamin D3 Tablets")


def test_broken_words_are_joined_and_two_words_stay_two():
    names = ["sulphamethoxazole"] * 3 + ["sulp hamethoxazole and trimethoprim", "vitamin c", "vitamin c", "folic acid"]
    assert whole(names)[3] == "sulphamethoxazole and trimethoprim" and whole(names)[4:] == names[4:]

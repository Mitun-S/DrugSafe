"""The seal. Only the person with the key can run this: python -m lists.seal

It shows what changed, refuses an older list, seals the files of data/out with Ed25519, checks the seal again with the public key of the app, and copies them into the app.
"""
import hashlib
import json
import os
import re
import sys
from pathlib import Path

from nacl.encoding import HexEncoder
from nacl.exceptions import BadSignatureError
from nacl.signing import SigningKey, VerifyKey

ROOT = Path(__file__).resolve().parent.parent
OUT, APP, KEY = ROOT / "data" / "out", ROOT / "app" / "src" / "main" / "assets" / "lists", ROOT / ".keys" / "ed25519.hex"


def public():
    """The public key that is built into the app."""
    return re.search(r'PUBLIC_KEY = "([0-9a-f]{64})"', (ROOT / "brain/src/main/kotlin/drugsafe/brain/Lists.kt").read_text(encoding="utf8"))[1]


def check(folder, key):
    """Raises when one file is changed, missing, or sealed with another key. Returns the newest month."""
    files = json.loads((folder / "manifest.json").read_text())["files"]
    for f in files:
        raw = (folder / f["file"]).read_bytes()
        VerifyKey(key, HexEncoder).verify(raw, bytes.fromhex(f["sig"]))
        if hashlib.sha256(raw).hexdigest() != f["sha256"] or json.loads(raw)["month"] != f["month"]:
            raise BadSignatureError(f["file"])
    return max(f["month"] for f in files)


def seal(out, app, signer, key):
    files = []
    for p in sorted(out.glob("*-????-??.json")):
        raw = p.read_bytes()
        body = json.loads(raw)
        files.append(dict(file=p.name, sha256=hashlib.sha256(raw).hexdigest(), sig=signer.sign(raw).signature.hex(), month=body["month"], rows=len(body["rows"])))
    if not files:
        raise SystemExit("Nothing to seal. First: python -m lists.build")
    if signer.verify_key.encode(HexEncoder).decode() != key:
        raise SystemExit("This is not the key of the app. Nothing was sealed.")
    if (app / "manifest.json").exists() and max(f["month"] for f in files) < check(app, key):
        raise SystemExit("The app already has a newer list. Nothing was sealed.")
    (out / "manifest.json").write_text(json.dumps(dict(v=1, files=files), indent=1), newline="\n")
    check(out, key)
    app.mkdir(parents=True, exist_ok=True)
    for old in app.glob("*-????-??.json"):
        old.unlink()
    for f in [x["file"] for x in files] + ["manifest.json"]:
        (app / f).write_bytes((out / f).read_bytes())
    return files


def rows(folder):
    got = {}
    for p in sorted(folder.glob("*-????-??.json")):
        j = json.loads(p.read_bytes())
        got.update({r[0]: dict(zip(j["cols"], r)) for r in j["rows"]})
    return got


def main():
    old, new = rows(APP), rows(OUT)
    changed = [k for k in old.keys() & new.keys() if any(old[k][c] != new[k][c] for c in ("batch", "exp", "product", "maker"))]
    print(f"{len(new)} batches. New: {len(new.keys() - old.keys())}. Gone: {len(old.keys() - new.keys())}. Changed: {len(changed)}.")
    for k in list(new.keys() - old.keys())[:5] + changed[:5]:
        print("  ", new[k]["batch"], "|", new[k]["product"][:50], "|", new[k]["exp"], "" if k not in old else f"| was {old[k]['batch']} {old[k]['exp']}")
    if "--yes" not in sys.argv and input("Seal these lists? Type yes: ").strip().lower() != "yes":
        raise SystemExit("Nothing was sealed.")
    raw = os.environ.get("DRUGSAFE_KEY") or KEY.read_text()
    for f in seal(OUT, APP, SigningKey(raw.strip(), HexEncoder), public()):
        print("sealed", f["file"], f["rows"], "rows")


if __name__ == "__main__":
    main()

"""Ed25519 signing. The private key stays in .keys (never committed) or in DRUGSAFE_KEY."""
import os
from pathlib import Path

from nacl.encoding import HexEncoder
from nacl.signing import SigningKey

FILE = Path(__file__).resolve().parent.parent / ".keys" / "ed25519.hex"


def key():
    if os.environ.get("DRUGSAFE_KEY"):
        return SigningKey(os.environ["DRUGSAFE_KEY"], HexEncoder)
    if not FILE.exists():
        FILE.parent.mkdir(exist_ok=True)
        FILE.write_text(SigningKey.generate().encode(HexEncoder).decode())
    return SigningKey(FILE.read_text().strip(), HexEncoder)


def sign(data: bytes) -> str:
    return key().sign(data).signature.hex()


def public() -> str:
    return key().verify_key.encode(HexEncoder).decode()

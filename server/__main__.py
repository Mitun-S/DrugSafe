"""python -m server                 start on this laptop only, http://localhost:8000
python -m server --demo          the same, with made-up shops, in its own database
python -m server key NAME ROLE [PLACE]     make a key. ROLE: shop, inspector or lists
"""
import json
import logging
import os
import sys
from datetime import timedelta

from alembic import command
from alembic.config import Config

from server import services
from server.db import ROOT, URL, Database, Entry, Finding, Shop

DEMO_KEYS = ROOT / ".keys/demo_keys.txt"


def prepare(url: str = URL) -> Database:
    """Bring the tables up to date and load the signed lists the app carries."""
    c = Config()
    c.set_main_option("script_location", str(ROOT / "server/migrations"))
    c.attributes["url"] = url
    command.upgrade(c, "head")
    db, lists = Database(url), ROOT / "web/public/ledger"
    with db.write.begin() as s:
        for f in json.loads((lists / "manifest.json").read_text())["files"]:
            services.ingest(s, (lists / f["file"]).read_bytes(), f["sig"], "server")
    return db


SHOPS = [("Annai Medicals", "Coimbatore"), ("Sri Murugan Pharmacy", "Pollachi"), ("City Care Medicals", "Tiruppur"), ("Lakshmi Medical Hall", "Erode"), ("Govt PHC store, Sulur", "Coimbatore")]


def demo(db: Database) -> None:
    """Five made-up shops at different points of a recall. Every one is marked as made up."""
    from server.api import FindingIn
    with db.write.begin() as s:
        if s.query(Shop).count():
            return
        rows = s.query(Entry).where(Entry.exp >= "2027-01", Entry.batch != "").order_by(Entry.id).limit(400).all()
        rows = [r for r in rows if "2026-11" in r.months and len(r.batch) in range(5, 14) and r.batch.isalnum()][:9]
        t, keys = services.now(), []
        plan = [(0, 0, 5, ""), (0, 1, 30, "a"), (0, 2, 60, "atb"), (1, 0, 26, ""), (1, 3, 40, "at"), (2, 0, 80, "a"), (2, 4, 3, "a"), (3, 5, 70, "at"), (3, 6, 12, "?"), (4, 7, 9, "?"), (4, 0, 50, "atb"), (4, 8, 2, "")]
        shops = []
        for name, place in SHOPS:
            shop, key = services.add_key(s, name, "shop", place, made_up=True)
            shops.append(shop)
            keys.append(f"shop       {name}: {key}")
        for name, role in (("Drugs Inspector (demo)", "inspector"), ("List loader (demo)", "lists")):
            keys.append(f"{role:10} {name}: {services.add_key(s, name, role, made_up=True)[1]}")
        for i, (who, r, ago, did) in enumerate(plan):
            row, found = rows[r], t - timedelta(hours=ago)
            at = lambda k, h: dict([(k, found + timedelta(hours=min(h, ago)))]) if k[0] in did else {}
            services.take(s, shops[who], [FindingIn(client_id=f"demo{i}", row_id=row.id, batch=row.batch.replace("0", "8", 1) if did == "?" else row.batch, exp="" if did == "?" else row.exp, answer="NEAR" if did == "?" else "MATCH", found_at=found,
                                                    held=(i * 7) % 40 + 4, supplier=("Kovai Pharma Dist", "Metro Drug House")[i % 2], steps={**at("aside", 6), **at("told", 9), **at("back", 48)})])
        DEMO_KEYS.parent.mkdir(exist_ok=True)
        DEMO_KEYS.write_text("Made-up shops, for the demo database only.\n" + "\n".join(keys) + "\n", encoding="utf8", newline="\n")


def main(args):
    logging.basicConfig(level=logging.INFO, format="%(message)s")
    logging.getLogger("alembic").setLevel(logging.WARNING)
    if args[:1] == ["key"] and len(args) in (3, 4) and args[2] in ("shop", "inspector", "lists"):
        with prepare().write.begin() as s:
            print("Shown once, not stored:", services.add_key(s, args[1], args[2], *args[3:])[1])
        return
    if args not in ([], ["--demo"]):
        raise SystemExit(__doc__)
    import uvicorn

    from server.api import make_app
    db = prepare(f"sqlite:///{(ROOT / 'data/server.sqlite.demo').as_posix()}" if args else URL)
    if args:
        demo(db)
        print(f"Demo keys are in {DEMO_KEYS.relative_to(ROOT)}")
    print("App: http://localhost:8000   Board: http://localhost:8000/board", flush=True)
    uvicorn.run(make_app(db), host=os.environ.get("DS_HOST", "127.0.0.1"), port=int(os.environ.get("DS_PORT", 8000)), access_log=False, log_level="warning", server_header=False)


if __name__ == "__main__":
    main(sys.argv[1:])

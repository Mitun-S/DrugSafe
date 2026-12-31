"""python -m cloud init                     tables and sealed lists
python -m cloud key NAME ROLE [PLACE]    a new key, shown once
python -m cloud demo                     made-up shops around real listed batches; keys go to .keys/cloud_demo.json
python -m cloud serve                    http://127.0.0.1:8080"""
import json
import random
import sys

from cloud import app as server
from cloud import db as store
from cloud import rules

LISTS = server.ROOT / "app/src/main/assets/lists"


def init(pool) -> None:
    for f in json.loads((LISTS / "manifest.json").read_text(encoding="utf8"))["files"]:
        with pool.connection() as c:
            print(server.ingest(c, (LISTS / f["file"]).read_bytes(), f["sig"], "server"))


def demo(pool) -> None:
    """The batches are on the official list. Who holds them, and how many, is made up."""
    init(pool)
    where = server.ROOT / ".keys/cloud_demo.json"
    where.parent.mkdir(exist_ok=True)  # a fresh copy has no such folder
    who = [("Marudham Medicals", "shop", "Pollachi"), ("Kovai Care Pharmacy", "shop", "Coimbatore"), ("Nila Medicals", "shop", "Palani"), ("Annai Distributors", "supplier", "Erode"), ("Metro Pharma Agency", "supplier", "Salem"), ("District inspector", "inspector", "Coimbatore")]
    with pool.connection() as c:
        if c.execute("select 1 from org where made_up limit 1").fetchone():
            return print("the made-up shops are there already, keys in", where)
        keys = {n: server.add_org(c, n, r, p, made_up=True) for n, r, p in who}
        rows = c.execute("select * from alert where exp >= '2026-12' and brand <> '' and length(batch) between 5 and 12 and '2026-11' = any(months) order by id").fetchall()
    where.write_text(json.dumps(keys, indent=1), encoding="utf8")
    r = random.Random(42)
    picks = r.sample(rows, 6)
    from fastapi.testclient import TestClient
    with TestClient(server.make_app()) as t:
        for i, shop in enumerate(n for n, role, _ in who if role == "shop"):
            lines = ["Item Name,Batch No,Expiry,Qty,Mfr,Supplier", f"Coldrif Syrup,SR-13,04/2027,{r.randint(8, 40)},Sresan Pharmaceutical,Annai Distributors"]
            for x in picks[i:i + 3]:
                lines.append(",".join(f'"{v}"' for v in (x["brand"], x["batch"], f"{x['exp'][5:]}/{x['exp'][:4]}", r.randint(5, 60), x["maker"], r.choice(who[3:5])[0])))
            x = picks[(i + 4) % 6]
            code = x["batch"][:-1] + ("7" if x["batch"][-1] != "7" else "3")
            lines.append(",".join(f'"{v}"' for v in (x["brand"], code, f"{x['exp'][5:]}/{x['exp'][:4]}", r.randint(5, 60), x["maker"], "Metro Pharma Agency")))
            a = t.post("/api/stock/upload", content="\n".join(lines).encode(), headers={"X-Key": keys[shop], "content-type": "text/csv"})
            print(shop, a.status_code, a.json())
    print("keys in", where)


def main(args: list[str]) -> None:
    if args[:1] == ["serve"]:
        from granian import Granian
        from granian.constants import Interfaces
        Granian("cloud.app:serve", factory=True, interface=Interfaces.ASGI, address="127.0.0.1", port=8080, workers=1).serve()
    elif args[:1] in (["init"], ["demo"]):
        with store.connect(size=4) as pool:
            (init if args[0] == "init" else demo)(pool)
    elif args[:1] == ["key"] and len(args) in (3, 4) and args[2] in ("shop", "supplier", "inspector", "lists"):
        with store.connect(size=4) as pool, pool.connection() as c:
            print(server.add_org(c, args[1], args[2], *args[3:]))
    else:
        raise SystemExit(__doc__)


if __name__ == "__main__":
    main(sys.argv[1:])

"""200 people at once, each with an own key, against a running server. python -m cloud.load URL SECONDS
Each waits about a second between two requests, as a person or a phone would. Prints one line of JSON; exit 1 when a mark is missed."""
import asyncio
import json
import random
import sys
import time
from pathlib import Path

import httpx

from cloud import app as server
from cloud import db as store

USERS, P95_MS = 200, 200


def people(pool) -> list[tuple[str, str]]:
    with pool.connection() as c:
        tag = f"{time.time_ns():x}"
        roles = ["shop"] * 160 + ["supplier"] * 30 + ["inspector"] * 10
        return [(r, server.add_org(c, f"load {tag} {i}", r, made_up=True)) for i, r in enumerate(roles[:USERS])]


async def person(client, i: int, role: str, key: str, end: float, seen: list, bad: list, listed: list[dict]):
    r = random.Random(42 + i)
    await asyncio.sleep(r.random())
    mine = []

    async def ask(what, method, path, **k):
        t = time.perf_counter()
        try:
            a = await client.request(method, "/api" + path, headers={"X-Key": key} | k.pop("headers", {}), **k)
            seen.append((what, (time.perf_counter() - t) * 1000))
            if a.status_code != 200:
                bad.append((what, a.status_code, a.text[:120]))
            return a.json()
        except httpx.HTTPError as e:
            bad.append((what, type(e).__name__, ""))
            return {}
    while time.perf_counter() < end:
        x = r.random()
        if role == "shop" and x < .25:
            rows = r.sample(listed, 3)
            lines = ["Item Name,Batch No,Expiry,Qty,Mfr,Supplier"] + [f'"{a["brand"] or a["product"]}",{a["batch"]},{a["exp"][5:]}/{a["exp"][:4]},{r.randint(1, 50)},"{a["maker"]}",load' for a in rows] + [f"Tonic {n},QX{n}Z{i},05/2028,9,None,load" for n in range(300)]
            await ask("stock file, 303 lines", "POST", "/stock/upload", content="\n".join(lines).encode(), headers={"content-type": "text/csv"})
            mine = [m for m in (await ask("matches", "GET", "/matches?state=confirmed&limit=50")).get("items", []) if not m["steps"]]
        elif role == "shop" and mine and x < .5:
            m = mine.pop()
            await ask("step", "POST", f"/matches/{m['alert']}/{m['stock']}/step", json=dict(step="aside", quantity=1))
        elif x < .8:
            await ask("matches", "GET", f"/matches?state={r.choice(['review', 'confirmed'])}&limit=50")
        else:
            await ask("recall", "GET", "/recall")
        await asyncio.sleep(r.uniform(.5, 1.5))


def busy() -> dict[str, float]:
    """Seconds of computing so far, for each server process and all of PostgreSQL. Only on Linux."""
    out = {}
    for d in Path("/proc").glob("[0-9]*"):
        try:
            name, rest = (d / "stat").read_text().split("(", 1)[1].rsplit(")", 1)
            name += (d / "cmdline").read_text().replace("\0", " ")
            used = sum(int(x) for x in rest.split()[11:13]) / 100
        except (OSError, IndexError, ValueError):
            continue
        if ("granian" in name or "multiprocessing" in name) and "sh" != name[:2] or "postgres" in name:
            key = "postgres" if "postgres" in name else f"server {d.name}"
            out[key] = out.get(key, 0) + used
    return out


async def main(url: str, seconds: int) -> int:
    with store.connect(size=4) as pool:
        who = people(pool)
        with pool.connection() as c:
            listed = c.execute("select brand, product, batch, exp, maker from alert where exp <> '' and batch !~ '[,\"]' and maker !~ '\"' and brand !~ '\"' and product !~ '\"' order by id limit 2000").fetchall()
        seen, bad = [], []
        async with httpx.AsyncClient(base_url=url, timeout=10, limits=httpx.Limits(max_connections=USERS, max_keepalive_connections=USERS)) as client:
            for _ in range(5):
                await client.get("/api/health")
            t, at_start = time.perf_counter(), busy()
            await asyncio.gather(*(person(client, i, r, k, t + seconds, seen, bad, listed) for i, (r, k) in enumerate(who)))
            took = time.perf_counter() - t
            load = {k: f"{(v - at_start.get(k, 0)) / took:.0%}" for k, v in busy().items()}
        with pool.connection() as c:
            whole = store.check_log(c)
    at = lambda xs, q: round(sorted(xs)[min(len(xs) - 1, int(len(xs) * q))], 1)
    kinds = {k: [ms for w, ms in seen if w == k] for k in sorted({w for w, _ in seen})}
    out = dict(users=USERS, seconds=round(took), requests=len(seen), per_second=round(len(seen) / took), p50_ms=at([x for _, x in seen], .5), p95_ms=at([x for _, x in seen], .95), p99_ms=at([x for _, x in seen], .99), errors=len(bad),
               log_whole=whole["ok"], log_lines=whole["lines"], busy=load, p95_by_kind={k: at(v, .95) for k, v in kinds.items()})
    print(json.dumps(out))
    print(*bad[:5], sep="\n")
    return 0 if out["p95_ms"] < P95_MS and not bad and whole["ok"] else 1


if __name__ == "__main__":
    sys.exit(asyncio.run(main(sys.argv[1], int(sys.argv[2]))))

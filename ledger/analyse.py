"""Numbers for the Radar page, counted from the whole ledger.  python -m ledger.analyse"""
import json
import statistics as st
from collections import Counter, defaultdict

from ledger.build import ROOT, entries, iso, merge, number
from ledger.clean import maker, tidy
from ledger.fetch import RAW
from ledger.makers import key, state, unknown

OUT = ROOT / "web" / "public" / "data" / "radar.json"


def bins(values, edges):
    """Counts between edges; the first and last bin are open."""
    out = [0] * (len(edges) + 1)
    for v in values:
        out[sum(v >= e for e in edges)] += 1
    return out


def main():
    src = list(entries())
    rows, _ = merge(src)
    newest = max(r["months"][-1] for r in rows)
    listed = Counter(m for r in rows for m in r["months"])
    names, places, seen, why = defaultdict(Counter), defaultdict(Counter), defaultdict(set), defaultdict(Counter)
    by_id = {}
    for e in src:  # every spelling of a maker, to show the most common one
        if not unknown(e["maker"]):
            k = key(e["maker"])
            names[k][maker(e["maker"])] += 1
            places[k][state(e["maker"])] += 1
            by_id[maker(e["maker"])] = k
    for r in rows:
        k = by_id.get(r["maker"])
        if k and r["kind"] == "N":
            seen[k].add(r["id"])
            why[k][r["group"]] += 1
    first = defaultdict(set)
    for r in rows:
        k = by_id.get(r["maker"])
        if k:
            first[k].update(r["months"])
    recent = [r for r in rows if r["months"][0] > f"{int(newest[:4]) - 2}{newest[4:]}"]  # last 24 months
    lag = [number(r["months"][0]) - number(r["mfg"]) for r in recent if r["mfg"] and number(r["months"][0]) >= number(r["mfg"])]
    left = [number(r["exp"]) - number(r["months"][0]) for r in recent if r["exp"]]
    top = sorted(seen, key=lambda k: (-len(seen[k]), k))[:40]
    missing = {}
    for f in RAW.glob("pending_*.json"):
        missing[iso(f.stem.split("_")[1])] = sorted(tidy(s["initcap"]).title() for s in json.loads(f.read_text(encoding="utf8")))
    last12 = sorted(missing)[-12:]
    out = dict(
        newest=newest, oldest=min(listed), entries=sum(listed.values()), batches=len(rows), makers=len(names),
        in_date=sum(bool(r["exp"]) and r["exp"] > newest for r in rows),
        months=[[m, listed[m]] for m in sorted(listed)],
        reasons=dict(all=Counter(r["group"] for r in recent).most_common(), newest=Counter(r["group"] for r in rows if newest in r["months"]).most_common()),
        states=Counter(r["state"] or "Not known" for r in recent).most_common(),
        lag=dict(edges=[3, 6, 12, 18, 24], counts=bins(lag, [3, 6, 12, 18, 24]), median=st.median(lag), n=len(lag)),
        left=dict(edges=[0, 6, 12, 18, 24], counts=bins(left, [0, 6, 12, 18, 24]), median=st.median(left), n=len(left)),
        repeat=dict(two_plus=sum(len(v) > 1 for v in seen.values()), all=len(seen),
                    top=[dict(name=names[k].most_common(1)[0][0], state=places[k].most_common(1)[0][0], batches=len(seen[k]), months=len(first[k]), why=why[k].most_common(3)) for k in top]),
        missing=dict(months=last12, states=[[s, [int(s in missing[m]) for m in last12]] for s in sorted({s for m in last12 for s in missing[m]})]),
    )
    out["missing"]["states"].sort(key=lambda x: (-sum(x[1]), x[0]))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(out, ensure_ascii=False, separators=(",", ":")), encoding="utf8", newline="\n")
    assert sum(out["reasons"]["all"][i][1] for i in range(len(out["reasons"]["all"]))) == len(recent) == sum(n for _, n in out["states"])
    print({k: out[k] for k in ("newest", "oldest", "entries", "batches", "makers", "in_date", "lag", "left")}, out["reasons"]["newest"][:4], out["states"][:6], out["repeat"]["two_plus"], out["repeat"]["all"], [(t["name"], t["batches"]) for t in out["repeat"]["top"][:4]], out["missing"]["states"][:3], OUT.stat().st_size)


if __name__ == "__main__":
    main()

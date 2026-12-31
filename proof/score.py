"""Turns the facts of set S into numbers. No number is typed by hand.

    python proof/score.py folder [name]      reads folder/**/facts*.jsonl, prints a table, returns the numbers

Five ways to answer the same question, on the same pictures (table for problem FH-2):
exact   the batch read in the first picture is looked up letter for letter
fuzzy   the closest batch and medicine name on the list by RapidFuzz
one     DrugSafe's closed list and rule, first picture only
many    the scan as the app does it, several pictures
look    the same, and then what the app asks for is shown closer
"""
import json
import math
import re
import sys
from pathlib import Path

from rapidfuzz import fuzz, process

sys.path.insert(0, str(Path(__file__).resolve().parent))
from set_s import plain, rows  # noqa: E402

WAYS = ("exact", "fuzzy", "one", "many", "look")


def far(a, b):
    p = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        c = [i]
        for j, y in enumerate(b, 1):
            c.append(min(p[j] + 1, c[-1] + 1, p[j - 1] + (x != y)))
        p = c
    return p[-1]


def span(k, n):
    """95% range of a share (Wilson)."""
    if not n:
        return [0, 1]
    z, s = 1.96, k / n
    m, d = (s + z * z / 2 / n) / (1 + z * z / n), z * math.sqrt(s * (1 - s) / n + z * z / 4 / n / n) / (1 + z * z / n)
    return [round(max(0, m - d), 3), round(min(1, m + d), 3)]


def rivals(facts):
    """The two simple ways. They get the same print from the same reader."""
    known = rows()
    by = {}
    for r in known:
        by.setdefault(plain(r["batch"]), []).append(r["id"])
    codes, names = [plain(r["batch"]) for r in known], [" ".join(re.findall(r"[a-z]{3,}", (r["product"] + " " + r["brand"]).lower())) for r in known]
    for f in facts:
        hit = [i for c in f["read"] for i in by.get(plain(c), [])]
        f["exact"] = dict(answer="MATCH" if hit else "NOT_LISTED" if f["read"] else "TELL", id=f["id"] if f["id"] in hit else hit[0] if hit else None, points=1 if hit else 0)
        best, text = (0, None), f["text"].lower()
        for c in f["read"]:
            for _, s, i in process.extract(plain(c), codes, scorer=fuzz.ratio, limit=25):
                t = .7 * s + .3 * fuzz.token_set_ratio(names[i], text)
                best = max(best, (t, known[i]["id"]))
        f["fuzzy"] = dict(answer="MATCH" if best[0] >= 90 else "NOT_LISTED" if f["read"] else "TELL", id=best[1], points=best[0])


def numbers(facts, way):
    g = {k: [f for f in facts if f["kind"] == k] for k in ("listed", "neighbour", "other")}
    a = lambda f: f[way]["answer"]
    right = lambda f: f[way].get("id") == f["id"]
    n, un = len(g["listed"]), g["neighbour"] + g["other"]
    hit = sum(a(f) == "MATCH" and right(f) for f in g["listed"])
    wrong = sum(a(f) == "MATCH" for f in un) + sum(a(f) == "MATCH" and not right(f) for f in g["listed"])
    hidden = sum(a(f) == "NOT_LISTED" for f in g["listed"])
    p, r = hit / max(1, hit + wrong), hit / n
    quiet = sum(a(f) != "MATCH" for f in un)
    p0, r0 = quiet / max(1, quiet + n - hit), quiet / len(un)
    f1 = lambda p, r: 2 * p * r / max(1e-9, p + r)
    # 1% false alerts: the points that at most 1% of the other, unlisted packs reach
    alert = lambda f: f[way]["points"] if a(f) in ("MATCH", "NEAR") or way in ("exact", "fuzzy") else -99
    o = sorted((alert(f) for f in g["other"]), reverse=True)
    limit = o[int(len(o) * .01)]
    found = sum(alert(f) > limit and right(f) for f in g["listed"])
    order = sorted([(alert(f), f["kind"] == "listed" and right(f)) for f in facts], key=lambda x: (-x[0], x[1]))
    tp = area = 0
    for i, (_, ok) in enumerate(order, 1):
        tp += ok
        area += ok * tp / i
    ms = sorted(f[way].get("ms", 0) for f in facts)
    return dict(
        packs=len(facts), listed=n, match=hit, match_share=round(r, 4), match_range=span(hit, n), precision=round(p, 4), f1=round(f1(p, r), 4), macro_f1=round((f1(p, r) + f1(p0, r0)) / 2, 4), pr_auc=round(area / n, 4),
        found_at_1_percent_false_alerts=round(found / n, 4), found_range=span(found, n),
        listed_called_not_listed=hidden, listed_called_not_listed_share=round(hidden / n, 4), listed_called_not_listed_range=span(hidden, n),
        listed_near=sum(a(f) == "NEAR" for f in g["listed"]), listed_no_answer=sum(a(f) in ("TELL", "UNREAD") for f in g["listed"]),
        other=len(g["other"]), other_match=sum(a(f) == "MATCH" for f in g["other"]), other_look_again=sum(a(f) == "NEAR" for f in g["other"]), other_look_again_share=round(sum(a(f) == "NEAR" for f in g["other"]) / len(g["other"]), 4),
        other_not_listed=sum(a(f) == "NOT_LISTED" for f in g["other"]),
        neighbour=len(g["neighbour"]), neighbour_match=sum(a(f) == "MATCH" for f in g["neighbour"]), neighbour_near=sum(a(f) == "NEAR" for f in g["neighbour"]),
        simulated_ms_median=ms[len(ms) // 2])


def live(facts):
    """All packs held up one after the other in one live scan. A wrong "not listed" beside another pack is counted as pictures."""
    f = [x for x in facts if "live" in x]
    if not f:
        return {}
    kinds = {k: {} for k in ("listed", "neighbour", "other")}
    for x in f:
        kinds[x["kind"]][x["live"]["answer"]] = kinds[x["kind"]].get(x["live"]["answer"], 0) + 1
    ms = sorted(x["live"]["first_ms"] for x in f if x["live"]["first_ms"] >= 0)
    return dict(live_packs=len(f), live_answers=kinds, live_listed_ever_not_listed=sum("NOT_LISTED >" in x["live"]["changes"] + " >" and x["kind"] == "listed" for x in f),
                live_pictures_not_listed_beside_other=sum(x["live"]["stale"] for x in f if "NOT_LISTED of another" in x["live"]["changes"]), live_expiry_right=sum(x["live"]["exp"] == x["exp"] for x in f), live_simulated_ms_median=ms[len(ms) // 2])


def reader(facts):
    out = {}
    for name, worn in (("clear", False), ("worn", True)):
        w = n = 0
        for f in facts:
            if f["worn"] == worn:
                t = plain(f["batch"])
                w, n = w + min([len(t)] + [far(plain(c), t) for c in f["read"]]), n + len(t)
        out[f"batch_letters_wrong_{name}"], out[f"batch_letters_{name}"] = w, n
        out[f"batch_letters_wrong_{name}_share"] = round(w / max(1, n), 4)
    both = sum(any(plain(c) == plain(f["batch"]) for c in f["read"]) and f["read_exp"] == f["exp"] for f in facts)
    out["batch_and_expiry_in_first_picture"] = both
    out["batch_and_expiry_in_first_picture_share"] = round(both / len(facts), 4)
    return out


def score(folder):
    facts = [json.loads(x) for p in sorted(Path(folder).glob("**/facts*.jsonl")) for x in p.read_text(encoding="utf8").splitlines()]
    facts.sort(key=lambda f: f["n"])
    assert len({f["n"] for f in facts}) == len(facts), "a pack was counted twice"
    rivals(facts)
    return facts, dict(reader=reader(facts), **{w: numbers(facts, w) for w in WAYS})


if __name__ == "__main__":
    facts, s = score(sys.argv[1])
    print(json.dumps(live(facts)))
    print(json.dumps(s["reader"]))
    keys = ["match_share", "found_at_1_percent_false_alerts", "listed_called_not_listed", "listed_near", "listed_no_answer", "precision", "f1", "pr_auc", "other_match", "other_look_again", "neighbour_match", "neighbour_near", "simulated_ms_median"]
    print("way".ljust(7), *[k[:22].rjust(23) for k in keys])
    for w in WAYS:
        print(w.ljust(7), *[str(s[w][k]).rjust(23) for k in keys])
    if len(sys.argv) > 2:
        for f in facts:
            if (f["kind"] == "listed" and f["look"]["answer"] != "MATCH") or (f["kind"] != "listed" and f["look"]["answer"] in ("MATCH", "NEAR")):
                print(f["n"], f["kind"], "worn" if f["worn"] else "", "split" if f["split"] else "", f["way"], f["batch"], f["exp"], "| read", f["read"], f["read_exp"], "| many", f["many"]["answer"], f["many"].get("hint"), "| look", f["look"]["answer"], f["look"].get("hint"), f["look"].get("ask"), f["look"].get("batch"), f["look"].get("exp"))

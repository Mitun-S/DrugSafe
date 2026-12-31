"""Stage 2.3: points for the matching rule, learned by Splink 4 from the lists, and a fair race against simpler ways.

    python -m proof.match make      packs from real rows with simulated reading errors; Splink learns; RapidFuzz and exact are scored
    gradlew :brain:test --tests "*MatchTest"      the app's own rule answers the same packs
    python -m proof.match show      the table

Splink is never told which pairs belong together. Weights: rows up to June 2026. Limits: July and August. Test: September to November. Seed 42.
"""
import csv
import json
import logging
import math
import random
import sys
from collections import Counter

from lists.build import OUT, ROOT
from lists.names import clean

WORK = OUT / "match"
LOOKS = {"O": "0", "0": "O8", "I": "1", "1": "I7L", "L": "1", "S": "5", "5": "S6", "B": "8", "8": "B3", "Z": "2", "2": "Z", "G": "6", "6": "G5", "3": "8", "7": "1"}
COMMON = set("tablet tablets capsule capsules injection syrup suspension solution oral sodium hydrochloride acid with and for the usp prolonged release gastro resistant dispersible film coated drops cream ointment gel powder "
             "infusion phosphate sulphate maleate citrate water sterile limited private pharma pharmaceutical pharmaceuticals healthcare laboratory laboratories labs lifesciences lifescience life sciences health care drugs drug industries industry india biotech "
             "under investigation mentioned not applicable company products product remedies remedy medicines manufacturer manufactured".split())
TURN = str.maketrans("OQDILSBZG", "000115826")


def bare(s):
    s = "".join(c for c in s.upper() if c.isascii() and c.isalnum())
    return s.lstrip("0") or s[-1:]


def fold(s):
    return bare(bare(s).translate(TURN))


def words(s):
    return sorted({w for w in "".join(c if c.isalpha() else " " for c in s.lower()).split() if len(w) >= 4 and w not in COMMON})


def misread(rng, s, rate):
    out = ""
    for c in s:
        r = rng.random()
        if rng.random() > rate:
            out += c
        elif r < .65 and c.upper() in LOOKS:
            out += rng.choice(LOOKS[c.upper()])
        else:
            out += rng.choice("ABCDEFGHJKLMNPRSTUVWXYZ0123456789") if r < .85 else "" if r < .95 else c + rng.choice("1I0")
    return out


def pack(rng, r, code, how):
    rate = 1 / 300 if how == "typed" else .03 if rng.random() < .7 else .08
    exp = "" if rng.random() < .1 else r["exp"]
    if exp and rng.random() < (.01 if how == "typed" else .05):
        i = rng.choice([3, 5, 6])
        exp = exp[:i] + rng.choice("0123456789") + exp[i + 1:]
    text = (misread(rng, r["maker"], rate) if rng.random() < .7 else "") + " " + (misread(rng, r["product"] + " " + r["brand"], rate) if rng.random() < .85 else "")
    return dict(batch=misread(rng, code, rate), exp=exp, text=text)


def sister(rng, r, taken):
    """A code the same maker could have used: one letter near the end is another one, and it is on no list."""
    spots = [i for i, c in enumerate(r["batch"]) if c.isascii() and c.isalnum()][-3:]
    for _ in range(20 if spots else 0):
        i = rng.choice(spots)
        code = r["batch"][:i] + rng.choice("0123456789" if r["batch"][i].isdigit() else "ACEFHJKMNPRTUVWXY") + r["batch"][i + 1:]
        if fold(code) not in taken:
            return code
    return None


def cases(rows, months, before, how, rng):
    first = [r for r in rows if r["months"][:7] in months]
    old = {fold(r["batch"]) for r in rows if r["months"][:7] <= before}
    taken = {fold(r["batch"]) for r in rows}
    out = []
    for r in first:
        p = pack(rng, r, r["batch"], how)
        out.append(dict(p, kind="listed", upto=max(months), row=r["id"], fold=fold(r["batch"])))
        if fold(r["batch"]) not in old:
            out.append(dict(p, kind="before", upto=before, row="", fold=""))
        s = sister(rng, r, taken)
        if s:
            out.append(dict(pack(rng, r, s, how), kind="neighbour", upto=max(months), row="", fold=""))
    return out


def level(sql, label, null=False):
    return {"sql_condition": sql, "label_for_charts": label, **({"is_null_level": True} if null else {})}


def found(col):
    """As in the app: half of the listed words are seen in the print."""
    return {"output_column_name": col, "comparison_levels": [level(f"len({col}_l) = 0 OR len({col}_r) = 0", "missing", True),
                                                             level(f"len(list_intersect({col}_l, {col}_r)) >= greatest(1, ceil(len({col}_r) / 2.0))", "found"), level("ELSE", "not_found")]}


SIZES = {"short": "length(fold_r) <= 4", "mid": "length(fold_r) BETWEEN 5 AND 6", "long": "length(fold_r) > 6"}


def settings():
    from splink import SettingsCreator, block_on
    batch = [level("bare_l = '' OR bare_r = ''", "missing", True)]
    for name, sql in (("exact", "bare_l = bare_r"), ("lookalike", "fold_l = fold_r"), ("one", "levenshtein(fold_l, fold_r) <= 1"), ("two", "levenshtein(fold_l, fold_r) <= 2")):
        batch += [level(f"{sql} AND {size}", f"{s} {name}") for s, size in SIZES.items()]
    return SettingsCreator(link_type="link_only", unique_id_column_name="id", retain_intermediate_calculation_columns=False, retain_matching_columns=False,
                           comparisons=[{"output_column_name": "batch", "comparison_levels": batch + [level("ELSE", "other")]},
                                        {"output_column_name": "exp", "comparison_levels": [level("exp_l = '' OR exp_r = ''", "missing", True), level("exp_l = exp_r", "same"), level("hamming(exp_l, exp_r) = 1", "digit"), level("ELSE", "different")]},
                                        found("maker"), found("product")],
                           blocking_rules_to_generate_predictions=[block_on("fold"), "abs(length(l.fold) - length(r.fold)) <= 2 AND levenshtein(l.fold, r.fold) <= 2"])


def table(items, names=None):
    import pandas as pd
    return pd.DataFrame([dict(id=i, bare=bare(x["batch"]), fold=fold(x["batch"]), exp=x["exp"] or "", maker=words(x.get("text") or names[x["id"]][0]), product=words(x.get("text") or names[x["id"]][1])) for i, x in items])


def base():
    """A fresh database in memory, on two processor cores."""
    import duckdb
    from splink import DuckDBAPI
    con = duckdb.connect()
    con.execute("SET threads = 2")
    return DuckDBAPI(con)


def learn(rows, names, rng):
    from splink import Linker, block_on
    logging.getLogger("splink").setLevel(logging.ERROR)
    old = [r for r in rows if r["months"][:7] <= "2026-06"]
    some = rng.sample(old, 1500)
    packs, listed = table([(f"p{i}", pack(rng, r, r["batch"], "camera")) for i, r in enumerate(some)]), table([(r["id"], r) for r in old], names)
    names2 = ["a_pack", "b_list"]
    # Chance agreement is learned from packs against all other rows. With their own rows inside, 1,500 true pairs would count as chance, and a long equal code would look weak.
    taken = {bare(r["batch"]) for r in some}
    chance = Linker([packs, listed[~listed.bare.isin(taken)]], settings(), base(), input_table_aliases=names2)
    chance.training.estimate_u_using_random_sampling(max_pairs=8e6, seed=42)
    known, pairs = chance.misc.save_model_to_json(), len(packs) * len(old)
    for c in known["comparisons"]:
        for x in c["comparison_levels"]:
            if not x.get("is_null_level") and not x.get("u_probability"):  # never seen by chance: half a time counts
                x["u_probability"] = .5 / pairs
    link = Linker([packs, listed], known, base(), input_table_aliases=names2)
    link.training.estimate_probability_two_random_records_match([block_on("bare", "exp")], recall=.7)
    link.training.estimate_parameters_using_expectation_maximisation(block_on("exp"))  # batch, maker, product
    link.training.estimate_parameters_using_expectation_maximisation(block_on("bare"))  # expiry, maker, product
    model = link.misc.save_model_to_json()
    out = {}
    for c in model["comparisons"]:
        out[c["output_column_name"]] = {x["label_for_charts"]: round(math.log2(max(x.get("m_probability") or 0, .5 / 1500) / max(x.get("u_probability") or 0, .5 / pairs)), 2) for x in c["comparison_levels"] if not x.get("is_null_level")}
    return model, out


def weights(points, rows, names):
    """The same file as the app reads now. A common name such as paracetamol says less than a rare one."""
    old = [r for r in rows if r["months"][:7] <= "2026-06"]
    held = Counter(w for r in old for w in words(names[r["id"]][1] + " " + r["brand"]))
    full = points["product"]["found"]
    common = {w: round(max(0, full + math.log2(sum(held.values()) / len(held) / n)), 2) for w, n in held.most_common(60)}
    b = points["batch"]
    batch = {s: {k: b[f"{s} {k}"] for k in ("exact", "lookalike", "one", "two")} for s in SIZES}
    return dict(made="Splink 4, rows up to June 2026", batch=batch, exp=dict(points["exp"], missing=0), maker=dict(points["maker"], missing=0), product=dict(points["product"], missing=0), match=5, near=15.5,
                common={w: p for w, p in sorted(common.items(), key=lambda x: x[1]) if p < full})


def make():
    WORK.mkdir(parents=True, exist_ok=True)
    with open(ROOT / "data/ledger.csv", encoding="utf8", newline="") as f:
        rows = [r for r in csv.DictReader(f) if r["batch"].isascii() and bare(r["batch"])]
    names = {c["id"]: (c["one_maker"], c["salts"] + " " + r["brand"]) for c, r in zip(clean(rows), rows)}
    rng = random.Random(42)
    model, points = learn(rows, names, rng)
    print(json.dumps(points))
    (WORK / "weights.json").write_text(json.dumps(weights(points, rows, names), indent=1), newline="\n")
    (WORK / "model.json").write_text(json.dumps(model))
    sets = {f"{part}-{how}": cases(rows, m, b, how, rng) for how in ("typed", "camera") for part, m, b in (("limits", ["2026-07", "2026-08"], "2026-06"), ("test", ["2026-09", "2026-10", "2026-11"], "2026-08"))}
    (WORK / "cases.json").write_text(json.dumps(sets))
    print({k: Counter(c["kind"] for c in v) for k, v in sets.items()})


def rivals():
    """Exact code, RapidFuzz and Splink by itself. Each may set its own limit on July and August."""
    from rapidfuzz import fuzz, process
    from splink import Linker
    with open(ROOT / "data/ledger.csv", encoding="utf8", newline="") as f:
        rows = [r for r in csv.DictReader(f) if r["batch"].isascii() and bare(r["batch"]) and (not r["exp"] or r["exp"] >= "2024-11")]
    names = {c["id"]: (c["one_maker"], c["salts"] + " " + r["brand"]) for c, r in zip(clean(rows), rows)}
    sets, model = json.loads((WORK / "cases.json").read_text()), json.loads((WORK / "model.json").read_text())
    out = {}
    for name, cs in sets.items():
        scored = {"exact": [], "rapidfuzz": [], "splink": []}
        for upto in sorted({c["upto"] for c in cs}):
            now, part = [r for r in rows if r["months"][:7] <= upto], [(i, c) for i, c in enumerate(cs) if c["upto"] == upto]
            codes, folds = {bare(r["batch"]): r for r in now}, [fold(r["batch"]) for r in now]
            for i, c in part:
                hit = codes.get(bare(c["batch"]))
                scored["exact"].append((i, 1.0 if hit else 0.0, fold(hit["batch"]) if hit else ""))
                best = process.extractOne(fold(c["batch"]), folds, scorer=fuzz.ratio)
                scored["rapidfuzz"].append((i, best[1], best[0]))
            link = Linker([table([(f"p{i}", c) for i, c in part]), table([(r["id"], r) for r in now], names)], model, base(), input_table_aliases=["a_pack", "b_list"])
            got = link.inference.predict().as_pandas_dataframe()
            top = got.sort_values(["match_weight", "id_r"], ascending=[False, True]).drop_duplicates("id_l")
            by = {r["id"]: fold(r["batch"]) for r in now}
            scored["splink"] += [(int(a[1:]), w, by[b]) for a, b, w in zip(top.id_l, top.id_r, top.match_weight)]
        out[name] = scored
    (WORK / "rivals.json").write_text(json.dumps(out))


def judged(cs, answers):
    """answers: {number of the pack: folded code of the row it names}. Only listed packs and the same packs before their list count for precision."""
    listed = [i for i, c in enumerate(cs) if c["kind"] == "listed"]
    right = sum(answers.get(i) == cs[i]["fold"] for i in listed)
    said = sum(i in answers for i, c in enumerate(cs) if c["kind"] != "neighbour")
    near = [i for i, c in enumerate(cs) if c["kind"] == "neighbour"]
    p, r = right / max(1, said), right / len(listed)
    return dict(precision=round(p, 4), recall=round(r, 4), f1=round(2 * p * r / max(1e-9, p + r), 4), neighbours=round(sum(i in answers for i in near) / len(near), 4))


def show():
    sets, other = json.loads((WORK / "cases.json").read_text()), json.loads((WORK / "rivals.json").read_text())
    ours = json.loads((WORK / "ours.json").read_text())
    out = {}
    for how in ("typed", "camera"):
        tune, test = sets[f"limits-{how}"], sets[f"test-{how}"]
        for way in ("exact", "rapidfuzz", "splink"):
            a, b = other[f"limits-{how}"][way], other[f"test-{how}"][way]
            limits = [.5] if way == "exact" else sorted({round(s, 1) for _, s, _ in a})
            best = max(limits, key=lambda t: judged(tune, {i: f for i, s, f in a if s >= t})["f1"])
            out[f"{how} {way}"] = judged(test, {i: f for i, s, f in b if s >= best})
        for w, by in ours.items():
            said = lambda part, near: {int(i): f if a == "MATCH" else top if total >= near else f for i, (a, f, total, top) in by[f"{part}-{how}"].items() if a in ("MATCH", "NEAR") or total >= near}
            # The limit: as low as possible while at most 1 in 100 unlisted packs of July and August is asked about because of it. One limit for both kinds of reading, set on the camera.
            unlisted = [t for i, (a, _, t, _) in by["limits-camera"].items() if sets["limits-camera"][int(i)]["kind"] == "before" and a == "NOT_LISTED"]
            near = 15.5 if w == "old" else next(x / 2 for x in range(20, 80) if sum(t >= x / 2 for t in unlisted) <= .01 * len(unlisted))
            out[f"{how} rule, {w} points"] = dict(judged(test, said("test", near)), near=near, match_only=judged(test, {int(i): f for i, (a, f, _, _) in by[f"test-{how}"].items() if a == "MATCH"}))
    for k, v in out.items():
        print(f"{k:34}", json.dumps(v))
    (WORK / "result.json").write_text(json.dumps(out, indent=1), newline="\n")


if __name__ == "__main__":
    {"make": make, "rivals": rivals, "show": show}[sys.argv[1]]()

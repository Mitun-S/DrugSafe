"""Splink scores the same packs with weights it learns by itself, without being told which pairs are true.

.venv/Scripts/python -m eval.splink_check     (after: node eval/measure.ts cases)
Same fields and the same candidate pairs as ours. Reads and writes data/raw/eval.
"""
import json
import logging
from pathlib import Path

import pandas as pd
from splink import DuckDBAPI, Linker, SettingsCreator, block_on

logging.getLogger("splink").setLevel(logging.ERROR)
WORK = Path(__file__).parents[1] / "data" / "raw" / "eval"


def level(sql, label, null=False):
    return {"sql_condition": sql, "label_for_charts": label, **({"is_null_level": True} if null else {})}


def words(col):
    return {"output_column_name": col, "comparison_levels": [
        level(f"len({col}_l) = 0 OR len({col}_r) = 0", "missing", True),
        level(f"len(list_intersect({col}_l, {col}_r)) >= 2", "two or more words"),
        level(f"len(list_intersect({col}_l, {col}_r)) = 1", "one word"),
        level("ELSE", "none")]}


CLOSE = "levenshtein(l.fold, r.fold) <= 2"
SETTINGS = SettingsCreator(
    link_type="link_only", unique_id_column_name="id",
    comparisons=[
        {"output_column_name": "batch", "comparison_levels": [
            level("norm_l = '' OR norm_r = ''", "missing", True),
            level("norm_l = norm_r", "same code"),
            level("fold_l = fold_r", "same after O and 0"),
            level("levenshtein(fold_l, fold_r) <= 1", "one character"),
            level("levenshtein(fold_l, fold_r) <= 2", "two characters"),
            level("ELSE", "different")]},
        {"output_column_name": "expiry", "comparison_levels": [
            level("exp_l = '' OR exp_r = ''", "missing", True),
            level("exp_l = exp_r", "same"),
            level("levenshtein(exp_l, exp_r) <= 1", "one digit"),
            level("ELSE", "different")]},
        words("maker"), words("product")],
    blocking_rules_to_generate_predictions=[CLOSE],
    retain_intermediate_calculation_columns=False, retain_matching_columns=False)


def rule(p, r):
    """The app's rule for a match, so both methods can be compared with it and without it."""
    if p["fold"] != r["fold"] or (p["exp"] and r["exp"] and sum(a != b for a, b in zip(p["exp"], r["exp"])) > 1):
        return False
    agree = (p["exp"] != "" and p["exp"] == r["exp"]) + bool(set(p["maker"]) & set(r["maker"])) + bool(set(p["product"]) & set(r["product"]))
    return agree >= (2 if len(r["fold"]) <= 4 else 1)


def main():
    d = json.loads((WORK / "cases.json").read_text(encoding="utf8"))
    rows, learn, packs = (pd.DataFrame(d[k]) for k in ("rows", "learn", "packs"))
    cols = ["id", "norm", "fold", "exp", "maker", "product"]
    old = rows[rows.month <= "2026-08"][cols]
    teach = Linker([learn[cols], old], SETTINGS, DuckDBAPI(), input_table_aliases=["a_pack", "b_list"])
    teach.training.estimate_probability_two_random_records_match([block_on("norm", "exp")], recall=0.7)
    teach.training.estimate_u_using_random_sampling(max_pairs=2e6, seed=42)
    teach.training.estimate_parameters_using_expectation_maximisation(block_on("norm"))
    teach.training.estimate_parameters_using_expectation_maximisation(block_on("exp"))
    model = teach.misc.save_model_to_json()
    linker = Linker([packs[cols], rows[cols]], model, DuckDBAPI(), input_table_aliases=["a_pack", "b_list"])
    got = linker.inference.predict().as_pandas_dataframe()
    got = got.merge(packs[["id", "upto"]], left_on="id_l", right_on="id").merge(rows[["id", "month"]], left_on="id_r", right_on="id", suffixes=("", "_row"))
    got = got[got.month <= got.upto]
    P, R = ({r["id"]: r for r in d[k]} for k in ("packs", "rows"))
    got["ruled"] = got.match_weight + [100 * rule(P[a], R[b]) for a, b in zip(got.id_l, got.id_r)]
    best = {name: {r.id_l: [round(getattr(r, col), 4), r.id_r] for r in got.sort_values(["id_l", col, "id_r"], ascending=[True, False, True]).drop_duplicates("id_l").itertuples()}
            for name, col in (("alone", "match_weight"), ("ruled", "ruled"))}
    (WORK / "splink_scores.json").write_text(json.dumps(best), encoding="utf8")
    weights = {c["output_column_name"]: {x["label_for_charts"]: [round(x["m_probability"], 4), round(x["u_probability"], 6)] for x in c["comparison_levels"] if "m_probability" in x and "u_probability" in x} for c in model["comparisons"]}
    (WORK / "splink_weights.json").write_text(json.dumps(weights, indent=1), encoding="utf8")
    print(len(best["alone"]), "of", len(packs), "packs had a close code;", json.dumps(weights))


if __name__ == "__main__":
    main()

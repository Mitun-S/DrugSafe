"""One spelling for makers, forms, strengths and salts. The official text is never changed: the clean names stand beside it.

python -m lists.names        writes data/out/names.csv (every change) and prints the counts

Two makers become one only when nothing but the writing differs: big letters, dots, "Pvt. Ltd.", "Labs" for "Laboratories", a typing
error in an everyday word. A name itself ("Medley", "Medline") is never repaired, except one doubled letter within the same state.
"""
import csv
import re
from collections import Counter, defaultdict

from lists.build import OUT, ROOT
from lists.clean import maker, tidy

WORDS = ("pharmaceutical laboratory formulation healthcare lifescience biotech remedy industry parenteral therapeutic chemical antibiotic drug surgical "
         "international corporation research product india limited private").split()  # not "medicare": Medicure and Medicate are names
ONE = {"pharmaceuticals": "pharmaceutical", "laboratories": "laboratory", "lab": "laboratory", "labs": "laboratory", "formulations": "formulation", "lifesciences": "lifescience", "remedies": "remedy",
       "industries": "industry", "parenterals": "parenteral", "therapeutics": "therapeutic", "chemicals": "chemical", "antibiotics": "antibiotic", "drugs": "drug", "surgicals": "surgical", "products": "product",
       "ltd": "limited", "ltd's": "limited", "pvt": "private", "pharmaceuticls": "pharmaceutical"}
LEGAL = {"private", "limited", "llp", "inc", "p", "the", "and", "company", "co"}
FORMS = {"tablet": "tablet tablets tab tabs", "capsule": "capsule capsules cap caps", "injection": "injection injections inj", "syrup": "syrup syp", "suspension": "suspension susp", "drops": "drop drops",
         "cream": "cream", "ointment": "ointment oint", "gel": "gel", "infusion": "infusion", "solution": "solution soln", "powder": "powder", "lotion": "lotion", "inhaler": "inhaler", "spray": "spray", "bolus": "bolus"}
FORM = {w: f for f, ws in FORMS.items() for w in ws.split()}
SHORT = dict(line.split(" ", 1) for line in (ROOT / "brain/src/main/resources/names.txt").read_text(encoding="utf8").splitlines() if line.strip())
STRENGTH = re.compile(r"(?<![\w.])(\d+(?:\.\d+)?)\s*(mg|mcg|µg|ml|gms?|g|iu|%)(?![a-z])\.?(?:\s*/\s*(\d*(?:\.\d+)?)\s*(ml|g|tablet)(?![a-z]))?", re.I)
UNIT = {"µg": "mcg", "gm": "g", "gms": "g", "iu": "IU"}


def far(a, b, most):
    """Changes between two words; two letters that swapped places count as one."""
    if abs(len(a) - len(b)) > most:
        return most + 1
    old, row = None, list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        new = [i] + [0] * len(b)
        for j, y in enumerate(b, 1):
            new[j] = min(row[j] + 1, new[j - 1] + 1, row[j - 1] + (x != y))
            if i > 1 and j > 1 and x == b[j - 2] and a[i - 2] == y:
                new[j] = min(new[j], old[j - 2] + 1)
        old, row = row, new
    return row[-1]


def everyday(w):
    """The everyday word that is meant, if [w] is one or is one with a typing error."""
    w = ONE.get(w, w)
    if len(w) >= 8 and w not in WORDS:
        for good in WORDS:
            if len(good) >= 8 and min(far(w, good, 2), far(w, good[:-1] + "ies" if good.endswith("y") else good + "s", 2)) <= (2 if len(good) >= 12 else 1):
                return good
    return w


def key(name):
    """The maker without its way of writing. Everything after "Ltd" is an address or a list number."""
    s = maker(name).lower().replace("&", " and ")
    s = re.sub(r"\b([a-z])\.\s?(?=[a-z]\b\.?)", r"\1", s)
    ws = re.sub(r"[^a-z0-9 ]", " ", re.sub(r"[.'’]", " ", s)).split()
    out = []
    for w in ws:
        w = everyday(w)
        if w in ("limited", "llp", "inc") and out:
            break
        if w not in LEGAL:
            out.append(w)
    s = " ".join(out)
    s = re.sub(r"\blife sciences?\b", "lifescience", s)
    return re.sub(r"\bhealth care\b", "healthcare", s)


def folded(k):
    """Doubled letters in long words written once: 'stallion' and 'stalion'. Not in short ones: 'JM' and 'JMM' are two makers."""
    return "".join(re.sub(r"(.)\1", r"\1", w) if len(w) >= 7 else w for w in k.split())


def makers(rows):
    """{written name: one name}. The way of writing that the lists use most often is taken."""
    groups, seen = defaultdict(Counter), {}
    for r in rows:
        k = key(r["maker"])
        if len(k.replace(" ", "")) < 4:
            continue
        # The same letters without blanks are the same maker. One doubled letter more or less needs the same state too.
        exact, loose = k.replace(" ", ""), (folded(k), r["state"])
        g = seen.get(exact) or (seen.get(loose) if r["state"] else None) or exact
        seen[exact] = g
        if r["state"]:
            seen.setdefault(loose, g)
        groups[g][r["maker"]] += 1
    out = {}
    for names in groups.values():
        best = max(names, key=lambda n: (names[n], not n.isupper(), n))
        out.update({n: best for n in names})
    return out


def strength(product):
    out = []
    for n, unit, per, of in STRENGTH.findall(product):
        n = n.rstrip("0").rstrip(".") if "." in n else n
        unit = UNIT.get(unit.lower(), unit.lower())
        out.append(f"{n} {unit}" + (f" in {per or 1} {of.lower()}" if of else ""))
    return "; ".join(dict.fromkeys(out))


def form(product):
    return next((FORM[w] for w in re.findall(r"[a-z]+", product.lower()) if w in FORM), "")


def salts(product):
    """The words of the name in one spelling: 'HCl' is hydrochloride, 'sulfate' is sulphate, 'Cephalexin' is cefalexin."""
    s = re.sub(r"\b([a-z])\.(?=[a-z]\b)", r"\1", STRENGTH.sub(" ", product).lower())
    ws = [SHORT.get(w, w) for w in re.findall(r"[a-z][a-z0-9]*", s) if w not in FORM and w not in ("ip", "bp", "usp", "for", "w", "v")]
    return " ".join(("sulph" + w[4:] if w.startswith("sulf") else w).replace("ceph", "cef") for w in ws)


def whole(names):
    """Broken words of the official text are joined ("sulp hamethoxazole") when the whole word is on the lists at least three times and one piece is no word there."""
    seen = Counter(w for n in names for w in set(n.split()))
    out = []
    for n in names:
        ws, done = n.split(), []
        while ws:
            w = ws.pop(0)
            if ws and seen[w + ws[0]] >= 3 and min(seen[w], seen[ws[0]]) <= seen[w + ws[0]] / 3:
                w += ws.pop(0)
            done.append(w)
        out.append(" ".join(done))
    return out


def clean(rows):
    one, names = makers(rows), whole([salts(r["product"]) for r in rows])
    return [dict(id=r["id"], maker=r["maker"], one_maker=one.get(r["maker"], r["maker"]), product=r["product"], form=form(r["product"]), strength=strength(r["product"]), salts=n) for r, n in zip(rows, names)]


def main():
    with open(ROOT / "data/ledger.csv", encoding="utf8", newline="") as f:
        rows = list(csv.DictReader(f))
    out = clean(rows)
    OUT.mkdir(parents=True, exist_ok=True)
    with open(OUT / "names.csv", "w", encoding="utf8", newline="") as f:
        w = csv.DictWriter(f, list(out[0]), lineterminator="\n")
        w.writeheader()
        w.writerows(out)
    was, now = {tidy(r["maker"]) for r in rows}, {r["one_maker"] for r in out}
    print(len(rows), "rows;", len(was), "ways of writing makers become", len(now), "makers;", sum(r["maker"] != r["one_maker"] for r in out), "rows changed;",
          sum(bool(r["form"]) for r in out), "with a form,", sum(bool(r["strength"]) for r in out), "with a strength")


if __name__ == "__main__":
    main()

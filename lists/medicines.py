"""Medicine names in English, Tamil and Hindi for the app, from Wikidata (free, licence CC0).

python -m lists.medicines fetch     asks Wikidata once for every item with an ATC code, the WHO's code for medicines
python -m lists.medicines           writes brain/src/main/resources/medicines.txt and prints the ingredients of our own lists that are not in it

One line: English, Tamil, Hindi, number of the item in Wikidata. An empty place means that Wikidata has no name in this language. Then the app shows the English name.
"""
import json
import re
import sys
import urllib.parse
import urllib.request
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RAW = ROOT / "data/raw/wikidata_atc.json"
OUT = ROOT / "brain/src/main/resources/medicines.txt"
QUERY = """SELECT ?i ?en ?ta ?hi (GROUP_CONCAT(DISTINCT ?a;separator=" ") AS ?atc) WHERE { ?i wdt:P267 ?a. ?i rdfs:label ?en. FILTER(lang(?en)="en")
 OPTIONAL{?i rdfs:label ?ta. FILTER(lang(?ta)="ta")} OPTIONAL{?i rdfs:label ?hi. FILTER(lang(?hi)="hi")} } GROUP BY ?i ?en ?ta ?hi"""
# Groups of medicines, things and everyday words. On a pack they are no ingredient.
NO_NAME = re.compile(r"\b(vaccine|agent|agents|drug|drugs|inhibitor|antibiotic|hormone|hormones|group|diuretic|laxative|immunoglobulin|antiserum|dressing|bandage|material|factor|blocker|analog|powder|allergen|class|medicine|disorders|combination|acidifier|product)\b")
WORDS = set("water oxygen feather platelet opioid vaccine antacid antidote gelatin silicone collagen nitrogen helium xenon air bromide epoxide mercury conker eosin flaxseed dressing taxane allergen diuretic protein blood plasma orange lemon honey salt "
            "azor kabiven reposal amlessa proquad glybera hemopure validol peginterferon copper iron zinc calcium sodium potassium magnesium carbon silver gold iodine chlorine alcohol tobacco cannabis soap talc".split())
# Brand names or wrong letters in the Tamil or Hindi place, found while reading the list. The English name is shown there.
WRONG = {("sildenafil", "ta"), ("sildenafil", "hi")}
# Ingredients of the Indian lists that Wikidata keeps under another name or without an ATC code.
MORE = ("warfarin salbutamol serratiopeptidase chlorpheniramine guaiphenesin pregabalin thiocolchicoside etofylline camylofin drotaverine levocetirizine cefuroxime cefpodoxime cefixime telmisartan hydrochlorothiazide chlorthalidone trypsin chymotrypsin "
        "bromelain rutoside diacerein glimepiride voglibose teneligliptin vildagliptin sitagliptin dapagliflozin methylcobalamin pantoprazole rabeprazole domperidone ondansetron ofloxacin ornidazole norfloxacin tinidazole nitrofurantoin sulphamethoxazole trimethoprim "
        "cotrimoxazole albendazole levosalbutamol clavulanate oxetacaine bupivacaine levetiracetam lactulose adrenaline noradrenaline miconazole thiamine povidone_iodine calamine simethicone lycopene methylfolate acebrophylline avibactam oxfendazole "
        "enrofloxacin oxyclozanide tricholine_citrate ursodeoxycholic_acid valproate glyceryl_trinitrate isosorbide_mononitrate isosorbide_dinitrate bacillus_clausii menthol camphor ergotamine mefenamic acid tranexamic acid ethamsylate clavulanic acid dicyclomine phenylephrine paracetamol ferrous ascorbate".replace("mefenamic acid", "mefenamic_acid").replace("tranexamic acid", "tranexamic_acid").replace("clavulanic acid", "clavulanic_acid").replace("ferrous ascorbate", "ferrous_ascorbate").split())


def fetch():
    url = "https://query.wikidata.org/sparql?" + urllib.parse.urlencode({"query": QUERY, "format": "json"})
    with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "medicine-names-fetch/1.0", "Accept": "application/sparql-results+json"}), timeout=70) as f:  # nosec B310, the address is fixed above
        rows = json.load(f)["results"]["bindings"]
    RAW.write_text(json.dumps([{k: v["value"] for k, v in r.items()} for r in rows], ensure_ascii=False), encoding="utf8")
    print(len(rows), "items")


def build():
    out = {}
    for x in json.loads(RAW.read_text(encoding="utf8")):
        name = re.sub(r"^\((?:rs|±|\+|-|−|e|z|s|r)\)-", "", x["en"].lower())
        if not any(len(a) == 7 for a in x["atc"].split()) or not re.fullmatch(r"[a-z][a-z\- ]{3,40}", name) or NO_NAME.search(name) or name in WORDS or name.count(" ") > 2:
            continue
        ta, hi = ("" if (name, l) in WRONG else x.get(l, "") for l in ("ta", "hi"))
        ta = ta if ta and all("\u0b80" <= c <= "\u0bff" or not c.isalpha() for c in ta) else ""
        hi = hi if hi and all("\u0900" <= c <= "\u097f" or not c.isalpha() for c in hi) else ""
        old = out.get(name)
        if old is None or len(ta + hi) > len(old[0] + old[1]):
            out[name] = (ta, hi, x["i"].rsplit("/", 1)[1])
    for n in MORE:
        out.setdefault(n.replace("_", " "), ("", "", ""))
    text = "# Names from Wikidata, licence CC0. Made by lists/medicines.py: English, Tamil, Hindi, item.\n" + "".join("\t".join((n, *v)) + "\n" for n, v in sorted(out.items()))
    OUT.write_text(text, encoding="utf8", newline="\n")
    print(len(out), "names,", sum(bool(v[0]) for v in out.values()), "Tamil,", sum(bool(v[1]) for v in out.values()), "Hindi,", len(text.encode()) // 1024, "kB")
    return out


def missing(out):
    """Words of our own lists that look like ingredients and have no name here."""
    have = {w for n in out for w in n.replace("-", "").split()}
    words = Counter()
    for f in (ROOT / "app/src/main/assets/lists").glob("*.json"):
        d = json.loads(f.read_text(encoding="utf8"))
        rows = d.get("rows") if isinstance(d, dict) else None
        for r in rows or []:
            words.update(set(re.findall(r"[a-z]{7,}", r[d["cols"].index("product")].lower())))
    return [(w, n) for w, n in words.most_common() if n >= 4 and w not in have]


if __name__ == "__main__":
    if "fetch" in sys.argv:
        fetch()
    print(" ".join(f"{w}:{n}" for w, n in missing(build())))

"""Plain rules without a database: is this line a listed batch, how far is the recall, is this note true.
The server answers never more strongly than the phone. A batch code alone is never a match."""
import csv
import io
import re
from datetime import timedelta

LOOK = str.maketrans("OQDILSBZG", "000115826")
COMMON = set("tablet tablets tab tabs capsule capsules cap caps syrup syp injection inj cream gel ointment drops solution suspension oral each contains and with for the of ip bp usp film coated "
             "uncoated dispersible hydrochloride hcl sodium pharma pharmaceutical pharmaceuticals pharmaceuticls limited ltd pvt private laboratories labs lab healthcare health care drugs "
             "india industries company biotech lifesciences remedies formulations manufacturer manufactured".split())
MONTHS = "jan feb mar apr may jun jul aug sep oct nov dec".split()
COLUMNS = {"batch": "batch batchno batchnumber bno lot lotno bn", "name": "itemname item product productname medicine name description particulars brand", "exp": "expiry exp expirydate expdate expdt",
           "maker": "mfr maker manufacturer mfg company mfgby mfrname", "supplier": "supplier vendor party distributor", "held": "qty quantity stock closingstock balance"}
BYTES, LINES = 5_000_000, 20_000


class Bad(Exception):
    """The file cannot be used. The text says why, in plain words."""


def bare(code: str) -> str:
    return re.sub(r"[^A-Z0-9]", "", code.upper())


def fold(code: str) -> str:
    """Letters that look like digits count as the digit."""
    return re.sub(r"^0+(?=.)", "", bare(code).translate(LOOK))


def words(text: str) -> set[str]:
    return {w for w in re.findall(r"[a-z]{4,}", text.lower()) if w not in COMMON}


def day(s: str) -> str:
    """"04/2027", "30/07/2029", "Apr-27" or "2027-04-30" as 2027-04. Empty when it is no date."""
    s = s.strip().lower()
    if m := re.match(r"(20\d\d)[-/](0[1-9]|1[0-2])\b", s):
        return f"{m[1]}-{m[2]}"
    if m := re.fullmatch(r"(?:\d{1,2}[-/. ])?(0?[1-9]|1[0-2])[-/. ](20\d\d|\d\d)", s):
        return f"{int(m[2]) % 100 + 2000}-{int(m[1]):02}"
    if m := re.fullmatch(r"(?:\d{1,2}[-/. ]*)?([a-z]{3})[a-z]*[-/. ,]*(20\d\d|\d\d)", s):
        return f"{int(m[2]) % 100 + 2000}-{MONTHS.index(m[1]) + 1:02}" if m[1] in MONTHS else ""
    return ""


def read_stock(raw: bytes) -> list[dict]:
    """A shop's stock file. It is only read: its text stays text, whatever it says."""
    if len(raw) > BYTES:
        raise Bad("The file is larger than 5 MB")
    if b"\0" in raw:
        raise Bad("This is not a CSV file")
    try:
        text = raw.decode("utf-8-sig")
    except UnicodeDecodeError:
        text = raw.decode("cp1252", "replace")
    first = next((x for x in text.splitlines() if x.strip()), "")
    cut = max(",;\t", key=first.count)
    try:
        rows = [r for _, r in zip(range(LINES + 12), csv.reader(io.StringIO(text), delimiter=cut))]
    except csv.Error:
        raise Bad("This is not a CSV file") from None
    if len(rows) > LINES + 1:
        raise Bad(f"The file has more than {LINES} lines")
    for at, head in enumerate(rows[:10]):
        names = [re.sub(r"[^a-z0-9]", "", h.lower()) for h in head]
        cols = {k: next((names.index(n) for n in v.split() if n in names), -1) for k, v in COLUMNS.items()}
        if cols["batch"] >= 0:
            break
    else:
        raise Bad("No column is called Batch")

    def cell(r, k):
        text = r[cols[k]] if 0 <= cols[k] < len(r) else ""
        return (text if text.isprintable() else "".join(c for c in text if c.isprintable())).strip()[:120]
    out = []
    for r in rows[at + 1:]:
        if fold(cell(r, "batch")):
            held = re.match(r"\d{1,6}", cell(r, "held"))
            out.append(dict(name=cell(r, "name"), batch=cell(r, "batch")[:40], exp=day(cell(r, "exp")), maker=cell(r, "maker"), supplier=cell(r, "supplier"), held=int(held[0]) if held else 0))
    if not out:
        raise Bad("The file has no line with a batch")
    return out


def one_away(a: str, b: str) -> bool:
    """One letter changed, missing or added."""
    if abs(len(a) - len(b)) > 1 or a == b:
        return False
    if len(a) > len(b):
        a, b = b, a
    i = next((i for i, (x, y) in enumerate(zip(a, b)) if x != y), len(a))
    return a[i + (len(a) == len(b)):] == b[i + 1:]


def edits(a: str, b: str) -> int:
    """How many letters must be changed, added or taken away."""
    row = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        last, row[0] = row[0], i
        for j, y in enumerate(b, 1):
            last, row[j] = row[j], min(last + (x != y), row[j] + 1, row[j - 1] + 1)
    return row[-1]


def holes(code: str) -> set[str]:
    return {code} | {code[:i] + code[i + 1:] for i in range(len(code))}


def agrees(seen: set[str], listed: set[str], short: set[str] = frozenset()) -> bool:
    """Half of the listed words, or the whole short name. One shared ingredient is not the same medicine."""
    return bool(listed) and len(seen & listed) * 2 >= len(listed) or bool(short) and short <= seen


class Lists:
    """The listed batches in memory, found by code, also when one letter is wrong."""
    def __init__(self, rows: list[dict]):
        self.exact, self.near, self.month = {}, {}, {}
        for r in rows:
            r["words"], r["brand_words"], r["maker_words"] = words(r["product"]) or words(r["brand"]), words(r["brand"]), words(r["maker"])
            self.exact.setdefault(r["fold"], []).append(r)
            if len(r["fold"]) > 6 and r["exp"]:
                for w in r["maker_words"]:
                    self.month.setdefault((r["exp"], w), []).append(r)
            if len(r["fold"]) > 4:
                for h in holes(r["fold"]):
                    self.near.setdefault(h, []).append(r)

    def check(self, item: dict) -> tuple[str, dict, dict] | None:
        """The answer, the listed row and the evidence for each field. None means: not on these lists."""
        code, seen = fold(item["batch"]), words(item["name"] + " " + item["maker"])
        found = {r["id"]: r for r in self.exact.get(code, [])}
        if len(code) > 4:
            found |= {r["id"]: r for h in holes(code) for r in self.near.get(h, []) if r["fold"] == code or one_away(code, r["fold"])}
        best = None
        for r in found.values():
            same = bare(item["batch"]) == bare(r["batch"])
            batch = "same" if same else "alike" if code == r["fold"] else "one letter"
            exp = "missing" if not item["exp"] or not r["exp"] else "same" if item["exp"] == r["exp"] else "different"
            digit = len(item["exp"]) == len(r["exp"]) and sum(x != y for x, y in zip(item["exp"], r["exp"])) == 1  # maybe only misread or mistyped
            name, maker = agrees(seen, r["words"], r["brand_words"]), agrees(seen, r["maker_words"])
            agree = (exp == "same") + name + maker
            if batch != "one letter" and exp != "different" and agree >= 2:
                answer, points = "MATCH", 10
            elif (batch == "same" and exp != "different") or (batch != "one letter" and (name or maker)) or (batch == "one letter" and (exp != "different" or (digit and name and maker))):
                answer, points = "NEAR", 0
            else:
                continue
            points += agree + 2 * (batch != "one letter") + same
            if best is None or points > best[0]:
                best = points, answer, r, dict(batch=batch, exp=exp, name="same" if name else "different" if item["name"] else "missing", maker="same" if maker else "different" if item["maker"] else "missing")
        if best is None and len(code) > 4:  # two letters are wrong in a long code, but expiry, medicine and maker are all the same
            for r in (r for w in words(item["maker"]) or seen for r in self.month.get((item["exp"], w), [])):
                if agrees(seen, r["maker_words"]) and agrees(seen, r["words"], r["brand_words"]) and edits(code, r["fold"]) == 2:
                    return "NEAR", r, dict(batch="two letters", exp="same", name="same", maker="same")
        return best and best[1:]


PLAIN = set("morning evening please thank thanks help back come call".split())  # greetings, though a listed product may carry such a word
ORDER = ("aside", "returned", "destroyed")
DUE = {"aside": timedelta(hours=24), "returned": timedelta(hours=72)}  # the strictest class of the CDSCO recall guideline


def clock(found, steps: dict, now) -> dict:
    """What must happen next, by when, and what came too late."""
    late = [k for k, d in DUE.items() if (steps[k]["at"] if k in steps else now) > found + d]
    todo = next((k for k in ORDER if k not in steps), None)
    due = found + DUE[todo] if todo in DUE else None
    return dict(next=todo, due=due, late=late, overdue=bool(due and now > due))


def month(ym: str) -> str:
    return f"{'January February March April May June July August September October November December'.split()[int(ym[5:]) - 1]} {ym[:4]}" if ym else "not known"


def note(m: dict) -> str:
    """Filled from the database. A person reads it and sends it."""
    return (f"To: {m['supplier'] or 'the supplier'}\nFrom: {m['shop']}\n\nThis batch is on the official failed-batch list of {month(m['listed']['months'][-1])}. Please take it back.\n\n"
            f"Medicine: {m['listed']['product']}\nBatch: {m['listed']['batch']}\nExpiry: {month(m['listed']['exp'])}\nReason on the list: {m['listed']['reason']}\nQuantity: {m['held']}\n")


ACCUSE = re.compile(r"\b(fraud\w*|cheat\w*|fake\w*|counterfeit\w*|criminal\w*|guilty|crime\w*|blacklist\w*|illegal\w*|bad (?:seller|shop|supplier)|safe|genuine|cure\w*)\b", re.I)


def check_note(text: str, m: dict, known: set[str]) -> list[str]:
    """What in this note is not in the database. An empty list means: nothing wrong was found.
    [known] are the names of all listed medicines, so that another medicine is noticed."""
    own = note(m)
    wrong = []
    flat = " ".join(text.split())
    for label, want in (("medicine", m["listed"]["product"]), ("batch", m["listed"]["batch"]), ("month of the list", month(m["listed"]["months"][-1]))):
        if not re.search(r"(?<![A-Za-z0-9])" + re.escape(" ".join(want.split())) + r"(?![A-Za-z0-9])", flat):
            wrong.append(f"The {label} is missing or not the one on the list: {want}")
    codes = lambda s: {x.strip(".-/") for x in re.findall(r"[A-Za-z0-9][A-Za-z0-9./\-]*", s) if any(c.isdigit() for c in x)}
    allowed = codes(own)
    wrong += [f"Not in the database: {x}" for x in sorted(codes(flat) - allowed)]
    dates = lambda s: {f"{a.title()} {y}" for a, y in re.findall(r"\b(january|february|march|april|may|june|july|august|september|october|november|december)\s+(20\d\d)", s, re.I)}
    wrong += [f"Another month: {x}" for x in sorted(dates(flat) - dates(own))]
    wrong += [f"Another medicine: {w}" for w in sorted((words(flat) & known) - words(own) - PLAIN)]
    wrong += [f"Not for a note: {x}" for x in sorted({x.lower() for x in ACCUSE.findall(flat)} - {x.lower() for x in ACCUSE.findall(own)})]
    return wrong

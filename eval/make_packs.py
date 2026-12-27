"""Draw test packs with real listed codes. Every picture is marked as a test print.

python -m eval.make_packs tune 60      September and October codes, for setting limits
python -m eval.make_packs test 200     November codes, for the final score only
"""
import csv
import json
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
FONTS = Path("C:/Windows/Fonts")
MON = "JAN FEB MAR APR MAY JUN JUL AUG SEP OCT NOV DEC".split()


def font(name, size):
    for n in (name, "DejaVuSans.ttf"):
        try:
            return ImageFont.truetype(str(FONTS / n) if (FONTS / n).exists() else n, size)
        except OSError:
            pass
    return ImageFont.load_default(size)


def dots(text, px, ink):
    """Dot-matrix print, as on strips and cartons."""
    f = font("consolab.ttf", 13)
    w = int(f.getlength(text)) + 2
    small = Image.new("L", (w, 14), 0)
    ImageDraw.Draw(small).text((1, 0), text, 255, f)
    out = Image.new("RGBA", (w * px, 14 * px))
    d, r = ImageDraw.Draw(out), px * 0.56
    for y in range(14):
        for x in range(w):
            if small.getpixel((x, y)) > 110:
                cx, cy = x * px + px / 2 + random.uniform(-.3, .3), y * px + px / 2 + random.uniform(-.3, .3)
                d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=ink + (random.randint(170, 255),))
    return out


def date(ym, style):
    y, m = ym.split("-")
    return [f"{m}/{y}", f"{MON[int(m) - 1]}.{y}", f"{MON[int(m) - 1]}-{y[2:]}", f"{m}/{y[2:]}"][style]


def draw(row, code, worn, rng):
    random.seed(rng.random())
    kind = rng.choice(["foil", "carton", "bottle"])
    W, H = 1100, 760
    base = {"foil": (176, 182, 188), "carton": (246, 246, 242), "bottle": (236, 240, 246)}[kind]
    img = Image.new("RGB", (W, H), base)
    d = ImageDraw.Draw(img)
    if kind == "foil":
        for x in range(0, W, 9):
            s = rng.randint(-14, 14)
            d.line((x, 0, x - 60, H), fill=tuple(c + s for c in base), width=9)
    ink = (28, 30, 36) if kind != "foil" else (24, 34, 74)
    col = rng.choice([(16, 60, 140), (150, 24, 40), (90, 30, 110), (20, 90, 110)])
    title = (row["brand"] or row["product"]).replace("\n", " ")
    y = 40
    for i in range(0, min(len(title), 68), 34):
        d.text((50, y), title[i:i + 34], col, font("arialbd.ttf", 46))
        y += 54
    d.text((50, y + 6), row["product"][:70], ink, font("arial.ttf", 25))
    y += 60
    st, sep = rng.randrange(4), rng.choice([" ", ": ", " : ", "."])
    lab = rng.choice([("B.No.", "MFG.", "EXP."), ("Batch No.", "Mfg. Date", "Exp. Date"), ("B. NO", "MFD", "EXP")])
    price = f"M.R.P. Rs.{rng.randint(12, 480)}.{rng.randint(10, 99)}"
    lines = [lab[0] + sep + code]
    if row["mfg"]:
        lines.append(lab[1] + sep + date(row["mfg"], st))
    if row["exp"]:
        lines.append(lab[2] + sep + date(row["exp"], st))
    lines.append(price)
    matrix = rng.random() < 0.55
    px = rng.choice([4, 5])
    for t in lines:
        if matrix:
            p = dots(t.upper(), px, ink)
            img.paste(p, (60, y), p)
            y += 14 * px + 10
        else:
            d.text((60, y), t, ink, font(rng.choice(["consola.ttf", "arial.ttf", "cour.ttf"]), 44))
            y += 58
    y = max(y + 14, H - 130)
    d.text((50, y), ("Manufactured by: " + row["maker"])[:74], ink, font("arial.ttf", 25))
    d.text((50, y + 34), f"Mfg. Lic. No. {rng.randint(10, 99)}/{rng.choice(['UA', 'MB', 'HP'])}/20{rng.randint(10, 24)}", ink, font("arial.ttf", 22))
    d.text((W - 330, 8), "TEST PRINT, NOT A MEDICINE", (120, 120, 120), font("arial.ttf", 19))
    if worn:  # rubbed print
        for _ in range(rng.randint(5, 14)):
            x, yy = rng.randint(40, 800), rng.randint(150, H - 120)
            d.line((x, yy, x + rng.randint(30, 160), yy + rng.randint(-40, 40)), fill=base, width=rng.randint(2, 5))
    if kind == "foil" or rng.random() < .3:  # a streak of glare
        g = Image.new("L", (W, H), 0)
        x = rng.randint(0, W)
        ImageDraw.Draw(g).polygon([(x, 0), (x + rng.randint(40, 170), 0), (x - 100, H), (x - 260, H)], fill=rng.randint(60, 200 if worn else 120))
        img = Image.composite(Image.new("RGB", (W, H), (255, 255, 255)), img, g.filter(ImageFilter.GaussianBlur(30)))
    pad = Image.new("RGB", (W + 160, H + 160), rng.choice([(92, 74, 58), (60, 66, 72), (200, 196, 188)]))
    pad.paste(img, (80, 80))
    j = lambda: rng.randint(0, 45)
    PW, PH = pad.size
    pad = pad.transform((PW, PH), Image.Transform.QUAD, (j(), j(), j(), PH - j(), PW - j(), PH - j(), PW - j(), j()), Image.Resampling.BICUBIC)
    pad = pad.rotate(rng.uniform(-7, 7), Image.Resampling.BICUBIC, fillcolor=(70, 70, 70))
    pad = pad.filter(ImageFilter.GaussianBlur(rng.uniform(1.2, 2.4) if worn else rng.uniform(0, 1.0)))
    noise = Image.effect_noise(pad.size, 22 if worn else 10).convert("RGB")
    return Image.blend(pad, noise, 0.10 if worn else 0.05)


def sister(code, taken, rng):
    spots = [i for i, c in enumerate(code) if c.isalnum()][-3:]
    for _ in range(30):
        i = rng.choice(spots)
        c = rng.choice("0123456789" if code[i].isdigit() else "ACEFHJKMNPRTUVWXY")
        new = code[:i] + c + code[i + 1:]
        if "".join(x for x in new.upper() if x.isalnum()) not in taken:
            return new
    return None


def main(name, n):
    months = {"tune": ("2026-09", "2026-10"), "test": ("2026-11",)}[name]
    rows = list(csv.DictReader(open(ROOT / "data" / "ledger.csv", encoding="utf8")))
    taken = {"".join(x for x in r["batch"].upper() if x.isalnum()) for r in rows}
    rng = random.Random(name)
    pool = [r for r in rows if r["months"].split()[0] in months and len(r["batch"]) <= 16]
    rng.shuffle(pool)
    out = ROOT / "data" / "raw" / f"packs_{name}"
    out.mkdir(parents=True, exist_ok=True)
    meta = []
    for i, r in enumerate(pool[:n]):
        want, code, worn = ("listed", "sister")[i % 2], r["batch"], i % 10 in (3, 6, 9)
        if want == "sister":
            code = sister(code, taken, rng)
            if not code:
                continue
        draw(r, code, worn, rng).save(out / f"{i:03d}.jpg", quality=88)
        meta.append(dict(file=f"{i:03d}.jpg", id=r["id"], printed=code, listed=r["batch"], exp=r["exp"], want=want, worn=worn, month=r["months"].split()[0]))
    (out / "packs.json").write_text(json.dumps(meta, indent=1), encoding="utf8")
    print(len(meta), "packs in", out)


if __name__ == "__main__":
    main(sys.argv[1], int(sys.argv[2]))

"""Set S: made packs, five pictures of each, as a phone sees them. Every picture says that it is a test print.

    python proof/set_s.py tune 100 out        rows first listed in September and October 2026: for choosing settings
    python proof/set_s.py exam 300 out        rows first listed in November 2026: for the score only
    python proof/set_s.py blind 300 out       set T: rows first listed before September 2026, never used for settings or for a score before. Opened once, on 2 January 2027
    python proof/set_s.py fresh 300 out       set U: rows from the same months that are not in set T. For the code that was repaired after set T. Opened once as well
    python proof/set_s.py last 300 out        set V: rows that are neither in set T nor in set U, after the second repair. Opened once as well
    PART=0/6 draws every sixth pack only, so that several computers share the work. The packs are the same however they are shared.

Half of the packs are listed. A quarter are "neighbours": the same medicine with one letter of the batch changed, not listed.
A quarter are "others": another batch, other dates, not listed. Seed 42.
"""
import json
import os
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
MON = "JAN FEB MAR APR MAY JUN JUL AUG SEP OCT NOV DEC".split()
W, H = 1019, 806  # the part of the camera picture that the app reads on an OPPO CPH1933
FONTS = [Path("/usr/share/fonts/truetype"), Path("C:/Windows/Fonts")]
SANS, BOLD, MONO = ("LiberationSans-Regular.ttf", "arial.ttf"), ("LiberationSans-Bold.ttf", "arialbd.ttf"), ("LiberationMono-Bold.ttf", "consolab.ttf")


def font(names, size):
    for d in FONTS:
        for n in names:
            for f in ([d / n] if (d / n).exists() else d.glob("*/" + n)):
                return ImageFont.truetype(str(f), size)
    raise SystemExit(f"no font {names}")


def plain(s):
    return "".join(c for c in s.upper() if c.isalnum() and c.isascii())


def rows():
    out = []
    for name in ("base-2026-10", "update-2026-11"):
        j = json.loads((ROOT / f"app/src/main/assets/lists/{name}.json").read_text(encoding="utf8"))
        out += [dict(zip(j["cols"], r)) for r in j["rows"]]
    return [r for r in out if r["batch"].isascii()]


def dots(text, px, ink, rng):
    """Dot-matrix print, as on strips and cartons."""
    f = font(MONO, 13)
    w = int(f.getlength(text)) + 2
    small = Image.new("L", (w, 15), 0)
    ImageDraw.Draw(small).text((1, 0), text, 255, f)
    out = Image.new("RGBA", (w * px, 15 * px))
    d, r = ImageDraw.Draw(out), px * .58
    for y in range(15):
        for x in range(w):
            if small.getpixel((x, y)) > 110:
                cx, cy = x * px + px / 2 + rng.uniform(-.3, .3), y * px + px / 2 + rng.uniform(-.3, .3)
                d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=ink + (rng.randint(170, 255),))
    return out


def solid(text, size, ink, names):
    f = font(names, size)
    out = Image.new("RGBA", (int(f.getlength(text)) + 4, int(size * 1.3)))
    ImageDraw.Draw(out).text((2, 0), text, ink + (255,), f)
    return out


def day(ym, style):
    y, m = ym.split("-")
    return [f"{m}/{y}", f"{MON[int(m) - 1]}.{y}", f"{MON[int(m) - 1]}-{y[2:]}", f"{m}/{y[2:]}"][style]


def stamp(p, ink, rng):
    """Batch, dates and price. Either with the label before each value, or labels left and values stamped lower on the right."""
    lab = rng.choice([("B.No.", "MFD.", "EXP."), ("Batch No.", "Mfg. Date", "Exp. Date"), ("B. NO", "MFG", "EXPIRY DATE")])
    st = rng.randrange(4)
    values = [p["batch"]] + ([day(p["mfg"], st)] if p["mfg"] else []) + ([day(p["exp"], st)] if p["exp"] else []) + [f"{rng.randint(12, 480)}.{rng.randint(10, 99)}"]
    labels = [lab[0]] + ([lab[1]] if p["mfg"] else []) + ([lab[2]] if p["exp"] else []) + ["M.R.P. Rs."]
    p["split"] = rng.random() < .3
    matrix, px = rng.random() < .6, rng.choice([3, 3, 4])
    write = lambda t: dots(t.upper(), px, ink, rng) if matrix else solid(t, rng.choice([38, 42]), ink, rng.choice([MONO, SANS]))
    parts, y = [], 0
    if p["split"]:
        for a, b in zip(labels, values):
            parts += [(solid(a + " :", 26, (40, 40, 46), SANS), 0, y), (write(b), 260, y + rng.randint(4, 24))]
            y += 15 * px + 14 if matrix else 60
    else:
        sep = rng.choice([" ", ": ", " : ", ""])
        for a, b in zip(labels, values):
            parts.append((write(a + sep + b), 0, y))
            y += 15 * px + 8 if matrix else 56
    w, h = max(x + i.width for i, x, _ in parts), max(yy + i.height for i, _, yy in parts)
    out = Image.new("RGBA", (w, h))
    for i, x, yy in parts:
        out.alpha_composite(i, (x, yy))
    return out


def pack(p, rng):
    """The flat pack and the place of its stamp."""
    kind = rng.choice(["foil", "foil", "carton", "bottle"])
    base = {"foil": (176, 182, 188), "carton": (246, 246, 242), "bottle": (236, 240, 246)}[kind]
    w, h = 1240, 900
    img = Image.new("RGB", (w, h), base)
    d = ImageDraw.Draw(img)
    if kind == "foil":  # a fine pattern pressed into the foil
        for x in range(0, w, 9):
            s = rng.randint(-14, 14)
            d.line((x, 0, x - 60, h), fill=tuple(c + s for c in base), width=9)
        for x in range(0, w, 14):
            for y in range(x % 28 // 2, h, 14):
                d.point((x, y), (225, 228, 232))
    ink = (28, 30, 36) if kind != "foil" else rng.choice([(24, 34, 74), (74, 34, 104), (20, 20, 26)])
    col = rng.choice([(16, 60, 140), (150, 24, 40), (90, 30, 110), (20, 90, 110)])
    title = " ".join((p["brand"] or p["product"]).split())
    y = 34
    for i in range(0, min(len(title), 60), 30):
        d.text((50, y), title[i:i + 30], col, font(BOLD, 46))
        y += 54
    for t in (" ".join(p["product"].split())[:74], "Store below 30 C. Protect from light and moisture.", "Dosage: As directed by the physician."):
        d.text((50, y + 4), t, ink, font(SANS, 25))
        y += 32
    s = stamp(p, ink, rng)
    p["way"] = rng.choice([0, 0, 0, 90, 270]) if s.width < h - 60 else 0
    if p["way"]:
        s = s.rotate(p["way"], expand=True)
        at = (w - s.width - 50, (h - s.height) // 2)
    else:
        s.thumbnail((w - 120, h - y - 130))
        at = (60, y + 14)
    img.paste(s, at, s)
    low = h - 100
    d.text((50, low), ("Manufactured by: " + p["maker"])[:62], ink, font(SANS, 25))
    d.text((50, low + 34), f"Mfg. Lic. No. {rng.randint(10, 99)}/{rng.choice(['UA', 'MB', 'HP'])}/20{rng.randint(10, 24)}", ink, font(SANS, 22))
    d.text((50, 6), "TEST PRINT, NOT A MEDICINE", (120, 120, 120), font(SANS, 19))
    if kind == "foil":  # bubbles of the tablets: soft light and shade across the print
        shade = Image.new("L", (w, h), 128)
        g = ImageDraw.Draw(shade)
        for x in range(120, w, 260):
            for yy in range(150, h, 260):
                g.ellipse((x - 85, yy - 85, x + 85, yy + 85), fill=150)
                g.arc((x - 85, yy - 85, x + 85, yy + 85), 20, 200, fill=80, width=8)
        shade = shade.filter(ImageFilter.GaussianBlur(5))
        img = Image.blend(img, Image.merge("RGB", [shade] * 3), .22)
    if p["worn"]:  # rubbed print
        d = ImageDraw.Draw(img)
        for _ in range(rng.randint(6, 16)):
            x, yy = rng.randint(40, w - 60), rng.randint(150, h - 100)
            d.line((x, yy, x + rng.randint(-120, 120), yy + rng.randint(-60, 60)), fill=base, width=rng.randint(2, 5))
    return img, (at[0], at[1], at[0] + s.width, at[1] + s.height)


def shot(img, box, worn, rng, close=None):
    """One camera picture of the pack: another angle, distance, light and hand each time. [close] is the part held nearer."""
    w, h = img.size
    if close:
        x0, y0, x1, y1 = close
        cx, cy, half = (x0 + x1) / 2, (y0 + y1) / 2, max((x1 - x0) / 2 + 50, ((y1 - y0) / 2 + 50) * W / H)
        view = (cx - half, cy - half * H / W, cx + half, cy + half * H / W)
    else:
        k = rng.uniform(1.0, 1.12)
        half = max(w, h * W / H) / 2 * k
        cx, cy = w / 2 + rng.uniform(-25, 25), h / 2 + rng.uniform(-25, 25)
        view = (cx - half, cy - half * H / W, cx + half, cy + half * H / W)
    j = (view[2] - view[0]) * .035
    q = [(view[0], view[1]), (view[0], view[3]), (view[2], view[3]), (view[2], view[1])]
    q = [c + rng.uniform(-j, j) for xy in q for c in xy]
    out = Image.new("RGB", (w * 2, h * 2), rng.choice([(92, 74, 58), (60, 66, 72), (200, 196, 188)]))
    out.paste(img, (w // 2, h // 2))
    out = out.transform((W, H), Image.Transform.QUAD, [c + (w // 2 if i % 2 == 0 else h // 2) for i, c in enumerate(q)], Image.Resampling.BICUBIC)
    out = out.rotate(rng.uniform(-6, 6), Image.Resampling.BICUBIC, fillcolor=(70, 70, 70))
    if rng.random() < .5:  # a streak of light that moves with the hand
        g = Image.new("L", (W, H), 0)
        x = rng.randint(0, W)
        ImageDraw.Draw(g).polygon([(x, 0), (x + rng.randint(40, 170), 0), (x - 100, H), (x - 260, H)], fill=rng.randint(60, 200 if worn else 130))
        out = Image.composite(Image.new("RGB", (W, H), (255, 255, 255)), out, g.filter(ImageFilter.GaussianBlur(30)))
    out = out.filter(ImageFilter.GaussianBlur(rng.uniform(.9, 2.0) if worn else rng.uniform(.3, 1.2)))
    return Image.blend(out, Image.effect_noise(out.size, 20 if worn else 10).convert("RGB"), .08 if worn else .05)


def packs(name, n):
    all_rows = rows()
    months = {"tune": ("2026-09", "2026-10"), "exam": ("2026-11",), "screen": ("2026-11",), "blind": {min(r["months"]) for r in all_rows if min(r["months"]) < "2026-09"}}["blind" if name in ("fresh", "last") else name]
    taken = {plain(r["batch"]) for r in all_rows}
    rng = random.Random(f"42 {name}")
    new = [r for r in all_rows if min(r["months"]) in months and 3 <= len(plain(r["batch"])) and len(r["batch"]) <= 16 and r["exp"] >= ("2026-01" if name in ("blind", "fresh", "last") else "1")]
    old = [r for r in all_rows if min(r["months"]) < "2026-08" and r["exp"] and len(r["batch"]) <= 16]
    if name in ("fresh", "last"):
        gone = {p["listed"] for s in (("blind",) if name == "fresh" else ("blind", "fresh")) for p in packs(s, 300)}
        new = [r for r in new if r["batch"] not in gone]
    rng.shuffle(new)
    out = []
    for i in range(n):
        kind = ("listed", "neighbour", "listed", "other")[i % 4]
        r = new[i % len(new)] if kind != "other" else rng.choice(old)
        fill = lambda r: {k: r[k] for k in ("id", "batch", "product", "brand", "maker", "mfg", "exp")} | {"listed": r["batch"]}
        p, tries = fill(r) | {"n": i, "kind": kind, "worn": rng.random() < .3}, 0
        while kind != "listed":
            tries += 1
            if tries % 1000 == 0:  # some old batches are one digit long and every such code is listed: take another row
                r = rng.choice(old)
                p |= fill(r)
            c = list(r["batch"])
            at = [k for k, x in enumerate(c) if x.isalnum()]
            for k in rng.sample(at, 1) if kind == "neighbour" else at:
                c[k] = rng.choice("0123456789" if c[k].isdigit() else "ABCDEFGHJKLMNPRSTUVWXY")
            p["batch"] = "".join(c)
            if plain(p["batch"]) not in taken:
                break
        if kind == "other":
            m = rng.randint(1, 30)
            y0, m0 = 2025 + m // 12, m % 12 + 1
            p["mfg"], p["exp"] = f"{y0}-{m0:02d}", f"{y0 + 2}-{m0:02d}"
        out.append(p)
    return out


def main(name, n, to):
    part, of = map(int, os.environ.get("PART", "0/1").split("/"))
    to = Path(to)
    to.mkdir(parents=True, exist_ok=True)
    meta = []
    for p in packs(name, n):
        if p["n"] % of != part:
            continue
        rng = random.Random(f"42 {name} {p['n']}")
        img, box = pack(p, rng)
        for f in range(5):
            shot(img, box, p["worn"], rng).save(to / f"{p['n']:03d}_{f}.jpg", quality=90)
        shot(img, box, p["worn"], rng, box).save(to / f"{p['n']:03d}_stamp.jpg", quality=90)
        shot(img, box, p["worn"], rng, (40, 20, 900, 240)).save(to / f"{p['n']:03d}_name.jpg", quality=90)
        meta.append(p)
    (to / f"packs_{part}.json").write_text(json.dumps(meta, indent=1), encoding="utf8")
    print(len(meta), "packs in", to)


if __name__ == "__main__":
    main(sys.argv[1], int(sys.argv[2]), sys.argv[3])

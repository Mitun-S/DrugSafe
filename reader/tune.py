"""Teaches the small reader real printed dates and made strip print. Runs on GitHub, never on the phone.

    python reader/tune.py data  Products-Real.zip lines.bin     cuts the lines out, draws made ones
    python reader/tune.py teach lines.bin a out/                 one setting (a to h); writes rec.onnx and the scores
Real photos: ExpDate, "Products-Real", training part only (Seker and Ahn 2022, CC BY 4.0). Its evaluation part is not opened here.
Only weights change. The network, its letters and its size stay the same. Seed 42.
"""
import io
import json
import pickle
import random
import re
import sys
import zipfile
from multiprocessing import Pool
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
MODEL = ROOT / "reader/models/rec_untouched.onnx"
LETTERS = (ROOT / "reader/src/main/resources/letters.txt").read_text(encoding="utf8").split("\n")
AT = {c: i for i, c in enumerate(LETTERS) if i and len(c) == 1}
MON = "JAN FEB MAR APR MAY JUN JUL AUG SEP OCT NOV DEC".split()
SETTINGS = {  # learning speed, how often a real line is shown, only the last layers, share of worn print
    "a": dict(lr=3e-4, real=2, last=False, worn=.35), "b": dict(lr=1e-3, real=2, last=False, worn=.35), "c": dict(lr=1e-4, real=2, last=False, worn=.35), "d": dict(lr=1e-3, real=2, last=True, worn=.35),
    "e": dict(lr=3e-4, real=5, last=False, worn=.35), "f": dict(lr=3e-4, real=0, last=False, worn=.35), "g": dict(lr=1e-3, real=5, last=False, worn=.35), "h": dict(lr=6e-4, real=2, last=False, worn=.6)}


def plain(s):
    return re.sub(r"[^A-Z0-9]", "", s.upper())


def packed(img, q=88):
    b = io.BytesIO()
    img.convert("RGB").save(b, "JPEG", quality=q)
    return b.getvalue()


def line(img):
    """As the app does it: 48 high, the width follows. Widths go in steps, so that lines of one width can be learned together."""
    w = int(np.clip(round(48 * img.width / max(1, img.height) / 32) * 32, 64, 960))
    return img.convert("RGB").resize((w, 48), Image.BILINEAR)


def real(path):
    """(photo, picture of the line, text) for every date in the training part that runs across the photo."""
    out, z = [], zipfile.ZipFile(path)
    notes = json.loads(z.read("Products-Real/train/annotations.json"))
    names = sorted(notes)
    random.Random(42).shuffle(names)
    kept_aside, rng = set(names[:200]), random.Random(7)
    for n in names:
        img = Image.open(io.BytesIO(z.read(f"Products-Real/train/images/{n}"))).convert("RGB")
        for a in notes[n]["ann"]:
            t = (a.get("transcription") or "").strip()
            x0, y0, x1, y1 = a["bbox"]
            h, w = y1 - y0, x1 - x0
            if len(plain(t)) < 4 or h < 6 or w < 1.5 * h or any(c not in AT for c in t):
                continue
            for k in range(1 if n in kept_aside else 3):
                m = (.1, .1, .1, .1) if n in kept_aside else [rng.uniform(-.03, .28) for _ in range(4)]
                cut = img.crop((int(x0 - h * m[0] * 1.5), int(y0 - h * m[1]), int(x1 + h * m[2] * 1.5), int(y1 + h * m[3])))
                out.append((n in kept_aside, packed(line(cut)), t))
    return [(b, t) for aside, b, t in out if not aside], [(b, t) for aside, b, t in out if aside]


FACES = None


def faces():
    global FACES
    if FACES is None:
        good = ("Liberation", "DejaVu", "Free", "OCR", "Inconsolata", "Ubuntu", "Lato", "OpenSans", "Roboto")
        FACES = [f for f in Path("/usr/share/fonts").rglob("*.[to]tf") if any(g.lower() in f.name.lower() for g in good) and not re.search("Italic|Oblique|Symbol|Math|Dingbat", f.name)]
        assert len(FACES) >= 12, FACES
    return FACES


def code(rng, like):
    """A made-up batch in the form of a real one: digits stay digits, letters stay letters. Zeros and look-alikes come often."""
    return "".join(rng.choice("0000112345566788899") if c.isdigit() else rng.choice("ABCDEFGHIJKLMNOPQRSTUVWXYZBSOGZ") if c.isalpha() else c for c in like.upper())


def words(rng, rows):
    r, p = rng.choice(rows), rng.random()
    if p < .5:
        c = code(rng, r["batch"])
        return rng.choice(["", "", "B.No.", "B.No. ", "Batch No. ", "B. NO: ", "B.NO:", "BATCH NO.", "LOT "]) + c, "code"
    if p < .75:
        m, y = rng.randint(1, 12), rng.randint(2023, 2031)
        d = rng.choice([f"{m:02d}/{y}", f"{MON[m - 1]}.{y}", f"{MON[m - 1]}-{y % 100}", f"{m:02d}/{y % 100}", f"{MON[m - 1]} {y}", f"{rng.randint(1, 28):02d}/{m:02d}/{y}"])
        return rng.choice(["", "EXP.", "EXP. ", "MFD.", "EXP: ", "Exp. Date: ", "MFG ", "EXPIRY DATE: "]) + d, "date"
    if p < .8:
        return f"M.R.P. Rs.{rng.randint(12, 480)}.{rng.randint(10, 99)}", "date"
    return " ".join(rng.choice([r["product"], r["maker"], r["brand"] or r["product"]]).split())[:rng.randint(14, 46)].strip(), "name"


def dots(text, px, ink, rng, face):
    f = ImageFont.truetype(str(face), 13)
    w = int(f.getlength(text)) + 2
    small = Image.new("L", (w, 16), 0)
    ImageDraw.Draw(small).text((1, 0), text, 255, f)
    out = Image.new("RGBA", (w * px, 16 * px))
    d, r = ImageDraw.Draw(out), px * rng.uniform(.42, .66)
    for y in range(16):
        for x in range(w):
            if small.getpixel((x, y)) > 110:
                cx, cy = x * px + px / 2 + rng.uniform(-.4, .4), y * px + px / 2 + rng.uniform(-.4, .4)
                d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=ink + (rng.randint(150, 255),))
    return out


def made(job):
    """One made line: printed, crooked, blurred, small, as the camera sees it."""
    seed, rows = job
    rng, far = random.Random(seed), np.random.default_rng(seed)
    text, kind = words(rng, rows)
    text = "".join(c for c in text if c in AT)
    if len(text.strip()) < 2:
        return None
    text = text.strip()
    worn = rng.random() < .35
    light = rng.random() < .2  # light print on dark ground
    base = tuple(rng.randint(20, 90) for _ in range(3)) if light else tuple([rng.randint(150, 252)] * 3)
    ink = tuple([rng.randint(200, 255)] * 3) if light else rng.choice([(24, 34, 74), (74, 34, 104), (20, 20, 26), (28, 30, 36), (90, 24, 30)])
    face = rng.choice(faces())
    if kind != "name" and rng.random() < .55:
        mono = [f for f in faces() if re.search("Mono|OCR|Incons", f.name)]
        s = dots(text, rng.choice([3, 4]), ink, rng, rng.choice(mono))
    else:
        f = ImageFont.truetype(str(face), 40)
        s = Image.new("RGBA", (int(f.getlength(text)) + 6, 56))
        ImageDraw.Draw(s).text((3, 2), text, ink + (255,), f)
    s = s.crop(s.getbbox())
    pad = [int(s.height * rng.uniform(.04, .3)) for _ in range(4)]
    img = Image.new("RGB", (s.width + pad[0] + pad[2], s.height + pad[1] + pad[3]), base)
    d = ImageDraw.Draw(img)
    if rng.random() < .5:  # pressed foil
        step = rng.randint(6, 16)
        for x in range(0, img.width + 40, step):
            k = rng.randint(-22, 22)
            d.line((x, 0, x - 20, img.height), fill=tuple(int(np.clip(c + k, 0, 255)) for c in base), width=step)
    img.paste(s, (pad[0], pad[1]), s)
    if worn:  # pieces of the print are gone
        for _ in range(rng.randint(1, 5)):
            x, y, r = rng.randint(0, img.width), rng.randint(0, img.height), rng.uniform(1.5, img.height * .1)
            d.ellipse((x - r * 2, y - r / 2, x + r * 2, y + r / 2), fill=base)
    img = img.rotate(rng.uniform(-1.6, 1.6), Image.BICUBIC, fillcolor=base)
    small = rng.uniform(11, 40) if not worn else rng.uniform(10, 26)
    img = img.filter(ImageFilter.GaussianBlur(rng.uniform(0, img.height / small * .55))).resize((max(8, int(img.width * small / img.height * rng.uniform(.92, 1.08))), int(small)), Image.BILINEAR)
    a = np.asarray(img).astype("float32")
    a = a * np.linspace(rng.uniform(.65, 1), rng.uniform(.8, 1.15), a.shape[1])[None, :, None] + far.normal(0, rng.uniform(0, 7), a.shape)
    return packed(line(Image.fromarray(a.clip(0, 255).astype("uint8"))), rng.randint(60, 92)), text, kind, worn


def data(path, target):
    rows = json.loads((ROOT / "app/src/main/assets/lists/base-2026-10.json").read_text(encoding="utf8"))
    rows = [r for r in (dict(zip(rows["cols"], r)) for r in rows["rows"]) if r["months"][0] < "2026-09" and r["batch"].isascii()]  # later months belong to the tests
    learn, aside = real(path)
    with Pool() as p:
        lines = [x for x in p.imap(made, ((s, rows) for s in range(34_000)), 200) if x]
        check = [x for x in p.imap(made, ((s, rows) for s in range(1_000_000, 1_003_000)), 100) if x]
    Path(target).write_bytes(pickle.dumps(dict(real=learn, real_aside=aside, made=lines, made_aside=check)))
    print("real lines", len(learn), "aside", len(aside), "made", len(lines), "aside", len(check))


def tensor(jpg, torch):
    a = np.asarray(Image.open(io.BytesIO(jpg))).astype("float32")
    return torch.from_numpy(a / 127.5 - 1).permute(2, 0, 1)


def edits(a, b):
    row = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        prev, row[0] = row[0], i
        for j, y in enumerate(b, 1):
            prev, row[j] = row[j], min(row[j] + 1, row[j - 1] + 1, prev + (x != y))
    return row[-1]


def teach(source, name, target):
    import onnx
    import torch
    from onnx import numpy_helper
    from onnx2torch import convert
    torch.manual_seed(42)
    rng, how, d = random.Random(42), SETTINGS[name], pickle.loads(Path(source).read_bytes())  # nosec B301: a file this script wrote itself, one job before
    graph = onnx.load(MODEL)
    net = convert(graph)
    net.eval()  # the network keeps its own averages
    for n, b in list(net.initializers.named_buffers()):  # letters and layer scales are plain numbers in the file: make them learnable
        if b.is_floating_point() and b.numel() > 1:
            delattr(net.initializers, n)
            net.initializers.register_parameter(n, torch.nn.Parameter(b.clone()))
    home, used = {}, set()
    for n, p in net.named_parameters():  # which weight of the file is it? Weights that cannot be told apart stay as they are
        same = [t.name for t in graph.graph.initializer if t.name not in used and tuple(t.dims) == tuple(p.shape) and np.array_equal(numpy_helper.to_array(t), p.detach().numpy())]
        p.requires_grad = len(same) == 1 and (not how["last"] or p.shape[-1] == len(LETTERS) or n.startswith(("Conv/35", "Conv/36", "BatchNormalization/3")))
        if len(same) == 1:
            home[n] = same[0]
            used.add(same[0])
    learn = [p for p in net.parameters() if p.requires_grad]
    print(name, how, "learns", sum(p.numel() for p in learn), "of", sum(p.numel() for p in net.parameters()), "numbers")

    def read(jpgs):
        with torch.no_grad():
            out = net(torch.stack([tensor(j, torch) for j in jpgs])).argmax(-1).tolist()
        return ["".join(LETTERS[c] for i, c in enumerate(r) if c and (i == 0 or r[i - 1] != c)) for r in out]

    def readall(jpgs):
        by, got = {}, [None] * len(jpgs)
        for i, j in enumerate(jpgs):
            by.setdefault(Image.open(io.BytesIO(j)).width, []).append(i)
        for v in by.values():
            for k in range(0, len(v), 32):
                for i, t in zip(v[k:k + 32], read([jpgs[i] for i in v[k:k + 32]])):
                    got[i] = t
        return got

    def score():
        out = {}
        for part, xs in (("real", [(b, t) for b, t in d["real_aside"]]), ("code", [x[:2] for x in d["made_aside"] if x[2] == "code"]), ("name", [x[:2] for x in d["made_aside"] if x[2] == "name"])):
            pairs = [(plain(g), plain(t)) for g, (_, t) in zip(readall([x[0] for x in xs]), xs)]
            out[part] = dict(lines=len(pairs), letters_wrong=round(sum(edits(g, t) for g, t in pairs) / sum(len(t) for _, t in pairs), 5), whole=round(sum(g == t for g, t in pairs) / len(pairs), 4))
        return out

    before = score()
    print("untouched", json.dumps(before), flush=True)
    # The labels of the real set do not always repeat the dots and blanks of the print. Where the reader has all letters right already, its own dots are kept.
    lines = [(b, g if plain(g) == plain(t) else t) for g, (b, t) in zip(readall([b for b, _ in d["real"]]), d["real"])] * how["real"]
    worn = [x for x in d["made"] if x[3]]
    clear = [x for x in d["made"] if not x[3]]
    n = min(22_000, int(len(worn) / how["worn"]))
    lines += [x[:2] for x in worn[:int(n * how["worn"])] + clear[:int(n * (1 - how["worn"]))]]
    by = {}
    for b, t in lines:
        w = Image.open(io.BytesIO(b)).width
        if len(t) * 2 + 1 <= w // 8:  # a line too narrow for its letters teaches nothing
            by.setdefault(w, []).append((b, t))
    rounds, size = 4, 32
    steps = rounds * sum(-(-len(v) // size) for v in by.values())
    opt = torch.optim.AdamW(learn, how["lr"], weight_decay=.01)
    plan = torch.optim.lr_scheduler.OneCycleLR(opt, how["lr"], total_steps=steps + 1, pct_start=.08)
    lost = torch.nn.CTCLoss(blank=0, zero_infinity=True)
    best, keep, log = -1e9, None, []
    for r in range(rounds):
        jobs = []
        for v in by.values():
            rng.shuffle(v)
            jobs += [v[k:k + size] for k in range(0, len(v), size)]
        rng.shuffle(jobs)
        total = 0
        for job in jobs:
            x = torch.stack([tensor(b, torch) for b, _ in job])
            x = ((x + 1) * torch.empty(len(job), 1, 1, 1).uniform_(.75, 1.2) - 1).clamp(-1, 1)
            y = net(x).clamp_min(1e-8).log().permute(1, 0, 2)
            loss = lost(y, torch.tensor([AT[c] for _, t in job for c in t]), torch.full((len(job),), y.shape[0]), torch.tensor([len(t) for _, t in job]))
            opt.zero_grad()
            loss.backward()
            torch.nn.utils.clip_grad_norm_(learn, 5)
            opt.step()
            plan.step()
            total += loss.item()
        s = score()
        # better on real dates and on made codes, and names not worse than allowed
        good = (s["real"]["whole"] - before["real"]["whole"]) + (before["code"]["letters_wrong"] - s["code"]["letters_wrong"]) * 3 - 9 * (s["name"]["letters_wrong"] > before["name"]["letters_wrong"] + .002)
        log.append(dict(round=r + 1, loss=round(total / len(jobs), 4), good=round(good, 4), **s))
        print(json.dumps(log[-1]), flush=True)
        if good > best:
            best, keep = good, {n: p.detach().numpy().copy() for n, p in net.named_parameters()}
    for t in graph.graph.initializer:
        for n, h in home.items():
            if h == t.name:
                t.CopyFrom(numpy_helper.from_array(keep[n].astype(numpy_helper.to_array(t).dtype), t.name))
    out = Path(target)
    out.mkdir(parents=True, exist_ok=True)
    onnx.checker.check_model(graph)
    onnx.save(graph, out / "rec.onnx")
    (out / "tuned.json").write_text(json.dumps(dict(setting=name, how=how, untouched=before, rounds=log, best=round(best, 4)), indent=1))


if __name__ == "__main__":
    {"data": data, "teach": teach}[sys.argv[1]](*sys.argv[2:])

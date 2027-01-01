"""The sample packs and the sample bill of the live page and the film, in demo/box. Everything here is drawn.

python proof/demo_box.py demo/box
"""
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw

from set_s import BOLD, MONO, SANS, font, shot

# Batches SR-13 and GTDI6068 are on the official lists, the second one only on the list of November 2026. The demo names and their batches are made up.
PACKS = [
    ("1_coldrif", "Coldrif Syrup", "Coldrif Syrup (Paracetamol, Phenylephrine Hydrochloride, Chlorpheniramine Syrup)", "SR-13", "05/2025", "04/2027", "Sresan Pharmaceutical Manufacturer", (150, 24, 40)),
    ("2_ciszole", "CISZOLE-400", "Albendazole Tablets IP 400 mg", "GTDI6068", "09/2026", "08/2028", "Francis Remedies (India) Pvt. Ltd", (20, 90, 110)),
    ("3_cold", "Demo Coldaway", "Each tablet contains: Cetirizine Hydrochloride IP 5 mg, Paracetamol IP 325 mg, Phenylephrine Hydrochloride IP 5 mg", "XCW60219", "02/2026", "01/2029", "Example Remedies", (90, 30, 110)),
    ("4_fever", "Demo Feverin 650", "Paracetamol Tablets IP 650 mg", "XFV51288", "12/2025", "11/2028", "Example Labs", (16, 60, 140)),
    ("5_blood", "Demo Warfin 5", "Warfarin Sodium Tablets IP 5 mg", "XWR26441", "05/2026", "04/2028", "Example Healthcare", (150, 24, 40)),
    ("6_heart", "Demo Heartcare 75", "Aspirin Gastro-resistant Tablets IP 75 mg", "XAS70335", "03/2026", "02/2028", "Example Labs", (20, 90, 60)),
    ("7_stomach", "Demo Pantocare", "Pantoprazole Gastro-resistant Tablets IP 40 mg", "XPN40127", "01/2026", "12/2028", "Example Remedies", (120, 70, 10)),
]
BILL = [("TELMAVIO 40 TAB", "ARV", "XTM40917", "11/28", "1", "112.40"), ("DOLORIN 650 TAB", "KES", "XDL90101", "09/28", "2", "61.20"), ("METFORD 500 TAB", "NWP", "XMF33871", "03/28", "3", "94.50"), ("PANTOCARE 40 TAB", "BLU", "XPN40127", "12/28", "1", "88.00")]


def pack(name, parts, batch, mfg, exp, maker, col):
    w, h = 1240, 900
    img = Image.new("RGB", (w, h), (247, 247, 243))
    d, ink = ImageDraw.Draw(img), (28, 30, 36)
    d.rectangle((0, 0, w, 54), fill=col)
    d.text((50, 12), "TEST PRINT, NOT A MEDICINE", (255, 255, 255), font(SANS, 24))
    d.text((50, 84), name, col, font(BOLD, 74))
    y, line = 184, ""
    for word in parts.split() + [None]:
        if word is None or font(SANS, 33).getlength(line + word) > w - 110:
            d.text((50, y), line, ink, font(SANS, 33))
            y, line = y + 44, ""
        line += (word or "") + " "
    top = y + 26
    for k, (a, b) in enumerate((("B.No.", batch), ("MFD.", mfg), ("EXP.", exp), ("M.R.P. Rs.", "96.50"))):
        d.text((50, top + k * 64), f"{a} {b}", ink, font(MONO, 50))
    d.text((50, h - 92), "Manufactured by: " + maker, ink, font(SANS, 26))
    d.text((50, h - 54), "Mfg. Lic. No. 70/UA/2023", ink, font(SANS, 24))
    return img, (40, top - 10, 900, top + 260)


def bill():
    w, h = 1700, 1150
    img = Image.new("RGB", (w, h), (178, 164, 142))
    d, ink = ImageDraw.Draw(img), (35, 35, 45)
    d.rectangle((50, 40, w - 50, h - 40), fill=(246, 245, 240))
    d.text((90, 76), "EXAMPLE MEDICALS", ink, font(BOLD, 48))
    d.text((90, 142), "MADE BILL, NOT A REAL ONE", ink, font(SANS, 28))
    d.text((90, 184), "Bill No. 1042   Date 02/01/2027   Patient: Cash", ink, font(SANS, 28))
    at = (90, 170, 660, 800, 1060, 1200, 1330)
    for x, t in zip(at, ("S.No", "Particulars", "Mfr", "Batch", "Exp", "Qty", "Amount")):
        d.text((x + (10 if x == 170 else 0), 270), t, ink, font(BOLD, 30))
    d.line((80, 262, w - 90, 262), ink, 2)
    d.line((80, 314, w - 90, 314), ink, 2)
    for n, row in enumerate(BILL):
        for x, t in zip(at, (str(n + 1),) + row):
            d.text((x + (10 if x == 170 else 0), 336 + n * 58), t, ink, font(SANS, 30))
    d.text((1060, 336 + len(BILL) * 58 + 24), "Total", ink, font(BOLD, 30))
    d.text((1330, 336 + len(BILL) * 58 + 24), "356.10", ink, font(BOLD, 30))
    d.text((90, h - 120), "Goods once sold will not be taken back", ink, font(SANS, 26))
    return img.rotate(.8, Image.Resampling.BICUBIC, fillcolor=(178, 164, 142))


if __name__ == "__main__":
    to = Path(sys.argv[1])
    to.mkdir(parents=True, exist_ok=True)
    for name, *p in PACKS:
        img, box = pack(*p)
        shot(img, box, False, random.Random(f"42 {name}")).save(to / f"{name}.jpg", quality=88)
    bill().save(to / "bill.jpg", quality=86)
    print(len(PACKS), "packs and a bill in", to)

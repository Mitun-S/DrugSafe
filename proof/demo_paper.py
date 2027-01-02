"""The sample prescription of the live page: four real handwritten words from RxHandBD (MIT, prescriptions in Bangladesh), put on one sheet.
No patient and no doctor stand on it, and the four medicines never stood together on one prescription.

python proof/demo_paper.py RxHandBD.zip demo/box/prescription.jpg      the zip: https://zenodo.org/records/18478741
"""
import io
import sys
import zipfile

from PIL import Image, ImageChops, ImageOps

WORDS = ["P3112", "P4344", "P3113", "P3101"]  # Paracetamol, Ibuprofen, Omeprazole, Ceftriaxone, all from the learning part

with zipfile.ZipFile(sys.argv[1]) as z:
    path = {n.split("/")[-1][:5]: n for n in z.namelist() if n.startswith("Train") and n.endswith(".jpg")}
    sheet = Image.new("L", (1000, 1300), 246)
    for i, w in enumerate(WORDS):
        word = ImageOps.autocontrast(Image.open(io.BytesIO(z.read(path[w]))).convert("L"), cutoff=(1, 30)).resize((760, 290), Image.Resampling.BICUBIC)  # the set squeezes every word into a square
        at = (110, 30 + i * 310)
        sheet.paste(ImageChops.darker(sheet.crop((*at, at[0] + 760, at[1] + 290)), word.point(lambda v: min(246, v))), at)
sheet.save(sys.argv[2], quality=88)

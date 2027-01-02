"""Writes docs/TECHNICAL_AND_TESTS.html, the one paper about how it works and how it was tested. The numbers come from proof/box.json and the lists in the app.

    python proof/paper.py      then print the page to docs/TECHNICAL_AND_TESTS.pdf with a browser
"""
import html
import json
import re
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
rows = json.loads((HERE / "box.json").read_text(encoding="utf8"))["rows"]
runs = json.loads((HERE / "box_runs.json").read_text(encoding="utf8"))
load = lambda p: json.loads((ROOT / p).read_text(encoding="utf8"))
res = "brain/src/main/resources/"
bans, dangers = len(load(res + "bans.json")["bans"]), load(res + "dangers.json")
old = load("proof/results.json")["exam"]


def find(start):
    hit = [r["result"] for r in rows if r["mark"].startswith(start)]
    assert hit, start
    return hit[0]


batches = f"{int(find('Every listed batch').split(' of ')[1]):,}"
SETS = (("T, before any repair", "Blind set T, 300 new made packs, opened once, before any repair"), ("U, after the first repair", "Set U, 300 other new packs, opened once, after the first repair"), ("V, after the second repair", "Set V, 300 more new packs, opened once, after the second repair"))
sets = "".join(f"<tr><td>{n}</td><td class='{'bad' if find(k + ': listed packs called')[0] != '0' else ''}'>{find(k + ': listed packs called')}</td><td>{find(k + ': other packs called')}</td><td>{find(k + ': listed packs with')}</td><td>{find(k + ': the same work again')}</td></tr>" for n, k in SETS)
rest = "".join(f"<tr><td>{html.escape(r['mark'])}</td><td>{html.escape(r['result'])}</td><td class='{'bad' if r['met'] is False else ''}'>{'met' if r['met'] else 'missed' if r['met'] is False else ''}</td></tr>" for r in rows if not r["mark"].startswith(tuple(k for _, k in SETS)))
rival = "".join(f"<tr><td>{n}</td><td>{old[k]['listed_called_not_listed']} of 150</td><td>{old[k]['other_match'] + old[k]['neighbour_match']} of 150</td></tr>" for k, n in (("exact", "Exact search"), ("fuzzy", "Fuzzy search (RapidFuzz)"), ("one", "Our rule, one picture"), ("many", "Our rule, several pictures")))

page = f"""<!doctype html><html lang="en"><meta charset="utf-8"><title>DrugSafe-Link: Technical and Tests</title><style>
@page {{ size: A4; margin: 17mm 17mm 16mm }} body {{ font: 10.3pt/1.45 "Segoe UI", Arial, sans-serif; color: #0E1726; max-width: 176mm; margin: auto }}
h1 {{ font-size: 23pt; line-height: 1.15; margin: 0 0 2mm }} h2 {{ font-size: 14pt; margin: 7mm 0 2mm; break-after: avoid }} h3 {{ font-size: 11pt; margin: 4mm 0 1mm; break-after: avoid }}
p, ul, ol {{ margin: 0 0 2.4mm }} ul, ol {{ padding-left: 5mm }} li {{ margin-bottom: .8mm }} .grey {{ color: #4A5568 }} .big {{ font-size: 12pt }}
table {{ border-collapse: collapse; width: 100%; margin: 1.5mm 0 3.5mm; font-size: 9.2pt }} td, th {{ text-align: left; vertical-align: top; padding: 1.1mm 2mm; border-bottom: .2mm solid #D5DAE3 }} th {{ background: #0E1726; color: #fff; font-weight: 600 }} tr {{ break-inside: avoid }}
.bad {{ color: #C4121A; font-weight: 700 }} img {{ width: 100% }} figure {{ margin: 2mm 0 3mm; break-inside: avoid }} figcaption {{ font-size: 8.6pt; color: #4A5568 }} code {{ font-size: 9pt }}
.flow {{ display: flex; gap: 2mm; align-items: stretch; margin: 2mm 0 }} .flow div {{ flex: 1; background: #EEF1F7; border-radius: 1.5mm; padding: 1.6mm 2mm; font-size: 8.8pt; line-height: 1.3 }} .flow b {{ display: block }} .flow span {{ align-self: center; color: #4A5568 }}
</style>
<h1>DrugSafe-Link<br>Technical and Tests</h1>
<p class="grey">Team codersnextDoor, SKCET Coimbatore. INCURSION 2027, FH-2, Last-Mile Recall. 2 January 2027. Code, tests and every result: github.com/Mitun-S/DrugSafe</p>
<p class="big">Show your medicines once. The app finds dangers that no eye can see, tells you what to do with each pack, and checks the whole box again with every new official list. Without internet.</p>

<h2>1. The problem</h2>
<p>Every month laboratories of the government in India name batches that failed their tests. The November 2026 list alone names 305. They are PDF tables with small codes. The person who holds the pack cannot search them by eye. In October 2025 the World Health Organization warned about the cough syrup Coldrif, batch SR-13. The batch stood on a public list, and a family had no practical way to know.</p>

<h2>2. What the person sees</h2>
<figure><img src="img/box.png" alt="Four screens of the app"><figcaption>Pack after pack, the result for the whole box, the packs that need a question, the card for the pharmacist. Pictures drawn by the app on GitHub, with made packs.</figcaption></figure>
<p>One round through the drawer, no button. Then one list in three groups: <b>Do not take</b>, <b>Ask first</b>, <b>Nothing found</b>. The app looks for a failed batch ({batches} listed batches), an expiry that is over, one of {bans} combinations named in government orders, the same ingredient twice, {len(dangers['pairs'])} pairs of medicines that need a question, and {len(dangers['child'])} rules for children. Each warning names its official page. "Nothing found" comes with the line that this is no proof.</p>

<h2>3. How it works</h2>
<div class="flow"><div><b>Camera</b>Pictures stay in memory and are not saved</div><span>&rsaquo;</span><div><b>Find and read print</b>PP-OCRv6 tiny on ONNX Runtime</div><span>&rsaquo;</span><div><b>Batch, expiry, name</b>Several pictures vote, letter by letter</div><span>&rsaquo;</span><div><b>Closed list and rule</b>Fixed rules, no AI model</div><span>&rsaquo;</span><div><b>Answer</b>or the one fact still missing</div></div>
<h3>The rule</h3>
<ul><li>A batch code alone never gives "Match". Expiry and name or maker must agree too.</li>
<li>"Not listed" needs pictures that agree letter for letter. A guess never gives it.</li>
<li>A code that is only a piece of a listed one is asked about, never called "Not listed", when expiry, medicine or maker agree.</li>
<li>No answer at all without a sign of a medicine in view. A food pack has a batch and a date too.</li>
<li>After 8 seconds without an answer the app offers a photo or typing. No scan is without an end.</li>
<li>The two small networks only read letters. No AI model decides an answer.</li></ul>
<h3>The box</h3>
<ul><li>A combination is named only when all ingredients are the same as in the order, none more and none less. Courts have stopped some orders, so the app says "order names this combination", not "illegal".</li>
<li>An unknown word in the composition means "not complete", and then no order is named.</li>
<li>An edit by the person never takes a warning away that the camera gave.</li></ul>
<h3>The lists</h3>
<p>Two programs, pdfplumber and Camelot, read each PDF and must agree on batch and expiry. A row that fails a check goes to a person. The finished list gets an Ed25519 seal. The phone takes a list only when the seal is right and the list is newer. It passes from phone to phone as a moving QR code, without internet.</p>
<h3>Parts</h3>
<table><tr><th>Part</th><th>Made with</th></tr>
<tr><td>Android app, Android 8 and newer, 34 MB</td><td>Kotlin, Jetpack Compose, CameraX, ONNX Runtime, zxing-cpp, Android Keystore (AES-GCM)</td></tr>
<tr><td>Live page, same code compiled to JavaScript</td><td>Kotlin/JS, ONNX Runtime Web in a worker, Svelte, Vite. No server</td></tr>
<tr><td>Recall board for shop, supplier and inspector (optional)</td><td>FastAPI, PostgreSQL, Svelte, live updates, a chained log</td></tr>
<tr><td>Lists</td><td>pdfplumber, Camelot, DuckDB, Splink for the points of the rule</td></tr></table>

<h2>4. How we tested</h2>
<ol><li><b>Marks first.</b> Each mark was fixed in a file before the code it judges. No mark was lowered after a result.</li>
<li><b>Blind sets, opened once.</b> We did not look at them before. What came out stays in the table.</li>
<li><b>Faults planted on purpose.</b> We broke the code in {find('Faults planted').split(' of ')[1]} places, one at a time. A test must notice each one.</li>
<li><b>Everything twice,</b> on GitHub, on Android emulators and in three browsers with the network off.</li></ol>
<p><b>What the packs are:</b> pictures drawn by a program around real listed batches, with changed fonts, wear, light and angle. They are not photos of real packs. Boxes and bills are made in the same way.</p>

<h3>The exam of the scan: three sets, 300 packs each</h3>
<table style="break-inside:avoid"><tr><th>Set</th><th>Listed packs called "Not listed", mark 0</th><th>Other packs called "Match", mark 0</th><th>Listed: Match, Near match, no answer</th><th>Packs that differ the second time</th></tr>{sets}</table>
<p><b>The first two sets missed the most important mark.</b> In set T the label stood far from the stamp, and the app trusted scraps of letters beside the label. In set U some batches had a gap, such as "CMT242 202B", as hundreds of them have in the official files, and the app read only the first piece. Both causes were repaired, each time the same failing packs were tried again, and a new set was opened. After set V nothing was changed any more. 0 of 150 is not proof of zero: up to about 2.5% could still be missed.</p>

<h3>Everything else</h3>
<table><tr><th>Mark</th><th>Result</th><th></th></tr>{rest}</table>

<h3>Against simpler ways</h3>
<p>Measured with the old scan, on its own set of 300 made packs, all ways on the same pictures.</p>
<table><tr><th>Way</th><th>Listed packs called "Not listed"</th><th>Other packs called "Match"</th></tr>{rival}</table>
<p>The older version also missed marks: first camera picture within 1.5 seconds on the emulator, growth of memory, server speed on older processors, and matching alone on later months. They stand in <code>proof/RESULTS.md</code>.</p>

<h2>5. Security and privacy</h2>
<ul><li>The app has no permission to use the internet. The build stops if one appears in the finished app.</li>
<li>The box is kept encrypted with a key that stays in the phone. Nothing about a person is asked for.</li>
<li>We attacked photo, bill, list file, square code and edit page with strange input. One hole was found in the last round: a false date could stop the check of the box. It is closed, and a planted fault keeps watch.</li>
<li>Semgrep, Bandit, pip-audit, Trivy, Gitleaks and Android Lint run on GitHub.</li></ul>

<h2>6. Cost and size</h2>
<p>A check costs nothing: no server, no account, no network. A new month is one sealed file, 305 rows for November 2026. The same file serves one phone or a whole country. The board is needed only by shops, suppliers and inspectors who want to see what was set aside.</p>

<h2>7. What is not proven</h2>
<ul><li>How well real packs are read. Free photos of packs with a readable batch could not be found.</li>
<li>Speed, camera and zoom on many real phones. The times come from emulators.</li>
<li>Real bills. Nobody has given us one.</li>
<li>No doctor or pharmacist has checked the warnings and the care page. No native speaker has checked Tamil and Hindi. The app says so.</li>
<li>No real shop, supplier or inspector has used the board.</li>
<li>CDSCO asks for permission before its contents are reproduced. We must ask before a pilot.</li>
<li>Most medicines are never tested by anyone. A pack that is on no list can still be bad.</li></ul>
<p><b>Next step, not agreed with anyone yet:</b> 30 days with 5 shops and 1 inspector, real strips, counted misses. Go on only if no listed pack was called "Not listed".</p>

<h2>8. Do it again</h2>
<p>The results come from these runs on GitHub: {", ".join(f"{k} {', '.join(str(x) for x in v)}" for k, v in runs.items())}. <code>python proof/box.py</code> reads their logs and writes the tables. Seed 42 everywhere.</p>
<p class="grey">Sources: CDSCO and state lists of failed medicines; Gazette orders listed by CDSCO; WHO medical product alert 5/2025; NHS and FDA pages named in <code>dangers.json</code>; Open Images V7 and ExpDate (Seker and Ahn 2022), CC BY 4.0. Licences: <code>docs/DATA.md</code>. An AI coding assistant helped to write the code, the tests and this paper.</p></html>"""
assert not re.search("[\u2013\u2014]", page)
(ROOT / "docs/TECHNICAL_AND_TESTS.html").write_text(page, encoding="utf8", newline="\n")

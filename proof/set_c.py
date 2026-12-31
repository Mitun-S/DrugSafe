"""Set C: 60 made packs on the laptop screen, scanned by a person with a real phone. Once.

    python proof/set_c.py make FOLDER          draws the packs and one page, FOLDER/index.html
    python proof/set_c.py score set_c.json     counts what the person pressed
"""
import base64
import io
import json
import random
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from set_s import pack, packs  # noqa: E402

N = 60
PAGE = """<!doctype html><html lang="en"><meta charset="utf-8"><title>Set C</title>
<style>body{margin:0;font:20px/1.4 system-ui;background:#fff;color:#0e1726;display:grid;grid-template-rows:1fr auto;height:100vh}
main{display:grid;place-items:center;overflow:hidden}img{max-width:96vw;max-height:78vh}
footer{display:flex;gap:10px;padding:12px;align-items:center;flex-wrap:wrap;justify-content:center}button{font:inherit;padding:12px 18px;border:2px solid #0e1726;border-radius:8px;background:#fff;cursor:pointer}button:focus-visible{outline:4px solid #1f3fbf}</style>
<main id="m"></main><footer><span id="n"></span><button data-a="MATCH">1 Match</button><button data-a="NEAR">2 Near match</button><button data-a="NOT_LISTED">3 Not listed</button><button data-a="NONE">4 No answer after 10 s</button><button id="b">Back</button></footer>
<script>const P=__PACKS__,K="drugsafe-set-c";let S=JSON.parse(localStorage.getItem(K)||"[]");
function show(){const i=S.length;if(i<P.length){m.innerHTML="";const g=new Image;g.src=P[i].src;g.alt="made pack";m.append(g);n.textContent=(i+1)+" of "+P.length}
else{const a=document.createElement("a");a.href=URL.createObjectURL(new Blob([JSON.stringify(S)],{type:"application/json"}));a.download="set_c.json";a.textContent="Done. Save set_c.json";m.replaceChildren(a);n.textContent=""}}
function say(a){if(S.length<P.length){S.push({n:P[S.length].n,said:a,at:Date.now()});localStorage.setItem(K,JSON.stringify(S));show()}}
document.querySelectorAll("[data-a]").forEach(b=>b.onclick=()=>say(b.dataset.a));b.onclick=()=>{S.pop();localStorage.setItem(K,JSON.stringify(S));show()};
onkeydown=e=>{const a={1:"MATCH",2:"NEAR",3:"NOT_LISTED",4:"NONE"}[e.key];if(a)say(a)};show()</script></html>"""


def chosen():
    out = packs("screen", N)
    random.Random("42 order").shuffle(out)
    return out


def make(to):
    to.mkdir(parents=True, exist_ok=True)
    shown = []
    for p in chosen():
        img, _ = pack(p, random.Random(f"42 screen {p['n']}"))
        b = io.BytesIO()
        img.save(b, "JPEG", quality=92)
        shown.append(dict(n=p["n"], src="data:image/jpeg;base64," + base64.b64encode(b.getvalue()).decode()))
    (to / "index.html").write_text(PAGE.replace("__PACKS__", json.dumps(shown)), encoding="utf8")
    print(len(shown), "packs in", to / "index.html")


def score(file):
    truth, said = {p["n"]: p for p in chosen()}, json.loads(Path(file).read_text(encoding="utf8"))
    assert len({s["n"] for s in said}) == len(said)
    count = {}
    for s in said:
        k = count.setdefault(truth[s["n"]]["kind"], {})
        k[s["said"]] = k.get(s["said"], 0) + 1
    gaps = sorted((b["at"] - a["at"]) / 1000 for a, b in zip(said, said[1:]))
    print(json.dumps(dict(recorded=len(said), of=N, answers=count, seconds_per_pack_with_the_hand_median=round(gaps[len(gaps) // 2], 1) if gaps else None)))


if __name__ == "__main__":
    make(Path(sys.argv[2])) if sys.argv[1] == "make" else score(sys.argv[2])

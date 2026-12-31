"""The middle of the thing on the screen that carries this text."""
import re
import sys

name = sys.argv[3] if len(sys.argv) > 3 else "text"
t = open(sys.argv[2], encoding="utf8").read()
m = [re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n) for n in re.findall(r"<node[^>]*>", t) if f'{name}="{sys.argv[1]}' + ('"' if name == 'text' else '') in n]
m = m[:1] if name != "text" else m
if m:
    print((int(m[-1][1]) + int(m[-1][3])) // 2, (int(m[-1][2]) + int(m[-1][4])) // 2)

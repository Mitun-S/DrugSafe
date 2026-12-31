"""The middle of the thing on the screen that carries this text."""
import re
import sys

t = open(sys.argv[2], encoding="utf8").read()
m = [re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n) for n in re.findall(r"<node[^>]*>", t) if f'text="{sys.argv[1]}"' in n]
if m:
    print((int(m[-1][1]) + int(m[-1][3])) // 2, (int(m[-1][2]) + int(m[-1][4])) // 2)

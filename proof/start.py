"""Middle and range of the cold starts: python proof/start.py start.csv"""
import csv
import statistics
import sys
from collections import defaultdict

got = defaultdict(list)
for build, how, _, name, ms in csv.reader(open(sys.argv[1], encoding="utf8")):
    got[build, how, name].append(int(ms))
names = list(dict.fromkeys(k[2] for k in got))
for name in names:
    print(name)
    for (b, h, n), v in sorted(got.items()):
        if n == name:
            print(f"  {b:6} {h:10} {statistics.median(v):6.0f} ms  ({min(v)} to {max(v)}, {len(v)} starts)")

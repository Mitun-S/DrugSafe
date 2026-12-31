"""Every library that is inside the app, with its version, checked against the public list of known holes (osv.dev).

    ./gradlew -q :app:dependencies --configuration releaseRuntimeClasspath > deps.txt
    python proof/parts.py deps.txt parts.json
"""
import json
import re
import sys
import urllib.request


def parts(text):
    """Gradle writes 'group:name:asked -> used'. The version that is used counts."""
    out = {}
    for line in text.splitlines():
        m = re.search(r"--- ([\w.\-]+):([\w.\-]+)(?::([\w.\-{}, ]+?))?(?: -> ([\w.\-]+))?(?: \([*c]\))?$", line)
        if m and (m[4] or m[3]):
            out[f"{m[1]}:{m[2]}"] = (m[4] or m[3]).split()[-1].strip("{}")
    return dict(sorted(out.items()))


def main(source, target):
    found = parts(open(source, encoding="utf8").read())
    assert len(found) > 50, f"only {len(found)} libraries were found, the list was not read right"
    names = list(found)
    ask = json.dumps({"queries": [{"package": {"ecosystem": "Maven", "name": n}, "version": found[n]} for n in names]}).encode()
    with urllib.request.urlopen(urllib.request.Request("https://api.osv.dev/v1/querybatch", ask, {"content-type": "application/json"}), timeout=60) as r:  # nosec B310: fixed https address
        got = json.load(r)["results"]
    assert len(got) == len(names)
    holes = {f"{n}:{found[n]}": [v["id"] for v in g["vulns"]] for n, g in zip(names, got) if g.get("vulns")}
    json.dump({"libraries": found, "known_holes": holes}, open(target, "w", encoding="utf8"), indent=1)
    print(len(found), "libraries in the app, with known holes:", holes or 0)
    return bool(holes)


if __name__ == "__main__":
    sys.exit(main(*sys.argv[1:3]))

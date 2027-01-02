"""Plant one fault at a time. A test must turn red, or the test is too weak.
python proof/faults.py list        names, for the GitHub job
python proof/faults.py <name>      plants it, runs the tests, puts the file back; exit 1 if nobody noticed
"""
import json
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
READER, BRAIN = "reader/src/main/kotlin/drugsafe/reader/", "brain/src/main/kotlin/drugsafe/brain/"
FAULTS = {
    "no-time-limit": ("reader", READER + "Reader.kt", "if (!closed) run.setTerminate(true)", "if (closed) run.setTerminate(true)"),
    "upside-down-ignored": ("reader", READER + "Reading.kt", "val over = clear(true) > clear(false)", "val over = false"),
    "code-alone-matches": ("brain", BRAIN + "Rule.kt", 'return agree >= if (size(s.row.fold) == "short") 2 else 1', "return agree >= 0"),
    "other-expiry-matches": ("brain", BRAIN + "Rule.kt", "if (s.exp == Date.DIFFERENT) return false", ""),
    "seal-not-checked": ("brain", BRAIN + "Lists.kt", 'if (!sealed(bytes, f.text("sig"), key)) throw BadList("seal")', ""),
    "evidence-added-up": ("brain", BRAIN + "Scan.kt", "ClosedList.fit(it, code) }) } / s.size", "ClosedList.fit(it, code) }) }"),
    "scan-never-ends": ("brain", BRAIN + "Scan.kt", "private val limitMs: Long = LIMIT", "private val limitMs: Long = LIMIT * 3"),
    "price-is-a-date": ("brain", BRAIN + "Fields.kt", 'price.replace(s) { " ".repeat(it.value.length) }', "s"),
    "wrong-date-hides-batch": ("brain", BRAIN + "Rule.kt", "&& (s.name == Word.FOUND || s.maker == Word.FOUND))", "&& false)"),
    "not-listed-from-one-picture": ("brain", BRAIN + "Scan.kt", "frames.sameCode(it) >= 2", "frames.sameCode(it) >= 1"),
    "unlabelled-code-is-believed": ("brain", BRAIN + "Scan.kt", "if (f.labelled && f.spots.any { Codes.fold(it.code) == Codes.fold(code) }) (if", "if (f.spots.any { Codes.fold(it.code) == Codes.fold(code) }) (if"),
    "neighbour-not-asked": ("brain", BRAIN + "Rule.kt", "fun neighbour(s: Scored) = s.code", "fun neighbour(s: Scored) = false && s.code"),
    "square-code-alone-matches": ("brain", BRAIN + "Scan.kt", "&& frames.codeOnly(s.read)) Verdict", "&& false) Verdict"),
    "scrap-wipes-warning": ("brain", BRAIN + "Scan.kt", "return !(again || (c.sure >= SURE && c.code.count { it.isLetterOrDigit() } >= 4))", "return false"),
    "clash-hidden": ("brain", BRAIN + "Scan.kt", "if (frames.clash) return", "if (false) return"),
    "short-list-is-taken": ("brain", BRAIN + "Lists.kt", "if (all.size < maxOf(FEWEST, have?.rows?.size ?: 0)) throw BadList(\"rows are missing\")", ""),
    "old-list-is-taken": ("brain", BRAIN + "Lists.kt", 'have?.rows?.size ?: 0)) throw BadList("rows are missing")\n        if (have != null && files.last().text("month") < have.month)', '0)) throw BadList("rows are missing")\n        if (have != null && files.last().text("month") < "")'),
    "live-forgets-the-date": ("brain", BRAIN + "Live.kt", "if (gap > KEEP && now.done == null)", "if (now.done == null)"),
    "live-warning-goes-away": ("brain", BRAIN + "Live.kt", "if (match != null) return now", "if (match != null) clear()"),
    "live-not-listed-beside-another": ("brain", BRAIN + "Live.kt", "now.done?.takeIf { it.verdict.answer == Answer.NEAR }", "now.done"),
    "live-old-date-hides-batch": ("brain", BRAIN + "Scan.kt", "pack.exp.isNotEmpty() && !frames.expSure)", "false)"),
    "live-label-comes-and-goes": ("brain", BRAIN + "Live.kt", "if (changed(f)) {", "if (false) {"),
    "live-answer-goes-away": ("brain", BRAIN + "Live.kt", "if (stay && now.done != null) return quiet", "if (false) return quiet"),
    "live-other-pack-changes-the-answer": ("brain", BRAIN + "Live.kt", "if (new != old && (c.sure", "if (false && (c.sure"),
    "live-turning-wipes-the-batch": ("brain", BRAIN + "Live.kt", "if (stay && now.batch.isNotEmpty()) 5 else", ""),
    "live-warning-does-not-come-back": ("brain", BRAIN + "Live.kt", "t - nearAt >= GIVE_UP", "false"),
    "live-speaks-about-things": ("brain", BRAIN + "Scan.kt", "return frames.labelled && sign }", "return true }"),
    "live-food-is-a-medicine": ("brain", BRAIN + "Scan.kt", "return frames.labelled && sign }", "return frames.labelled }"),
    "live-near-without-asking": ("brain", BRAIN + "Live.kt", "if (ask != null) t - nearAt >= GIVE_UP else", ""),
    "live-no-choice": ("brain", BRAIN + "Live.kt", "n.marks, n.ask, true)", "n.marks, n.ask, false)"),
    "live-stands-still": ("brain", BRAIN + "Live.kt", "        plain = false // only", "        // only"),
    "live-near-look-never-ends": ("brain", BRAIN + "Live.kt", "nears < 2 &&", ""),
    "live-near-look-cuts-the-batch": ("brain", READER + "Picture.kt", "(from - room - more) / all", "(from + room + more) / all"),
    "live-letters-of-two-pictures": ("brain", BRAIN + "Scan.kt", "if (same.size < 3) return null", "return null"),
    "live-letters-not-sure": ("brain", BRAIN + "Scan.kt", "&& frames.votes(it) >= 3 && frames.everyLetter(it))", ")"),
    "live-never-looks-closer": ("brain", BRAIN + "Live.kt", "&& turns % 3 != 0) Look.CLOSER", "&& false) Look.CLOSER"),
    "stock-loses-expiry": ("brain", BRAIN + "Stock.kt", 'day(t("exp"))', '""'),
    "stock-note-accuses-near": ("brain", BRAIN + "Stock.kt", "found.filter { it.answer == Answer.MATCH }", "found.filter { it.answer != Answer.NOT_LISTED }"),
    "passed-list-gap-is-taken": ("brain", BRAIN + "Relay.kt", "if (s.month != Lists.next(m)) throw NotTaken(NotTaken.Why.GAP)", ""),
    "passed-list-seal-not-checked": ("brain", BRAIN + "Relay.kt", 'if (!Lists.sealed(raw, sig, key)) throw IOException("seal")', ""),
    "passed-list-false-part": ("brain", BRAIN + "Relay.kt", "packet.takeIf { good }", "packet"),
    "photo-unsure-not-listed": ("brain", BRAIN + "Still.kt", "done.verdict.answer == Answer.NOT_LISTED || ", ""),
    "photo-scrap-is-a-batch": ("brain", BRAIN + "Still.kt", " || !scan.frames.labelled", ""),
    "box-edit-takes-warning-away": ("brain", BRAIN + "Dangers.kt", "for (x in k.all)", "for (x in listOf(k))"),
    "box-strength-of-another-row": ("brain", BRAIN + "Contents.kt", "if (!typed && (stray || out.any { it.amount.isEmpty() }))", "if (false)"),
    "box-strength-of-an-unknown-word": ("brain", BRAIN + "Contents.kt", "if (other) other = false", "if (false) other = false"),
    "parts-slant-not-straightened": ("brain", BRAIN + "Fields.kt", "val c = cos(turn); val s = sin(turn)\n        class At", "val c = 1f; val s = 0f\n        class At"),
    "box-order-with-one-missing": ("brain", BRAIN + "Dangers.kt", "fun fits(c: Contents): Boolean = c.parts.map { it.name }.toSet() == names.toSet()", "fun fits(c: Contents): Boolean = names.containsAll(c.parts.map { it.name })"),
    "box-order-with-something-unknown": ("brain", BRAIN + "Dangers.kt", "if (c.whole && c.parts.size > 1)", "if (c.parts.size > 1)"),
    "box-order-any-strength": ("brain", BRAIN + "Dangers.kt", "(strengths.isEmpty() ||", "(true ||"),
    "box-same-strip-is-a-danger": ("brain", BRAIN + "Dangers.kt", "if (!Shelf.sameProduct(a, b)) for", "for"),
    "box-child-not-asked-is-no": ("brain", BRAIN + "Dangers.kt", "child != false", "child == true"),
    "box-pair-one-way-only": ("brain", BRAIN + "Dangers.kt", "else if (p.a in y && x.containsAll(p.b))", "else if (false)"),
    "box-camera-word-is-lost": ("brain", BRAIN + "Dangers.kt", "val said = k.said ?: return now", "val said = k.said ?: return now; if (true) return now"),
    "box-letter-guessed-at-once": ("brain", BRAIN + "Contents.kt", "if (p.sure) 2 else 1", "2"),
    "box-unknown-word-is-ignored": ("brain", BRAIN + "Contents.kt", "return out to (strange == 0 && out.isNotEmpty())", "return out to out.isNotEmpty()"),
    "round-near-is-lost": ("brain", BRAIN + "Live.kt", "open?.let { open = null; left(it) }", "open = null"),
    "round-counts-twice": ("brain", BRAIN + "Round.kt", "val at = all.indexOfFirst { Shelf.samePack(it, here) }", "val at = mine"),
    "round-next-pack-not-noticed": ("brain", BRAIN + "Round.kt", "if (!gone(f, d)) {", "if (true) {"),
    "paper-half-an-instruction-is-explained": ("brain", BRAIN + "Paper.kt", ".trim()] ?: return emptyList() }", ".trim()] ?: continue }"),
    "paper-unclear-writing-gets-a-name": ("brain", BRAIN + "Paper.kt", "if (sure < SURE) emptyList() else text", "text"),
    "paper-short-writing-gets-a-name": ("brain", BRAIN + "Paper.kt", "filter { it.length >= LETTERS }", "filter { it.length >= 4 }"),
    "paper-other-strength-is-the-same": ("brain", BRAIN + "Paper.kt", "&& mine[it] == o[it] } && b.contents.whole", "} && b.contents.whole"),
    "paper-says-more-than-ask": ("brain", BRAIN + "Paper.kt", "it.danger in ASK && ", ""),
    "paper-line-that-was-not-read-is-checked": ("brain", BRAIN + "Paper.kt", "if (l.unread) Have.NONE else have", "have"),
    "paper-almost-same-name-is-not-told": ("brain", BRAIN + "Paper.kt", "Codes.edits(it, name) <= 2 }", "Codes.edits(it, name) < 0 }"),
    "paper-speck-is-a-line": ("brain", BRAIN + "Paper.kt", "it.b - it.t >= high * .5f || ", "true || "),
    "paper-two-rows-become-one": ("brain", BRAIN + "Paper.kt", ") * .25f) row += x", ") * -9f) row += x"),
    "bill-two-readings-may-differ": ("brain", BRAIN + "Bill.kt", "x.sure && y != null && y.batch == x.batch && y.exp == x.exp &&", "x.sure && y != null &&"),
    "bill-without-a-second-reading": ("brain", BRAIN + "Bill.kt", "Billed(it.name, it.batch, it.exp, false, it.at) }; val b", "Billed(it.name, it.batch, it.exp, true, it.at) }; val b"),
    "bill-zero-in-a-name": ("brain", BRAIN + "Bill.kt", '.replace(Regex("(?<=[A-Za-z])0(?=[A-Za-z]{2})"), "O")', ""),
    "box-batch-is-an-ingredient": ("brain", BRAIN + "Contents.kt", ' || words[e] == "b" && words.getOrNull(e + 1) == "no"', ""),
    "box-new-list-not-used": ("brain", BRAIN + "Dangers.kt", "if (now.answer == Answer.MATCH || now.answer == said", "if (now.answer == said"),
    "card-without-the-reason": ("brain", BRAIN + "Note.kt", '"Failed for" to r.reason, ', ""),
    "card-hides-that-more-may-be-in-it": ("brain", BRAIN + "Note.kt", "if (k.contents.whole) \"\" else", "if (true) \"\" else"),
    "card-without-the-page": ("brain", BRAIN + "Note.kt", ": ${it.url}", ""),
    "reminder-in-the-past": ("brain", BRAIN + "Shelf.kt", "< 25) 0 else 1", "< 32) 0 else 1"),
    "stock-expiry-not-checked": ("brain", BRAIN + "Stock.kt", "today.isNotEmpty() && Shelf.over(it.exp, today)", "false"),
    "stock-order-not-checked": ("brain", BRAIN + "Stock.kt", "Ban.of(Composition.read(it.name))", "null"),
    "stock-no-batch-is-not-listed": ("brain", BRAIN + "Stock.kt", "val unread get() = answer == Answer.UNREAD", "val unread get() = false"),
    "second-bill-takes-the-order-away": ("brain", BRAIN + "Round.kt", "return if (a?.whole == true) a else b", "return b"),
    "second-edit-stops-the-camera": ("brain", BRAIN + "Round.kt", "if (o == null) out += n else {", "if (o == null) out += n else if (o.seen == null) {"),
    "second-weaker-word-wins": ("brain", BRAIN + "Round.kt", "o.said != null && o.said <= n.said", "o.said != null && o.said >= n.said"),
    "second-one-batch-two-medicines": ("brain", BRAIN + "Shelf.kt", "&& !other(a, b) &&", "&&"),
    "second-weaker-age-for-a-child": ("brain", BRAIN + "Dangers.kt", "compareBy({ it.strict }, { it.age })", "compareBy({ it.strict }, { -it.age })"),
    "second-no-way-on": ("brain", BRAIN + "Live.kt", "if (n.ask != null) GIVE_UP * 2 else GIVE_UP)", "GIVE_UP * 99)"),
    "second-near-without-asking": ("brain", BRAIN + "Live.kt", "if (ask != null) t - nearAt >= GIVE_UP else", "if (ask != null) true else"),
    "attack-date-stops-the-check": ("brain", BRAIN + "Shelf.kt", "= MONTH.matches(exp) && !over(exp, today)", "= exp.length == 7 && !over(exp, today)"),
    "second-piece-gives-not-listed": ("brain", BRAIN + "Rule.kt", "?: piece(pack, rows, p)", ""),
    "second-guess-gives-not-listed": ("brain", BRAIN + "Scan.kt", "&& !frames.guessed(it))", ")"),
    "second-scrap-hides-the-batch": ("brain", BRAIN + "Fields.kt", "own?.takeIf { it.sure >= Frames.WEAK }", "own"),
    "second-bracket-cuts-the-batch": ("brain", BRAIN + "Fields.kt", "ahead.find(s.substring(i))?.let", "ahead.find(\"\")?.let"),
    "second-end-of-the-bill-is-a-name": ("brain", BRAIN + "Bill.kt", "&& r[0].y < near)", ")"),
    "votes-by-luck": ("brain", BRAIN + "Scan.kt", "v[1].value * 2 > v[0].value", "v[1].value > v[0].value"),
}

if __name__ == "__main__":
    name = sys.argv[1]
    if name == "list":
        print(json.dumps(list(FAULTS)))
        sys.exit()
    module, file, old, new = FAULTS[name]
    only = "*PhotoTest" if name == "evidence-added-up" else "*"
    only = "*LiveTest" if name.startswith("live-") else only
    only = "*StockTest" if name.startswith("stock-") else "*RelayTest" if name.startswith("passed-") else "*LiveTest" if name.startswith("photo-") else only
    only = "*BoxTest" if name.startswith(("box-", "card-")) else "*BillTest" if name.startswith("bill-") else "*ShelfTest" if name.startswith("reminder-") else "*StockTest" if name.startswith("stock-") else "*RoundTest" if name.startswith("round-") else "*SecondTest" if name.startswith("second-") else only
    only = "*AttackTest" if name.endswith("list-is-taken") or name.startswith("attack-") else "*PartsTest" if name.startswith("parts-") else only
    only = "*PaperTest" if name.startswith("paper-") else only
    only = "*BrainTest" if module == "brain" and only == "*" else only
    path = ROOT / file
    good = path.read_text(encoding="utf8")
    assert good.count(old) == 1, f"{name}: the line to change is not there once"
    path.write_text(good.replace(old, new), encoding="utf8", newline="\n")
    try:
        run = subprocess.run(["./gradlew", "--no-daemon", "-q", f":{module}:test", "--tests", only], cwd=ROOT, capture_output=True, text=True, timeout=900)
    finally:
        path.write_text(good, encoding="utf8", newline="\n")
    text = run.stdout + run.stderr
    assert "\ne: " not in "\n" + text, "the fault does not even compile:\n" + text[-1500:]
    results = (ROOT / module / "build/test-results/test").glob("*.xml")
    failed = [c.get("name") for f in results for c in ET.parse(f).iter("testcase") if c.find("failure") is not None or c.find("error") is not None]  # nosec B314  # nosemgrep: use-defused-xml-parse  (our own test results)
    print(name, "NOTICED by" if run.returncode else "NOT NOTICED", *failed, sep="\n  ")
    if run.returncode and not failed:
        print("no test failed, the build itself broke:\n" + text[-1500:])
    sys.exit(0 if run.returncode and failed else 1)

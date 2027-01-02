# Limits

## Not proven

- **Real packs.** The exam used 300 pictures drawn by a program. They are cleaner than life. Only a few real packs have been tried, and those were used to repair the app, so they prove nothing.
- **Real phones.** One phone was tried with an older build, and it was too slow then. The times in the results come from an emulator.
- **Free photos of real packs.** We looked for photos of medicines with a free licence. Nearly all show pills, bottles or the front of a pack, and hardly any shows a batch that can be read. So they show only that no wrong warning came. They do not show how well real packs are read.
- **0 of 150 is not zero.** With 150 packs, up to about 2.5% could still be missed.
- **Passing a list between two real phones** has only been tested by program, not by hand.
- **No doctor has checked the care page.** Its lines come from WHO, NHS, AIIMS and Indian government pages. The app says so itself.
- **Nobody has checked the Tamil and Hindi words.** They are marked as drafts.
- **Large letters in the app.** The phone can ask for letters of 200%. In English and Hindi most text follows; titles and the labels on the camera stop earlier. Tamil words are long and would break, so Tamil stops at 140%, and at 115% on a narrow phone. The cards in My medicines stop at 140% in every language. Reading aloud helps where the phone has a voice. The live page grows to 200% in all three.
- **Two strips with one batch number.** The app keeps them apart by their ingredients or names. When neither was read, they count as one pack.
- **Warnings of the medicine box.** No doctor or pharmacist has checked them. Each one names its official page and the day we read it. A page can change after that day. The app knows only the few pairs of medicines in `dangers.json`: two medicines without a warning can still be a danger together.
- **Names of ingredients** come from Wikidata, which everybody can edit. A name that is not known is shown as "not read", and then the checks for ingredients stay silent for that pack.
- **Strengths** are shown only when every ingredient of the composition has one in the same picture. Otherwise the app shows the names alone.
- **Zoom.** The camera of the emulator cannot zoom, so zoom has not been tried on any device yet.
- **Camera of the live page.** Tested only in Chromium, with made pictures played as if a camera saw them. Firefox and WebKit ran the page with sample pictures and photos, without a camera.
- **One planted fault was not noticed.** 93 of 94 were found by a test in [this run](https://github.com/Mitun-S/DrugSafe/actions/runs/53320502093). The one left takes away a second lock: a prescription line may only ask, never say "Do not take". Such a line has no batch and no date, so the first lock already stops it. A test for the second lock alone is still missing.
- **Bills.** The bill photo was tried only with bills drawn by a program. Nobody has given us a real one.
- **Prescriptions.** The reader learned print, not handwriting, and alone it reads only a small part of handwritten words right. So the person reads, and the app only helps. It seldom suggests a name by itself, and in the blind part it suggested none, so that help is not proven. The test words come from prescriptions in Bangladesh, because no free Indian set was found, and each word was cut out already. No whole real prescription was tried, and no pharmacist has checked this part.
- **Short words on prescriptions.** OD, BD, TDS, QDS, AC, PC, PRN, nocte and stat come from an NHS page. That page does not have 1-0-1, SOS and HS, so there the app says "usually" and sends you to the pharmacist.
- **Brand names on prescriptions.** The app knows ingredients, not brands. A brand is found only when a pack with that name is in the box. Otherwise the card asks what is in it. The names offered for the first letters are ingredients too, and a rare one can stand among them.
- **One order cannot be found on a pack.** S.O. 3299(E) speaks of a flavoured syrup base, and no pack prints that in a form the app can compare.
- **Banned combinations.** Courts have stopped some orders. So the app names the order and asks for a pharmacist. It does not say "illegal".
- **The monthly reminder** comes from the phone's own clock. Some phones hold back reminders of apps that are seldom opened.
- **No real shop, supplier or inspector** has used the board. The shops shown are made up.

## Marks we missed

**Blind sets T and U, each opened once.** In both, a few listed packs were called "Not listed". That is the worst mistake this app can make, and there were two causes.

- **Scraps (set T).** The label "B.NO" stood far from the stamp. The reader saw only scraps of the stamp beside the label, and two equal scraps were enough for an answer. Now a guess never gives "Not listed", and a sure code beside the label counts more than a scrap.
- **Gaps (set U).** Hundreds of batches stand in the official PDF files with a gap in the middle, such as "CMT242 202B". The app read only the first piece and found nothing. Now it asks when the code is a piece of a listed one and the expiry, medicine or maker agrees.

After that, every listed batch was tried one by one, and set V, 300 more new packs, was opened once. All results stand in the [table](../proof/BOX.md), the missed ones too. A few batches, such as "HM-SB 003" or batches of one digit, are not taken from the picture at all. Then the app gives no answer and the person types the batch.

**The old scan.** They are marked "missed" in the [results](../proof/RESULTS.md): the first picture alone gives batch and expiry too seldom, the camera starts too slowly on the emulator, memory grows too much, the server is too slow on older processors, and matching by itself asks "look again" too often for its precision mark. Before the exam: 96.8% of the rows of a government PDF were found by the two table readers, the mark was 98%. Rows that are not sure go to a person.

**The server again, 2 January 2027.** 12 more load runs with 200 users, 60 seconds each. In 11 of them 95 of 100 answers came within 200 ms. [One](https://github.com/Mitun-S/DrugSafe/actions/runs/53306985072) needed 1,356 ms, without an error. That is slower than any run in the older table, so the mark stays missed. In that run the server and the database computed no more than in the quick ones, so they were waiting for something. We have not found out for what. [Six more runs](https://github.com/Mitun-S/DrugSafe/actions/runs/53315534690) on the same code took 34 to 179 ms. The app and the live page do not use this server.

Two ideas did not help and we say so. Our own training of the reader did not make it better on real photos. The closer look the app asks for changed no answer in the exam.

## Limits of the idea

- It only knows batches that a laboratory tested and the government listed. Most medicines are never tested.
- A fake that carries a code which is not listed is not found.
- Some states send no list for some months. The app shows how many.
- A phone that never gets a new list knows nothing new.
- The square codes on most packs do not hold the batch, so the print must be read.
- The website of CDSCO asks for permission before its contents are reproduced. We must ask before a pilot.

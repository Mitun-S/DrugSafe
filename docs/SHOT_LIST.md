# Film: every shot and every word

Length about 4:20. The rule says 3 to 5 minutes. Film each shot on its own, then join them. No pause longer than 2 seconds.
**Bold** is spoken. Speak as to a friend. Read each line once aloud before you film it.

## Before you film (5 minutes)

1. Install the new `DrugSafe.apk`. Open it once and allow the camera.
2. On the laptop open `data/film/packs.html` in Chrome, press F11, brightness full. Right arrow shows the next pack, left arrow the one before.
3. Go through all five packs once with the phone. Expected: 1 Match, 2 Match, 3 Near match, 4 Not listed, 5 Match. The reader of the app gave exactly these answers on this laptop, a phone has not tried them yet. If a pack fails twice, skip it with the arrow key and say so in your own words. Never film a wrong answer as a right one.
4. On the laptop open http://127.0.0.1:8080 in two Chrome windows, side by side, one of them in private mode. Left: key of "Marudham Medicals". Right: key of "District inspector". Both keys are in `.keys/cloud_demo.json`. **Do not film that file.**
5. Phone: do not disturb on, battery above 40%, screen recorder on (sound from the microphone).

| Take | How |
|---|---|
| Phone screen | the phone's own screen recorder |
| Your hand, phone and laptop | a second phone, or the laptop camera |
| Laptop | Windows + Alt + R records one window |

## The shots

| # | Time | You see | You say |
|---|---|---|---|
| 1 | 0:00 to 0:20 | Your face, or the pack of shot 4 large | **In October 2025 the World Health Organization warned the world about a cough syrup from India. Its name was Coldrif. Children had died. The batch was SR-13. The government named that batch on a public list. But who checks a list before giving a child a spoon of syrup?** |
| 2 | 0:20 to 0:40 | The CDSCO PDF on the laptop. Scroll fast through its pages | **This is such a list. Page after page of small codes, new every month. The one for November 2026 alone has 305 failed batches. A shopkeeper would have to compare every strip on the shelf with every line here. Nobody has time for that.** |
| 3 | 0:40 to 0:55 | Phone: swipe down, turn on airplane mode, open DrugSafe | **This is DrugSafe. I turn on airplane mode, so there is no internet at all. The app does not even have permission to use it. All 5,442 listed batches are already inside the phone.** |
| 4 | 0:55 to 1:15 | One take from here to shot 7. Phone in front of pack 1 | **I made these packs myself, around real listed batches, because I will not hold real poison. I point, and I press nothing. Match. Do not use this medicine. Same batch, same expiry, same maker. It failed for being adulterated.** |
| 5 | 1:15 to 1:30 | Pack 2, worn print | **Next pack, no button between them. This print is rubbed off. It still reads it. Match.** |
| 6 | 1:30 to 1:52 | Pack 3, one letter differs | **Now the important one. This code is one letter away from a failed batch. A fuzzy search would call it failed and accuse an honest seller. DrugSafe says near match, marks the one letter that differs, and asks me to show it closer. It does not accuse.** |
| 7 | 1:52 to 2:12 | Pack 4, then pack 5 | **This batch is not on the lists. Look at the words. It does not say safe, and there is no green tick, because nobody tested this pack. And the last one, printed sideways: match again. Five packs, airplane mode, one take.** |
| 8 | 2:12 to 2:40 | Back to pack 1. Tap "I already took it", scroll, tap "Show the doctor" | **But what if the child already drank it? One tap. It may contain poison, get help now, even without signs. The danger signs come from the WHO alert. One button calls 112. And this card is for the doctor: name, batch, maker, and what the laboratory found. No doctor has checked this page yet, and the app says so itself.** |
| 9 | 2:40 to 2:58 | Tap the loudspeaker. Change the language to Tamil, tap it again | **Many people cannot read English on a pack, so it speaks.** Let the phone speak Tamil. **Tamil and Hindi are drafts. Next a native speaker must check them.** |
| 10 | 2:58 to 3:10 | "My medicines", with a pack saved before | **At home I keep my medicines here, encrypted. Each new list checks them again, and it warns when two of them hold the same ingredient.** |
| 11 | 3:10 to 3:42 | Laptop, two windows. Left, the shop: "Check a stock file", choose `demo/shop_test.csv`. Then "Set aside" on one batch. The right window changes by itself | **A warning is worth nothing until the medicine leaves the shelf. A shop drops in its stock file, here one thousand lines. The listed ones come up at once. The shop sets a batch aside, and the inspector sees it the same second: how many packs are held, set aside, sent back and destroyed. These shops are made up. The batches are real.** |
| 12 | 3:42 to 4:08 | Slide 6 with the table, full screen | **Does it work? We fixed our marks before we wrote the code, then opened the exam once. 300 made packs. Of 150 listed packs, none was called not listed. Of 150 others, none was called a match. A simple search missed eight. And here is what we missed: the camera starts too slowly, the server slows down on an old processor, and we have not tested enough real strips.** |
| 13 | 4:08 to 4:20 | Your face, or the scan screen | **No cost for each check. No internet. No false comfort. The government already knows which batches failed. DrugSafe brings that to the hand that holds the medicine. We are codersnextDoor.** |

## If something goes wrong

- **The voice says nothing:** the phone has no Tamil voice. Drop the Tamil half of shot 9.
- **Shot 10 is empty:** scan pack 4, tap "Keep in My medicines", then film.
- **The board does not open:** drop shot 11 and add its first sentence to shot 13. The app works without it.
- **Little time:** shots 1, 3, 4, 6, 7, 8, 12 and 13 are enough for 3 minutes.

## What must not be in the film

- "Safe", "genuine", "100%", "AI doctor", "first in the world".
- The number of children who died. Newspapers give different numbers.
- That the closer look or the tuning made the numbers better. Our exam did not show that.
- `.keys`, your notifications, names of medicines somebody at home takes (unless you choose to).

Sources: [WHO medical product alert 5/2025](https://www.who.int/news/item/13-10-2025-medical-product-alert-n-5-2025--substandard-(contaminated)-oral-liquid-medicines), CDSCO list of November 2026, `proof/results.json`.

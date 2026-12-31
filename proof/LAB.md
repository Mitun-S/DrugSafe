# Lab notes, v6

What was tried, what failed, what was changed. Newest at the bottom.

## 31 December 2026

- **Old app hung on a real phone.** The scan was stuck and the speed test never ended. From the code: a web page on one processor thread, up to 40 lines read one after another, no time limit. No log from the phone exists, so this is a reading of the code, not a proof. The old app is replaced, not repaired.
- **First build failed** on a Kotlin syntax error and on an Android version that was too low (37.0, the libraries need 37.1).
- **The APK was 96 MB**, over our own 60 MB mark. Packing the reading library and removing unused code brought it to 41 MB.
- **The camera library asked for internet access.** Taken out. A build that asks for it now fails.
- **Planted faults: the first count was worthless.** The tests did turn red, but the script could not name the test that noticed, so it refused to count any. It now reads the result files, and tells a failed test from a broken build.
- **60 saved photos, same reader as on the phone, on GitHub's computer:** see the `app` run. These photos are made by us and were used while building the old app, so they are a check of the code, not a result to show.
- **Seven of eight planted faults were caught, one was not.** Adding up the evidence of many pictures, where it must be averaged, changed no final answer on 20 photos, so the test saw nothing. The test now compares the evidence itself.
- **The secret scan went red.** It had found the public key that every phone needs to check a list. No private key, demo key or `.env` value is in the history (searched for each). That one public value is now allowed by name, everything else is still refused.
- **XNNPACK crashed the whole app** on the Android emulator, inside its own native code, while several lines were read at once. No code of ours can catch that. It is out. The main reader never used it, only a comparison in the phone test did. The phone test now saves each line of its result at once.
- **Second emulator run:** the app opens, the camera shows, the phone test finishes, no crash, no scan over its limit, in airplane mode. No pack was in view: the walk to the picture on the wall did not start (wrong path). So reading a pack through an Android camera was not shown by this run.
- **All eight planted faults are caught**, each by the test that was written for it.
- **Dangerous fault, found on the emulator before any person relied on it.** Third run, now with the Coldrif demo pack in view: 20 of 20 scans in the phone test gave MATCH. But the first scan, while the camera was still moving, answered **"Not listed"** for this listed syrup. It had read the price "Rs.309.18" as an expiry of 2018-09. Two changes: prices are never dates and nothing expires before it is made; and when batch and medicine (or maker) agree but the date differs, the app asks for the date and no longer says "not listed". This can raise the number of questions. How much is to be measured on set S.

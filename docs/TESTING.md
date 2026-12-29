# SideQuest — testing and inference verification

Use the exact source revision and APK being submitted. A test's existence is not a pass, and an emulator's Pixel name is not evidence of a local model. Record actual output, device identity, and inference source.

## 1.0.25 · 29 December 2026 · bundle for the closed test

The signed bundle is `dist/SideQuest-1.0.25.aab` (version code 31, SHA-256 `f0ae2e13e1f1bd0dbed0799503255f2c66b35030f795d38f3b649eb7c3a059a1`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.24 bundle and has the same certificate and permissions. The adventure limits are on, and they are new: 3 adventures as a gift, then 1 per rolling week, and 5 per rolling day with Premium.

- All 317 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English): the run of 39 ended without a failure, and so did the 9 that ask Gemini and the map services, run separately with their switches on.
- **The limits** were used up on the emulator in Russian. An update from 1.0.24 started with 3 of 3 gifts, although the old weekly limit was used up. Three adventures took them away. Then the setup screen and the preview named the date a week later, **Generate adventure** was disabled and **Get Premium** opened the paywall. With the saved dates moved back by a week, exactly one more adventure was available.
- **Back from Premium** the preview is where it was before.
- **Premium's own limit** of 5 a day was only checked by JVM tests, because the subscription doesn't exist in Play Console yet.
- **The bundle itself:** in an APK made from it with bundletool (signed with the debug key so it could replace the debug build) the weekly adventure, in Prague and in Russian, was created and played to the ending without a crash.

Still to check: App Check, reports and messages to the developer in a build installed from Google Play, and buying Premium with a license tester.

## 1.0.24 · 27 December 2026 · replaced by 1.0.25

The signed bundle is `dist/SideQuest-1.0.24.aab` (version code 30, SHA-256 `843eb800ae86a2832de703089cb6787c4457496e78243226e3f8999433bfbc61`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.23 bundle and has the same certificate and permissions. The adventure limits are on. The only change to the app: a replaced stop leads to a new place when there is one nearby.

- All 313 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English): the run of 39 ended without a failure. The tests for a physical phone and the test-data helpers skip themselves.
- **Replaced stops** were simulated on the map data of ten cities, 120 in each, on the second and third walk of the same player. The share that led to a place from an earlier walk, before and after: Kraków 67% → 0%, Warsaw 42% → 0%, Prague 47% → 0%, Lviv 61% → 0%, Odesa 69% → 19%, Wrocław 59% → 45%, where nothing new is mapped nearby. The walk became at most 92 m longer on average and 498 m in the worst case.
- **The price** is fewer photos, because the best known places are used up first: Kraków 93% → 53%, Warsaw 64% → 35%, Prague 91% → 85%, Sopot 47% → 3%, Odesa 45% → 8%. First walks are as before.
- **The bundle itself:** in an APK made from it with bundletool (signed with the debug key so it could replace the debug build) a Russian adventure in Prague, created in the debug build, was played to the ending without a crash. Two stops were replaced on the way. Both new ones were places the journal didn't have yet, one of them with a photo, and the end counted 3 new places.

## 1.0.23 · 27 December 2026 · replaced by 1.0.24

The signed bundle is `dist/SideQuest-1.0.23.aab` (version code 29, SHA-256 `12e5cfa564248aa84f981001075c57fd2e897e7842b0cf25de21b3e93b17aadc`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.22 bundle and has the same certificate and permissions. The adventure limits are on.

- All 312 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English): the run of 39 ended without a failure. The tests for a physical phone and the test-data helpers skip themselves.
- **My places** was looked at on the emulator with 40 places in 9 cities: in Russian and English, in the light and the dark theme, with text at 150%, and without internet with the photos in the cache. The way from a place to its adventure and back was tried, and so was the one from the end of an adventure to the album.
- **A real adventure** in Prague was played to the ending in Russian. Its first stop was replaced by a square with a photo, and the end counted 3 new places.
- **Replaced stops** were simulated on the map data of ten cities, 60 in each. The share of new stops with a photo, before and after: Kraków 36% → 85%, Warsaw 23% → 70%, Prague 56% → 95%, Sopot 0% → 36%, Odesa and Zakopane 0% → 0%. The walk became at most 51 m longer on average. In Wrocław 4 of the 60 had been places to leave out, now none.
- **The bundle itself:** an APK made from it with bundletool (signed with the debug key so it could replace the debug build) opened the album, a place, its adventure and the journal without a crash. After the merge an adventure in Prague was played in it to the ending, with a replaced stop. The new stop was a square from an earlier walk, which led to 1.0.24.

## 1.0.22 · 27 December 2026 · replaced by 1.0.23

The signed bundle is `dist/SideQuest-1.0.22.aab` (version code 28, SHA-256 `e07048723086ec721571c917944753a75086360e013d08b0c879fefa6a9d2201`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.21 bundle and has the same certificate. The adventure limits are on.

- All 299 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English for the service checks): 36 passed and none failed, including the database upgrades and the 6 that call Gemini. The test that needs a physical phone and 2 test-data helpers were skipped.
- **How many places have a photo:** of 376 mapped places in the centres of ten cities, from three of 22 in Odesa and 3 of 24 in Zakopane to 30 of 37 in Prague. 54 of the photos were looked at, and all showed the right place.
- **The choice of stops** was simulated on those places, 20 players per city with three walks of 60 minutes each. The share of stops with a photo on the first walk, before and after: Warsaw 35% → 93%, Kraków 38% → 95%, Lviv 40% → 80%, Sopot 20% → 78%, Odesa 18% → 55%. The price is variety between players: in Sopot all 20 first walks used the same 4 places, in Warsaw 12 instead of 27. The later walks of one player still go to new places, in Sopot and Odesa mostly to ones without a photo.
- **Real adventures:** 7 in Russian, in Kraków, Lviv, Odesa, Warsaw, Wrocław, Sopot and Zakopane. 19 of 21 stops had a photo, and each adventure took 5–9 s, as long as before. In one fact about Odesa a Ukrainian word was left in the Russian text.
- **The photos** were looked at on the emulator: on the preview and in the chapter, whole after a tap, in the light and the dark theme and with text at 150%. The line under a photo opened its page on Wikimedia Commons, as far as Chrome's welcome screen. Without internet the chapter showed the photo from the cache; with an empty cache it had none and left no gap, and with internet again the photo came back.
- **Replaced stops:** two were replaced by places that the map says nothing about, so these chapters had no photo; a third one, in Prague, got the photo of its new place.
- **Photos left out on purpose:** in the adventure in Prague two of the three stops had none, although Commons has one for each. One file doesn't name its author, which its licence asks for, and the Wikidata item of the other place has no coordinates, so it isn't sure to be about the place.
- **The database** of the emulator's app was upgraded from version 7 to 8 with its journal intact.
- **The bundle itself:** in an APK made from it with bundletool (signed with the debug key so it could replace the debug build) a Russian adventure in Zakopane, created in the debug build, was played to the ending without a crash. One stop was replaced on the way, and after its cache was cleared the app downloaded the photo of the last stop again.

Still to check: App Check, reports and messages to the developer in a build installed from Google Play, and buying Premium with a license tester.

## 1.0.21 · 25 December 2026 · replaced by 1.0.22

The signed bundle is `dist/SideQuest-1.0.21.aab` (version code 27, SHA-256 `35c52755a2c026c43f68ad14d506b6ab772de9186b29376671acf696ca8065aa`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.20 bundle and has the same certificate. The adventure limits are on.

- All 281 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English for the service checks): 36 passed and none failed. The test that needs a physical phone and 2 test-data helpers were skipped.
- **The route** was looked at on the emulator in the light and the dark theme and with text at 150%, before, during and after a walk. The distances are straight lines and the times a guess; they were not compared with a real walk.
- **"Done when":** 10 adventures in 8 towns were read, 8 in Russian and 2 in English, each with one stop replaced. None of the results was a command any more; in the first four stories most began with "in the note", so the instructions were changed once more.
- **Replaced stops:** where the new stop was of another type, the task fitted it, such as counting the openings of a fountain or giving a tree a job.
- **Still seen:** shadows in a task after dark and a wrong ending of a Russian word.
- **The bundle itself:** in an APK made from it with bundletool (signed with the debug key so it could replace the debug build) a Russian adventure in Odesa, created in the debug build, was played to the ending without a crash, and its second stop was replaced on the way.

Still to check: App Check, reports and messages to the developer in a build installed from Google Play, and buying Premium with a license tester.

## 1.0.20 · 25 December 2026 · replaced by 1.0.21

The signed bundle is `dist/SideQuest-1.0.20.aab` (version code 26, SHA-256 `fa81841f0153b18a7ad64bf7d326f8a837fca22be709910bae4563f8fc3b3ca5`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.19 bundle and has the same certificate. The adventure limits are on.

- All 269 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English for the service checks): 36 passed and none failed, including the database upgrades and the 6 that call Gemini. The test that needs a physical phone and 2 test-data helpers were skipped.
- **How many places have facts:** of 250 parks, squares, sculptures, fountains and other sights near the centres of seven cities, 106 had an author, a year, an inscription, a description or an article: many in Kraków, Lviv and Gdańsk, one of 14 in Bochnia.
- **Facts in real adventures:** 16 adventures in 9 towns, 12 in Russian and 4 in English. All 17 facts they showed were compared with the map or the article they came from, and agreed. Whether the map itself is right was not checked. An article about the hero Telamon, linked from the Atlantes of Odesa, is left out because it isn't about the place. A Ukrainian word got into one Russian sentence; the instructions now forbid it, and sentences with letters that Russian doesn't have are dropped.
- **Tasks:** with the lists for each kind of place, a castle got a guard's post, a sculpture its pose, a square a house to choose. Some tasks are still general, and the AI sometimes picks a plain one after a stop is replaced.
- **Waiting:** the lookup needs one request to Nominatim and usually one to Wikipedia, each answered within about a second. One at a time, whole adventures took 4–11 s.
- **Under load:** with three adventures at once, two took 20–23 s, and in one of these two squares showed the link to the article without a retelling. The cause wasn't established; it didn't happen one at a time. One adventure (Toruń) failed because Gemini was overloaded.
- **The database** of the emulator's app was upgraded from version 6 to 7 with its journal intact.
- **The bundle itself:** in an APK made from it with bundletool (signed with the debug key so it could replace the debug build) a Russian adventure in Odesa, created in the debug build, was played to the ending without a crash, and its first stop was replaced on the way.

Still to check: App Check, reports and messages to the developer in a build installed from Google Play, and buying Premium with a license tester.

## 1.0.19 · 25 December 2026 · replaced by 1.0.20

The signed bundle is `dist/SideQuest-1.0.19.aab` (version code 25, SHA-256 `f19443fd6f8514330021d0be62aa29afdde814cd394c0094b62d6cf2d7149ccd`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.18 bundle and has the same certificate. The adventure limits are on.

- All 255 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English for the service checks): 36 passed and none failed, including the 6 that call Gemini. The test that needs a physical phone and 2 test-data helpers were skipped.
- **Report a problem or an idea:** the settings no longer link to GitHub issues. A test message sent from the debug build was accepted by the database.
- **The bundle itself:** an APK made from it with bundletool (signed with the debug key so it could replace the debug build) started, and the form opened. No message was sent from it, because a build outside Google Play can't pass App Check.

Still to check: App Check, reports and messages to the developer in a build installed from Google Play, and buying Premium with a license tester.

## 1.0.18 · 25 December 2026 · replaced by 1.0.19

The signed bundle is `dist/SideQuest-1.0.18.aab` (version code 24, SHA-256 `e23afc6fdbf7153cf14280a49d82ad2fd19ce1e437e63d6a75df10ded2ed4d06`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.17 bundle and has the same certificate. The adventure limits are on.

- All 255 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English for the service checks): 36 passed and none failed, including the 6 that call Gemini. The test that needs a physical phone and 2 test-data helpers were skipped.
- **Interests on the live map:** about 70 real adventures in 20 cities, by day and after dark, while the search was being improved. With the final code "Sea" in Odesa led to three stops by the sea, and lions in Lviv, music in Kraków and pirates in Gdańsk got places too. In the rounds just before it "Sea" in Gdańsk led to the beaches and the pier in Brzeźno 7 km from the centre, and there were places for dragons in Kraków, dwarfs in Wrocław, and castles in Lublin and Tallinn. Earlier rounds covered Los Angeles (the ocean 23 km away), San Francisco, football in Warsaw, Kafka in Prague, goats in Poznań, a misspelled wish and an attempt to give the AI orders through the field, which it ignored.
- **When there is nothing:** for "Sea" in Bochnia and "sarcasm" in Lublin the preview says that no places were found, and the story is still about the interest.
- **Not every choice is right.** Gemini judges by the name, the kind and what it knows about the city, so it can miss a good place or pick a weak one. Beaches are offered after dark as well; the tasks then stay on lit paths, and the preview warns about the darkness, but the map doesn't say which paths are lit.
- **Pace of the map requests:** a first version asked Photon five times a second, and the emulator tests caught that it answered 503. Later it didn't answer at all for a while, perhaps because of my measurements. The app asks once a second again, and Nominatim takes over when Photon fails: tried with Photon switched off, "Sea" in Odesa still led to three beaches.
- **Waiting:** with interests the search for places took about 8 s on the first adventure after the start of the app and 3–4 s on the next one in the same city, plus 2–3 s for the story.
- **No parks:** the municipal hospital of Odesa turned up as a stop, because its grounds are mapped as a park. Names of hospitals, consulates and similar institutions are now left out, and so are old cemeteries in more languages. The list was compared with the parks of 21 cities; it can't know every name.
- Swapping a beach in the middle of an adventure offered another beach.
- **The bundle itself:** in an APK made from it with bundletool (signed with the debug key so it could replace the debug build) a Russian adventure by the sea in Odesa, created in the debug build, was played to the ending without a crash.

Still to check: App Check, reports and messages to the developer in a build installed from Google Play, and buying Premium with a license tester.

## 1.0.17 · 24 December 2026 · replaced by 1.0.18

The signed bundle is `dist/SideQuest-1.0.17.aab` (version code 23, SHA-256 `f0c3e35698c1ab9c9a6ed7bc9f4f381b13594c48751ba06e149aad2efd386321`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.16 bundle and has the same certificate. The adventure limits are on.

- All 232 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English for the service checks): 36 passed and none failed, including the 6 that call Gemini. The test that needs a physical phone and 2 test-data helpers were skipped.
- **New places:** six adventures of 60 minutes in a row were simulated 60 times per city on the live map, with and without the memory of earlier stops. The share of stops that came back, by day and after dark: Kraków 23% → 0% and 35% → 9%, Tallinn 19% → 0% and 39% → 24%, Warsaw 22% → 0% and 27% → 0%. Small towns have too few mapped places for that: Bochnia 64% → 56% and 65% → 56%, Kazimierz Dolny 83% → 78% by day and 83% after dark either way.
- **Stories:** 33 real Russian stories were read. In five in a row for Kraków no kind of story came back and one stop of 15 did. The first ones had an English word left inside a sentence twice, spelling mistakes, and once a task to face the sun. The temperature for Russian is now 0.5 instead of 0.85: nine stories at 0.85 still had one such word, nine at 0.5 had none. The rule about the sun and the reworded tasks are new too. Odd phrases still occur, and one ending described the player as a man in spite of the rule against it.
- **Waiting and cancelling:** both stages were seen on the emulator. Cancelling on the form, with **Back**, and while another version was being written brought back what was there before. The hint after 10 seconds of waiting is covered only by a JVM test.
- **A familiar place:** a second adventure in Kazimierz Dolny came back to a sculpture and showed the note written there in the first.
- **Write to the developer:** `firestore.rules` were tried in Google's local Firestore emulator (30 checks) and then published. Two messages sent from the emulator arrived in `feedback` with the expected fields; the live database refused writes without a valid App Check token, and reading. Without internet the form said so and kept the text.
- The form and the waiting stages were looked at in the dark theme with the largest text size (200%).
- **The bundle itself:** in an APK made from it with bundletool (signed with the debug key so it could replace the debug build) a Russian adventure in Kazimierz Dolny, created in the debug build, was played to the ending without a crash. A message sent from it arrived, but the app may have reused the App Check token of the debug build, so this says nothing about a build from Google Play.

Still to check: App Check, reports and messages to the developer in a build installed from Google Play, and buying Premium with a license tester.

## 1.0.16 · 24 December 2026 · replaced by 1.0.17

The signed bundle is `dist/SideQuest-1.0.16.aab` (version code 22, SHA-256 `50c925de3e3adda97088f6d5860b227a54e3a7b977633568168307ff6390149c`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.15 bundle and has the same certificate. The adventure limits are on.

- All 221 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English for the service checks): 36 passed and none failed, including the 6 that call Gemini. The test that needs a physical phone and 2 test-data helpers were skipped.
- **More kinds of stops:** the choice of stops was run against the live map in seven cities, by day and after dark. The centre of Kazimierz Dolny, which has no mapped park or square, now gets sculptures and, by day, a viewpoint. The first version made poor evening routes: three sculptures within 40 metres in Bochnia, and an unlit hill in Kazimierz Dolny. Now stops are at least 100 m apart where the map allows it, and viewpoints are for daylight only.
- **Sights that are no use as a stop:** sculptures and viewpoints with a house number are left out (indoors, or on a paid roof). So are sculptures whose names point to worship or to the dead, and squares in memory of victims: in spite of the rule against it, one real story had a joke beside a figure of the Virgin Mary, and another a contest between rivals on Plac Ofiar Getta in Lublin. The word list was compared with the real names in ten more cities; it can't know every name.
- **Daylight and season:** 38 real stories (27 in Russian, 11 in English) were read while the rules were being improved, nearly all for a dark winter evening; the last 5 used the final code. None depended on the sun, flowers or running water. Reading them led to more rules for the evening: no dark corners, no hidden places, and nobody watching or following the player. Gemini mostly keeps to them, but not always: a later story still had courtiers watching from the shadows. The position of the sun is covered by JVM tests with known dates.
- **Wording the app corrects itself**, because asking Gemini wasn't enough: "close your eyes for a minute" becomes "stand still for a minute", and a formal Russian command in an informal text ("придумай … и запишите") becomes informal.
- A Russian adventure in Wrocław was played from the form to the ending, with one stop swapped on the way. Both chapters used the notes, and the ending used all three.
- **The bundle itself:** in an APK made from it with bundletool (signed with the debug key so it could replace the debug build) a Russian adventure in Gdańsk, created in the debug build, was played to the ending. One stop was swapped, two chapters were rewritten from the notes, and there was no crash.

Still to check: App Check and reports in a build installed from Google Play, and buying Premium with a license tester.

## 1.0.15 · 24 December 2026 · replaced by 1.0.16

The signed bundle is `dist/SideQuest-1.0.15.aab` (version code 21, SHA-256 `9e3dab79da470e3baa3c9ba6bba13569bd0166516972d0b2e6865100d2df54e2`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.14 bundle and has the same certificate. The adventure limits are on.

- All 201 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English for the service checks): 36 passed and none failed, including the 6 that call Gemini. The test that needs a physical phone and 2 test-data helpers were skipped.
- **Chapter screen:** measured from the app's code on a 412×868 dp screen with sample chapters, the note field moved from 1199, 1380 and 1485 dp below the top (chapters 1, 2 and 3) to 741, 672 and 672 dp. On the emulator a Russian adventure in Odesa was played from the form to the ending with the new order, with a camera photo in the first chapter.
- **Form for a new adventure:** with a known city **Generate adventure** ends at 749 dp instead of 965 dp. The first version kept the old name in the field after **Change**, so a new name would have been typed in front of it; now the field opens empty. Finding and choosing another city was tried on the emulator.
- **Sharing as a picture:** the picture was shown in the dialog, in Android's share sheet and in the print preview, which is another app. It was tried with a photo and with the drawing; sending as text still works. After an adventure was deleted, its shared picture was gone too. It was not sent through a messenger.
- **Large text and narrow screens:** rendering the new screens at 360 dp and at 200% text showed two labels broken in the middle of a word (the city, and the Russian photo button). Both are fixed, and JVM tests that fail without the fixes cover them. The sharing dialog was checked at 200% in the dark theme on the emulator.
- **The bundle itself:** in an APK made from it with bundletool (signed with the debug key so it could replace the debug build) a Russian adventure in Kraków was played through all three chapters with a camera photo. Both chapters were rewritten from the discoveries, the ending used all three, and the picture with the photo reached Android's share sheet. There was no crash.

Still to check: App Check and reports in a build installed from Google Play, and buying Premium with a license tester.

## 1.0.14 · 24 December 2026 · replaced by 1.0.15

The signed bundle is `dist/SideQuest-1.0.14.aab` (version code 20, SHA-256 `006fc7459adc308911ef08b6c992091cc619547e4b108389aa7590b2ce97c966`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.13 bundle and has the same certificate. The adventure limits are on.

- All 186 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English for the service checks): 35 passed and none failed, including the 6 that call Gemini and the database upgrade from version 5 to 6. The test that needs a physical phone and 2 test-data helpers were skipped.
- **How it ended:** the first prompt gave poor endings: they skipped a discovery, told the player what to do and were hard to follow. The prompt was rewritten and compared on six adventures at a time (saved and sample ones, English and Russian). With the final prompt both rounds gave 12 endings out of 12, in 2–10 seconds, each using the discoveries. In an earlier round one of 12 ended with a timeout, for which the app offers a retry. The backup model still makes an occasional spelling mistake in Russian.
- Without internet the adventure was completed, the level and achievement were shown, and the ending offered **Try again**; back online it was written in about 3 seconds. An adventure finished in an earlier version got its ending from the journal. Reading aloud and sharing were tried with the ending too.
- **Complete mission** now says what is still missing. The first version of that hint moved the choices when it disappeared, so a quick second tap could miss; now nothing moves, on the emulator too, and a JVM test that fails without the fix covers it.
- The ending was checked in light and dark, in English and Russian, and with the largest text size (200%).
- **The bundle itself:** in an APK made from it with bundletool (signed with the debug key so it could replace the debug build) the last chapter of a Russian adventure in Odesa was completed. The ending came in about 2 seconds and used all three discoveries, one of them in clumsy grammar; the new level and achievement were shown. An older adventure got its ending from the journal and kept it after a restart. There was no crash.

Still to check: App Check and reports in a build installed from Google Play, and buying Premium with a license tester.

## 1.0.13 · 24 December 2026 · replaced by 1.0.14

The signed bundle is `dist/SideQuest-1.0.13.aab` (version code 19, SHA-256 `31d2c2bf811447fc0a8e1bb58eaee36c591df4d5459dae73042781dfa19a6907`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.12 bundle and has the same certificate. The adventure limits are on.

- All 169 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English for the service checks): 32 passed and none failed, including the 5 that call Gemini. The test that needs a physical phone and 2 test-data helpers were skipped. In the first run one of the 5 had failed, see the next point.
- **A failed story, fixed.** In that run the story for Odesa ended with an error: the main model gave no usable answer and the backup's story had a word in mixed alphabets. In 6 more Odesa stories made to find the cause, "Gemini Developer API is overloaded" came up twice, and the backup saved both. The backup now gets one more attempt when its story is invalid, within the same 36 seconds. English stories are also asked not to copy place names that the map has only in another alphabet. After the change 6 of 6 Odesa stories were created, but Gemini was not overloaded then, so the extra attempt is covered only by JVM tests. One story still copied such a name.
- **Light theme:** every screen was looked at in light, either on the emulator or rendered from the app's code. A JVM test keeps text contrast at 4.5:1 or more in both themes. Changing the theme keeps the open screen, and the launch screen has the right colour too (after a move to a new phone, from the second launch). **Device default** follows the phone when it switches.
- **Moving to a new phone:** with Android's device-transfer test mode the app was backed up, uninstalled and installed again. The active adventure, journal, XP, both photos (same checksums), an unsent note and the theme were there; the Firebase files were not. An ordinary backup of the same app contained no files. The first version of the rules, with everything excluded from cloud backups, passed the backup step but restored nothing, so both lists now name the same files and `TransferBackupAgent` decides. A transfer between two real phones has not been tried.
- **Achievements:** a city visited in English and in Russian counts as one city for "three different cities".
- **The bundle itself:** in an APK made from it with bundletool (signed with the debug key so it could replace the debug build) a chapter in Kraków was completed in the light theme and the next one rewritten from the discovery, with no crash. Its transfer backup held the same files as in the debug build; restoring it was tried only in the debug build.

Still to check: App Check and reports in a build installed from Google Play, and buying Premium with a license tester.

## 1.0.12 · 24 December 2026 · replaced by 1.0.13

The signed bundle is `dist/SideQuest-1.0.12.aab` (version code 18, SHA-256 `4f02f4d862bbe4a80ed56e6e37e98e0ff4f5e9f299aefc55923087c3da5d59ae`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.11 bundle and has the same certificate. The adventure limits are on.

- All 161 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build, app language English for the service checks): 32 passed and none failed, including the 5 that call Gemini. The test that needs a physical phone and 2 test-data helpers were skipped.
- **Waiting for a story:** the backup model used to start only after 22 seconds of silence, and the longest wait was 50 seconds. It now starts after 8 seconds next to the first one, and the longest wait is 36 seconds. After the change 10 of 10 Russian adventures for Warsaw were created in a row, one every 2–8 seconds; three more made in the app took 7–15 seconds, including the search for places. The first model was never silent for the full deadline during these runs, so the parallel start is covered only by JVM tests.
- **Can't get there?** In Saint Petersburg the stop on Palace Square was swapped for the Winter Palace garden, then Senate Square, then Saint Isaac's Square, in 3–8 seconds each. The stops turned down did not come back after a restart, the note stayed, the story kept its language, and the next chapter was adapted as usual. Without internet the chapter stayed as it was and the app said so. In Jastarnia, which has one mapped park, the app said that there is no other place and that the task counts at any open public spot.
- **City search:** two villages called Ivanovka in one district of the Kursk region are now told apart by their rural council. Jastarnia was selected at once although a similar name from India was also found; Kraków was left to the player because there is a Krakow in Missouri.
- The new dialog and messages were checked in English and Russian, and in Russian with the largest text size (200%).
- **The bundle itself:** in an APK made from it with bundletool (signed with the debug key so it could replace the debug build) a stop in Kraków was swapped, the chapter completed and the next one rewritten from the discovery, with no crash.

Still to check: App Check and reports in a build installed from Google Play, and buying Premium with a license tester.

## 1.0.11 · 23 December 2026 · replaced by 1.0.12

The signed bundle is `dist/SideQuest-1.0.11.aab` (version code 17, SHA-256 `2b7f3a88c2494501ecd327a8433920eb451fede5125508e42d7e221c899bd302`), built with `scripts/build-signed-apk.ps1 -Bundle`. It replaces the 1.0.10 bundle and has the same certificate. The adventure limits are on.

- All 148 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build): 31 passed and none failed, including the 5 that call Gemini. The test that needs a physical phone and 2 test-data helpers were skipped. The service checks compare English names and words, so set the app language to English before running them: with Russian, five of them fail.
- **City search:** the Russian names of ten foreign cities (Берлин, Прага, Париж, Варшава and others) are all found. Before, Photon alone missed some of them or offered a village instead.
- **Route:** **Show the whole route** opened a walking route in Google Maps through all three stops in Gdańsk without location access. Google's walk there was 2.1 km for a preview that said "At least 650 m between stops", because the river has few bridges. The preview therefore gives the straight-line minimum and has the route link next to it.
- **Camera:** a photo taken with **Take photo** was attached to the chapter and `cache/camera` was empty afterwards, also when Android closed SideQuest while the camera was open.
- **Russian stories:** 9 of 10 adventures for Moscow and Gdańsk were created with the final prompt; one ended with a timeout. Place names no longer appear in the wrong case. Occasional typos and slips such as "соберите" instead of "собери" remain.
- The largest text size (200%) was checked on the setup, home, journal, profile, preview and chapter screens and in the dialog for ending an adventure.
- **The bundle itself:** an APK made from it with bundletool (signed with the debug key so it could replace the debug build) played three chapters to the end on the emulator, with a camera photo and two chapters rewritten from discoveries, and no crash. It also refused a fourth adventure in the same week. City search and a new adventure were checked in a separate build of the same code, shrunk the same way but without the limit.

Still to check: App Check and reports in a build installed from Google Play, and buying Premium with a license tester.

## 1.0.10 · 23 December 2026

The signed bundle is `dist/SideQuest-1.0.10.aab` (version code 16, SHA-256 `28fcb66f8a9b5d190a5f7cdecde961f6a24dad2a1dc69f767f2128417f3d99f9`), built with `scripts/build-signed-apk.ps1 -Bundle`. It carries the same certificate as earlier signed builds and Play Integrity, not the debug App Check provider. The adventure limits are on again.

- All 136 JVM tests passed. Debug lint reported 0 errors, 20 warnings and 1 hint.
- Emulator tests (Pixel_10_Pro_XL, Android 17, debug build): 29 passed and none failed, including the 5 that call Gemini. The test that needs a physical phone and 2 test-data helpers were skipped.
- **Limits:** the counter went from 3 to 0 with three adventures. Then **Generate adventure** was disabled, the setup screen showed when the next one unlocks (English and Russian, also after restarting the app), and **Get Premium** opened the paywall. Without the subscription in Play Console it says that subscriptions aren't available.
- **Failed adventures, fixed.** In 16 adventures requested before the fix, the main model's text was refused 6 times for the length of one field, which cost a second request. The lengths measured after the fix show why: about half of the English texts are slightly longer than asked. "Gemini Developer API is overloaded" ended with a general error without trying the backup model. The app now accepts fields up to 1.5 times the requested length and treats that message as busy. After the fix, 14 of 14 adventures (8 English, 6 Russian) in the shrunk release build succeeded with the main model in 5–10 seconds. Gemini did not report an overload during these runs, so that path is covered only by a JVM test.
- **The bundle itself:** an APK made from it with bundletool (signed with the debug key so it could replace the debug build) ran a whole adventure on the emulator: generation, three chapters with discoveries, two chapters rewritten from them, completion and the journal, with no crash.

## 1.0.9 · 23 December 2026

On the computer:

- All 134 JVM tests passed. 25 are new: the report document and its sending, the report dialog (send, failure and retry, cancel), and every main screen drawn in English and Russian with Robolectric. Debug lint reported 0 errors, 20 warnings and 1 hint.
- `firestore.rules` passed 15 checks in Google's local Firestore emulator through the same REST call the app makes: valid reports are stored, including 6,000 Cyrillic characters; reports with missing, extra, too long or unknown values are refused, and so is reading, changing or deleting a report or writing to another collection.

On a new Pixel_10_Pro_XL emulator (Android 17, Google Play image), debug build:

- 24 emulator tests passed and none failed: photos, drafts, Room storage and migrations, narration, model availability, and the live worldwide city search. The test that needs a physical phone and 2 test-data helpers were skipped; the 5 cloud tests ran separately, see below.
- **Report AI text** was present on the current chapter, a photo description and a saved story. With no registered App Check token, sending ended with "The report wasn't sent" and kept the reason and comment, also after rotating the screen. In landscape that message was below the visible part of the dialog; the dialog now scrolls to it.
- While the report dialog was open and idle, Android drew 0 frames in 5 seconds. The endless layout that Robolectric shows for a dialog with a text field at some screen sizes does not happen on Android.

With the emulator's App Check debug token registered, all 5 tests that call Gemini passed with the new safety settings: a new adventure for Odesa (it also checks the App Check token), Warsaw and a small settlement, a chapter update from a discovery, and a photo description. Separately, an adventure for Gdańsk was created through the app's screens in 8 seconds, and **Report AI text** was present on its preview.

In the project's own Firestore database, with `firestore.rules` published and App Check enforced for Firestore:

- A report sent from the preview of a new Gdańsk adventure ended with "Thanks, the report was sent" and appeared in `aiReports` with the seven expected fields and nothing else.
- Well-formed reports sent from the computer with no App Check token and with a made-up one were refused with 403. So was an attempt to read the reports.

Still to check: the same report from a build installed from Google Play, which uses Play Integrity instead of a debug token.

## 1.0.8 test build · 15 December 2026

The signed APK is `dist/SideQuest-1.0.8.apk` (version code 14, SHA-256 `ba3ad0393e146ed8ce45674b0ce8247befb0d39168f4a91eb45eea0fee6cba76`). APK Signature Scheme v2 verified with the same certificate as 1.0.7. The test switch disables generation limits. Device checks below used the debug build on the Pixel_10_Pro_XL emulator. Release Play Integrity and physical-device Nano inference remain unverified for this build.

- All 109 JVM tests passed, including foreign place names in narration and chapter adaptation. Debug lint reported 0 errors, 20 warnings and 1 hint.
- All 27 selected emulator tests passed across two runs. After registering this emulator in App Check for the Android application ID `io.github.todosievnikolay.sidequest`, the Odesa test obtained an App Check token and generated three mapped chapters within 30 minutes and 30 PLN of planned activity. The test ran in 7.038 seconds.
- The other 26 tests covered the application ID, photos, drafts, Room storage and migrations, narration, model availability, cloud photo interpretation, chapter adaptation and a Warsaw quest requested in Russian.
- In the journal, opening a completed adventure and expanding **View chapters and places** showed all three chapters and both map actions for each. In the active adventure, selecting a 5600 × 4400 test PNG and pressing Back immediately after **Done** left the photo attached on return. Removing the test photo and leaving again cleared the attachment. The active quest and 300 XP remained.

## Earlier builds

| Check | Historical result |
| --- | --- |
| Debug compilation, JVM tests, and lint | Passed; **92 JVM tests** (1.0.6), zero failures/errors; debug lint completed with no errors |
| Offline voices, app icon, launcher shortcuts, and rating prompt (1.0.6) | `StoryNarratorTest` passed 3 of 3 on an emulator, including a Russian sentence: Google's engine logged the embedded voices `ru-ru-x-ruf-seanet-embedded` and `en-us-x-iog-seanet-embedded` (before this change Russian had defaulted to `ru-ru-x-dfc-server`, a network voice). The new adaptive icon was rendered on the device as the masked launcher icon and as the 512×512 store icon; the app drawer showed it. Long-pressing the icon listed **New adventure**, **Adventure journal**, and **Continue adventure** with the app's own language set to Russian and the phone in English (labels in English, matching the phone); each opened its screen (the quest in progress, the setup, the journal). `ReviewPolicyTest` covers when the rating prompt is asked for. **Not checked:** the rating sheet itself, which Play shows only to builds installed from Play, and a read failure without a connection |
| Read aloud, another adventure, achievements, and weekly streak (1.0.5) | `StoryNarratorTest` passed 2 of 2 on an emulator against the installed Google text-to-speech engine (preparing → speaking → idle; stopping one chapter and starting another). The profile showed all eight achievements and "Weekly streak · 1 week" for an existing player with two adventures completed this week. JVM tests cover the streak's week boundaries (Monday 00:00 and Sunday late evening, Europe/Warsaw), a missed week, distinct cities, and the photo and ten-adventure thresholds. Through the UI, after registering the emulator's reset App Check debug token: a Rome adventure was generated, then **Generate another adventure** showed "Generating adventure…" and a different adventure with the same setup (the free-plan note stayed hidden in the test build). In chapter 1 of the started quest, **Read chapter aloud** switched to **Stop reading** while Google's on-device English voice played speech audio, and returned after about 30 s when the text ended; **Stop reading** and leaving the chapter for the home screen both stopped the audio |
| Testing switch, maps app, and journal deletion (1.0.4) | Passed on an emulator with `sidequest.unlimitedGenerations=true`: the setup screen and profile showed "Test build · no adventure limit"; `checkGenerationLimitsForPlay` (run by `bundleRelease`) failed while the switch was on and passed with `-Psidequest.unlimitedGenerations=false`. A generated Gdańsk adventure's **Open in maps app** opened Google Maps with a pin named "Skwer Za Murami" and a Directions button. Deleting the in-progress adventure from the journal asked for confirmation, then emptied the journal and reset XP to 0. `QuestArtifactRepositoryTest` passed 5 of 5, including the new deletion test (rows cascade, XP drops, photo paths are returned); the other instrumentation classes were not re-run |
| Place lookup fallback, remembered setup, and story language (1.0.2) | Passed on an emulator while photon.komoot.io answered in ~30 s: "Gdansk" resolved through the Nominatim fallback; after an app restart the city, 30 min and Chill were preselected; an English-locale adventure and its adapted chapter 2 were generated in English with a listening task built on the recorded discovery |
| Sharing, "Use my location", and the on-device model card (1.0.3) | Passed on an emulator: **Share adventure** on a completed quest opened the system share sheet with the title, city, and each finished chapter with its discovery; the permission dialog offered approximate location only; **Use my location** selected "Mountain View, California, United States" (the emulator's fixed position) and the generated adventure was pinned at that point; with photon.komoot.io not answering, the reverse lookup went through Nominatim. Reverse lookups for a city district (Gdańsk) are covered by JVM tests only. The on-device model card is hidden when the model is unavailable |
| Room migrations, artifact persistence, progression, and abandonment | Passed; 4 quest-repository tests, 4 migration tests covering versions 1/2/3/4→5, and 4 artifact-repository tests |
| Photo import, image bounds/orientation, metadata removal, and owned-file checks | Passed; 3 photo-store instrumentation tests |
| Initial cloud adventure generation | Passed on the version-code-4 candidate: real Photon lookup for Odesa, Ukraine, mapped parks/squares, App Check, and Firebase generation; exactly 3 chapters with story context and mapped locations within the time/budget bounds; `OK (1 test)` in 6.403 seconds |
| Fresh generation through the app UI | Passed: selected Odesa, Ukraine from country/region results; a new mapped quest preview appeared in 8.2 seconds; **Start quest** saved it and opened chapter 1 with its source map link. This was a new real request, not a replay fixture. |
| Cloud chapter adaptation | Passed; 1 actual Firebase adaptation check |
| Hybrid photo analysis and emulator availability | Passed; 2 checks, including real `CLOUD` photo interpretation using reported model `gemini-3.5-flash-lite` |
| Emulator local-model availability | Actual reported status: `UNAVAILABLE`; no local execution claim |
| Physical-device `ONLY_ON_DEVICE` execution with Nano 4 model metadata | **Not verified**; strict local request failed with `FirebaseAIOnDeviceNotAvailableException` on the remote phone described below |
| Signed release build, signature, and packaging | Passed for `0.4.0-rc1` / version code 4; release lint has 0 errors, 14 warnings, 1 hint; same signing certificate as the previous shared APK; ARM64 included; checked DEX files contain no debug provider or UI fixture |
| Signed release installation and update over the prior test version | Passed: replacement installation from signed version 3 (`0.3.0-test`) to version 4, unchanged original install time, successful cold launch, existing level/XP retained, new journal/profile controls visible. Tested on an isolated emulator; no physical release attestation success is claimed. |
| Saved-adventure UI path and offline restart | Passed: system photo picker → real cloud interpretation → explicitly copied/editable note → adapted chapter; photo, note, actual source/model, and chapter survive an offline process restart; journal/history, photo achievement, confirmed early ending, retained XP, and new-quest setup checked |

There are **19 distinct successful instrumentation checks** across the documented runs. The main run contains 18 tests: 4 quest-repository, 4 migration, 4 artifact-repository, 3 photo-store, 2 photo/availability, and 1 actual adaptation check. A later `FirebaseCloudSmokeTest` run adds the fresh mapped adventure-generation check. The separate failed physical-device local-only check is not included in the success count.

The photo/offline UI check replayed a visibly labelled, previously generated development adventure to isolate the new flow from a Photon DNS failure on the emulator. Its gallery image was an owned synthetic blue-circle/yellow-stripes fixture; the cloud interpretation and subsequent chapter adaptation were genuine requests. After DNS recovery, the separate cloud smoke test and a fresh UI flow verified Odesa lookup, mapped-place retrieval, App Check, real adventure generation, and starting the generated quest. Fresh preview/chapter screenshots were captured separately from the labelled QA captures. QA captures contain test data and must be labelled accordingly.

Signed APK SHA-256: `2e1ec6354e7fc703d5aefd1034766e0df5e11308b8862385ff197b2f499d7144`.

Candidate code revision: [`52a2e3f`](https://github.com/TodosievNikolay/SideQuest/commit/52a2e3f). Verification-document updates may follow this code revision without changing the signed APK.

### Remote physical-device finding

The tested remote phone reports model **SM-S938U1**, Android **15**, and AICore version **`0.stub.618919160`**. Probes for both `STABLE` and `PREVIEW_FAST` reported `UNAVAILABLE`. The strict `ONLY_ON_DEVICE` request failed with `FirebaseAIOnDeviceNotAvailableException`; it did not establish a Nano 4 run and must not be counted as cloud fallback success.

Google Play sign-in/update and AICore provisioning remain pending manual steps on that remote phone. After completing any permitted setup, refresh model availability and rerun the strict check. Until it returns genuine `ON_DEVICE` output with an identifying model version, Nano 4 execution remains unverified.

For a successful physical-device record, retain the device model/OS, APK revision and hash, test result, actual `ON_DEVICE` source, and the reported model identifier. Unknown model metadata does not prove Nano 4.

## Local build checks

Run from the repository folder in PowerShell with Android Studio's JDK installed.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:lintDebug --console=plain
```

Room schemas are exported under `app/schemas/`. When a new schema is generated for the first time, rebuild `:app:assembleDebugAndroidTest` so the test APK includes the latest schema assets. Do not change schema identity hashes manually.

## Install without losing the registered debug token

Complete the Firebase and debug App Check setup in the [README](../README.md). Select the intended device serial from `adb devices`.

```powershell
$sideQuestAdb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
$sideQuestSerial = 'emulator-5554'
& $sideQuestAdb devices
& $sideQuestAdb -s $sideQuestSerial install -r app/build/outputs/apk/debug/app-debug.apk
& $sideQuestAdb -s $sideQuestSerial install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
& $sideQuestAdb -s $sideQuestSerial shell am start -W -n io.github.todosievnikolay.sidequest/com.example.sidequest.MainActivity
```

Use replacement installation and the ADB runner. Do not clear app data, uninstall the development app, or wipe the emulator merely to rerun tests: that can remove its registered per-install debug token and saved adventures. Keep all debug tokens private.

## Database and private-image instrumentation

The data-package tests exercise isolated test databases and owned image fixtures rather than requiring a network model response.

```powershell
& $sideQuestAdb -s $sideQuestSerial shell am instrument -w `
  -e package com.example.sidequest.data `
  io.github.todosievnikolay.sidequest.test/androidx.test.runner.AndroidJUnitRunner
```

Read the runner output. An ADB process exit code by itself does not establish that JUnit passed; check for failures, errors, and skipped tests. Photo-store fixtures must clean up only their own files and MediaStore entries.

## Opt-in service checks

Network and local-model checks require explicit runner arguments and the app in English (`adb shell cmd locale set-app-locales io.github.todosievnikolay.sidequest --locales en`), because they compare English names. They may consume the project's existing service quota. Run only the needed check and avoid repeated bulk lookups against the public Photon service.

| Test class | Enable argument | Purpose |
| --- | --- | --- |
| `FirebaseCloudSmokeTest` | `firebaseSmokeTest=true` | Real cloud adventure response, chapter count, time, and cost |
| `FirebaseCityGenerationTest` | `citySmokeTest=true` | Warsaw quest with mapped parks/squares |
| `FirebaseCityGenerationTest` | `settlementSmokeTest=true` | Real settlement-area fallback and generation |
| `FirebaseCityGenerationTest` | `cityLookupSmokeTest=true` | City, town, village, and one-character lookup coverage |
| `FirebaseChapterAdaptationTest` | `adaptationSmokeTest=true` | Actual saved observation carried into a real adapted chapter |
| `FirebaseArtifactAnalysisTest` | `photoSmokeTest=true` | Real interpretation of an explicitly generated test bitmap |
| `FirebaseArtifactAnalysisTest` | `onDeviceAvailabilityTest=true` | Emulator must not pretend that Nano is available |

### Cloud chapter adaptation

```powershell
& $sideQuestAdb -s $sideQuestSerial shell am instrument -w `
  -e class com.example.sidequest.FirebaseChapterAdaptationTest `
  -e adaptationSmokeTest true `
  io.github.todosievnikolay.sidequest.test/androidx.test.runner.AndroidJUnitRunner
```

This test uses a saved-quest fixture to isolate adaptation from the map provider. The fixture is test input; the adapted text must come from the actual Firebase request.

### Cloud fallback for photo interpretation on emulator

```powershell
& $sideQuestAdb -s $sideQuestSerial shell am instrument -w `
  -e class com.example.sidequest.FirebaseArtifactAnalysisTest `
  -e photoSmokeTest true `
  -e expectedInferenceSource CLOUD `
  -e onDeviceAvailabilityTest true `
  io.github.todosievnikolay.sidequest.test/androidx.test.runner.AndroidJUnitRunner
```

The test bitmap is deliberately generated by the test. The interpretation is a real provider response. The check requires the SDK's actual `CLOUD` source; the availability assertion is specific to emulators and skips on physical phones.

### Physical or remote phone: genuine local Nano 4 check

Use a supported physical phone with the requested preview model available. The application configures `PREVIEW_FAST`; the profile checks that configured category rather than the SDK's generic default category. Follow current [Firebase configuration guidance](https://firebase.google.com/docs/ai-logic/hybrid/android/configuration-options) and [AICore preview instructions](https://developers.google.com/ml-kit/genai/aicore-dev-preview) when preparing the device.

Open **Explorer profile**, tap **Refresh AI status**, and use **Download local model** only if the device reports that it is downloadable. A model may require preview enrollment, a compatible OS/RAM configuration, storage, and download access. Availability alone is not proof of inference.

Install both debug APKs on the physical-device serial and register that installation's private debug App Check token if cloud testing is also needed. Then run:

```powershell
& $sideQuestAdb -s $sideQuestSerial shell am instrument -w `
  -e class 'com.example.sidequest.FirebaseArtifactAnalysisTest#interpretsAnActualBitmapAndReportsTheInferenceSource' `
  -e photoSmokeTest true `
  -e expectedInferenceSource ON_DEVICE `
  io.github.todosievnikolay.sidequest.test/androidx.test.runner.AndroidJUnitRunner
```

This invokes `analyzeOnDevice`, configured with `ONLY_ON_DEVICE`. It must reject a cloud result and require model metadata identifying Nano 4. Retain the exact reported identifier and compare it with current official model/device documentation. A missing, ambiguous, or different model identifier must remain unverified.

Keep the test app in the foreground while local inference runs. The instrumentation check must launch and hold a resumed app activity; starting an activity before a runner that restarts the target process is insufficient. ML Kit blocks background GenAI use, so a background-use failure does not establish that the model is unsupported. [ML Kit foreground requirement](https://developers.google.com/ml-kit/genai#background_usage)

The app's normal **Analyze photo** action uses `PREFER_ON_DEVICE` and can legitimately fall back to cloud AI. Its badge and saved metadata show the actual source. A successful normal cloud fallback is not a successful local Nano 4 check.

## Android Device Streaming

Google's service connects Android Studio to remote physical phones. A phone being present in the catalog does not establish that the required AICore model is available. Follow the [official Device Streaming guide](https://developer.android.com/studio/run/android-device-streaming) and the [current supported-model list](https://developers.google.com/ml-kit/genai).

1. Open **View > Tool Windows > Device Manager** in Android Studio and select the Firebase device-streaming button.
2. Sign in manually if needed and select the existing Firebase project. Inspect the displayed quota and [current streaming quota/pricing](https://firebase.google.com/docs/test-lab/usage-quotas-pricing#android-device-streaming-quotas) before reserving a device. The documented Spark allowance is 30 minutes per project per month; check the actual remaining quota rather than assuming a fresh allowance. No billing change is required by this testing procedure.
3. Use **+ > Select Remote Devices** to inspect the actual catalog. Select a device supported by the requested Nano 4 category if one is available. Partner labs may require separate project access.
4. Check AICore/model availability on that phone. Preview enrollment or model downloads may be restricted by the lab; record the limitation instead of claiming a run.
5. Use the remote ADB serial for the same explicit `ON_DEVICE` test above. Save the result and actual model metadata before the session ends.
6. Return the device through **Return and Erase Device** when finished. Sessions consume device minutes, and remote devices are wiped after return; keep verification evidence locally and exclude credentials from it.

Never assume that a remote Pixel 9, a Pixel-named emulator, or an available model status proves Nano 4. Use actual SDK source and model output metadata.

## Manual app checks

| Scenario | Expected result |
| --- | --- |
| New quest | Correct country/region, exactly three chapters, authoritative mapped locations, bounded duration/cost |
| Text discovery | Nonblank note and an explicit direction for chapters 1/2; saved before adaptation |
| Photo from the camera | The phone's camera app opens without a permission request; the picture is attached and `cache/camera` is empty afterwards |
| Photo selection | System picker, bounded local preview, no automatic analysis request |
| Whole route | Google Maps shows a walking route through the remaining stops, also without location access |
| Photo analysis and correction | Explicit request, actual source/model badge, **Use description**, editable reviewed note |
| Completed mission | One progress increment and 50 XP even after repeated taps |
| Story failure/offline | Discovery retained; retry or continue original chapter |
| Restart | Active chapter, notes, photos, and pending update remain available |
| End adventure | Confirmation, retained earned XP and journal records, new quest allowed |
| Journal and profile | All saved adventures can reopen; deterministic counts and achievements match completed records |
| Release update | Same signing key, data preserved over the previous signed test build |

On an emulator, temporarily disabling connectivity can test saved-play behavior; restore its previous network state afterward. Do not disable networking on a remote session as a substitute for the explicit local-only inference test.

## Development UI fixture

`QuestDiscoveryUiFixtureTest` runs only with `discoveryUiFixture=true`. It replays the latest completed development adventure as a visibly labelled QA quest and refuses to overwrite an active quest. Use it only when intentionally preparing development UI checks. It is not a real newly generated adventure, does not belong in a production demo without disclosure, and is excluded from the release APK.

## Release verification

Build with private signing environment variables as documented in the README. Verify the final APK with `apksigner verify --verbose --print-certs`, confirm its package/version and ABI support, and install it as an update on a suitable test device. Check that the release uses Play Integrity and contains neither the debug provider nor development fixture classes. Keep the signed artifact's SHA-256 and source revision with the final testing record.

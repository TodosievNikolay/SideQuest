# SideQuest

SideQuest is a native Android game that turns everyday urban exploration into three-chapter adventures. Find a city, select the matching country and region, choose the time, mood, companions, and interests, then generate an adventure with Firebase AI Logic. The preview shows the goal, mapped locations, estimated time, and each chapter's brief story context, action, and completion criteria.

**Generate another adventure** on the preview asks for a new one with the same setup (on the free plan it uses one of the week's adventures). Tap **Start quest** to save it to Room and open its first chapter. **Read chapter aloud** reads the current chapter (and the introduction before the first one) with the phone's text-to-speech engine, in the story's language, so it can be followed with the phone in a pocket. It prefers an installed offline voice; without one, the engine may use an online voice (Google's sends the text to Google), and a failed read, for example offline with no voice downloaded, is reported on screen; it stops when the chapter is completed or the screen is left. **Complete mission** advances one chapter at a time. After restarting the app, **Continue adventure** resumes the saved chapter, including offline. SideQuest keeps one active quest at a time and retains completed quests in the database.

After completion, **View last adventure** reopens the latest completed quest. **Adventure journal** opens all saved adventures, including their discoveries and photos; a card shows one of the player's own photos, or a photo of a place on the walk. These records remain available after restarting offline.

**My places** on the home screen is an album of the stops where the player completed a mission, by city, the latest first (`visitedPlaces`). A place counts once however often it was visited, and an approximate area of a settlement doesn't count. Tap a place for its photo with author and licence, what is known about it, the link to the maps app, and every visit with the note and photos from there. The end of an adventure says how many new places it added. The album is worked out from the saved adventures: deleting an adventure takes its places away, unless another one went there too.

Search the journal by city, place, title, discovery or ending, and filter by **Active**, **Completed** or **Ended early**. For example, searching for `Wroclaw` also finds `Wrocław`. Open a finished adventure and tap **View chapters and places** to revisit the story and map links.

**Share adventure** turns a finished adventure into a picture with its title, city and ending (or the player's notes when there is no ending), under a photo from any chapter or the app's own drawing. The dialog shows the exact picture before anything leaves the phone; **Send as text** shares the chapters, places and notes instead. The picture is drawn on the phone without AI, and only the last one is kept, in the app's cache.

The app saves unfinished notes and story choices locally for the active chapter. Returning to the journal while a photo is being imported lets the import finish. Applying a photo description asks for confirmation before replacing an existing note. While a story is being written, the app says what it is doing and can be stopped. If you cancel a new generation or it fails, you can still start the adventure from the previous preview.

Record a short **Your discovery** note when completing each mission. For the first two chapters, choose **Look closer** or **Connect clues** to guide the story. SideQuest saves the note, choice, chapter progress, and XP before sending the discovery to Firebase AI Logic to adapt the next chapter. The update preserves the quest, completed missions, mapped locations, and rewards. Player notes describe the player's own observations; AI does not verify that a mission was completed or that an object was found at a particular location.

The next chapter opens after the update is saved. If the update fails, use **Retry story update** or **Continue original chapter**. The original chapter remains playable offline, and the discovery stays saved. After an app restart, a pending update offers **Update next chapter** and the same original-chapter option. Completing the final chapter saves the last note, and AI writes **How it ended**: a closing scene of four or five sentences built from all three discoveries. It is saved with the adventure, can be read aloud, shared and reported, and doesn't count towards the adventure limit. Without a connection the adventure still counts as completed, and the ending can be written later; adventures finished in earlier versions offer **Write the ending** too. Adventures ended early have none. The same screen shows a new level and the achievements that this adventure unlocked (`AdventureRewards`), without AI.

## Photo discoveries and hybrid AI

Attach an optional image with **Take photo** (the phone's camera app takes it, so SideQuest needs no camera permission) or **Choose photo**, then tap **Analyze photo** to request an interpretation. Taking or selecting a photo alone does not send it to the AI provider. SideQuest prepares a private JPEG copy with a maximum side of 1,280 pixels and removes the original image metadata. **Use description** copies the interpretation into the editable **Your discovery** field; the player can correct it before completing the mission. The reviewed discovery becomes context for the next chapter.

Adventure generation and chapter adaptation use cloud Firebase AI Logic. Photo interpretation uses the Firebase AI Logic hybrid API with `PREFER_ON_DEVICE` and the `PREVIEW_FAST` model category. Unsupported phones can use cloud photo analysis. Model downloads require an explicit action in **Explorer profile**. The UI records and displays the SDK's actual inference source and reported model version, rather than assuming that a preferred local model ran.

The requested local category targets the Gemini Nano 4 preview integration. A successful local Nano 4 run has **not yet been verified** for the current submission candidate. An emulator, a device's model name, or an **Available** status alone is not proof of Nano 4 inference. The opt-in physical-device check uses `ONLY_ON_DEVICE`, rejects cloud fallback, and checks reported model metadata. See [testing and verification](docs/TESTING.md) and the [Firebase hybrid guide](https://firebase.google.com/docs/ai-logic/hybrid/android/get-started).

Photos, reviewed notes, and quest progress are stored in the app's local storage and Room database. They are never part of a cloud backup: `TransferBackupAgent` hands them over only when Android copies apps and data straight to a new phone during its setup, without Firebase and Play identifiers. There is no account or cloud journal sync. Uninstalling the app removes its local records. AI photo interpretation can use the cloud only after the player taps **Analyze photo**; it does not prove identity, location, access rights, or mission completion.

## Journal, progression, and achievements

Each completed chapter earns 50 XP. The player starts at level 1 and gains a level every 100 XP. The home screen shows progress based on all completed chapters saved in Room.

**Explorer profile** shows adventure, mission, discovery, and photo totals, and the weekly streak: weeks in a row (Monday to Sunday, in the phone's time zone) with at least one completed adventure, kept alive through the current week. Eleven achievements are calculated by deterministic Kotlin logic: complete one, three, and ten adventures; save five discoveries; complete one and five missions with a photo; complete missions at ten and at thirty different places, and at five kinds of places; complete adventures in three different cities (a city visited in English and in Russian counts once); and complete an adventure three weeks in a row. The ones still ahead show how far the player has come. AI cannot award XP, unlock achievements, or advance progress. **End adventure** preserves earned XP and collected records in the journal and allows a new quest to start.

## Launcher shortcuts and rating prompt

Long-press the SideQuest icon for **New adventure**, **Adventure journal** and, while an adventure is in progress, **Continue adventure**; the labels follow the phone's language. When the player leaves the ending of their second or a later adventure, the app asks Google Play for its in-app rating prompt, at most once every 120 days (`ReviewPolicy`); Play decides whether the sheet appears, and only for builds installed from Play.


## Languages, Premium, and privacy

The app is available in English and Russian. On Android 13 and later, use **Profile › Settings › App language** to override the phone's language. **Theme** in the same place offers a light and a dark theme, or follows the phone. New adventures and photo descriptions use the app language. Chapter updates and narration follow the saved story, even when the map uses a different alphabet.

The free plan starts with 3 adventures as a gift, which never expire, and then includes 1 new adventure per rolling week. **SideQuest Premium**, an auto-renewing Google Play subscription (`sidequest_premium`, `monthly` and `yearly` base plans), raises this to a fair-use limit of 5 per day. Chapter updates, endings, photo discoveries, the journal, and achievements are available on both plans. The paywall shows prices and trials from Google Play and offers restore and subscription management.

For testing, `sidequest.unlimitedGenerations=true` in `gradle.properties` turns both limits off in every build (the setup screen and profile then say "Test build · no adventure limit") and nothing is counted. `:app:bundleRelease` refuses to build a Play bundle until it is set back to `false`.

On first launch, an onboarding screen explains play, outdoor safety, and data use, links to the [privacy policy](docs/PRIVACY.md) and [terms of use](docs/TERMS.md), and lets the player choose whether to send Firebase Crashlytics crash reports. The choice can be changed in **Explorer profile › Settings**. Crash collection stays off until onboarding is completed.

**Report AI text** on the preview, the current chapter, a saved story and a photo description sends the text, a reason and an optional comment to the developer without leaving the app. Reports go to the `aiReports` collection in Cloud Firestore through its REST API; [`firestore.rules`](firestore.rules) lets the app add reports and nothing else. **Report a problem or an idea** in **Explorer profile › Settings** sends a message about the app itself, with the phone's model and Android version, to the `feedback` collection in the same way. All cloud AI requests use the same Gemini safety settings (`StorySafety.kt`), and a blocked story is explained on the setup screen.

See the [Google Play release checklist](docs/PLAY_RELEASE.md) for the January 2027 timeline and the Firebase, subscription, and store setup.

## Real places

Location lookup and nearby places use Photon and OpenStreetMap. Photon is asked first; for a Russian interface or a query in Cyrillic it is Nominatim, because Photon doesn't know most Russian names of foreign cities. If the first service fails, times out (5 s) or finds nothing, the other one is asked, and a service that failed is asked last for the next 3 minutes. Place names follow the app language: Russian names in countries that sign their streets in Cyrillic, otherwise English or local ones. The last selected city and setup options are remembered for the next adventure. **Use my location** asks for approximate location only (no precise or background access), reads it once, finds the town, and searches for places around the player instead of the town centre. Search covers mapped cities, towns, villages, hamlets, and municipalities, including one-character names. City and smaller-settlement searches both run, and the choices retain country and region so you can select the intended location; namesakes in one region also show their district. A city is selected at once when it is the best match and the only one with the name you typed. The app searches when you press **Find city**, caches results, and limits requests to the public service.

New quests use mapped parks, squares, fountains, sculptures, murals, viewpoints, castles and city gates within 0.5–2 km of the selected settlement reference point, depending on the chosen time. Stops are picked so that the straight-line route between them takes at most half of that time (with an allowance for streets); if three don't fit, two or one are used. Stops are at least 100 m apart (two such stops are preferred to three side by side) and at most one of them is a single sight, such as a sculpture, a castle or a viewpoint, unless the map has nothing else. Among the routes that fit, those with the fewest stops from earlier adventures win, so a place comes back only when there is nothing new left; among those, the routes with the most places that have an article, a photo, an author or a year (`PlaceFactsFinder.survey`, one request for up to 50 places) win. Places that the map marks as private or as a war memorial, or whose inscription is about victims, are left out. A chapter at a place from an earlier adventure shows the player's old note from there. A sculpture or viewpoint with a house number is left out, because it is probably indoors or on a paid roof, and so are a sculpture whose name points to worship or to the dead and a square in memory of victims, because the stories are playful. Grounds of hospitals, consulates and similar institutions that are mapped as parks are left out too. The app works out from the date and the position of the sun whether it will be light during the walk: after sunset the route has no viewpoints or castles and as few parks as possible, and Gemini is told the season and the light, so that no task needs shadows in the dark or flowers in winter. **Interests** decide where the walk goes: Gemini turns the player's words, in any language, into kinds of places (`InterestKind`, such as a beach, a pier, a mill or a café) and words for their names ("Smok" for dragons in Kraków), Photon looks for them up to 12 km from the centre (25 km when there is nothing closer, and then only for the thing itself, such as the ocean), and Gemini picks the ones that really fit from the names found (`InterestPlaces`). Every route then has at least one of them, and as many as fit the time; ordinary stops fill the gaps. If Photon doesn't answer, Nominatim is asked for the first word and the four best kinds. The preview names those places and says when the walk starts 2 km or more from the centre. When nothing fits, as with a mood, the interests shape only the story, and the preview says that too. When none are mapped nearby, the quest uses the actual settlement reference point, labelled **Area near [name]**. The player chooses one accessible public spot nearby for three different tasks. Before the story is written, the app reads what is known about the stops (`PlaceFactsFinder`): the kind of artwork, its author, year and inscription from OpenStreetMap, and the beginning of the Wikipedia article if the map links to one that is really about the place. The story gets these facts for its tasks, and `PlaceFactsTeller` has Gemini retell them in a separate question at temperature 0; a retelling with a number that isn't in the source, or in the wrong language, is dropped. The chapter shows it under **About this place**, apart from the story and with its source. About four in ten mapped sights have such facts; without them, or when a service doesn't answer, the chapter simply has no such section. `PlacePhotoFinder` looks for a photo of each stop on Wikimedia Commons: the file that the map names, or the picture of its Wikidata item if the item lies within 3 km of the stop, because a statue may link to the person it shows. Only free licences are taken, and the author and the licence always stand under the photo. In the centres of ten cities about one in three places had one: three of 22 in Odesa, 30 of 37 in Prague. The photos are shown on the preview and in the chapter, and `PlacePhotoStore` keeps the last 200 (about 40 MB) in the cache for the walk without internet and for the album; one that Android has cleared is downloaded again when it is shown. The kind of task is drawn from a list for the type of place (`StorySeed`), with one general task in every story. The result under **Done when** is a statement about what ends up in the player's note, and a swapped stop of another type gets a task from the list for its own type. The preview, the current chapter and a finished adventure draw the walk as a sketch (`RouteCard`): the stops in their real directions and at one scale, with the straight-line distance rounded down and a guess of the walking time (streets 1.3 times longer than the straight line, 4 km/h). It needs no map service and no internet. From the second chapter on, the card also says which way to go from the last stop. Each chapter has links to the phone's maps app and OpenStreetMap, and **Show the whole route** opens walking directions through all the stops in Google Maps, also from the preview. If a stop is closed or out of reach, **Can't get there?** on the current chapter finds another place nearby, preferably on the way to the next stop, and Gemini rewrites the chapter for it; a place with an article, a photo, an author or a year wins if it makes the walk at most 250 m longer. If that would lead to a place from an earlier adventure, a new one is taken instead, as long as the walk gets at most 500 m longer; the note, photo and progress stay, and stops turned down before are not offered again. If nothing else is mapped nearby, the app says that the task counts at any open public spot. Names, coordinates, and links are supplied by the app and persisted with the quest. Coverage depends on the map index; unlisted settlements need another spelling or a country qualifier. Network and map-service failures remain visible. Check current access and the walking route before setting off. The public Photon endpoint permits moderate project use and has no availability guarantee. [Photon service and API](https://github.com/komoot/photon), [OpenStreetMap attribution](https://www.openstreetmap.org/copyright)

Generation uses Gemini 3.5 Flash-Lite, with Gemini 3.1 Flash-Lite as the backup after an overloaded service or an invalid story. If the backup's story is invalid too, it is asked once more. Each story starts from a random genre, hook and three kinds of task (`StorySeed`); the ones used lately are remembered on the phone and left out for a while. If the first model is silent for 8 seconds, the second one starts alongside it and the first valid answer wins; the longest wait is 36 seconds. Both requests use Firebase AI Logic and the same validated city context.

## Architecture

This is a single-module Kotlin application with Jetpack Compose, Material 3, ViewModels, StateFlow, coroutines, and Room. Room schema version 8 adds the photos of places and version 7 the facts about them; version 6 added the ending, and version 5 photo metadata and quest timestamps. Migrations from all earlier versions are kept. Private image files remain separate from the database. Transactions guard completion, photo attachment, adaptation, and abandonment against stale or duplicate operations.

The build uses Android SDK 37, a minimum API level of 26, AGP 9.5.1, and Kotlin/Compose compiler 2.4.21. The documented root KGP override lets AGP's built-in Kotlin compiler read the current ML Kit SDK's Kotlin 2.4 metadata. `firebase-ai-ondevice:16.0.0-beta08` is declared separately from the Firebase BOM. [AGP Kotlin override](https://developer.android.com/build/releases/agp-9-0-0-release-notes#runtime-dependency-on-kotlin-gradle-plugin)

## Run on Windows

1. Open this folder in Android Studio and sync Gradle. Use the bundled JDK 25 for Gradle. Install Android SDK Platform 37 in **Tools > SDK Manager** if it is missing.
2. Open **Tools > Device Manager** and start a virtual device. The app requires Android 8.0 (API 26) or higher.
3. Select the `app` configuration and the emulator, then click **Run**. Open **Start new adventure**, choose your preferences, and tap **Generate adventure**. Use **Start quest** to begin playing.

Build the debug APK and run the local tests in PowerShell. They include screen tests that run on the computer with Robolectric, so no emulator is needed.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

## Connect Firebase and verify cloud inference

The UI builds before Firebase registration. The Google Services plugin is applied when `app/google-services.json` is present.

1. Create or open the **SideQuest** Firebase project. In **Project settings > General > Your apps**, register the Android application ID `io.github.todosievnikolay.sidequest`. Download `google-services.json` into the local `app/` folder. [Firebase Console](https://console.firebase.google.com/)
2. In **AI Services > AI Logic**, click **Get started**. Select **Gemini Developer API** and complete the setup. See the [Firebase AI Logic setup guide](https://firebase.google.com/docs/ai-logic/get-started).
3. Build and install both debug APKs on the emulator with the PowerShell commands below, then open SideQuest. In Android Studio **Logcat**, filter by `tag~:.*DebugAppCheckProvider`. If the provider has yet to print a token, run the smoke test command once to trigger it.
4. In Firebase Console, open **Security > App Check > Apps**. Open the Android app's overflow menu, choose **Manage debug tokens**, and register the token from Logcat. In **App Check > APIs**, verify that Firebase AI Logic is enforced. Keep the debug token private. See the [Android App Check debug guide](https://firebase.google.com/docs/app-check/android/debug-provider).
5. Run the cloud smoke test from PowerShell. It generates an adventure through the app's Firebase AI Logic integration and checks the chapter count, time, and cost. Installing with `-r` and running the test through ADB preserves the emulator's registered debug token across test runs.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$sideQuestAdb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
& $sideQuestAdb install -r app/build/outputs/apk/debug/app-debug.apk
& $sideQuestAdb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
& $sideQuestAdb shell am start -W -n io.github.todosievnikolay.sidequest/com.example.sidequest.MainActivity
```

```powershell
& $sideQuestAdb shell am instrument -w `
  -e class com.example.sidequest.FirebaseCloudSmokeTest `
  -e firebaseSmokeTest true `
  io.github.todosievnikolay.sidequest.test/androidx.test.runner.AndroidJUnitRunner
```

Debug builds use the App Check debug provider. Release builds install the Play Integrity provider before Firebase AI is used. A debug APK's registered emulator token does not authorize another phone.

## Share a signed test APK

Release signing reads `SIDEQUEST_SIGNING_STORE_FILE`, `SIDEQUEST_SIGNING_STORE_PASSWORD`, `SIDEQUEST_SIGNING_KEY_ALIAS`, and `SIDEQUEST_SIGNING_KEY_PASSWORD` from the environment. Supply all four values for a private PKCS12 keystore, then run `:app:assembleRelease --no-configuration-cache --no-daemon`. Keep the key and passwords outside the repository and APK, and reuse the same key for updates. A checkout without these values can still build debug APKs and an unsigned release.

For an APK distributed exclusively outside Google Play, enable the **Play Integrity API** in the same Cloud project, register the APK signing certificate's SHA-256 with the Firebase Android app, and configure **App Check > Apps > Play Integrity > Advanced settings** as follows.

| Setting | Value for this sideloaded APK |
| --- | --- |
| Require `PLAY_RECOGNIZED` | Off |
| Require `LICENSED` | Off |
| Minimum device integrity | Device integrity (`MEETS_DEVICE_INTEGRITY`) |

Keep Firebase AI Logic enforcement enabled. Do not embed a shared debug token or disable App Check to distribute the app. These settings follow the [Firebase Play Integrity guide](https://firebase.google.com/docs/app-check/android/play-integrity-provider). The API can be enabled directly in Cloud Console as described in the [Android setup guide](https://developer.android.com/google/play/integrity/setup).

Test the signed APK on a genuine Android 8+ phone with Google Play services, a certified system, and internet access. Rooted devices, custom systems, and emulators may fail device integrity. Successful debug inference on the emulator does not verify the release attestation path. Test generation on a physical phone after applying the cloud settings. Friends share the project's existing Gemini quota and region restrictions.

## Verification and submission materials

- [Testing, cloud checks, and physical-device Nano 4 verification](docs/TESTING.md)
- [Google Play release checklist](docs/PLAY_RELEASE.md)
- [Privacy policy](docs/PRIVACY.md) and [terms of use](docs/TERMS.md)
- [English submission draft and remaining publication gates](docs/SUBMISSION.md)
- [Demo recording plan, under three minutes](docs/DEMO_SCRIPT.md)

Version 1.0.0 passes debug compilation and lint, a release bundle build with the Crashlytics plugin, and 57 JVM tests with no failures/errors. Onboarding, the free-limit notice, the paywall fallback when Play has no product, and the Russian UI were checked on an emulator; a real purchase and Firebase AI on the new application ID still need the setup in the [Play release checklist](docs/PLAY_RELEASE.md). Earlier candidates passed and 19 successful instrumentation checks across the documented runs. These cover persistence, migrations, photo handling, real cloud photo interpretation, chapter adaptation, and fresh Odesa lookup with mapped places and bounded Firebase adventure generation. The photo SDK reported `CLOUD` with model `gemini-3.5-flash-lite`. Saved-adventure UI checks passed, including photo review, editable notes, adaptation, offline restart, journal, achievements, and early ending. The signed `0.4.0-rc1` APK passed signature, packaging, and update-installation checks over the previous signed test version on an isolated emulator. The remote phone's local-only check failed while its AICore installation reported a stub version, so Nano 4 execution remains unverified. See the full [verification record](docs/TESTING.md) before publishing capability claims.

## Public test build

[Download SideQuest 0.4.0-rc1 for Android](https://github.com/TodosievNikolay/SideQuest/releases/download/v0.4.0-rc1/SideQuest-0.4.0-rc1.apk) or view the [release notes, checksum, and verification record](https://github.com/TodosievNikolay/SideQuest/releases/tag/v0.4.0-rc1).

Android 8.0 or newer with Google Play services is required. City lookup and cloud AI need internet access. No SideQuest account is required. Version 1.0.0 uses a new application ID, so it installs next to 0.4.x test builds instead of upgrading them; saves from 0.4.x stay in the old app. Actual Nano 4 local execution remains unverified for this candidate.

## License

[Apache License 2.0](LICENSE)

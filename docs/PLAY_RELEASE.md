# Google Play release checklist (1.0.25)

The steps below need your accounts and cannot be done from the repository.

## Timeline for a January 2027 release

A personal developer account created after 13 November 2023 needs a [closed test](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en) with at least 12 testers opted in for 14 days in a row before it can apply for production access. Google usually answers that application within 7 days. These two waits set the dates; a delay in any row moves the rows after it.

| Latest date | What |
| --- | --- |
| 30 December | Register the Play developer account and start [identity verification](https://support.google.com/googleplay/android-developer/answer/10841920?hl=en) (it can take a few days). A personal account must also [confirm access to a real Android phone](https://support.google.com/googleplay/android-developer/answer/14316361?hl=en). Ask 15–20 people to be testers, so that a few can drop out. |
| 31 December | Payments profile and trader status in Play Console (section 2). Firebase: Blaze plan (section 1). The Firestore database for reports was set up on 23 December. |
| 1 January | Upload the bundle, create the subscription, fill in the listing and forms (sections 2–4), send the closed test for review. |
| 3 January | At least 12 testers have opted in. The 14 days start here. |
| 17 January | Apply for production access. |
| 20 January | A build installed from the closed test creates a story with App Check enforced (section 1, step 4). |
| 24 January | Access granted (estimate). Send the production release for review. |
| 31 January | Public release (estimate: the review time of a first release varies). |

## 1. Firebase for the new application ID

The application ID changed from `com.example.sidequest` (rejected by Play) to `io.github.todosievnikolay.sidequest`. Until Firebase knows the new ID, builds succeed but AI and crash reporting are disabled, and Gradle prints a warning.

1. Firebase Console › **Project settings › Your apps › Add app › Android**. Package name `io.github.todosievnikolay.sidequest`.
2. Download the new `google-services.json` into `app/` (it lists both apps; that is fine). Keep it out of Git as before.
3. **Upgrade the project to the Blaze plan.** The Gemini Developer API free tier has low rate limits, is unavailable in some regions, and Google may use free-tier data to improve its products, which the privacy policy does not allow for. New billing accounts [pay for Gemini in advance](https://ai.google.dev/gemini-api/docs/billing): usually at least US$5, non-refundable and valid for 12 months. When the balance reaches zero, the app cannot create stories for anyone, so top it up before the closed test and check it regularly. Set a budget alert in Cloud Billing.
4. **App Check › Apps**: register the new app with Play Integrity. Add the SHA-256 of the **Play app signing key** (Play Console › Test and release › App integrity) and of your upload key. In **App Check › APIs**, make sure Firebase AI Logic is enforced. Google starts enforcing it by itself on 21 January 2027: from then on, a build that fails App Check cannot create stories. Register a new debug token for the emulator, because the debug app now has a different ID.
5. **Crashlytics**: open the dashboard once; the first crash from a build with the plugin activates it. Release builds upload R8 mapping files automatically.
6. **Firestore for reports about AI text and messages from players.** Play [requires AI apps](https://support.google.com/googleplay/android-developer/answer/13985936?hl=en) to let players report offensive text without leaving the app. Without this database **Report AI text** always ends with "The report wasn't sent". Steps 1–3 and the debug build in step 4 were done on 23 December 2026, with the database in Warsaw (`europe-central2`).
   1. Create a **Firestore Database** with the ID `(default)`, in production mode, in a European location. The location cannot be changed later.
   2. Replace the text in its **Rules** tab with [`firestore.rules`](../firestore.rules) and publish. The app can add reports (`aiReports`) and messages (`feedback`); it cannot read, change or delete them.
   3. **App Check › APIs › Cloud Firestore**: turn enforcement on. Without it anyone who knows the project ID could add reports.
   4. Send a report from a debug build whose App Check token is registered, and find it in the `aiReports` collection. Repeat with the build from Play.
   5. Read new reports and messages regularly, at least weekly, and delete them within 12 months, as the privacy policy promises.

## 2. Play Console app

The first release sells Premium (decided 23 December 2026), so the account must be able to sell:

- Check that your country is on Google's list for [merchant registration](https://support.google.com/googleplay/android-developer/answer/9306917?hl=en), then create the [payments profile](https://support.google.com/googleplay/android-developer/answer/7161426?hl=en). Its country cannot be changed later, a PO box is not accepted as the address, and the bank account must be in the same country. Add and verify the bank account early: [verification can take up to five days](https://support.google.com/googleplay/android-developer/answer/13628312?hl=en).
- **What becomes public.** A personal account shows your legal name, country and developer email address. An account that sells also shows [your full address](https://support.google.com/googleplay/android-developer/answer/13628312?hl=en).
- **Trader status.** Play Console asks whether you are a trader under EEA and UK law. Intending to earn from the app, for example with a subscription, is one of the listed criteria. A trader with a personal account must also publish a phone number, confirm the status for the app and give a link to its terms (`https://github.com/TodosievNikolay/SideQuest/blob/main/docs/TERMS.md`). Read [Google's page](https://support.google.com/googleplay/android-developer/answer/17594752?hl=en); the declaration is yours, and Google suggests a lawyer if you are unsure.
- Put the public support email into `PRIVACY.md` and `TERMS.md` as well. Both now point to the form in the app, which can't be answered, and to the email address on the app's Google Play page, so that address has to be there and be read.

Then:

1. Create the app: default language English (US), app, free (with in-app purchases).
2. Upload a signed bundle, built with:
   ```powershell
   .\scripts\build-signed-apk.ps1 -Bundle
   ```
   The bundle is `dist/SideQuest-<version>.aab`. Every upload needs a higher `versionCode` in `app/build.gradle.kts`. The build stops with an error while `sidequest.unlimitedGenerations` is `true`, because that turns the adventure limits off. Use Play App Signing; the existing PKCS12 key becomes the upload key. Keep a private backup of the key.
   The bundle keeps English and Russian together (`bundle.language.enableSplit = false`), so the per-app language setting and the launcher shortcuts always find both.
   The in-app rating prompt shows only for a build installed from Play: check it on the internal or closed testing track by finishing two adventures with a tester account that has not reviewed the app.
3. **New personal developer accounts** must run a closed test with at least 12 testers for 14 continuous days before applying for production access. Ask them to use **Report a problem or an idea** in **Explorer profile › Settings** and to play at least twice: the application asks what feedback you collected and what you changed because of it.

## 3. Premium subscription

Play Console › **Monetize with Play › Products › Subscriptions**:

| Field | Value (must match the code) |
| --- | --- |
| Product ID | `sidequest_premium` |
| Base plan 1 | `monthly`, auto-renewing, 1 month |
| Base plan 2 | `yearly`, auto-renewing, 1 year |
| Prices (decided 8 Dec 2026) | `monthly` US$2.99, `yearly` US$19.99; let Play convert other countries |
| Offer | 7-day free trial for new customers on both base plans (eligibility: never had this subscription) |

The paywall shows whatever prices and trials Play returns; nothing is hard-coded. A payments profile (merchant account) is required. Activate the subscription and both base plans before the closed test starts, or the paywall says that subscriptions aren't available.

Add every closed-test tester as a [license tester](https://support.google.com/googleplay/android-developer/answer/6062777?hl=en) too (Manage account › Play apps settings › Monetization settings › License testing). License testers can subscribe without being charged; other testers would pay for real.

Limits are in `GenerationQuota` (decided 29 December 2026): free players get 3 adventures as a gift that doesn't expire and then 1 per rolling 7 days, Premium has 5 per rolling day. Adventures created with Premium don't use up the gift. The app and store texts say "one a week" in words, so change them together with the constants.

## 4. Store listing and policy forms

- **Privacy policy URL**: `https://github.com/TodosievNikolay/SideQuest/blob/main/docs/PRIVACY.md` (the in-app links point to the same file on `main`, so merge this branch before release). A GitHub Pages URL is nicer; if you move it, update `ExternalLinks.kt`.
- **Support email**: Play requires one; use a dedicated address, not a personal one.
- **App access**: all features are available without login.
- **Ads**: no.
- **Content rating**: questionnaire — no violence, no user-to-user communication, no sharing of the player's location with other users; AI-generated text is constrained to outdoor observation tasks, filtered by Gemini's safety settings (`StorySafety.kt`) and can be reported in the app.
- **Target audience**: 13+ (the privacy policy is written for this).
- **Data safety** (answers for this build):

  | Data type | Collected | Shared | Purpose | Optional |
  | --- | --- | --- | --- | --- |
  | Other user-generated content (typed city search, interests, discovery notes; reports about AI text with an optional comment; messages to the developer) | Yes. Not ephemeral: reports and messages are stored for up to 12 months, the rest is only processed | No | App functionality | No |
  | Photos | Yes, ephemeral, only on Analyze photo | No | App functionality | Yes |
  | Crash logs, diagnostics | Yes | No | Analytics (crash reporting) | Yes (toggle) |
  | Device or other IDs (Crashlytics installation ID) | Yes | No | Analytics (crash reporting) | Yes (toggle) |
  | Purchase history | Yes (Google Play) | No | App functionality | Yes |
  | Approximate location | Yes, processed ephemerally by service providers (map lookup) | No | App functionality | Yes |

  The app asks for **approximate location only** (`ACCESS_COARSE_LOCATION`, no precise or background location) and reads it once, when the player taps **Use my location**. The coordinates go to the map services to find the town and nearby places, the town and nearby place names go to Gemini as usual, and the position is kept on the device as the remembered city. Typing a city still works without the permission. Data is encrypted in transit; there is no account, so no account deletion URL is needed. Users delete single adventures in the journal, or all data by clearing storage or uninstalling.

  **Read chapter aloud** hands the AI-written chapter text to the phone's text-to-speech engine, a separate system service; SideQuest transmits nothing for it, so it adds no row here. The privacy policy still says that Google's engine may use an online voice when no offline voice is installed.
- **Listing texts and graphics are ready** in `docs/store/en-US` and `docs/store/ru-RU`: title, short and full description, a 1024×500 feature graphic and eight 1080×1920 phone screenshots each, the most Google Play takes. Put `8-route` right after the chapter when uploading. The 512×512 icon is `docs/store/play-icon-512.png` (full square; Play applies its own corner mask).
- The screenshots are the app's real screens with sample adventures, drawn by `StoreScreenshots.kt` without an emulator. After changing a screen, draw them again:
  ```powershell
  .\gradlew.bat :app:testDebugUnitTest --tests "*StoreScreenshots*" -PstoreScreenshots=docs/store
  ```

## 5. Things to watch after launch

- **Photon** (photon.komoot.io) and **Nominatim** (nominatim.openstreetmap.org) are free public services without an SLA. Photon asks for moderate use; Nominatim's [usage policy](https://operations.osmfoundation.org/policies/nominatim/) allows at most 1 request per second and forbids heavy app traffic. Each phone limits itself to 1 request per second (Photon was seen to answer 503 to faster series). An adventure without interests asks Photon twice, one with interests usually 4–8 times, and up to 14 when nothing is found within 12 km. Nominatim is asked first by players with the Russian interface or a Cyrillic query, and otherwise when Photon fails or finds nothing. Every adventure and every replaced stop also asks it once for what is known about the places (up to 50 in one request), Wikipedia once for each language of the articles, and Wikidata and Wikimedia Commons once each for the photos, which are about 200 KB apiece; without an answer the story just has no facts or photos. Its limit applies to all players together, so watch how many Russian-speaking players there are. With real traffic, self-host Photon or switch to a paid geocoder, then change `PlaceSource` in `PhotonPlacesService.kt`.
- **Entitlement is checked on the device** from Google Play's purchase records; there is no backend validating purchase tokens, and the free limit is stored locally (clearing app data resets it). This is acceptable for launch; add server-side verification with Real-time Developer Notifications if fraud or cost becomes a problem.
- **Gemini models**: `gemini-3.5-flash-lite` with fallback `gemini-3.1-flash-lite`. Watch model deprecation notices.
- Nano 4 on-device photo analysis is still unverified on real hardware; do not advertise it in the listing.

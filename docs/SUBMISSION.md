# SideQuest — submission draft

This document is an English submission draft, not a record that the project has been submitted. Publish only the features and verification evidence present in the final candidate.

## Tagline

Turn your real surroundings into an adventure shaped by your discoveries.

## Inspiration

A familiar walk can contain interesting details that are easy to overlook. SideQuest gives those details a role in a small fictional adventure. The player chooses the time and kind of experience they want, then their observations influence what happens next.

## What it does

SideQuest is a native Android exploration game. The player selects a mapped city, town, or village, available time, mood, companions, budget, and optional interests. Firebase AI Logic generates one adventure with exactly three chapters, a clear goal, concrete missions, and completion criteria.

Locations come from Photon and OpenStreetMap. The app attaches source locations and map links independently of model output. If no nearby parks or squares are mapped, it uses a clearly labelled settlement area and asks the player to choose an accessible public spot nearby.

After each mission, the player records a discovery. For the first two chapters, **Look closer** or **Connect clues** guides the continuation. The app saves the completed mission, note, choice, and XP before asking AI to adapt the next chapter. A failed request leaves the discovery safe and the original chapter available.

A discovery can include a photo selected through Android's system picker. The player explicitly requests analysis, reviews the short interpretation, and can edit it before using it in the story. The journal retains adventures, notes, decisions, and local photo copies. The profile shows progress and four achievements. Ending an adventure early preserves earned XP and collected discoveries.

## How we built it

The app uses Kotlin, Jetpack Compose, Material 3, ViewModels, StateFlow, coroutines, and Room in one Android module. Room migrations preserve earlier saves. Deterministic application logic controls progression, XP, levels, and achievements; generated text cannot change those values.

All generative requests use Firebase AI Logic. Cloud generation and chapter adaptation use bounded structured responses with validation and limited fallback attempts. Photo interpretation integrates the Firebase hybrid API with `PREFER_ON_DEVICE` and an explicit `PREVIEW_FAST` local model category. The app reports the inference source and model metadata returned by the SDK. An explicit download action is available when the selected local model can be downloaded.

The app uses the App Check debug provider for development and Play Integrity in release builds. Signing credentials and Firebase configuration are local setup files and are excluded from source control.

## Responsible use and data handling

Photo input is optional. Selection creates a bounded private JPEG copy; the original EXIF metadata is removed. Tapping **Analyze photo** may send that selected image to cloud AI when local processing is unavailable. The player sees this before analysis and reviews the result before it becomes story context.

Interpretations describe visible details. They do not verify where a photograph was taken or prove that a mission was completed. Activities focus on quiet public-space observation, notes, and sketches. The app does not verify current public access, walking routes, hours, or prices. It asks the player to check access and the route before setting off.

The journal is local to the device. It is never part of a cloud backup and moves only straight to a new phone during its setup; there is no cloud journal sync. Uninstalling the app removes local data.

## Challenges and learning

The core engineering challenge was connecting a changing fictional story to stable game state. Completing a mission must remain durable even if an AI request fails or finishes late. The app therefore saves the discovery and progression first, then applies validated text only to the next eligible chapter. Locations, earned XP, and completed missions remain owned by application logic.

Hybrid availability is a separate concern from the user's chosen inference preference. A local preference does not prove local execution. The implementation keeps actual provider metadata and includes a physical-device test that prohibits cloud fallback.

## Attribution and development disclosures

The project uses Android Studio starter launcher artwork, standard AndroidX/Material components, Firebase SDKs, and Photon/OpenStreetMap map data. OpenStreetMap attribution is visible in the app. Development used AI coding assistance. Programmatically generated images in automated tests are labelled test inputs, not user discoveries or fabricated model responses. Review any additional assets in the final release and disclose their sources when submitting.

## Current verification statement

The current candidate passed debug compilation and lint, 53 JVM tests with no failures/errors, and 19 distinct successful instrumentation checks across the documented runs. These include Room migrations from versions 1/2/3/4 to 5, progression and artifact persistence, image handling, real cloud photo analysis, actual next-chapter adaptation, and fresh Odesa lookup with mapped places and bounded Firebase adventure generation. Photo analysis reported `CLOUD` with model `gemini-3.5-flash-lite`. Saved-adventure UI checks and signed APK signature, packaging, and update-installation checks passed. A separate fresh UI check selected Odesa, generated a new mapped preview in 8.2 seconds, and started the saved quest; its captures are separate from the disclosed photo/offline QA replay. The detailed record is in [TESTING.md](TESTING.md).

The code integrates the Gemini Nano 4 preview category through Firebase AI Logic, but a successful **Nano 4 on-device execution has not yet been verified** for this candidate. Do not describe it as verified offline Nano 4 or replace missing physical-device evidence with an emulator result. Complete the explicit local-device check and retain its actual source and model metadata before changing this statement.

The remote SM-S938U1 phone on Android 15 currently reports AICore `0.stub.618919160`. Both stable and preview-fast availability probes returned `UNAVAILABLE`, and the strict local-only request failed with `FirebaseAIOnDeviceNotAvailableException`. Google Play/AICore provisioning remains a manual setup step. This failure is disclosed separately from the 19 successful instrumentation checks. Physical release attestation has not been verified by the isolated-emulator update test.

## Links and materials to publish

| Material | Current destination or required final action |
| --- | --- |
| Source repository | [TodosievNikolay/SideQuest](https://github.com/TodosievNikolay/SideQuest) |
| License | [Apache-2.0](../LICENSE) |
| Build and setup instructions | [README](../README.md) |
| Testing instructions | [TESTING](TESTING.md) |
| Signed test APK | [Download 0.4.0-rc1](https://github.com/TodosievNikolay/SideQuest/releases/download/v0.4.0-rc1/SideQuest-0.4.0-rc1.apk) · [Release notes and checksums](https://github.com/TodosievNikolay/SideQuest/releases/tag/v0.4.0-rc1). Public unauthenticated download verified against the recorded APK SHA-256. |
| Demo video | Add the actual public YouTube URL after recording and uploading the final demo. |
| Screenshots | Attach captures of the final app: quest setup, a mapped chapter, reviewed photo interpretation with its actual source, journal, and profile. |

## Submission gates

1. Verify the final candidate builds, installs, preserves old saves, and completes the documented checks. Record the actual result without converting skips or failures into passes.
2. Resolve or clearly disclose the local Nano 4 verification status. The Android category specifies a Nano 4 integration; configuration alone must not be described as a demonstrated run.
3. Source, migrations, tests, and documentation are pushed, and the signed test APK is publicly available in the tagged GitHub release. Keep the published artifact aligned with its recorded source revision and keep keys and tokens private.
4. Publish an English demo no longer than three minutes and supply working, free test access. Keep the test service and access available during judging, through 16 December 2026.
5. Complete the Devpost submission by **30 November 2026, 14:00 PST / 23:00 Europe/Warsaw**. Confirm eligibility and disclosures against the actual rules when submitting.

The authoritative requirements are the [official hackathon rules](https://firebasehybridaihackathon.devpost.com/rules). This draft does not submit forms, accept terms, publish accounts, or certify eligibility.

# Android regression tests

The tests use AndroidJUnitRunner. Eye Diagnosis hosts the photo and camera workflows. Both Eye Diagnosis and Miniris compile the same authorization tests. The test APKs use the debug applications, so use a dedicated emulator or spare device with disposable app data.

## Run locally

Install the tools in the [build guide](android-architecture.md#build-locally) and connect one API 28 or newer device or emulator. An API 28 AOSP image can run the incoming-photo tests and the Play-unavailable tests without external services. On API 29 and newer, start each app once and select a writable Eye Photo folder through the system picker before running its activity tests. The test code provisions the required runtime permissions and uses temporary app-cache folders for its photos.

```sh
cd AugendiagnoseIdea
gradle :augendiagnose:connectedDebugAndroidTest :miniris:connectedDebugAndroidTest
```

Gradle prints pass, failure and assumption-skip counts and writes HTML reports under each app module's `build/reports/androidTests/connected/`. By default, the camera, installed Unlocker, and live Play cases skip unless selected with the arguments below.

## Automated coverage

| Test | What it checks |
| --- | --- |
| `PhotoWorkflowTest` | Starts the organizer with two incoming JPEGs, swaps sides, submits a name and verifies the moved JPEGs and their metadata. Exercises pair date changes and the per-file rename used by the person-list action. Opens the detail view, runs the iris and pupil guide, renders a numbered overlay, changes brightness and contrast, performs a two-pointer zoom, edits the comment, and verifies persisted edits after reopening. Checks independent zoom in the two-photo view. |
| `CameraWorkflowTest` | Opens the built-in camera through Camera1, accepts right and left exposures, checks the handoff to Organize and reads back both valid JPEGs and their side tags. |
| `AuthorizationTest` | Checks the actual installed Unlocker handshake, Play-unavailable behavior for each cached entitlement, and the optional Play inventory and startup entitlement queries. |

`SyntheticEye` draws a pair of distinguishable eye illustrations and encodes them as JPEGs at test time. The tests verify which image lands in each eye slot and read metadata from disk after writes finish. The fixtures have known geometry and contain no photographs of people.

## Camera

Use a device with a rear camera or an AVD configured with a virtual scene or webcam as the rear camera. Leave the screen unlocked and use a test installation with no pending captures. For review or focus checks on a physical device, point the camera at a static test image.

```sh
gradle :augendiagnose:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.camera=true
```

For physical-device coverage, also try the opposite eye order, decline and retake an exposure, verify rotation and framing, and compare the Camera1 and Camera2 settings on a device that supports both. Check that the captured pair can be organized under a new name and then opened in the viewer.

## Iridology Unlocker

Build the companion and main apps with the same test key. The checkout has a placeholder in the shared resources and the companion expects a separate private resource. The Gradle property supplies a fixture key to the debug variants for local regression testing. After installing the companion APK, open Iridology Unlocker once and tap **OK** on its informational screen before starting the regression tests. This lets the main app receive the companion’s activity result without waiting for a tap.

```sh
gradle :augendiagnoseUnlocker:assembleDebug -PunlockerTestKey=fixture-unlocker-key
adb install -r augendiagnoseUnlocker/build/outputs/apk/debug/augendiagnoseUnlocker-debug.apk
```

After confirming the informational screen, run the tests.

```sh
gradle :augendiagnose:connectedDebugAndroidTest :miniris:connectedDebugAndroidTest \
  -PunlockerTestKey=fixture-unlocker-key \
  -Pandroid.testInstrumentationRunnerArguments.unlocker=true
```

The test begins with trial access and checks that launcher startup obtains full access using the installed companion. To check removal manually, uninstall the companion on the test device, disable other sources of entitlement and cold-start several times. The application allows four failed verifications before clearing the cached companion status.

## Google Play Billing

The Play-unavailable test runs on an AOSP device image and checks that the helper reports no access with empty entitlement flags and preserves cached access independently for a pack and for a subscription.

To exercise live inventory and entitlement, use a Play-enabled device or emulator signed into a Play Console license tester account. Make both product catalogs available for the application ID under test. Android instrumentation requires matching app and test APK signatures. A license tester can use a sideloaded debug pair with the Play Console application ID. See [Google Play Billing testing](https://developer.android.com/google/play/billing/test) and use only tester payment methods.

1. With an account owning neither product, run the query with `playOwned=none`.
2. Buy an eligible pack using a test payment method. Run with `playOwned=pack` and confirm full access after a cold start.
3. Use a separate account with an active test subscription and no pack, or reset the previous test purchase. Run with `playOwned=subscription`.
4. Use Play Billing Lab and test payment instruments to exercise checkout cancellation, declined or pending payment, subscription expiry and renewal. Check the resulting access in the app after the Play state changes and the app refreshes its inventory.

```sh
gradle :augendiagnose:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=de.jeisfeld.augendiagnose.test.AuthorizationTest#playInventoryAndStartupEntitlementAgree \
  -Pandroid.testInstrumentationRunnerArguments.playOwned=subscription
```

Use `:miniris:connectedDebugAndroidTest` for the Miniris product catalog. The query checks live inventory before asserting startup entitlement so a missing Play connection cannot pass the no-purchase case. Checkout and subscription lifecycle steps need a licensed account and Play's test instruments.

The startup test asserts pack and subscription flags independently. The current startup implementation also performs an `INAPP` query during the subscription check and uses the pack product IDs when inspecting the combined results. A live subscription-only run checks for differences between the startup flags and the inventory screen.

## Additional UI checks

- Import from Android sharing or the gallery and verify the source is retained. Import from a configured input folder and verify that an existing same-day pair prompts before overwrite.
- Compare a right/left pair and two photos from different dates or people. Pan and zoom one view while checking that the other view stays fixed.
- Use the detail view's Save menu to exercise its save and reset actions. Reopen the photo, then copy the JPEG to a separate viewer to inspect compatible metadata.
- On a current Android version, exercise first-run folder selection, denial and re-grant of permissions, and a library directory on removable storage where supported.

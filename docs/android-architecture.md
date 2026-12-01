# Android architecture

Eye Diagnosis and Miniris share the Android code for organizing eye photos, displaying and comparing them, and storing edits. The apps provide their own entry screens, resources and settings. The localized in-app help describes the user workflows. The English sources are [Eye Diagnosis help](../AugendiagnoseIdea/augendiagnose/src/main/res/values/strings_html.xml) and [Miniris help](../AugendiagnoseIdea/miniris/src/main/res/values/strings_html.xml). The shared library provides the help navigation labels and HTML display.

## Project layout

| Path | Responsibility |
| --- | --- |
| [AugendiagnoseIdea/augendiagnose](../AugendiagnoseIdea/augendiagnose) | Eye Diagnosis Android app, launcher, import entry points and app-specific resources |
| [AugendiagnoseIdea/miniris](../AugendiagnoseIdea/miniris) | Miniris Android app, with a camera-first workflow and its own launcher and resources |
| [AugendiagnoseIdea/augendiagnoseLib](../AugendiagnoseIdea/augendiagnoseLib) | Shared Android activities, fragments, widgets, image/file utilities, camera integrations and Play Billing |
| [AugendiagnoseIdea/augendiagnoseUnlocker](../AugendiagnoseIdea/augendiagnoseUnlocker) | Separate Iridology Unlocker Android app |
| [AugendiagnoseFX](../AugendiagnoseFX) | Separate JavaFX desktop companion that can open organized photo folders and read JPEG metadata |

Most shared source lives under [de.jeisfeld.augendiagnoselib](../AugendiagnoseIdea/augendiagnoseLib/src/main/java/de/jeisfeld/augendiagnoselib). The Android Gradle root is [AugendiagnoseIdea](../AugendiagnoseIdea). The similarly named top-level Android directories are outside this Gradle build.

## Photo lifecycle

1. **Acquire.** Eye Diagnosis can organize JPEGs from its input folder or a selection supplied through Android sharing or the gallery. The built-in camera uses `CameraActivity` and either `Camera1Handler` or `Camera2Handler`. It stages captures in the app cache, assigns right/left metadata, and shows each exposure for review. After acceptance it hands the photos to the organizer. Miniris uses the same camera and organizer in its camera-first flow.
2. **Organize.** `OrganizeNewPhotosActivity` selects the two latest images for the input-folder flow. It uses capture dates and any existing side metadata, with the configured eye order as a fallback. The user can exchange sides, edit the name and date, and confirm the move. Input-folder imports relocate the source files. Imports from an explicit file selection copy them. The destination is a per-person folder. `EyePhoto` builds and parses filenames with the person name, the `yyyy-MM-dd` date, and a localized side suffix. Matching photos for the same person and date form an `EyePhotoPair`. The app asks before replacing an existing destination.
3. **Browse.** `ListFoldersBaseFragment` lists people from the photo library. `ListPicturesForNameBaseFragment` groups their photos by date. A detail view can show one photo, a date pair, or two selected photos from different dates or people. Changing the date renames the corresponding photos and updates their JPEG metadata. Renaming a person renames their folder first and then updates the enclosed photo filenames and person metadata.
4. **Display and edit.** `DisplayOneActivity` and `DisplayTwoActivity` host the display fragments. `OverlayPinchImageView` builds on `PinchImageView` for gestures, and applies color adjustments and overlay bitmaps. Each view manages its own pan and zoom. Guided setup aligns the iris and then the pupil. The stored geometry describes the position and scale relative to the image and the pupil relative to the iris. Capture and automatic iris detection can supply initial geometry that users can refine.

## Storage

The library is a directory tree of image files. On current Android versions the application uses the Storage Access Framework to obtain write access to the selected photo directory, and `FileUtil` handles file operations and document-provider fallbacks. `MediaStoreUtil` updates Android's media index where applicable. Preferences hold settings such as the selected folders, overlay controls, default eye order and authorization state.

`JpegMetadata` contains the name, date, side, comment, orientation, iris and pupil geometry, color adjustments, and saved view position. `JpegMetadataUtil` reads and writes JPEG metadata through `XmpHandler` and the EXIF code. The storage setting allows no metadata writes, XMP writes, or XMP plus EXIF. `JpegSynchronizationUtil` serializes writes for each file and provides pending metadata to readers within the app. A test that needs to establish persistence should wait for queued writes and then read the JPEG directly. Saving view adjustments changes metadata, while the normal display applies the saved adjustments during rendering.

## Authorization

`ApplicationSettings` calculates access from the trial start date, the companion Unlocker, cached Play pack and subscription status, and a supported user key. During launcher startup, `StandardActivity` finds the installed companion and requests an activity result. `UnlockActivity` returns the response and the main app verifies it before marking the Unlocker active.

`GoogleBillingHelper` connects to Play, queries purchases and product details, launches the checkout UI, and acknowledges completed purchases. Startup can use cached entitlement when the Play connection is unavailable. Product IDs and the main apps' application IDs must match their Play Console configuration for a live test. See the [testing guide](android-testing.md) for the Play test account workflow.

## Build locally

Use JDK 17 or newer, Gradle 9.6.0 or a compatible later version, Android SDK Platform 37.0, and Android SDK Build-Tools 36.1.0. The project uses Android Gradle Plugin 9.4.1 and targets API 37. Set `ANDROID_HOME` to your SDK, or update your local copy of `AugendiagnoseIdea/local.properties` to your own SDK path. Keep that machine-specific edit out of commits. Use installed Gradle because this checkout omits the wrapper JAR and wrapper properties.

```sh
cd AugendiagnoseIdea
gradle :augendiagnose:assembleDebug :miniris:assembleDebug
```

The companion APK needs a matching Unlocker resource. For a clean checkout, build the debug test pair with the [Unlocker test fixture](android-testing.md#iridology-unlocker). Release builds use the project’s private resource configuration.

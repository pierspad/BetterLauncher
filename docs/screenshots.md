# Screenshot capture

The README and store images are captured from BetterLauncher running on an Android
emulator, with demo apps and no personal data. English screenshots are in
`docs/images/screenshots/` and `fastlane/metadata/android/en-US/images/phoneScreenshots/`.
The Italian store listing has its own localized screenshots.

Build and install the debug app and test APK on a disposable Android emulator:

```sh
./gradlew assembleDebug assembleDebugAndroidTest
export ANDROID_SERIAL=emulator-5580
adb install -r app/build/outputs/apk/debug/betterlauncher-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/betterlauncher-debug-androidTest.apk
adb shell appwidget grantbind --package com.pierspad.betterlauncher.debug --user 0
adb shell am instrument -w -e storeScreenshots en \
  com.pierspad.betterlauncher.debug.test/app.olauncher.FeedbackRegressionInstrumentation
```

The capture runner refuses physical devices. It resets the emulator's debug app
preferences, supplies demo Home apps and groups, and captures the actual UI for
Home, app groups, Settings, font appearance, wallpaper rotation and widget controls.
The emulator must include the Android Clock app and its widget provider. Captures
are PNG files in the debug app's `cache/store-screenshots/en/` directory. Run again
with `-e storeScreenshots it` for Italian.

Use `adb exec-out run-as com.pierspad.betterlauncher.debug cat
cache/store-screenshots/en/home.png` to retrieve a file. Convert screenshots to JPEG
without changing their content before copying them into the numbered store-image
folders. Capture at 1080 × 1920, and visually inspect every image for clipping,
keyboard overlays and stale dialogs before replacing the published assets.

The shared `fastlane/metadata/android/` descriptions and images are the source for
Google Play and F-Droid. Committing these files prepares the next release; it does
not itself update a live store listing. See [F-Droid](f-droid.md) and
[Google Play release automation](google-play-release.md).

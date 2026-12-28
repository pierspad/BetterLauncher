# Regression invariants

The Release workflow requires the CI build, lint, script tests and Android
regression suite to pass before producing a release. Regression checks describe
observable behavior that must survive future updates:

- HOME selection stays selected after successful or cancelled role requests;
  repeated HOME intents and idle clock updates do not recreate the launcher.
- Font edits remain drafts until Save; Cancel leaves saved typography unchanged.
  Settings, Home and drawer keep their independent fonts and sizes; linked Home
  and drawer use the same style. Nested row inflation preserves each surface.
- Font controls remain usable with large text and in landscape. The font grid
  scrolls separately in a bounded viewport with a persistent scrollbar.
- Group reordering affects only the selected group. Hidden/unavailable members
  keep their stored positions. The group order lock prevents reordering while
  membership editing remains available; accessibility follows the same lock.
- Settings, dialogs and wallpaper scrims remain dark under both daytime and
  nighttime resource configurations, including newly inflated settings rows.
- Unknown OEM permission states display no completion/pending indicator.
- Moved settings remain searchable through their translated names and aliases.
- Protected groups hide member apps from the flat drawer and from search while
  locked by default. Unlocking reveals members inside the group and in search;
  relocking removes them again. Unprotected groups can independently show apps
  only inside their group, while keeping them searchable.
  Membership in another group must not reveal a concealed app. Visibility policy
  survives backup/restore, with older protected groups defaulting to hidden.
- Invalid backups leave the complete configuration and custom font intact.

Run the same local checks as CI:

```sh
./gradlew assembleDebug assembleDebugAndroidTest lintDebug
python -m unittest discover -s scripts -p 'test_*.py' -v
node --test scripts/test-bump-version.js
ANDROID_SERIAL=<device-serial> bash scripts/run-android-regressions.sh
```

The device runner updates the debug app and test APK without clearing app data.
Behavioral fixtures use isolated preferences or captured callbacks. The runner
fails if any check fails or a regression group does not finish. CI runs Android
API 29; also run on the connected phone for manufacturer-specific behavior.

For a bug fix, add the smallest behavior check that fails without the fix. Avoid
asserting incidental layout details or duplicating implementation logic. Keep
real-device smoke checks for platform behavior that the emulator cannot verify.

## Local release preflight

Before pushing a release, run the same checks on an Android 10 emulator. Testing
only a newer Android version or a phone can miss compatibility regressions.
Create an isolated AVD once with Android SDK command-line tools:

```sh
sdkmanager 'system-images;android-29;default;x86_64'
echo no | avdmanager create avd -n BetterLauncher_CI_API_29 -k 'system-images;android-29;default;x86_64'
emulator -avd BetterLauncher_CI_API_29 -port 5580 -no-snapshot
# Once Android has finished booting:
ANDROID_SERIAL=emulator-5580 bash scripts/check-before-release.sh
```

The preflight rejects a device with a different API level or architecture. CI and
local Android tests save instrumentation output and logcat under
`app/build/reports/android-regressions/`; CI uploads these diagnostics even when
the app crashes. Scoped typography checks inflate the complete Home and drawer,
including AppCompat backgrounds, rather than testing text widgets alone.

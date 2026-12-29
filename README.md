# <img src="docs/images/icon.png" alt="" height="36"> BetterLauncher

[<img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play" width="180">](https://play.google.com/store/apps/details?id=com.pierspad.betterlauncher)
[<img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" width="180">](https://f-droid.org/packages/com.pierspad.betterlauncher/)

[![Release](https://img.shields.io/badge/GitHub-Download%20APK-24292f?logo=github)](https://github.com/pierspad/BetterLauncher/releases/latest)
[![CI](https://github.com/pierspad/BetterLauncher/actions/workflows/release.yml/badge.svg)](https://github.com/pierspad/BetterLauncher/actions/workflows/release.yml)
[![License](https://img.shields.io/github/license/pierspad/BetterLauncher)](LICENSE)
[![Android](https://img.shields.io/badge/Android-7.0%2B-3ddc84?logo=android&logoColor=white)](https://github.com/pierspad/BetterLauncher/releases/latest)

[![GitHub Sponsors](https://img.shields.io/badge/Sponsor-%E2%9D%A4-ea4aaa?logo=github&style=flat)](https://github.com/sponsors/pierspad) [![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20A%20Coffee-Donate-yellow?logo=buymeacoffee)](https://buymeacoffee.com/pierspad) [![Ko-fi](https://img.shields.io/badge/Ko--fi-Support-ff5e5b?logo=ko-fi)](https://ko-fi.com/pierspad)

[Features](#features) · [Screenshots](#screenshots) · [Install](#install) · [Search](#search) · [Gestures](#gestures-and-accessibility) · [Development](#development) · [Contributing](CONTRIBUTING.md)

An Android launcher based on [Olauncher](https://github.com/tanujnotes/olauncher), with customizable shortcuts, widgets, folders and optional tools to reduce distracting app use. Free software, without ads or premium reminders.

## Features

- Text-based home screen with adjustable font, size, alignment and background opacity.
- A compact font editor: link Settings and Home/drawer styles with a lock, or customize them separately. New configurations start at 80% text size; saved choices are preserved.
- Up to eight home apps and eight customizable shortcut icons; drag to reorder.
- Collapsible app groups with drag-to-reorder and searchable multi-app selection.
- A home-screen widget slot with long-press replacement and size sliders, a built-in photo widget, hidden apps, updated monochrome Lawnicons and [installed icon packs](docs/icon-packs.md).
- App opening protected by device credentials or biometrics within the launcher.
- Optional app limits with progressive cooldowns.
- Precise and flexible app search, with optional contact and Android settings results.
- Custom TrueType/OpenType fonts and an app language independent of the system.
- Settings import/export through JSON files or clipboard.
- Optional double tap to lock the screen, plus visual confirmation when a sideways swipe opens an app.
- Offline wallpaper rotation from folders you choose, once or twice a day.

## Screenshots

Select a screenshot to open it at full size.

| Home screen | App groups | Settings |
| :---: | :---: | :---: |
| <a href="docs/images/screenshots/home.jpg"><img src="docs/images/screenshots/home.jpg" width="180" alt="Text-based Home with configurable shortcuts" /></a> | <a href="docs/images/screenshots/drawer-groups.jpg"><img src="docs/images/screenshots/drawer-groups.jpg" width="180" alt="App drawer with Everyday and Tools groups" /></a> | <a href="docs/images/screenshots/settings.jpg"><img src="docs/images/screenshots/settings.jpg" width="180" alt="Searchable BetterLauncher settings" /></a> |

| Font appearance | Wallpaper rotation | Widget controls |
| :---: | :---: | :---: |
| <a href="docs/images/screenshots/font-appearance.jpg"><img src="docs/images/screenshots/font-appearance.jpg" width="180" alt="Compact font editor with a lock between Settings and Home and drawer" /></a> | <a href="docs/images/screenshots/wallpaper-rotation.jpg"><img src="docs/images/screenshots/wallpaper-rotation.jpg" width="180" alt="Wallpaper rotation switch beside the title" /></a> | <a href="docs/images/screenshots/widget-resize.jpg"><img src="docs/images/screenshots/widget-resize.jpg" width="180" alt="Widget size sliders and Change widget action" /></a> |

## Install

Download `betterlauncher-release.apk` from the [latest GitHub release](https://github.com/pierspad/BetterLauncher/releases/latest). Updates must use the same signing key as your existing installation.

BetterLauncher is also available on [F-Droid](https://f-droid.org/packages/com.pierspad.betterlauncher/) and [Google Play](https://play.google.com/store/apps/details?id=com.pierspad.betterlauncher). See [how F-Droid updates work](docs/f-droid.md).

## Settings backups

Export or import a JSON file from Settings → Import / Export settings. The backup
includes effective default values, linked or separate font styles and sizes, Home
apps and folders, shortcut icons and their actions/order, app aliases, search
preferences, widget provider and dimensions, wallpaper schedule and collapsed
settings sections. An imported custom font is restored from the attached file.
Invalid values are rejected before replacing the saved configuration.

Android permissions and widget IDs belong to the device. Restore the permissions,
reselect wallpaper folders and configure the widget again, including any photo
widget sources. Screen locking and Xiaomi accessibility gestures stay off until
set up again. Widget dimensions are applied to the new binding where supported.
Legacy backups without a text-size entry retain their original 100% default.

Keep exported files private: they contain your launcher configuration, including
app choices and aliases. Screenshots use disposable emulator data; see
[screenshot capture](docs/screenshots.md) to reproduce them.

## Search

| Mode | Behavior | Example |
| :--- | :--- | :--- |
| Precise (default) | Consecutive fragments inside separate words, in order | `edd` → Reddit; `ton ail` → Proton Mail |
| Flexible | Query characters may occur anywhere, in order | `rdd` → Reddit |

A unique matching app opens automatically. Multiple matches remain available for
selection. Updating to 1.5.3 selects Precise once, including existing installations;
you can choose Flexible afterward. Contact search is optional and requires contact
permission. Ordinary app search works without it.

## Gestures and accessibility

Enable **Double tap to lock** in Settings → Gestures and enable BetterLauncher in Android Accessibility settings. The in-app notice includes troubleshooting help.

The optional accessibility service also enforces configured app cooldowns. A separate disclosure explains its access before activation. Accessibility data is processed on the device. You can decline or disable the service and keep using ordinary launcher features.

App lock protects launches through BetterLauncher; it does not prevent another application or Android itself from opening the target app.

## Development

Use JDK 17, Android SDK 36 and the included Gradle wrapper:

```sh
./gradlew assembleDebug assembleDebugAndroidTest lintDebug
```

The debug app has a separate `.debug` package. See [CONTRIBUTING.md](CONTRIBUTING.md) for emulator regression checks and the release workflow. Google Play release automation is described in [docs/google-play-release.md](docs/google-play-release.md).

## Contributing

Bug reports, translations and focused pull requests are welcome. Please discuss substantial changes in an issue first. See [CONTRIBUTING.md](CONTRIBUTING.md).

## Acknowledgements

Based on [Olauncher](https://github.com/tanujnotes/olauncher), with monochrome icons from [Lawnicons](https://github.com/LawnchairLauncher/lawnicons). Their respective licenses and attribution remain in the source.

## AI disclosure

Development and documentation have been assisted by language models. Contributions still require review and verification.

## License

[GNU GPL v3](LICENSE).

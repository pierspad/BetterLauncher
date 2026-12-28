# Localization and group duration review — 2026-12-28

## Coverage

The resource catalog has 496 translatable keys across five XML files:
`strings.xml` (395), `shortcut_icons.xml` (87), `font_editor_strings.xml` (7),
`ui_consistency_strings.xml` (5), and `settings_panels.xml` (2).

All 24 localized resource folders were checked against the English catalog,
including the legacy `iw` alias for Hebrew (`he`). Checks cover missing/extra
keys, duplicates, empty values, format arguments, apostrophe escaping, language
packaging, and synchronization of all five Hebrew resource files. The icon
catalog, settings labels, app actions, group controls, search examples, help and
permission text were also reviewed for context and terminology. Matching English
technical names such as Wi-Fi, Bluetooth, NFC and font-family names were retained
where appropriate.

This change corrects 406 string values, including four English group labels.
Corrections include:

- Group protection consistently uses the same group terminology as membership
  and ordering, with matching grammatical gender in state labels.
- The protection description explains selecting an unlock duration and the
  screen-off relock behavior.
- Uninstalling an app and removing a shortcut have distinct action labels.
- Opening an app and opening its information have distinct error messages.
- Display, Storage, Location, rating, enabled/disabled states and several gesture
  labels no longer use literal translations with the wrong meaning.
- The literal search examples `edd → Reddit` and `ton ail → Proton Mail` remain
  usable in Bengali, Hindi and Korean rather than translating the typed queries
  or product name.
- Older localized sharing prompts match the current English message instead of
  claiming download totals or referring to 2023.
- Accessibility permission text no longer describes screen-lock permission or
  screen resolution. Bengali, Hindi and Korean disclosures correctly describe
  reading information about clicked views, rather than clicking that information.
- Corrupted paragraph markers were removed. Hindi help now correctly says that
  ordinary launcher features remain available when accessibility is disabled.
- Italian action labels, swipe status messages and pinned-shortcut terminology
  were corrected, including “Ottimo”, “Apri link” and “Disinstalla”.

## Exclusive duration choices

The dialog uses a native RadioGroup with four AppCompatRadioButtons. Every
option has a visible indicator at the start of its label (on the right for RTL),
and only one can be selected. Opening selects the saved duration. Changing a
selection remains a draft until confirmation; cancellation preserves settings.
The underlying durations remain 1, 5, 15 minutes, or until screen-off.

Android layout regressions exercise 24 language/region configurations at 100%
and 200% text scale in a 320dp viewport. They check label resources, indicators
at the text start, exclusive selection and unclipped radio labels. Italian and
Arabic previews were also visually inspected. Long content remains scrollable.

The translation tests now additionally guard literal search examples, distinct
app actions/errors, corrupted paragraph markers and four distinct duration
labels. These checks detect concrete regressions; passing structural checks does
not itself certify idiomatic wording in every language.

## Validation

- `./gradlew assembleDebug assembleDebugAndroidTest lintDebug`: passed; no new
  lint findings relative to the existing baseline.
- `python -m unittest discover -s scripts -p 'test_*.py' -q`: 37 tests passed.
- Final debug app and test APK installed on the connected phone. All 15 Android
  regression groups passed, including the multilingual radio-button layouts.

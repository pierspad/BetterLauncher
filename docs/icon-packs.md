# Icon packs

[Guida in italiano: installazione, creazione e associazione delle icone](icon-packs.it.md)

Tap **Settings → Icons → Icon pack: name**. The fixed-size selector shows the
installed packs in a scrollable list. Tap a pack to apply it. Its two fixed footer
actions open **Renkin · GitHub** to create a pack, or **Install pack (.apk)** to
choose an APK with Android's file picker. The information icon opens a styled,
step-by-step guide.

APK installation is handed to Android. On Android 8 and later, Android may first
ask you to allow BetterLauncher as an installation source. Installation still
requires confirmation in the system installer; the launcher never installs in
the background. The list refreshes when you return, including after cancellation.
Select **Lawnicons (default)** to restore the default set.

The selected pack takes priority for app icons on Home and in the drawer. An
unmapped app falls back to the built-in Lawnicons in monochrome mode, then to the
original app icon. Colorful mode keeps the pack's colors and uses the original
app icon as fallback; monochrome mode tints mapped pack icons to the text color.
Explicit favorite-symbol choices and pinned shortcut artwork remain unchanged.

Supported packs provide standard `appfilter.xml` component-to-drawable mappings,
either as an Android XML resource or as a root asset. Android bitmap, vector and
adaptive drawable resources are loaded from the installed package without
executing its code. Relative activity names are normalized, exact activity
matches take priority, and the first mapping for a package is the fallback.

Pack selection is included in settings export/import. If the selected pack is
missing or cannot be read, normal icons are used; reinstalling or updating the
pack refreshes its icons. The app does not download packs. Pack-specific masks,
background composition, dynamic calendar/clock overrides and manual selection of
an arbitrary icon from a pack are not currently supported.

## Bundled Lawnicons

The current snapshot contains 11,475 SVG icons from upstream develop commit
`50acb2225583f9c9c355cbf0d38d30916c37eb31`, replacing the previous 10,240-icon
snapshot. `app/src/main/assets/lawnicons/source.json` records the source revision
and count, and the upstream Apache license is bundled alongside the assets.

After fetching and fast-forwarding a local Lawnicons checkout, synchronize it:

```sh
python scripts/sync_lawnicons.py --source lawnicons
python -m unittest discover -s scripts -p 'test_*.py' -q
```

The sync validates every mapped SVG before copying, removes obsolete SVGs and
preserves the upstream index and license. No application code from Lawnicons is
imported. Snapshot checks validate all index references and SVG XML files; Android
regressions exercise actual SVG rendering and an installed fixture icon pack.

## Validation

The debug build and Android test APK compile successfully, and Android lint has
no new findings relative to the existing baseline. The 38 Python and 4 Node
tests pass. All 15 Android regression groups pass on the connected phone,
including a real installed fixture pack, activity-specific caching, monochrome
and colorful rendering, backup round trips and portrait/landscape settings
controls. The test APK is removed after this verification so it does not appear
as an icon pack during manual review.

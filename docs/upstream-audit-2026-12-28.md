# Upstream comparison — 2026-12-28

Reference checkouts live outside `github` at
`/home/ribben/Desktop/pierspad/upstream/Olauncher` and
`/home/ribben/Desktop/pierspad/upstream/Ogesture`.
Both were fetched and updated with `git pull --ff-only`.

- Olauncher `origin/master`: `0cc0a38` (app version 6.11.5, code 117).
  The old checkout was `2606973`: changes since that checkout only add the
  privacy policy and repair the store description's HTML.
- Ogesture `origin/main`: `a0001e7` (tag `v1.0`); already current.

BetterLauncher is a divergent fork. Updating its version number or merging
upstream wholesale would not establish feature or bug-fix parity. This review
compared the recent functional fixes with the owning BetterLauncher code.

| Upstream change | BetterLauncher finding / action |
| --- | --- |
| Olauncher `56ef8a4`: repeated auto-launch and drawer navigation | Search already guards each query generation. Plain drawer pops remained: replaced them with a targeted pop of `appListFragment`; late duplicate exit callbacks now stop before emitting another Home message. Added a real navigation regression. |
| Olauncher `04c7dbf`: empty drawer / app loading failure | The outer loading catch still allowed one broken profile/app to skip later entries. Added per-profile and per-app catches while preserving coroutine cancellation. Auto-launch already excludes non-app/padding rows. Existing search and loading regressions exercise normal loading and launch behavior; vendor exceptions are not injected by these tests. |
| Olauncher `17cc616`: legacy hidden-app key separator | Already present in `Utils.upgradeHiddenApps`. |
| Olauncher `5153aff`: theme recreation loop | BetterLauncher forces its dark theme in `MainActivity` and has no upstream theme-mismatch recreation timer. The upstream patch does not apply to this implementation. |
| Olauncher `17d37fb`, `106873e`: blocking / inflated screen time | Daily screen time already runs on IO and uses `ScreenTimeCounter`, with overlap, activity-stop, midnight and screen-state regressions. The older per-app interval parser's guardian still lacked `ACTIVITY_STOPPED`: ported the resumed-activity check so an old activity stopping cannot close its successor. |
| Olauncher `f9d5ff0`: pinned shortcut action label | Still said Uninstall: now says Remove for shortcuts and resets to Uninstall for apps when the row is reused. Imported available upstream translations and supplied the remaining supported locales. |
| Olauncher `61cc35c`, `1d998a4`: accessibility disclosure / Hebrew packaging | BetterLauncher already has its own explicit disclosure and includes both `he` and `iw` resources in the build. Upstream disclosure text describes fewer capabilities and must not replace ours. |
| Olauncher Persian and Traditional Chinese additions | Not imported: BetterLauncher's complete translation set and language picker do not yet support `fa` or `zh-TW`. These are language coverage gaps, not evidence that the launcher behavior is broken. |
| Ogesture `a0001e7`: cancel and rearm Back at the edge | Existing BetterLauncher cancellation was permanent and used a smaller return threshold. Ported 16dp/24dp hysteresis and rearming, preserving bottom Home/Recents behavior. A gesture that armed is never replayed as a tap. Added left/right return, jitter and rearm regressions. |
| Ogesture `5dab91a`: cap replayed holds at 600ms | BetterLauncher allowed 3000ms: reduced to 600ms. |
| Ogesture overlay geometry / permission recovery | BetterLauncher already respects navigation insets and refreshes on navigation mode, display, screen, preference and accessibility-service lifecycle changes. Its overlay remains opt-in and Xiaomi-specific. Ogesture's separate settings/menu/master-switch defaults do not apply. |

## Group visibility

Protection now always conceals members until authentication, including in search
and other groups. Legacy `hideAppsWhenLocked: false` is deliberately ignored.
After unlocking, protected members remain inside their group in the unfiltered
drawer and become searchable, matching the previous default behavior.

Every group's menu now offers **Show apps only in this group**, off by default.
For unprotected groups this removes the duplicate flat-drawer row while keeping
members searchable. The option is serialized with folders and included in the
existing settings backup/restore. Removing group membership restores the normal
flat row unless another group still requires it to be hidden.

## Validation

- `./gradlew assembleDebug assembleDebugAndroidTest lintDebug`: passed; no new
  lint issues relative to the existing baseline.
- Python script suite: 33 tests passed; Node version-bump suite: 4 tests passed.
- Final debug app and test APK installed on the connected phone; all 15 Android
  regression groups passed using `scripts/run-android-regressions.sh`.
- Xiaomi overlay behavior still depends on ROM permissions and navigation mode;
  the automated gesture checks exercise recognition state transitions, not a
  manual end-to-end gesture session in every vendor ROM.

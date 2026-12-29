## [1.15.2](https://github.com/pierspad/BetterLauncher/compare/v1.15.1...v1.15.2) (2026-12-29)

### Bug Fixes

* align icon pack help title with the reading direction ([3ad36d6](https://github.com/pierspad/BetterLauncher/commit/3ad36d678c4840a3b994c6dff2f083471c29bd51))
* make icon pack help immediate and preserve back navigation ([0992dad](https://github.com/pierspad/BetterLauncher/commit/0992dad882d1e474e0bc267c227e2daf935a9c79))

## [1.15.1](https://github.com/pierspad/BetterLauncher/compare/v1.15.0...v1.15.1) (2026-12-29)

### Bug Fixes

* remove REQUEST_INSTALL_PACKAGES and in-app APK installer for Google Play compliance ([7c72093](https://github.com/pierspad/BetterLauncher/commit/7c7209395e79d1eac55cb059833cc24206361191))

## [1.15.0](https://github.com/pierspad/BetterLauncher/compare/v1.14.1...v1.15.0) (2026-12-29)

### Features

* add group-only drawer visibility and harden drawer actions ([349d873](https://github.com/pierspad/BetterLauncher/commit/349d8731b5d1f4d85689951daf474d446819a044))
* add styled icon pack picker dialog and APK installer ([d2444e9](https://github.com/pierspad/BetterLauncher/commit/d2444e911a90be5e64043d0b8bcd398c9d20bff8))
* support installed icon packs with guided setup ([6666a11](https://github.com/pierspad/BetterLauncher/commit/6666a1174ff5253eb044395e2a37f96948a15025))

### Bug Fixes

* add paddingStart for RTL symmetry in icon pack dialogs ([f5ab254](https://github.com/pierspad/BetterLauncher/commit/f5ab254d89245793534ef1d03f2f4012bdbb68f0))
* clarify group unlock choices and correct translations ([f486aeb](https://github.com/pierspad/BetterLauncher/commit/f486aeb99fd5e14471ee27df74f281c12bac0369))
* polish icon pack dialog speed, centering, icons and actions ([28cfac4](https://github.com/pierspad/BetterLauncher/commit/28cfac46d25630522eaef2f9c92a625d77623cfa))
* port upstream gesture and usage session corrections ([9896217](https://github.com/pierspad/BetterLauncher/commit/9896217121fe2fcaa4b2262fbcc1e3be8de12455))
* refresh bundled Lawnicons artwork and mappings ([6f241c4](https://github.com/pierspad/BetterLauncher/commit/6f241c4860b083523f3599cf65056e97e87f5b33))

## [1.14.1](https://github.com/pierspad/BetterLauncher/compare/v1.14.0...v1.14.1) (2026-12-14)

### Bug Fixes

* **icons:** scale Lawnicon SVGs to target bitmap bounds ([200b511](https://github.com/pierspad/BetterLauncher/commit/200b5113e71bfcb916b686cb58f44377849e575e))

## [1.14.0](https://github.com/pierspad/BetterLauncher/compare/v1.13.2...v1.14.0) (2026-12-14)

### Features

* **groups:** hide locked group apps from drawer and search with toggle ([7cdf83a](https://github.com/pierspad/BetterLauncher/commit/7cdf83a8b89ae1dda4292d11d674bfb0a1dd6558))

### Performance Improvements

* cache fonts, icons, search labels and skip redundant reloads ([5cdd117](https://github.com/pierspad/BetterLauncher/commit/5cdd117e2bfb57eea1393271813dfa0c4e15a4a4))
* **drawer:** remove open stutter and lazy-inflate row actions ([4cc59ea](https://github.com/pierspad/BetterLauncher/commit/4cc59ea10def56407e10822bb4350ed5eaae8c5a))

## [1.13.2](https://github.com/pierspad/BetterLauncher/compare/v1.13.1...v1.13.2) (2026-12-13)

### Bug Fixes

* reduce launcher idle work and localize remaining UI text ([572bc1b](https://github.com/pierspad/BetterLauncher/commit/572bc1be88a65a3c6b773e6e388dc3ac57037948))

## [1.13.1](https://github.com/pierspad/BetterLauncher/compare/v1.13.0...v1.13.1) (2026-12-13)

### Bug Fixes

* **search:** avoid auto-opening ambiguous app prefixes ([a308e9b](https://github.com/pierspad/BetterLauncher/commit/a308e9bfcb90b2ac78be6a1bb3eb960741584b4f))

## [1.13.0](https://github.com/pierspad/BetterLauncher/compare/v1.12.0...v1.13.0) (2026-12-06)

### Features

* add biometric folder protection and improve drawer search ([583b1e1](https://github.com/pierspad/BetterLauncher/commit/583b1e118c1bda5a1524c4fdb5dd249b3be9138c))

### Bug Fixes

* enforce dark theme and scrims across daytime configurations ([ad1dad7](https://github.com/pierspad/BetterLauncher/commit/ad1dad7bc6bf3bbcb6bcff8b310b92eb5e31232a))

## [1.12.0](https://github.com/pierspad/BetterLauncher/compare/v1.11.1...v1.12.0) (2026-12-01)

### Features

* unify font, wallpaper and home widget controls ([80648b9](https://github.com/pierspad/BetterLauncher/commit/80648b94fc09fe45c275b0eb57917729b3b7a94d))
* use 80 percent text size for new configurations ([5abde16](https://github.com/pierspad/BetterLauncher/commit/5abde166dee3fb6d9fb6cd317fe94485739030e5))

### Bug Fixes

* preserve complete portable state in settings backups ([0f6ecf1](https://github.com/pierspad/BetterLauncher/commit/0f6ecf192a7b99825d252f58d5ad1f2157849bec))
* preserve home aliases and reordered shortcut actions ([d822bc1](https://github.com/pierspad/BetterLauncher/commit/d822bc164046ab7e73275eda855753d0306f11d4))
* publish localized phone screenshots with store listings ([e961109](https://github.com/pierspad/BetterLauncher/commit/e96110954bfe8790cc7fdc1dbc2a12daf4e7e0db))
* remove the unreliable accessibility service status dot ([ad54395](https://github.com/pierspad/BetterLauncher/commit/ad54395c829ca628ead4fc3b8bc4504bdc105769))

## [1.11.1](https://github.com/pierspad/BetterLauncher/compare/v1.11.0...v1.11.1) (2026-11-29)

### Bug Fixes

* prevent OutOfMemoryError in SettingsSearchRegression ([f0ce20e](https://github.com/pierspad/BetterLauncher/commit/f0ce20e9d50cd9f97892e2e2379110c561784a52))

## [1.11.0](https://github.com/pierspad/BetterLauncher/compare/v1.10.3...v1.11.0) (2026-11-29)

### Features

* refine typography settings and drawer group ordering ([e311de7](https://github.com/pierspad/BetterLauncher/commit/e311de741b1c9a5711a2af1125ec68b00cbfea34))

### Bug Fixes

* preserve AppCompat themes in scoped font contexts ([de59b0e](https://github.com/pierspad/BetterLauncher/commit/de59b0efed9b7ef7a10bc6a611cfcbb91617c0c2))

## [1.10.3](https://github.com/pierspad/BetterLauncher/compare/v1.10.2...v1.10.3) (2026-11-26)

### Bug Fixes

* improve search icons and Home widget layout ([66e7f83](https://github.com/pierspad/BetterLauncher/commit/66e7f832456c65f3bcac33f11d20b8566f55da6c))

## [1.10.2](https://github.com/pierspad/BetterLauncher/compare/v1.10.1...v1.10.2) (2026-11-20)

### Bug Fixes

* keep Home text readable across wallpaper changes ([127fa6e](https://github.com/pierspad/BetterLauncher/commit/127fa6efafa4bb5b0d3f9e4d1a45a16a755251aa))

## [1.10.1](https://github.com/pierspad/BetterLauncher/compare/v1.10.0...v1.10.1) (2026-11-19)

### Bug Fixes

* keep app icon fallbacks monochrome ([6fde538](https://github.com/pierspad/BetterLauncher/commit/6fde5385a45d308edf272551012936f7f2814fa2))

## [1.10.0](https://github.com/pierspad/BetterLauncher/compare/v1.9.0...v1.10.0) (2026-11-19)

### Features

* expand the home shortcut icon picker ([b741a4c](https://github.com/pierspad/BetterLauncher/commit/b741a4cc40e8ac93fde09c6645d47c84ac4d662d))

## [1.9.0](https://github.com/pierspad/BetterLauncher/compare/v1.8.0...v1.9.0) (2026-11-19)

### Features

* add an independent Android photo widget ([818837d](https://github.com/pierspad/BetterLauncher/commit/818837d7d84f8ce73406332f8a945a8e33525d29))

## [1.8.0](https://github.com/pierspad/BetterLauncher/compare/v1.7.4...v1.8.0) (2026-11-18)

### Features

* add searchable bulk app selection for groups ([76a5a9e](https://github.com/pierspad/BetterLauncher/commit/76a5a9ef50db6ccf0ae42a29ca6ec6db8aaa39ac))
* organize and reorder app drawer groups ([9fe8347](https://github.com/pierspad/BetterLauncher/commit/9fe8347437c116de1081b00a508a17bc516aa20b))
* rotate local wallpapers on a configurable schedule ([ab1e360](https://github.com/pierspad/BetterLauncher/commit/ab1e3600ee19ae51e8d63bd11554b70f83e239df))

### Bug Fixes

* apply the selected font to switches and launcher menus ([3defcb0](https://github.com/pierspad/BetterLauncher/commit/3defcb0a30cdd51760014b20f8cd3a25f3380d26))
* harden settings checkbox inflation on Android 10 ([2ec1d62](https://github.com/pierspad/BetterLauncher/commit/2ec1d62416c92f6cec678a5a94e5a1b22d977144))

## [1.7.4](https://github.com/pierspad/BetterLauncher/compare/v1.7.3...v1.7.4) (2026-11-16)

### Bug Fixes

* refresh localized store listings and screenshots ([a70505c](https://github.com/pierspad/BetterLauncher/commit/a70505c9e4d77c81f0e3810b255572fb0daea829))

## [1.7.3](https://github.com/pierspad/BetterLauncher/compare/v1.7.2...v1.7.3) (2026-11-15)

### Bug Fixes

* improve launcher theme contrast and build diagnostics ([3023c7e](https://github.com/pierspad/BetterLauncher/commit/3023c7ef36a64f6fa1a0ace3a36f6313e8459c79))

## [1.7.2](https://github.com/pierspad/BetterLauncher/compare/v1.7.1...v1.7.2) (2026-11-11)

### Bug Fixes

* match dialog colors to launcher settings ([78a3481](https://github.com/pierspad/BetterLauncher/commit/78a3481b8e08d5c053ea44a4f6ca3b6ae7b6498d))

## [1.7.1](https://github.com/pierspad/BetterLauncher/compare/v1.7.0...v1.7.1) (2026-11-11)

### Bug Fixes

* **i18n:** complete Android translations and verify store assets ([0fc09c4](https://github.com/pierspad/BetterLauncher/commit/0fc09c4f29c0816fb2224f4a2d9d097284ac9750))

## [1.7.0](https://github.com/pierspad/BetterLauncher/compare/v1.6.4...v1.7.0) (2026-11-10)

### Features

* **clock:** add time-only mode and optional seconds ([00de09e](https://github.com/pierspad/BetterLauncher/commit/00de09e53ac3116625156dfd2f08dfd62e05dc55))
* **clock:** customize Home clock and date with live preview ([d6119d0](https://github.com/pierspad/BetterLauncher/commit/d6119d0598cf89568f5dcc1141d8451e7c0b6dd4))
* **widgets:** add searchable previews and Home sizing controls ([2f4ad6e](https://github.com/pierspad/BetterLauncher/commit/2f4ad6e766322fc2fb6b0c1dc015c00518045492))

### Bug Fixes

* **android:** resolve release lint for widgets and clock settings ([fdf028b](https://github.com/pierspad/BetterLauncher/commit/fdf028b1b1d93b0a720fe6f802c1307d041bd42b))
* **home:** reduce bottom spacing for app and shortcut rows ([b99477c](https://github.com/pierspad/BetterLauncher/commit/b99477c920d61a6e4d05eba0a96a30b3f1396ca7))
* **widgets:** keep Gallery photos visible after layout ([3575819](https://github.com/pierspad/BetterLauncher/commit/3575819e61d16d2e0fc1751fdb064aa60b6af114))
* **widgets:** preserve Xiaomi Gallery photo framing ([2aa7de4](https://github.com/pierspad/BetterLauncher/commit/2aa7de438e1027da13f702a8e96d99e6e472b580))
* **widgets:** round full-width picker row highlights ([c4e3303](https://github.com/pierspad/BetterLauncher/commit/c4e33036017ea578d97f1cd70116a3b2e48f1e2a))
* **widgets:** style resize dialog like BetterLauncher ([f0449e9](https://github.com/pierspad/BetterLauncher/commit/f0449e92c2cc8bcd1d5de8025417570c523c6f79))

### Performance Improvements

* **widgets:** prepare picker thumbnails off the UI thread ([7ea9692](https://github.com/pierspad/BetterLauncher/commit/7ea9692974c4c64f3fea74446cd10cd7b63fe497))

## [1.6.4](https://github.com/pierspad/BetterLauncher/compare/v1.6.3...v1.6.4) (2026-11-09)

### Bug Fixes

* match app names across word separators ([bf25025](https://github.com/pierspad/BetterLauncher/commit/bf25025e049dcd2dbcf3e8db7a95a8079b1accbe))

## [1.6.3](https://github.com/pierspad/BetterLauncher/compare/v1.6.2...v1.6.3) (2026-11-09)

### Bug Fixes

* refresh BetterLauncher store assets and opacity preview ([3ef91ca](https://github.com/pierspad/BetterLauncher/commit/3ef91ca232659a86d7dac3ff220775051ac6034c))

## [1.6.2](https://github.com/pierspad/BetterLauncher/compare/v1.6.1...v1.6.2) (2026-10-30)

### Bug Fixes

* keep launcher controls readable and clear of system bars ([055955c](https://github.com/pierspad/BetterLauncher/commit/055955c6c78d154a80da5e484e0761929110141c))

## [1.6.1](https://github.com/pierspad/BetterLauncher/compare/v1.6.0...v1.6.1) (2026-10-29)

### Bug Fixes

* preserve settings view parents during section construction ([7e48441](https://github.com/pierspad/BetterLauncher/commit/7e48441df612e246b7834eb3504787368133ea48)), closes [#3](https://github.com/pierspad/BetterLauncher/issues/3) [#7](https://github.com/pierspad/BetterLauncher/issues/7) [#7](https://github.com/pierspad/BetterLauncher/issues/7) [#4](https://github.com/pierspad/BetterLauncher/issues/4) [#3](https://github.com/pierspad/BetterLauncher/issues/3) [#5](https://github.com/pierspad/BetterLauncher/issues/5) [#6](https://github.com/pierspad/BetterLauncher/issues/6)

## [1.6.0](https://github.com/pierspad/BetterLauncher/compare/v1.5.5...v1.6.0) (2026-10-26)

### Features

* add persistent collapsible settings sections ([a50d270](https://github.com/pierspad/BetterLauncher/commit/a50d270cf845801049e1a23f220ef4ee573c4272))
* expand localized store listings and publishing support ([6509902](https://github.com/pierspad/BetterLauncher/commit/65099024e721157e162a65a582b7fe84e3e51e86))

### Bug Fixes

* keep collapsible settings consistent in landscape ([53ce8ae](https://github.com/pierspad/BetterLauncher/commit/53ce8ae1ce59664a85d41833243c2123b1d41eda))

## [1.5.5](https://github.com/pierspad/BetterLauncher/compare/v1.5.4...v1.5.5) (2026-10-24)

### Bug Fixes

* align Xiaomi gesture zones with active navigation mode ([098dc47](https://github.com/pierspad/BetterLauncher/commit/098dc4774c19a27c6bcbd2d801ac46d518b68017))
* complete settings recovery and optional Xiaomi navigation ([5dcf987](https://github.com/pierspad/BetterLauncher/commit/5dcf98745309fc9f27dd389baf999c1b3c61b2ab))
* make drawer app actions readable in two aligned rows ([8bad673](https://github.com/pierspad/BetterLauncher/commit/8bad673b9273b983fb978962444c53e259997c50))
* refine gesture recognition and guard game navigation ([404abc4](https://github.com/pierspad/BetterLauncher/commit/404abc4dc16517a0fdb2d36ebd22e4c022cdf95e))
* reuse accessibility permission and simplify setup navigation ([481bcfc](https://github.com/pierspad/BetterLauncher/commit/481bcfce99e44c656b223bbdb91f5515b9a9b18d))

## [1.5.4](https://github.com/pierspad/BetterLauncher/compare/v1.5.3...v1.5.4) (2026-10-22)

### Bug Fixes

* prevent inflated screen time from overlapping and inactive sessions ([6ba9d67](https://github.com/pierspad/BetterLauncher/commit/6ba9d6762e755f129925af22076ad715286c4034))

## [1.5.3](https://github.com/pierspad/BetterLauncher/compare/v1.5.2...v1.5.3) (2026-10-22)

### Bug Fixes

* enforce precise search on upgrade and optimize launcher refreshes ([530fb82](https://github.com/pierspad/BetterLauncher/commit/530fb82ab575dea94be63dc61a2f27acdc5788aa))

## [1.5.2](https://github.com/pierspad/BetterLauncher/compare/v1.5.1...v1.5.2) (2026-10-22)

### Bug Fixes

* make precise search the default and keep consent actions visible ([511da3d](https://github.com/pierspad/BetterLauncher/commit/511da3d91c53f0050564326a2ca023fa6af1b010))

## [1.5.1](https://github.com/pierspad/BetterLauncher/compare/v1.5.0...v1.5.1) (2026-10-19)

### Bug Fixes

* hide review shortcut and share BetterLauncher instead of Olauncher ([2135f89](https://github.com/pierspad/BetterLauncher/commit/2135f895aee0077067c92f5331231f1c81ab7772))
* initialize settings ViewModel before restoring the fragment back stack ([7425f40](https://github.com/pierspad/BetterLauncher/commit/7425f40918053ffa9bf47605cdab9b02ea762b7d))

## [1.5.0](https://github.com/pierspad/BetterLauncher/compare/v1.4.4...v1.5.0) (2026-10-16)

### Features

* add Catalan app translation ([24a412d](https://github.com/pierspad/BetterLauncher/commit/24a412dec8cfa4ff3c2c6392ac154f712c3d8998))
* add Catalan Play Store metadata ([595fce2](https://github.com/pierspad/BetterLauncher/commit/595fce2ed7bf1e6b45cb38e6895b484cb6f397d5))
* add Catalan translation and Spanish store metadata ([#2](https://github.com/pierspad/BetterLauncher/issues/2)) ([8a66d1a](https://github.com/pierspad/BetterLauncher/commit/8a66d1a7e33ecbbed0d2b390528907ffa6340ff0))
* add Spanish Play Store metadata ([3de658d](https://github.com/pierspad/BetterLauncher/commit/3de658d1cc613db3b79b9b21447194d2e8dcac00))

### Bug Fixes

* **ci:** install explicit supported Android SDK packages ([7d01404](https://github.com/pierspad/BetterLauncher/commit/7d0140491faab97ab8d7bec734401b23be47218e))
* harden launcher state and streamline release workflows ([3083820](https://github.com/pierspad/BetterLauncher/commit/3083820f432ee724b4d5f4730d62173c3867515f))

## [1.4.4](https://github.com/pierspad/BetterLauncher/compare/v1.4.3...v1.4.4) (2026-10-16)

### Bug Fixes

* preserve Android workflows and style accessibility consent ([527e72d](https://github.com/pierspad/BetterLauncher/commit/527e72d6b4616a6afab076cd29f3dc3206e7a1d5))

## [1.4.3](https://github.com/pierspad/BetterLauncher/compare/v1.4.2...v1.4.3) (2026-10-14)

### Bug Fixes

* omit dependency signing block for F-Droid ([1a83fa6](https://github.com/pierspad/BetterLauncher/commit/1a83fa6efc196dcc1c780cce40b2bb3f09937bb4))

## [1.4.2](https://github.com/pierspad/BetterLauncher/compare/v1.4.1...v1.4.2) (2026-10-14)

### Bug Fixes

* disclose accessibility use and make releases reproducible ([d6d59f8](https://github.com/pierspad/BetterLauncher/commit/d6d59f806894679d31340c06f620b7bfc00abf10))

## [1.4.1](https://github.com/pierspad/BetterLauncher/compare/v1.4.0...v1.4.1) (2026-08-21)

### Bug Fixes

* shrinkResource = true ([d047491](https://github.com/pierspad/BetterLauncher/commit/d0474918888f5fc5590eee909236b9c45adb86aa))

## [1.4.0](https://github.com/pierspad/BetterLauncher/compare/v1.3.1...v1.4.0) (2026-08-21)

### Features

* first play store release and device ui fix ([29785c1](https://github.com/pierspad/BetterLauncher/commit/29785c1649bc579d7547c2aa8217b3097eb90675))

## [1.3.1](https://github.com/pierspad/BetterLauncher/compare/v1.3.0...v1.3.1) (2026-08-01)

### Bug Fixes

* updated link to privacy policy ([5549467](https://github.com/pierspad/BetterLauncher/commit/55494675b1c29848889e32092124861474035035))

## [1.3.0](https://github.com/pierspad/BetterLauncher/compare/v1.2.0...v1.3.0) (2026-07-31)

### Features

* **drawer:** add custom search mode dialog, folder management and UI settings enhancements ([af5ad60](https://github.com/pierspad/BetterLauncher/commit/af5ad605075787c5c31ee24553b6c8f0dcb59c62))

### Bug Fixes

* **edge-to-edge:** support Android 15 edge-to-edge and remove orientation restrictions ([cc33dee](https://github.com/pierspad/BetterLauncher/commit/cc33deeb248c23860c69e670102eb62fbf089a6e))

## [1.2.0](https://github.com/pierspad/BetterLauncher/compare/v1.1.3...v1.2.0) (2026-07-28)

### Features

* **search:** add configurable app drawer search modes ([ec7e1c1](https://github.com/pierspad/BetterLauncher/commit/ec7e1c1888a93f7299a9ea451179a9c1db33b56a))

## [1.1.3](https://github.com/pierspad/BetterLauncher/compare/v1.1.2...v1.1.3) (2026-07-11)


### Bug Fixes

* refactoring and cleaning of the code ([8c74e73](https://github.com/pierspad/BetterLauncher/commit/8c74e73b7de2159cbb82313a235e525d34a303f2))

## [1.1.2](https://github.com/pierspad/BetterLauncher/compare/v1.1.1...v1.1.2) (2026-07-11)


### Bug Fixes

* improved cooldown/ban dialog ([0747e7c](https://github.com/pierspad/BetterLauncher/commit/0747e7c18ede7e267ce52e5c36579c62e1858054))

## [1.1.1](https://github.com/pierspad/BetterLauncher/compare/v1.1.0...v1.1.1) (2026-07-07)


### Bug Fixes

* added hourglass icon in the homepage while an app has a ban ([6c490d7](https://github.com/pierspad/BetterLauncher/commit/6c490d77478d4e03cfa9dc796afa3be9caf1a8c4))
* untrack accidentally committed lawnicons gitlink and add to .gitignore ([d8142ff](https://github.com/pierspad/BetterLauncher/commit/d8142ff73233a900782fc0a73de0d3de1c1d9f61))

# [1.1.0](https://github.com/pierspad/BetterLauncher/compare/v1.0.6...v1.1.0) (2026-07-07)


### Features

* build and upload signed .aab bundle to GitHub Releases ([14d9ae1](https://github.com/pierspad/BetterLauncher/commit/14d9ae1a743abcc8ac87eeed42f5bf6f7119dccc))

## [1.0.6](https://github.com/pierspad/BetterLauncher/compare/v1.0.5...v1.0.6) (2026-07-07)


### Bug Fixes

* increase horizontal margin for shortcut icons to prevent clipping ([e9af9c4](https://github.com/pierspad/BetterLauncher/commit/e9af9c42f198ee625afe28530141147515b81205))

## [1.0.5](https://github.com/pierspad/BetterLauncher/compare/v1.0.4...v1.0.5) (2026-07-07)


### Bug Fixes

* synchronize versioning by removing local-bump and removing v prefix ([cf76426](https://github.com/pierspad/BetterLauncher/commit/cf76426f631af074bed51c4b6bab114ded63d261))

## [1.0.4](https://github.com/pierspad/BetterLauncher/compare/v1.0.3...v1.0.4) (2026-07-07)


### Bug Fixes

* update only icons switch translation text and escape special XML characters ([2e38ed9](https://github.com/pierspad/BetterLauncher/commit/2e38ed92c1640fe14b4df363ff4b2d00c82c9ddf))

## [1.0.3](https://github.com/pierspad/BetterLauncher/compare/v1.0.2...v1.0.3) (2026-07-07)


### Bug Fixes

* corrected implementation of the minimal lawnicons ([10f8ddf](https://github.com/pierspad/BetterLauncher/commit/10f8ddf199e0cc0f1ff053718595cda70bd0b50c))

## [1.0.2](https://github.com/pierspad/BetterLauncher/compare/v1.0.1...v1.0.2) (2026-07-07)


### Bug Fixes

* implement exact row-based alignment and separate icons settings section ([8aedc46](https://github.com/pierspad/BetterLauncher/commit/8aedc466f8f072f253cd3d4a331bb5455415f136))
* minimal icons added ([0833063](https://github.com/pierspad/BetterLauncher/commit/08330630a289035b5604d2371f9878c691aec601))

## [1.0.1](https://github.com/pierspad/BetterLauncher/compare/v1.0.0...v1.0.1) (2026-07-06)


### Bug Fixes

* version script, build signed apk and release loop ([64904dc](https://github.com/pierspad/BetterLauncher/commit/64904dc8e93a6a0ef1aab976a4507635379df08c))

# 1.0.0 (2026-07-06)


### Features

* setup build pipeline and release APK ([d3e9a6f](https://github.com/pierspad/BetterLauncher/commit/d3e9a6f1b5c9baef5a7cdcfcf040f5a0ecca5448))

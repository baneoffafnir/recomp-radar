# Emu Radar

Android news reader for emulation, handhelds, recomps/ports and retro gaming. Kotlin + Jetpack Compose (Material 3),
single activity, no DI framework, no database. Repo name is `recomp-radar` (the app's old name); the package id
`app.radar` must never change, or existing installs stop receiving updates.

## Language and style

- Everything user-facing is **English**: UI strings, README, release notes, commit messages, code comments.
- US spelling ("color", not "colour").
- Commit messages: short imperative subject, optional body. **No `Co-Authored-By` or other attribution trailers.**
- Keep the README in its current structure (badges, What's new, Features table, Installation, Obtainium, Sources,
  Building, Structure, Legal). Update "What's new" and the screenshots when user-visible things change.

## Build

```sh
export JAVA_HOME=~/Android/jdk21   # required in every shell, Gradle finds no Java otherwise
./gradlew assembleDebug        # app.radar.debug, installs alongside the release build
./release.sh                   # signed release APK -> out/emu-radar-<VERSION>.apk
./release.sh install           # + adb install
```

- compileSdk 37 (minor 2), minSdk 31, targetSdk 36. AGP 9 with built-in Kotlin (do not add the kotlin-android plugin).
- Versions live in `gradle/libs.versions.toml`. Check that new library versions don't require a higher compileSdk.
- `versionName` comes from `/VERSION`; `versionCode` is minutes since the epoch (must stay above 29936703, the last
  1.x build). Both can be overridden with `-PversionName` / `-PversionCode`.
- Release builds use R8 (`isMinifyEnabled`, `isShrinkResources`). Test the release build, not only debug, after
  touching serialization or reflection.

## Releases and updates

Users update through **Obtainium** from GitHub releases. There is no in-app updater and there must not be one
(no `REQUEST_INSTALL_PACKAGES`).

- `./release.sh prerelease` publishes a dev build `v<VERSION>-dev.N` as a GitHub **pre-release** from the current,
  pushed commit. Use this for test builds.
- `./release.sh release` publishes `v<VERSION>` as latest, with notes from `docs/release-notes/<VERSION>.md`.
- Both need a clean, pushed tree. Release asset name: `emu-radar-<version>.apk` (+ source zip).
- Secrets live outside the repo in `~/.local/share/recomp-radar/` (`key.p12`, `pass`, `github-token`,
  `github-repo`). Never copy them into the repo, never print the token. The signing key's SHA-256 is
  `a4a3cd8a…2bdd`; every APK must be signed with it.
- Only publish a release or pre-release when explicitly asked to.

## Architecture

```
app/src/main/java/app/radar/
  RadarApp.kt            Application: Settings + FeedRepository singletons, notification channel, Coil loader
  MainActivity.kt        Splash, edge-to-edge, notification permission, controller keys (L1/R1/Y)
  data/Models.kt         Catalog, Category, Source, Item, Kind, SourceStatus (kotlinx.serialization)
  data/Parsers.kt        RSS/Atom (XmlPullParser), JSON Feed and GitHub search parsing -> Entry
  data/FeedFinder.kt     Pasted link/search term -> feed URL (site autodiscovery, GitHub/GitLab/Forgejo, YouTube, Reddit,
                         Mastodon, Bluesky, Steam, Google News)
  data/Opml.kt           OPML export/import of own sources
  data/FeedRepository.kt Fetch (6 parallel, one request per URL), filter, merge, persist JSON in filesDir,
                         og:image lookup, saved items, remote catalog refresh
  data/Settings.kt       SharedPreferences-backed Prefs StateFlow, read markers
  data/Http.kt           Shared OkHttp client with disk cache and User-Agent
  work/CheckWorker.kt    Periodic background refresh + notifications for followed categories
  ui/MainViewModel.kt    Feed state (category, search), refresh, prefs updates
  ui/RadarRoot.kt        Scaffold, bottom navigation, reader overlay, item bottom sheet, link handling
  ui/feed/               FeedScreen (header, category chips, sections) and Cards (hero, row, video, release tile)
  ui/reader/             Reader: hidden WebView runs assets/reader/extract.js, result rendered with JS off + CSP
  ui/sources/            Topic and source toggles with per-feed status
  ui/settings/           Appearance, reading, notifications, data, about/licenses
  ui/theme/              Colors (brand mint #2EE6A6, blip pink #FF5C8A), Space Grotesk headings, shapes
```

### Source catalog

`catalog/sources.json` is bundled as an asset (via `sourceSets.assets`) **and** fetched at runtime from
`raw.githubusercontent.com/.../main/catalog/sources.json` (at most every 12 h). A downloaded catalog is only used if
its `schema` equals the bundled one. So:

- Adding/fixing feeds: edit the JSON, keep `schema` unchanged, push to `main`. No release needed.
- Changing the catalog format in an incompatible way: bump `schema` in both the JSON and the app together.
- Verify every new feed URL with curl before adding it. Prefer official feeds and GitHub `releases.atom`.
- Never add sources that link to ROMs, BIOS files or piracy.

### Own sources

Users can add their own feeds (Sources → Add source, or Share → Emu Radar). They are `Source`s with an `user:` id
prefix, stored in `filesDir/user_sources.json`, mixed into `FeedRepository.catalog` and never uploaded. The virtual
topic `mine` ("My sources") appears only when used. Own sources notify per source (`notify`), not per topic.
Rules for the catalog and the user-facing FAQ live in `docs/SOURCES.md`; keep it in sync with the app.

### Items

- `Item.id` is an FNV-1a hash of the URL. `firstSeen` drives the "NEW" marker and notifications.
- Release titles get the project name prefixed if missing. Google News titles are split into headline and publisher.
- Videos open in the YouTube app, releases/repos in a Custom Tab, articles in the reader (if enabled).

## Screens and layouts

`ui/Layout.kt` derives the layout from the window size (not the device): `rail` (width >= 600dp, side
navigation), `twoPane` (landscape/large: feed + reader side by side), `short` (height < 560dp: slim bars, no hero).
This covers phones, landscape handhelds (~900x400dp), tablets and the small second screen of dual-screen devices.

Dual-screen handhelds (AYN Thor, Retroid Pocket Duo) expose the second screen as a public display.
`ui/Displays.kt` finds "the other" display; with the `secondScreen` setting on, articles open in `ReaderActivity`
(own task, singleTask) on that display via `ActivityOptions.setLaunchDisplayId`, videos and links likewise. If the
launch is refused, everything falls back to the current screen. Then two-pane is skipped: the list gets the full width.

Testing in the emulator: `adb emu multidisplay add 1 1080 1240 360 0` adds a second screen (`del 1` removes it),
`adb emu screenrecord screenshot <dir> --display 1` captures it, `adb shell am start --display 2 ...` starts the app there.
Landscape: `adb shell settings put system user_rotation 1` (0 = portrait).

## Startup performance

- Nothing heavy on the main thread at startup: `FeedRepository.load()` reads the cache on IO, the splash waits for
  `ready` (max 600 ms), WorkManager is scheduled from a background coroutine.
- Baseline profile: `baselineprofile/` module, output committed in `app/src/release/generated/baselineProfiles/`.
  Regenerate after larger UI changes with `./gradlew :app:generateBaselineProfile` (emulator API 33+ running;
  it uninstalls `app.radar` from the device first).

## UI guidelines

- Dark-first, high contrast, generous spacing, Space Grotesk only for headlines and titles.
- Each category has its own color from the catalog; darkened automatically in light mode (`categoryColor`).
- Every clickable surface uses `focusRing` so it is usable with a D-pad on handhelds.
- Animations are short (80–260 ms). Avoid spinners for content: use the skeleton rows.
- Test changes in the emulator and take a screenshot before calling UI work done.

## Testing

No unit test suite yet. Before committing: `./gradlew assembleDebug` must pass without errors, and for anything
touching data or serialization also `./release.sh` (R8) and a run on the emulator.

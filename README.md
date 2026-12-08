<div align="center">

<img src="docs/logo.svg" width="96" alt="Emu Radar logo">

# Emu Radar

**All the news on emulation, handhelds, recomps and retro gaming in one fast, clean feed.**

[![Latest release](https://img.shields.io/github/v/release/baneoffafnir/recomp-radar?label=Release&color=2EE6A6)](https://github.com/baneoffafnir/recomp-radar/releases/latest)
[![Android 12+](https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white)](#installation)
[![Obtainium](https://img.shields.io/badge/Updates-Obtainium-7B61FF)](#updates-with-obtainium)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![No tracking](https://img.shields.io/badge/Tracking-none-FF5C8A)

[**Download**](https://github.com/baneoffafnir/recomp-radar/releases/latest) ·
[New in 2.0](#whats-new-in-20) · [Features](#features) · [Installation](#installation) · [Sources](#sources) · [Building](#building-it-yourself) · [Legal](#legal)

</div>

<p align="center">
  <img src="docs/screenshots/feed.png" width="200" alt="Feed">
  <img src="docs/screenshots/videos.png" width="200" alt="Videos">
  <img src="docs/screenshots/reader.png" width="200" alt="Reader view">
  <img src="docs/screenshots/add-source.png" width="200" alt="Add your own source">
</p>

> [!NOTE]
> **Built together with AI:** Emu Radar is developed together with [Claude Code](https://claude.com/claude-code).
> I guide, review and test every change myself. If AI-assisted development isn't for you, there is surely a project
> out there that suits you better, and that's perfectly fine.

---

## What's new in 2.0?

Recomp Radar is now **Emu Radar**: rebuilt from scratch for everyone who follows the emulation scene, not just one device.

- **Six topics:** Emulation, Handhelds, Recomps & Ports, Retro Gaming, Releases and Videos, from about 70 hand-picked sources.
- **New tab:** right next to All, every unread story from the last two days across all topics.
- **Add your own sources:** paste any website, feed, GitHub/GitLab/Codeberg repository, YouTube channel, subreddit, Mastodon or Bluesky account, or share a link straight to Emu Radar. Export and import them as OPML.
- **New look:** dark-first story cards with headline, short description and a large picture, plus a top story, a shelf of the latest emulator releases and big video cards.
- **Reader view:** articles open as clean text without ads or pop-ups. One tap opens the original instead.
- **Your feed, your sources:** switch whole topics or single sites on and off. See at a glance which feeds work.
- **Self-updating source list:** dead or moved feeds are fixed in this repo and reach the app without an update.
- **Notifications** for new items in the topics you choose, checked in the background every 3 to 24 hours.
- **Saved for later**, search, share and "mark all as read".
- **Made for handhelds:** full D-pad navigation with a visible focus ring, L1/R1 switch topics, Y refreshes.
- **Landscape and big screens:** side navigation, and the feed with the article right next to it.
- **Dual-screen handhelds** like the AYN Thor or Retroid Pocket Duo: the feed stays on one screen, articles and videos open on the other.
- **Fast start:** cached feed loads off the main thread, and the release build ships a baseline profile.
- **Light, dark and pure black** themes, optional wallpaper colors.
- **Updates through Obtainium:** the built-in updater is gone, and so is the permission to install apps.

Older versions and their changes are listed under [Releases](https://github.com/baneoffafnir/recomp-radar/releases).

## Features

| | |
|---|---|
| 📡 **One feed** | News, releases, GitHub projects and videos, newest first, grouped by day. |
| 🗂️ **Topics** | Emulation, Handhelds, Recomps & Ports, Retro Gaming, Releases, Videos. |
| 🚀 **Releases** | New versions of Dolphin, PCSX2, Azahar, Eden, DuckStation, RetroArch, shadPS4, Ship of Harkinian and many more. |
| 🧩 **Recomps & ports** | Fresh recompilation and decompilation projects on GitHub, with stars and description. |
| 📖 **Reader view** | Clean article text, no ads, no scripts. |
| ➕ **Your own sources** | Paste a link or share it to the app; Emu Radar finds the feed and shows a preview. [What works →](docs/SOURCES.md#adding-your-own-sources) |
| 🔔 **Notifications** | Only for the topics you pick, at the interval you pick. |
| 🔖 **Saved** | Keep anything for later with a long press. |
| 🎮 **Controller ready** | D-pad, shoulder buttons and a focus ring for handhelds like Retroid, AYN Odin or Anbernic. |
| 🖥️ **Any screen** | Phone, landscape handheld, tablet or the small second screen of a dual-screen device. |
| 🪟 **Two screens** | On the AYN Thor, Retroid Pocket Duo and similar, read on one screen while you browse on the other. |
| 🌗 **Themes** | Dark, light, pure black (OLED) and Material You. |
| 🔒 **Private** | No account, no ads, no analytics. The app talks only to the feeds you enable. |

## Installation

1. Download the APK from the [latest release](https://github.com/baneoffafnir/recomp-radar/releases/latest).
2. Open it and allow "Install unknown apps" for your browser or file manager.

Requires Android 12 or newer. Tested on current Android phones and the Android emulator.

### Updates with Obtainium

The app does not update itself. The easiest way is [Obtainium](https://github.com/ImranR98/Obtainium):

1. In Obtainium choose **Add App**.
2. Paste `https://github.com/baneoffafnir/recomp-radar` and confirm.

Obtainium reports and installs every new release. Every version is signed with the same key, so Play Protect asks at
most on the first install. Coming from Recomp Radar 1.x? 2.0 installs right over it, your app keeps working.

**Dev builds:** between releases, fixes and new features are published as pre-releases (e.g. `2.1.0-dev.1`). To test
them, turn on **Include prereleases** for the app in Obtainium. Without it you only get the proper releases.

## Sources

The source list lives in [`catalog/sources.json`](catalog/sources.json). The app ships with a copy and fetches the
current version from this repo twice a day, so fixes reach everyone without a new release.

Missing a site, channel or emulator? [Suggest it](https://github.com/baneoffafnir/recomp-radar/issues/new?template=source.yml)
or send a pull request that adds it to the catalog. What gets in, and how to add your own sources, is explained in
[docs/SOURCES.md](docs/SOURCES.md). A source needs a public RSS or Atom feed (GitHub releases have one at
`https://github.com/<owner>/<repo>/releases.atom`). Optional filters keep a feed on topic:

```json
{ "id": "rel-dolphin", "category": "releases", "name": "Dolphin", "type": "rss", "kind": "release",
  "url": "https://github.com/dolphin-emu/dolphin/releases.atom", "limit": 3 }
```

| Field | Meaning |
|---|---|
| `type` | `rss` (RSS or Atom) or `github_search` (new repositories by `query`, `createdDays`, `minStars`) |
| `kind` | `article`, `release` or `video`, decides how an item is shown and opened |
| `include` / `exclude` | Case-insensitive regular expressions on the title |
| `limit`, `maxAgeDays` | How many items and how old they may be |
| `noShorts` | Skips YouTube Shorts |
| `enabled` | `false` makes a source opt-in |

## Building it yourself

```sh
./gradlew assembleDebug     # debug build (app.radar.debug, installs next to the release)
./release.sh                # signed release APK in out/
./release.sh install        # the same, installed with adb
./release.sh prerelease     # dev build v$(cat VERSION)-dev.N as a GitHub pre-release
./release.sh release        # release v$(cat VERSION) with APK and source ZIP on GitHub
./gradlew :app:generateBaselineProfile   # refresh the startup profile (needs a running emulator, API 33+)
```

Requirements: JDK 21 and the Android SDK (platform 37) in `~/Android`. Gradle comes with the wrapper.

<details>
<summary><b>Setting up releases (once)</b></summary>

`release.sh` reads its secrets from `~/.local/share/recomp-radar` (override with `RADAR_SECRETS`):

| File | Content |
|---|---|
| `key.p12` | Signing key (PKCS#12, alias `radar`) |
| `pass` | Its password |
| `github-repo` | `baneoffafnir/recomp-radar` |
| `github-token` | Fine-grained token for this repo only, with **Contents: Read and write** |

New version: raise `VERSION`, write `docs/release-notes/<version>.md`, commit, push, `./release.sh release`.

**Back up that folder!** It holds the signing key. Without it installed apps can no longer be updated, only reinstalled.
</details>

## Structure

```
app/src/main/java/app/radar/
├── data/           Catalog and feed models, RSS/Atom and GitHub parsers, feed repository, settings
├── work/           Background check and notifications (WorkManager)
└── ui/             Compose screens: feed, reader, saved, sources, settings, theme and shared components;
                    Layout.kt (phone / landscape / two-pane), Displays.kt (dual-screen support)
baselineprofile/              Generator for the baseline profile in app/src/release/generated
app/src/main/assets/reader/   Article extraction script and reader styles
catalog/sources.json          Topics and sources (bundled into the APK and fetched at runtime)
docs/                         Logo, screenshots, release notes
release.sh                    Signed builds and GitHub releases
```

## Legal

Emu Radar shows headlines, short excerpts, preview pictures and links from public RSS/Atom feeds and the GitHub API.
**All articles, videos, pictures, names and trademarks belong to their respective owners.** Emu Radar is not
affiliated with, endorsed or sponsored by any of the sites, channels, projects or companies it lists. Reader view
formats a page you chose to open on your own device; nothing is stored on or sent to any server of this project.

Emu Radar does not link to, host or help find ROMs, BIOS files or other copyrighted game data, and source suggestions
of that kind will not be accepted.

The project is free, contains no ads and has no commercial purpose. If you run one of the listed sites and want it
removed, please open an issue: it will be done promptly.

The [Space Grotesk](https://github.com/floriankarsten/space-grotesk) font is licensed under the SIL Open Font License 1.1 (see `licenses/`).

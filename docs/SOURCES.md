# Sources

Emu Radar reads two kinds of sources:

- **The catalog**: the default sources everyone gets, maintained in [`catalog/sources.json`](../catalog/sources.json).
  The app ships with a copy and fetches updates from this repo, so fixes reach everyone without a new release.
- **Your own sources**: feeds you add in the app. They live only on your device.

The catalog is curated and has strict rules. Your own sources only have technical limits: what you read is up to you.

## Rules for the catalog

A source is added when it meets all of these:

| Area | Rule |
|---|---|
| **Legal** | No sites that link to or host ROMs, BIOS files, ISOs, keys or firmware dumps. No leaks. Emulators, recomps and ports must have public source code, and their downloads must not include games, keys or firmware. Tools that work from your own dumps are fine. |
| **On topic** | Most posts are about emulation, handhelds, recomps/ports or retro gaming. Broader sites need an `include` filter that keeps only the relevant posts. |
| **Primary source first** | A project's own blog or `releases.atom` beats a site that reports on it. |
| **Active** | News sites and blogs: at least one post in the last 6 months. Releases and videos: at least one in the last 12 months. |
| **Volume** | At most ~20 items a week after filters. Nightly or CI builds only if the project has no stable releases. |
| **Quality** | No AI content farms, no clickbait, no feeds that are mostly deals or affiliate links. Deal posts are filtered with `exclude`. |
| **Technical** | HTTPS, a valid RSS, Atom or JSON feed, responds within 5 seconds, no paywall or login. Articles should work in the reader view. |
| **Language** | English, for now. |
| **Variety** | At most 2–3 sources per publisher. YouTube channels with a clear focus, Shorts filtered out. |

A source is **disabled** (`"enabled": false`) after 14 days of errors and **removed** after 3 months, or right away
if it breaks the legal rules.

### Suggesting a source

[Open an issue](https://github.com/baneoffafnir/recomp-radar/issues/new?template=source.yml) with the link and the
topic it belongs to, or send a pull request that edits `catalog/sources.json`. Every feed URL is checked by hand
before it goes in. The field reference is in the [README](../README.md#sources).

## Adding your own sources

In the app, go to **Sources → Add source** and paste a link, or share a link to Emu Radar from your browser or the
YouTube app (**Share → Emu Radar**). The app finds the feed, shows a preview, and lets you pick a topic and an optional filter.

### Links that work

| You paste | Emu Radar reads |
|---|---|
| A feed URL (`…/feed`, `…/rss.xml`, `…/atom.xml`, `…/feed.json`) | The feed itself |
| A website or blog (`https://dolphin-emu.org`) | The feed the site announces, or common feed paths (`/feed`, `/rss`, `/atom.xml`, `/index.xml`) |
| A GitHub repository (`github.com/owner/repo`) | Its releases (`releases.atom`), or its tags if it has no releases |
| A GitLab, Codeberg, Forgejo or Gitea repository | Its releases or tags feed |
| A YouTube channel (`youtube.com/@name`, `/channel/UC…`), a video or a playlist | The channel's (or playlist's) uploads, without Shorts |
| A subreddit (`reddit.com/r/SBCGaming`) | The top posts of the week |
| A Mastodon or other fediverse account (`mastodon.social/@name`) | The account's RSS feed |
| A Bluesky account (`bsky.app/profile/name`) | The account's RSS feed |
| A search term | A Google News search for it |
| A Steam game page | The game's news feed |

### Links that don't work

- **Sites without a feed.** Emu Radar does not scrape web pages; they break too easily.
- **Discord, X/Twitter, Instagram, TikTok, Facebook.** They don't offer open feeds.
- **Feeds behind a login or paywall**, and plain `http://` links.
- **A single article.** Paste the site's home page instead; the app suggests this when it spots an article.

### Limits

- Up to 50 own sources.
- A feed may be up to 4 MB; larger feeds are cut off.
- Own sources are fetched together with the catalog, never more often.
- Posts from the last 12 months are shown, so slow feeds still show their latest posts.

## FAQ

**Is my list of sources sent anywhere?**
No. Your own sources are stored only on your device. Emu Radar fetches the feeds directly; there is no Emu Radar
server in between.

**How do I find out whether a site has a feed?**
Just paste the site's address. If the app finds no feed, the site has none that Emu Radar can read. Many sites show
an RSS icon or link to `/feed` in their footer.

**Why does my source show an error?**
The status under each source says what went wrong. Common causes: the site is down, the feed moved, the site blocks
automated requests (Reddit does this from time to time), or the feed is not valid XML. Emu Radar tries again on the
next refresh.

**Can I filter a source?**
Yes. Words in **Only show** keep matching posts, words in **Hide** remove them. Separate several words with `|`, for
example `retroid|odin|thor`. Filters match the title and ignore case.

**Which topic should I put a source in?**
The one where you want to see it. You can also use **My sources**, a separate topic that only holds your own sources.

**Will I get notifications for my own sources?**
Only if you turn them on for that source. They are off by default, so a busy feed can't flood your notifications.

**Can I back up or move my sources?**
Yes. **Settings → Data → Export sources** saves them as an OPML file, which most feed readers can import. **Import
sources** reads OPML from Emu Radar or from another feed reader.

**I added a great source. Can everyone get it?**
Tap **Suggest for the catalog** on the source. This opens a prefilled GitHub issue. If the source meets the catalog
rules above, it is added for everyone.

**Why was a source removed from the catalog?**
It stopped working, stopped posting, or broke the rules above. You can still add it as your own source if it works.

**Why are some sites never added to the catalog?**
Emu Radar does not list sites that link to ROMs, BIOS files or other copyrighted downloads. The app doesn't stop you
from adding them yourself, but they will not be suggested or accepted into the catalog.

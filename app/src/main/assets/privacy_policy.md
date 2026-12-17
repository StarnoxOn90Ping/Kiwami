# Privacy Policy

Last updated: December 17, 2026

## Introduction

This policy explains what Kiwami does with your information. Kiwami is an anime and manga tracker for Android that works with AniList and MyAnimeList, or without an account. It is an independent fork of [Dantotsu](https://github.com/rebelonion/Dantotsu) and is not operated by the Dantotsu developers.

Kiwami is a tracker. It keeps what it needs on your device, talks only to the services its features need, and does not sell your data. Extensions and the Downloader are off by default, and Kiwami itself provides no content, extensions or repositories. Kiwami is open source, so you can check anything in this policy against the code.

Kiwami relies on a number of third-party services. They run on their own servers under their own policies, and Kiwami has no control over what they do. This policy lists each one, what Kiwami sends it and when. Whenever Kiwami contacts any server, that server can see your IP address and your device's basic network information, as with any internet connection.

## Information stored on your device

Kiwami stores the following locally, on your device only:

- Your AniList and MyAnimeList sign-in tokens, only for the accounts you connect
- If you use Kiwami without an account, your list and progress
- Links between AniList and MyAnimeList titles, updates waiting to be sent, and a history of MyAnimeList changes used for undo
- Your Discord login token, only if you connect Discord
- A short-lived sign-in token for the comments service, only if you turn comments on
- App settings and preferences, including whether Extensions and the Downloader are turned on (both are off by default)
- Your streak, along with your watch and reading time for the day
- Calendar and airing data, saved home content, and episode and chapter details (titles, numbers and air dates), cached so they work offline and load faster
- A copy of a public skip-times database, which can be downloaded as a fallback for skip buttons
- Custom covers and banners you set for titles
- Downloaded anime, manga and novels, and your download queue
- Backups you create
- Cached images and other temporary files
- Log files, only if you turn on logging

None of this is sent to the Kiwami developer. Clearing the app's data, or uninstalling the app, removes it.

## Services Kiwami connects to

### AniList
When you sign in, Kiwami uses the official AniList API to read and update your lists, profile, activity, forum and airing schedule. Your login happens through AniList. Kiwami does not see or store your AniList password. What AniList collects is governed by [AniList's terms and privacy policy](https://anilist.co/terms). Kiwami also loads cover and banner images from AniList's servers. Titles and details come from AniList even if you have no AniList account.

### MyAnimeList (optional)
When you connect MyAnimeList, Kiwami uses the official MyAnimeList API to read your profile name and picture, and to read, update and delete entries on your lists. To link a title, Kiwami may search MyAnimeList by its ID or name. Your login happens through MyAnimeList, and Kiwami does not see or store your password. Kiwami may also load cover images from MyAnimeList's servers. What MyAnimeList collects is governed by [its privacy policy](https://myanimelist.net/about/privacy_policy).

### Comments (optional, run by Dantotsu)
Kiwami can show and post comments on titles. This feature uses the comments server of the Dantotsu project, **not a server run by the Kiwami developer**. Comments are off by default. They are controlled by the "Enable Comments" switch in Settings → Accounts, and Kiwami only contacts the comments server when that switch is on.

When comments are on, Kiwami sends the following to that server:

- Your AniList access token, to sign you in to the comments service
- Your AniList username and avatar, which are shown next to comments you post
- The text of comments you write, edit or delete, along with the title and episode they belong to
- Your votes and any reports you submit
- Regular background requests to check for replies to your comments

The server is operated and moderated by the Dantotsu team, and how it handles this information is up to them. See [Dantotsu's privacy policy](https://github.com/rebelonion/Dantotsu/blob/main/privacy_policy.md). If you do not want any of this shared, leave comments switched off, or switch them off at any time.

When you search for a GIF while writing a comment, your search text is sent to Klipy, the GIF provider.

### Discord (optional)
If you turn on Discord Rich Presence, Kiwami shares what you are currently watching or reading (the series and episode) with Discord for as long as you are using the app. This is off unless you enable it. See [Discord's privacy policy](https://discord.com/privacy).

Signing in to Discord uses a Discord application registered by the PreMiD project, and its redirect address is `login.premid.app`. When you sign in you will see PreMiD named on Discord's authorization screen. Kiwami stores the resulting token on your device and uses it only for Rich Presence.

### GitHub and other code hosts
Kiwami contacts GitHub to check whether a newer release is available, to show the contributors list on the Developers screen, and to load this policy when you open it (with jsDelivr as a backup, and a copy bundled in the app for when you are offline). It also reads two public data sets hosted on GitHub: a dub episode schedule (AniSchedule) and a public skip-times database used as a fallback for skip buttons. If you turn on Extensions and add a repository, Kiwami also downloads from the hosts that repository uses, such as GitHub, jsDelivr, GitLab or Codeberg. These hosts can see your IP address when this happens. See [GitHub's privacy statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).

### Information about titles
When you open a title, Kiwami may look up extra details about it from these services, such as episode and chapter lists, air dates and artwork. Kiwami sends the title's identifier (such as its AniList, MyAnimeList, IMDb or TMDB ID) or its name, and the season or episode number where relevant. None of your account details are sent. The results are cached on your device.

| Service | Used for |
|---|---|
| ani.zip | ID mappings, artwork and title logos |
| Jikan (an unofficial MyAnimeList API) | Opening and ending songs, chapter counts and other series details |
| Kitsu | Episode and chapter titles, counts and images |
| TMDB, IMDb API (imdbapi.dev) and TVmaze | Episode mapping and artwork |
| An ID-mapping service hosted on Hugging Face | Converting between AniList, MyAnimeList and other IDs |
| AnimeThemes | Opening and ending songs |
| MangaBaka, MangaUpdates and MangaDex | Manga chapter lists and counts, and release information for the calendar |
| Kuroiru, Anime News Network and Chiaki | Related news and watch order |
| AniSkip, IntroDB and TheIntroDB | Intro and outro timestamps for skip buttons |
| YouTube | Trailer thumbnails and playback |

### Features that send your content to a service
These only run when you use the feature.

| Feature | What is sent, and to whom |
|---|---|
| Subtitle search in the player | The title, episode and language, to OpenSubtitles, SubSource, Wyzie Subs and Stremio's subtitle service |
| Image search | The image you pick, to trace.moe |
| Translating manga pages | Text recognition runs on your device. The recognized text is then sent to Google Translate or MyMemory to be translated |
| Translating novel text | The text you choose, to Google Translate or MyMemory |
| Dictionary in the novel reader | The word you look up, to dictionaryapi.dev |
| GIF search in comments | Your search text, to Klipy |

### Proxies and DNS
- **Data saver:** if you turn on the reader's data saver, the images you read are fetched through wsrv.nl or through the proxy server set in the reader settings (by default a proxy hosted on Vercel), so the proxy sees which images you load.
- **Proxy for timestamps:** if you turn on "Use Proxy for Timestamps", skip-time requests go through corsproxy.io.
- **DNS over HTTPS:** if you choose a DNS provider in Settings, your DNS lookups go to that provider. The list includes Google, Cloudflare, AdGuard, Quad9, Mullvad and others.

### Extensions and the Downloader (optional, off by default)
Extensions and the Downloader are off by default and only turn on if you switch them on in Settings → Add-ons and confirm the notice. Kiwami provides no extensions and no repositories.

If you turn Extensions on, you can load extensions made by independent third parties by adding a repository link of your own. They are not provided, reviewed or endorsed by Kiwami, and they have their own behaviour and their own data practices. Review any extension you install and the services it connects to.

The Downloader is built into Kiwami. It saves what extensions give you to your device, and it only works while Extensions are on.

### Casting
If you cast to a compatible device on your network, the video you are watching is streamed to that device.

### Google Play Services and ML Kit
Kiwami uses Google Play Services for casting and Google's ML Kit for on-device text recognition. Text recognition runs on your device. These are Google components, and Google may collect diagnostic information through them under [Google's privacy policy](https://policies.google.com/privacy).

## What we do not do

- The Kiwami developer does not run any server that stores your personal information.
- Kiwami itself includes no analytics, advertising or crash-reporting services. Crash information stays on your device unless you choose to share a log yourself.
- We do not sell or rent your data.
- We do not track what you watch or read. The services listed above can see what is sent to them, as described.

## Your choices

- Leave optional features off: Extensions, the Downloader, comments, Discord Rich Presence, data saver, proxies, subtitle search, translation and image search all work only when you use or enable them.
- Sign out of AniList, MyAnimeList or Discord in Settings, or clear the app's data to remove stored tokens.
- Choose whether to turn on Extensions and the Downloader, and which repositories to add.

## Permissions

Kiwami asks for permissions such as internet and network access, notifications, exact alarms (for airing reminders), starting at boot, foreground services and battery-optimization exemption (for background checks and downloads), audio and Bluetooth (for playback), and package installation and removal (for extensions and updates). You can review or revoke permissions at any time in your device settings.

## Data deletion

Most of your data lives on your device, so you can delete it yourself by clearing the app's storage or uninstalling Kiwami.

- Comments: you can delete your own comments in the app, and switch comments off in Settings → Accounts. To have other data held by the comments server removed, contact the Dantotsu team.
- AniList, MyAnimeList and Discord: use those services directly.
- Other services listed above: Kiwami does not keep an account for you with them, so there is nothing to delete through Kiwami. Contact the service if you have a concern.

## Children's privacy

Kiwami is not directed to children under 13, and we do not knowingly collect information from them.

## Changes to this policy

We may update this policy from time to time. Changes will be posted on this page with a new "Last updated" date.

## Contact

Questions about this policy: ask in the [Kiwami Discord server](https://discord.gg/xfwCAmYWFc). Please don't post tokens, logs with personal details or other private information in public.

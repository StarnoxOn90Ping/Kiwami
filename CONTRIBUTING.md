# Contributing to Kiwami

Thanks for wanting to help with Kiwami. This guide covers how to set the project up, how to submit a change, and how commits, versions and releases are written. **Every commit says what kind of change it is, and the kind decides the next version number.**

Please also read the [Code of Conduct](CODE_OF_CONDUCT.md). To report a security problem, don't open a public issue. Message a moderator on the [Discord server](https://discord.gg/xfwCAmYWFc) and ask for a private way to share the details.

## Ways to help

- **Report a bug.** Post in the Bugs channel on the [Discord server](https://discord.gg/xfwCAmYWFc), which usually gets the quickest response, or use the [bug report form](https://github.com/StarnoxOn90Ping/Kiwami/issues/new/choose) on GitHub. Turn on **Settings → About → Log to File**, reproduce the problem and attach the log. Search existing reports first.
- **Suggest a feature.** Create a post in the Suggestions channel on Discord, or use the feature request form. Not every request will be accepted.
- **Ask a question.** The Discord server is the quickest place, or use the question form.
- **Send a pull request.** Fixes and small improvements are always welcome. For a big change or a new feature, open an issue or ask on Discord first, so nobody spends time on something that won't be merged.

## Setting up

You need:

- The latest stable [Android Studio](https://developer.android.com/studio)
- A recent JDK. CI builds with Temurin 25, and the project compiles to Java 17 bytecode
- The Android SDK that Android Studio offers to install when you open the project

Clone the repository, open it in Android Studio, let Gradle sync, then build from the terminal or the IDE:

```
./gradlew assembleGoogleDebug
```

### Flavors and build types

There are two store flavors and four build types. A variant is one of each, for example `googleDebug` or `googlePrerelease`.

| Flavor | What it is |
|---|---|
| `google` | The default flavor, and the one CI builds |
| `fdroid` | The same app with an `-fdroid` version suffix |

| Build type | What it is |
|---|---|
| `alpha` | The experimental build. Debuggable and not minified. Installs as `nox.kiwami.beta` with the alpha icon |
| `debug` | The beta build. Not minified. Installs as `nox.kiwami.beta` with the beta icon, so it replaces an alpha install and not your stable one |
| `prerelease` | The public Pre-Release build. Minified with R8, uses the stable app id `nox.kiwami` |
| `release` | The final release build. Minified with R8, uses the stable app id `nox.kiwami` |

Build output goes to `app/build/outputs/apk/<flavor>/<build type>/`. Only `prerelease` and `release` run R8, so problems that only appear after minification will not show up in `debug` or `alpha`. Test a minified build before sending anything that touches reflection, serialization or native code.

By default Gradle builds an APK for each ABI (`armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`) plus a universal one. For a faster build of just `arm64-v8a`, which is what CI does, pass `-Pkiwami.arm64Only=true`.

## Project layout

The code lives in `app/src/main/java/nox/kiwami`. The main areas:

| Package | What's in it |
|---|---|
| `media` | Anime, manga and novel pages, the player, the readers and comments |
| `home`, `profile`, `calendar`, `forum` | The home screen, user profiles, the airing calendar and the AniList forum |
| `connections` | AniList, Discord, GitHub, comments and subtitle providers |
| `parsers` | The extension adapters for anime, manga and novel sources |
| `download`, `addons` | Downloads and the optional Downloader add-on |
| `settings` | Settings screens, preferences and backups |
| `widgets`, `notifications` | Home screen widgets and notifications |
| `others`, `util` | Shared helpers |

Code under `eu.kanade` and `tachiyomi` comes from Aniyomi and Mihon. Please keep changes there minimal so it stays easy to compare with upstream.

## Making a change

1. Fork the repository and create a branch from `main`. Name it after the change, for example `fix-player-resume`.
2. Keep the change focused. One logical change per commit, and one topic per pull request.
3. Follow the code guidelines below.
4. Build and run the app. If your change touches the player, readers, downloads, extensions or anything that uses reflection, test it in a minified (`prerelease`) build as well.
5. Write your commits using the format below.
6. Open the pull request and describe what changed and why. Mention the issue it fixes, if any. Screenshots or a short recording help for UI changes.

### Code guidelines

- Follow the Kotlin coding conventions and match the style of the file you are editing.
- Use explicit imports. Don't add wildcard imports, and remove unused ones.
- Write comments only where the code can't explain itself, such as a workaround or a non-obvious reason. Don't narrate what the code already says, and don't leave commented-out code behind.
- Don't use `println`, `Log.d` or `printStackTrace()`. Use `Logger.log(e)` for exceptions so they end up in the log file users can share.
- Don't swallow exceptions silently. Handle them or log them, unless ignoring them is clearly harmless, such as closing a stream during cleanup.
- Avoid `!!` in new code. Prefer a safe call, an elvis operator or an explicit check.
- Keep Kiwami a tracker. Don't add built-in sources, bundled extension repositories, or links to content. Anything beyond tracking must stay optional and off by default, behind the existing add-on switches and notices.
- Never commit secrets, tokens, keystores or personal data.
- No analytics, advertising or tracking. Kiwami has none and must not gain any.

### Privacy policy changes

If your change makes the app contact a new service, sends new data to an existing one, or stores new data on the device, update [privacy_policy.md](privacy_policy.md) in the same pull request. The policy is a promise to users, so it has to match what the code does. The app shows the policy from GitHub and falls back to a bundled copy when it is offline, so keep `app/src/main/assets/privacy_policy.md` identical to `privacy_policy.md`.

### Strings and translations

English strings live in `app/src/main/res/values/strings.xml`. Translations are managed through Crowdin (see `crowdin.yml`), so don't edit translated `values-xx` files by hand. When you remove a string, make sure nothing still references it.

### Contribution license

Kiwami is released under the [Unabandon Public License](LICENSE.md). By submitting a contribution you agree that it is licensed under the same terms.

## Commit messages

Format:

```
type(scope): short description
```

The scope is optional. Example: `fix(player): fixed crash when resuming playback`.

### Types

| Type | Use it for | Version bump |
|---|---|---|
| `feat` | a new feature or visible improvement | minor (0.1.0 → 0.2.0) |
| `fix` | a bug fix | patch (0.1.0 → 0.1.1) |
| `perf` | making something faster or lighter | patch |
| `refactor` | cleaning up code without changing behavior | none |
| `style` | formatting, whitespace, no code change | none |
| `docs` | README, this guide, privacy policy, comments | none |
| `build` | Gradle, dependencies, signing, versions | none |
| `ci` | GitHub workflows | none |
| `chore` | everything else (renames, cleanup, assets) | none |

"Minor fix" and "major fix" are not commit types. The **type** says what the change is, and the **size** shows up in the version number. A small bug fix and a big one are both `fix`.

### Scopes (optional)

Name the area when it helps. Suggested scopes: `player`, `reader`, `anilist`, `discord`, `comments`, `downloads`, `addons`, `extensions`, `notifications`, `widgets`, `settings`, `home`, `profile`, `calendar`, `ui`, `updater`, `onboarding`, `r8`, `faq`.

### Writing the description

- Write it in the past tense, describing what the commit did: "added", "fixed", "removed", not "add" or "adds". Use the same tense in every commit.
- Lowercase, no full stop at the end, aim for 72 characters or fewer.
- Say what changed, not how. "fixed crash when opening an empty list" beats "fixed null check".
- One logical change per commit. If you need "and" in the description, it may be two commits.

### Body (optional)

Add a blank line, then explain **why** the change was needed or anything non-obvious. Keep lines under about 72 characters.

```
fix(updater): included pre-releases when checking for updates

The "latest release" endpoint skips pre-releases, so testers never saw
0.x updates. The updater now uses the releases list and takes the
newest entry instead.
```

### Breaking changes

If a change breaks something for existing users (old backups stop restoring, settings are reset, the app id changes), add `!` after the type and explain in the body:

```
feat(settings)!: moved preferences to a new file

BREAKING CHANGE: backups made before 0.3.0 can no longer be restored.
```

### Examples

```
feat(widgets): added a continue-watching widget
fix(anilist): fixed login token not refreshing before it expires
fix(reader): fixed page position resetting after rotating the screen
perf(downloads): sped up queue loading
refactor(player): split the controls into separate classes
docs: updated the privacy policy for the comments server
build: bumped version to 0.2.0
build: removed firebase and crashlytics
ci: changed the build to upload only the arm64 apk
chore: renamed app id to nox.kiwami
```

## Versions

Kiwami uses `MAJOR.MINOR.PATCH`:

- **PATCH** (0.1.**1**): bug fixes only
- **MINOR** (0.**2**.0): new features, nothing broken. Patch resets to 0
- **MAJOR** (**1**.0.0): big overhauls or breaking changes. Minor and patch reset to 0

While the app is at `0.x`, it is still in early development. The jump to `1.0.0` means "I consider this stable".

Test builds carry a suffix with the commit they were built from: `0.2.0-alpha+<commit>`, `0.2.0-beta+<commit>` and `0.2.0-prerelease+<commit>`. These are produced automatically by the workflows. Only the final release build has the clean version number.

### Changing the version

Edit the one line near the top of `app/build.gradle.kts`:

```kotlin
val baseVersion = "0.1.0"
```

Rules: three plain numbers, each below 1000, no text like `-beta` in it. `versionName` and `versionCode` are calculated from this line. Never lower the version after a release has shipped, because Android refuses to update to a lower version code.

## Making a release

This section is for maintainers.

1. Make sure everything for the release is committed and the build passes.
2. Bump `baseVersion` and commit it: `build: bumped version to 0.2.0`
3. Build the APKs. The workflows (`alpha`, `beta`, `prerelease`, `release`) sign the build with the keystore stored in the repository secrets and upload an arm64 APK as a workflow artifact. For a public release, build the other ABIs and the universal APK locally with `./gradlew assembleGoogleRelease`, without `-Pkiwami.arm64Only=true`, signed with the same release key.
4. Tag it: `git tag v0.2.0`, then `git push --tags`
5. On GitHub, create a release from that tag titled `Kiwami v0.2.0`. For a test release, tick **Set as a pre-release**.
6. Attach the APKs, named `Kiwami-0.2.0-arm64-v8a.apk`, `Kiwami-0.2.0-armeabi-v7a.apk`, `Kiwami-0.2.0-x86.apk`, `Kiwami-0.2.0-x86_64.apk` and `Kiwami-0.2.0-universal.apk`.
7. Write the release notes. The **Release Notes** workflow can generate a draft by grouping the commits since the last tag by type (features, fixes, other).
8. Publishing the release triggers the Discord announcement workflow.

Always sign every release with the same key. An APK signed with a different key can't update an existing install, and losing the key means users have to uninstall to update.

## Quick checklist before committing

- [ ] Does the type match what the change really is?
- [ ] Is the description in the past tense, short, lowercase, no full stop?
- [ ] Is it one change?
- [ ] Did I mark it with `!` if it breaks existing users' data or settings?
- [ ] Does the code build and run, and did I test minified builds where it matters?
- [ ] Did I update the privacy policy if the app now contacts or stores something new?
- [ ] Are there no secrets, stray debug prints or commented-out code?

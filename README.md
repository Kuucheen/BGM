# Better GitHub Mobile

A native GitHub client for Android that aims to do everything github.com does, in GitHub's own
[Primer](https://primer.style) design. It is written with Kotlin Multiplatform and Compose Multiplatform, so that an iOS app can
share everything but a thin shell.

This is an independent project. It is not made, endorsed or supported by GitHub.

## What it does

- **Home, inbox and search:** what needs your attention, activity, notifications with swipe actions and system alerts, search for
  repositories, code, issues, people and more, explore, trending and topics
- **Code:** browse, edit and commit files, syntax highlighting, blame, history, branches, tags, comparing, images, tables, notebooks
- **Issues and discussions:** filters, issue forms, sub-issues, relationships, labels, milestones, polls, answers
- **Pull requests:** reviews with inline comments and suggestions, checks, merging, merge queue, auto-merge, stacked branches
- **Actions:** runs, job graph, logs, manual runs, deployments, caches, runners
- **Projects:** tables, boards and roadmaps with filters, grouping and all field types
- **Repositories:** overview, releases, packages, wiki, deployments, insights, security alerts and advisories, all settings
- **People:** profiles, contributions, stars and lists, organizations, teams, sponsors, organization settings
- **More:** gists, Copilot agent tasks and spaces, codespaces, several accounts, GitHub Enterprise, all 14 Primer themes, tablets

What GitHub offers no API for opens in the browser, and the app says so. Examples are Copilot Chat, resolving merge conflicts,
achievements and pinning discussions.

## Building

You need a JDK (built and tested with version 25) and the Android SDK (platform 37).

```sh
./gradlew :androidApp:assembleDebug     # androidApp/build/outputs/apk/debug
./gradlew :androidApp:installDebug      # on a connected device
```

For a signed release, create `keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`, then run
`./gradlew :androidApp:assembleRelease`.

## Signing in

**With a personal access token:** works without any setup. The app links to a page on github.com with the right scopes selected.

**With GitHub in the browser:** needs an OAuth app of your own. Create one under *Settings → Developer settings → OAuth Apps*, turn on
*Enable Device Flow*, and set its client ID. The option is hidden until then.

```properties
# gradle.properties, or ~/.gradle/gradle.properties
bgm.oauthClientId=Ov23li…
```

Tokens are encrypted with a key from the Android Keystore, are excluded from backups, and are only sent to the GitHub server of
their account. The app has no analytics.

## Development

[AGENTS.md](AGENTS.md) explains the modules, the rules and how to test. Tests with real data run through `node tools/api-proxy.mjs`,
a read-only proxy that uses your GitHub CLI sign-in.

### iOS

All shared code avoids Android and JVM APIs. `./gradlew compileIos -Pbgm.enableIos=true` checks that it compiles for iOS. Still missing
are an Xcode project, `SecureStore` with the Keychain, `FileActions`, and notifications in the background.

## Licenses

[Mona Sans](licenses/MonaSans-OFL.txt) is licensed under the SIL Open Font License, [Octicons](licenses/Octicons-MIT.txt) and Primer's
design tokens under the MIT License. "GitHub" is a trademark of GitHub, Inc.

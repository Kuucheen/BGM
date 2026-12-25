<p align="center">
  <img src="docs/banner.png" alt="Better GitHub Mobile showing insights, a gist and repository settings">
</p>

<h1 align="center">Better GitHub Mobile</h1>

<p align="center">
  A native GitHub client that aims to do everything github.com does,<br>
  in GitHub's own <a href="https://primer.style">Primer</a> design.
</p>

<p align="center">
  <a href="#installing">Install</a> ·
  <a href="#building">Build</a> ·
  <a href="#signing-in">Sign in</a> ·
  <a href="#development">Develop</a>
</p>

It runs on Android and iOS. Both apps are written with Kotlin Multiplatform and Compose Multiplatform and share everything but a thin shell.

This is an independent project. It is not made, endorsed or supported by GitHub.

## What it does

- **Home, inbox and search:** what needs your attention, activity, notifications with swipe actions and system alerts, search for
  repositories, code, issues, people and more, explore, trending and topics
- **READMEs:** exactly like on github.com, with animations, diagrams, formulas and videos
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

## Installing

Every [release](https://github.com/Kuucheen/BGM/releases) has a file for each system.

**Android** (8.0 or later): download the `.apk`, open it, and allow installing apps from there.

**iOS** (16 or later): the `.ipa` isn't signed, so a tool has to sign it with your own Apple account while installing it. Use
[SideStore](https://sidestore.io), [AltStore](https://altstore.io) or [Sideloadly](https://sideloadly.io). With a free account the app
stops opening after 7 days unless the tool refreshes it.

Because Apple only lets an app open links to its own website, links to github.com can't open in the iOS app directly. Replace
`https` with `bettergithub`, for example in a shortcut: `bettergithub://github.com/owner/repo`. iOS also decides itself how often the
app may look for new notifications, so they can arrive late.

## Building

### Android

You need a JDK (built and tested with version 25) and the Android SDK (platform 37).

```sh
./gradlew :androidApp:assembleDebug     # androidApp/build/outputs/apk/debug
./gradlew :androidApp:installDebug      # on a connected device
```

For a signed release, create `keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`, then run
`./gradlew :androidApp:assembleRelease`.

### iOS

You need a Mac with Xcode 26 and a JDK. Open `iosApp/BetterGitHub.xcodeproj`, choose your team under *Signing & Capabilities* and run
the app, or build the file for sideloading:

```sh
iosApp/build-ipa.sh BetterGitHubMobile.ipa
```

### Releases

Publish a release on GitHub with a tag such as `v1.2.3`. The [workflow](.github/workflows/build.yml) then builds both apps with that
version and adds them to the release, which takes a while. It signs the `.apk` with the key in the secrets `ANDROID_KEYSTORE`
(the file in Base64, with the alias `release`) and `ANDROID_KEYSTORE_PASSWORD`. Keep a copy of that key: Android refuses updates that
are signed with another one.

## Signing in

### With GitHub

1. Tap *Sign in with GitHub*. The app shows a code.
2. Open github.com from there, enter the code and authorize the app.

Organizations can restrict OAuth apps. An owner then has to approve this one before it can reach their private data.

### With a personal access token

Lets you choose what the app may do. Use a **classic** token. A fine-grained token works too, but never for notifications, packages,
your own projects, or repositories of others that you contribute to.

1. In the app, tap *Use a personal access token*, then *Create token on github.com*. On a computer, open
   [this page](https://github.com/settings/tokens/new?scopes=repo,workflow,notifications,user,admin:org,gist,project,write:packages,delete:packages,delete_repo,admin:org_hook,admin:public_key,admin:ssh_signing_key,admin:gpg_key,admin:repo_hook,codespace,read:audit_log,copilot&description=Better%20GitHub%20Mobile)
   instead. Both have everything the app needs already ticked.
2. Choose under *Expiration* how long the token should last. When it expires, create a new one and replace it in the app under
   *Settings → Accounts*.
3. Press *Generate token* at the bottom and copy the token, which starts with `ghp_`. GitHub shows it only once.
4. Paste it into the app and tap *Sign in*.
5. If an organization uses SAML single sign-on, press *Configure SSO* next to the token on
   [github.com/settings/tokens](https://github.com/settings/tokens) and authorize it for that organization.

If you get there by hand, it is *Settings → Developer settings → Personal access tokens → Tokens (classic) → Generate new token →
Generate new token (classic)*. Tick these scopes:

| Scope | What the app needs it for |
|---|---|
| `repo` | Repositories: code, issues, pull requests, settings |
| `workflow` | Editing GitHub Actions workflow files |
| `notifications` | Your inbox and the repositories you watch |
| `user` | Your profile, emails, follows, blocked users and billing |
| `admin:org` | Organizations: members, teams, invitations, settings |
| `gist` | Creating and editing gists |
| `project` | Project boards |
| `write:packages` | Packages and restoring their versions |
| `delete:packages` | Deleting packages |
| `delete_repo` | Deleting repositories |
| `admin:org_hook` | Webhooks of organizations |
| `admin:public_key` | SSH keys for Git access |
| `admin:ssh_signing_key` | SSH keys that sign commits |
| `admin:gpg_key` | GPG keys that sign commits |
| `admin:repo_hook` | Webhooks of repositories |
| `codespace` | Codespaces |
| `read:audit_log` | Audit logs of organizations |
| `copilot` | Copilot settings |

You can leave out what you don't want the app to do, such as `delete_repo`. The app then tells you what won't work. Treat the token like
a password: whoever has it can do all of this in your name.

### With your own OAuth app

The client ID in `gradle.properties` belongs to this project. If you publish your own version of the app, use your own:

1. Open [github.com/settings/applications/new](https://github.com/settings/applications/new) (*Settings → Developer settings → OAuth
   Apps → New OAuth app*). Any name, homepage and callback URL will do, since the app doesn't use the callback.
2. Tick *Enable Device Flow* and register the app.
3. Copy the client ID, set it as `bgm.oauthClientId`, and build again. The client ID isn't secret, and the app needs no client secret.
   If it is empty, the app only offers signing in with a token.

### How tokens are kept

Tokens are encrypted with a key from the Android Keystore or kept in the Keychain of iOS, are excluded from backups, and are only sent to the GitHub server of
their account. The app has no analytics.

## Development

[AGENTS.md](AGENTS.md) explains the modules, the rules and how to test. Tests with real data run through `node tools/api-proxy.mjs`,
a read-only proxy that uses your GitHub CLI sign-in.

## Licenses

[Mona Sans](licenses/MonaSans-OFL.txt) is licensed under the SIL Open Font License, [Octicons](licenses/Octicons-MIT.txt), Primer's
design tokens and [github-markdown-css](licenses/github-markdown-css-MIT.txt) under the MIT License, and
[MathJax](licenses/MathJax-Apache-2.0.txt) under the Apache License 2.0. "GitHub" is a trademark of GitHub, Inc.

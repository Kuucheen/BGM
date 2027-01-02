<p align="center">
  <img src="docs/banner.png" alt="BGM (Better GitHub Mobile) showing insights, a gist, and repository settings">
</p>

<h3 align="center">An unofficial GitHub app for Android and iOS</h3>

<p align="center">
  Built to match github.com, using GitHub's own <a href="https://primer.style">Primer</a> design system.
</p>

<p align="center">
  <a href="#installing"><img src="https://img.shields.io/badge/Android_8.0%2B-151b23?style=for-the-badge&logo=android&logoColor=3DDC84" alt="Android 8.0 or later"></a>
  <a href="#installing"><img src="https://img.shields.io/badge/iOS_16%2B-151b23?style=for-the-badge&logo=apple&logoColor=white" alt="iOS 16 or later"></a>
  <a href="https://discord.gg/7FWAGXzhkC"><img src="https://img.shields.io/badge/Discord-151b23?style=for-the-badge&logo=discord&logoColor=5865F2" alt="Join the Discord server"></a>
</p>

<p align="center">
  <a href="#features"><b>Features</b></a> &nbsp;·&nbsp;
  <a href="#installing"><b>Install</b></a> &nbsp;·&nbsp;
  <a href="#signing-in"><b>Sign in</b></a> &nbsp;·&nbsp;
  <a href="#building"><b>Build</b></a>
</p>

> [!NOTE]
> BGM is in early development, so expect bugs and rough edges. If you run into one, please open an
> [issue](https://github.com/Kuucheen/BGM/issues).

## Screenshots

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/repository.webp" alt="A repository with its description, topics, stars, branches, and files"><br>
      <sub><b>Repos</b></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/review.webp" alt="A pull request diff with an inline review comment"><br>
      <sub><b>Reviews</b></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/actions.webp" alt="A workflow run with its job graph and list of jobs"><br>
      <sub><b>Actions</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/issues.webp" alt="A list of issues with labels, filters, and pinned issues"><br>
      <sub><b>Issues</b></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/code.webp" alt="A source file with syntax highlighting and a switch to blame"><br>
      <sub><b>Code</b></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/widgets.webp" alt="A home screen with widgets for contributions, favorites, and your work"><br>
      <sub><b>Widgets</b></sub>
    </td>
  </tr>
</table>

## Features

- **Home and search:** Your dashboard and activity feed, search across all of GitHub, Explore, Trending, and Topics.
- **Inbox:** Notifications with swipe actions and system alerts.
- **Code:** Browse, edit, and commit files, with syntax highlighting, blame, history, and branch comparisons.
- **READMEs:** Rendered to match github.com, including diagrams, math, animations, and videos.
- **Pull requests:** Inline reviews and suggestions, checks, merge queue, auto-merge, and stacked branches.
- **Issues and discussions:** Issue forms, sub-issues, labels, milestones, polls, and accepted answers.
- **Actions:** Workflow runs, job graphs, logs, manual runs, deployments, caches, and runners.
- **Projects:** Table, board, and roadmap views with filters and grouping.
- **Repositories:** Releases, packages, wikis, insights, security alerts, and full repository settings.
- **People and organizations:** Profiles, contributions, stars and lists, teams, sponsors, and organization settings.
- **Widgets:** 15 for your home screen, and some for the iPhone lock screen.
- **And more:** Gists, Codespaces, Copilot agent tasks, multiple accounts, GitHub Enterprise, 14 Primer themes, and tablet layouts.

Some things aren't available through GitHub's API, such as Copilot Chat and resolving merge conflicts. The app labels them and opens them
in your browser.

## Installing

### Android

Requires Android 8.0 or later.

1. Download the `.apk` from the [latest release](https://github.com/Kuucheen/BGM/releases/latest).
2. Open it, and allow installing apps from your browser or file manager if prompted.

To get updates automatically, add BGM to [Obtainium](https://github.com/ImranR98/Obtainium) instead:

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Kuucheen/BGM"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="54"></a>

### iOS

Requires iOS 16 or later, and iOS 17 for widgets.

1. Download the `.ipa` from the [latest release](https://github.com/Kuucheen/BGM/releases/latest).
2. Sideload it with [SideStore](https://sidestore.io), [AltStore](https://altstore.io), or [Sideloadly](https://sideloadly.io). If the
   tool asks whether to remove the app extension, keep it, because the widgets need it.

To get updates inside SideStore or AltStore instead, open the **Sources** tab, tap **+**, and add this source URL:

```text
https://github.com/Kuucheen/BGM/releases/latest/download/altstore-source.json
```

With a free Apple Account, the app expires after 7 days unless the tool refreshes it. iOS also has [a few limits](docs/ios.md) on links,
notifications, and widgets.

## Signing in

1. Tap **Sign in with GitHub** to get a one-time code.
2. Open github.com from the app, enter the code, and authorize access.

You can also use a personal access token to choose exactly which permissions the app receives. The [sign-in guide](docs/signing-in.md)
covers the required scopes, SAML SSO, and organization approval.

Tokens are stored encrypted on your device and only sent to the GitHub host they belong to. The app contains no analytics or tracking.

## Building

BGM is built with Kotlin Multiplatform and Compose Multiplatform, so Android and iOS share the same core app.

```sh
./gradlew :androidApp:installDebug    # Android: builds and installs on a connected device
iosApp/build-ipa.sh BGM.ipa           # iOS: builds an unsigned .ipa, needs a Mac
```

The [build guide](docs/building.md) covers requirements, signed releases, and using your own OAuth app. For the module structure and
guidelines, see [AGENTS.md](AGENTS.md).

## Community

Questions, ideas, or feedback? Join the [Discord server](https://discord.gg/7FWAGXzhkC) or open an
[issue](https://github.com/Kuucheen/BGM/issues).

## License

BGM is available under the [MIT License](LICENSE). It includes third-party work under these licenses:

- [Mona Sans](licenses/MonaSans-OFL.txt): SIL Open Font License
- [Octicons](licenses/Octicons-MIT.txt), Primer design tokens, and [github-markdown-css](licenses/github-markdown-css-MIT.txt): MIT
  License
- [MathJax](licenses/MathJax-Apache-2.0.txt): Apache License 2.0

<sub>BGM is an independent project, not affiliated with, endorsed by, or supported by GitHub. "GitHub" is a trademark of GitHub, Inc.</sub>

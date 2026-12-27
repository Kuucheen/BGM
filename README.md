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
  <a href="#development"><img src="https://img.shields.io/badge/Kotlin_Multiplatform-151b23?style=for-the-badge&logo=kotlin&logoColor=A97BFF" alt="Built with Kotlin Multiplatform"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/MIT_license-151b23?style=for-the-badge" alt="MIT license"></a>
  <a href="https://discord.gg/7FWAGXzhkC"><img src="https://img.shields.io/badge/Discord-151b23?style=for-the-badge&logo=discord&logoColor=5865F2" alt="Join the Discord server"></a>
</p>

<p align="center">
  <a href="#installing"><b>Install</b></a> &nbsp;·&nbsp;
  <a href="#signing-in"><b>Sign in</b></a> &nbsp;·&nbsp;
  <a href="#building"><b>Build</b></a> &nbsp;·&nbsp;
  <a href="#development"><b>Develop</b></a> &nbsp;·&nbsp;
  <a href="https://discord.gg/7FWAGXzhkC"><b>Discord</b></a>
</p>

<p align="center">
  <sub>An independent project, not affiliated with, endorsed by, or supported by GitHub.</sub>
</p>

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

- **Home, inbox, and search:** Personalized dashboard, activity feed, notifications with swipe actions and system alerts, search across
  repositories, code, issues, people, and more, plus Explore, Trending, and Topics.
- **READMEs:** Rendered to match github.com, including animations, diagrams, math formulas, and videos.
- **Code:** Browse, edit, and commit files with syntax highlighting, blame, history, branches, tags, branch comparisons, images, tables,
  and notebooks.
- **Issues and discussions:** Filters, issue forms, sub-issues, relationships, labels, milestones, polls, and accepted answers.
- **Pull requests:** Reviews with inline comments and suggestions, checks, merging, merge queue, auto-merge, and stacked branches.
- **Actions:** Workflow runs, job graphs, logs, manual runs, deployments, caches, and runners.
- **Projects:** Table, board, and roadmap views with filters, grouping, and support for all field types.
- **Repositories:** Overview, releases, packages, wikis, deployments, insights, security alerts and advisories, and full repository
  settings.
- **People and organizations:** Profiles, contributions, stars and lists, organizations, teams, sponsors, and organization settings.
- **Widgets:** 15 for the home screen, the same on Android and iOS: notifications, pull requests, review requests, assigned issues, an
  overview of your work, contributions, streak, favorites, new releases, trending, and shortcuts, plus the state, workflow runs, issues,
  and pull requests of any repository. iPhones also show some of them on the lock screen.
- **More:** Gists, Copilot agent tasks and spaces, Codespaces, multiple accounts, GitHub Enterprise, all 14 Primer themes, and tablet
  layouts.

For features that GitHub doesn't expose through its API (such as Copilot Chat, resolving merge conflicts, achievements, and pinning
discussions), the app clearly labels them and opens them in your browser.

## Installing

Every [GitHub Release](https://github.com/Kuucheen/BGM/releases) includes installers for both platforms:

- **Android (8.0+):** Download the `.apk`, open it, and allow installing apps from your browser or file manager if prompted.
  To get updates automatically, add BGM to [Obtainium](https://github.com/ImranR98/Obtainium), which installs apps straight from their
  GitHub releases:

  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Kuucheen/BGM"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="54"></a>

- **iOS (16+, widgets need 17+):** The `.ipa` is unsigned, so you'll need a sideloading tool that signs it with your Apple Account,
  such as [SideStore](https://sidestore.io), [AltStore](https://altstore.io), or [Sideloadly](https://sideloadly.io). With a free Apple
  Account, sideloaded apps expire after 7 days unless refreshed by the sideloading tool.

> **iOS platform limitations:**
> - **Opening `github.com` links:** iOS only lets apps intercept Universal Links for domains they own, so tapping a `github.com` link
>   won't open directly in the app. You can still deep-link into the app (for instance, with an Apple Shortcut) by replacing `https` with
>   `bettergithub` (e.g. `bettergithub://github.com/owner/repo`).
> - **Notifications:** iOS schedules background refresh on its own cadence, so new notification alerts may arrive with a delay.
> - **Widgets:** They show what the app loaded last, which it does when you open or leave it and whenever iOS refreshes it in the
>   background. When sideloading, keep the app extension if the tool asks whether to remove it.

## Building

### Android

Requires a JDK (built and tested with JDK 25) and the Android SDK (API level 37).

```sh
./gradlew :androidApp:assembleDebug   # outputs APK to androidApp/build/outputs/apk/debug
./gradlew :androidApp:installDebug    # builds and installs on a connected device
```

To build a signed release APK, create a `keystore.properties` file in the project root with `storeFile`, `storePassword`, `keyAlias`,
and `keyPassword`, then run:

```sh
./gradlew :androidApp:assembleRelease
```

### iOS

Requires a Mac with Xcode 26 and a JDK. Open `iosApp/BetterGitHub.xcodeproj`, select your team under **Signing & Capabilities**, and
run the app, or build an unsigned `.ipa` for sideloading:

```sh
iosApp/build-ipa.sh BGM.ipa
```

## Signing in

You can sign in directly with GitHub (the fastest option) or use a personal access token if you want full control over which permissions
the app receives.

### With GitHub

1. Tap **Sign in with GitHub** to get a one-time device code.
2. Open github.com from the app, enter the code, and authorize access.

> **Note:** Organizations can restrict third-party OAuth apps. If yours does, an organization owner needs to approve this app before it
> can access private organization data.

### With a personal access token

Signing in with a personal access token lets you pick the exact permissions you want to grant the app.

Use a **classic** token. Fine-grained tokens also work, but GitHub does not support them for notifications, packages, your personal
projects, or repositories owned by other people that you contribute to.

1. In the app, tap **Use a personal access token**, then **Create token on github.com** (or open
   [this pre-filled link](https://github.com/settings/tokens/new?scopes=repo,workflow,notifications,user,admin:org,gist,project,write:packages,delete:packages,delete_repo,admin:org_hook,admin:public_key,admin:ssh_signing_key,admin:gpg_key,admin:repo_hook,codespace,read:audit_log,copilot&description=Better%20GitHub%20Mobile)
   on a computer). Both pre-select all scopes the app uses.
2. Under **Expiration**, choose how long the token should stay valid. When it expires, generate a new one and update it in the app under
   **Settings → Accounts**.
3. Scroll to the bottom, click **Generate token**, and copy it (it starts with `ghp_`). GitHub only shows the token once.
4. Paste the token into the app and tap **Sign in**.
5. **SAML SSO organizations:** If an organization requires SAML single sign-on, open
   [github.com/settings/tokens](https://github.com/settings/tokens), click **Configure SSO** next to your token, and authorize it for
   that organization.

If you prefer to navigate there manually instead of using the pre-filled link, go to **Settings → Developer settings → Personal access
tokens → Tokens (classic) → Generate new token → Generate new token (classic)** and select these scopes:

| Scope | Used for |
|---|---|
| `repo` | Repositories: code, issues, pull requests, and settings |
| `workflow` | Editing GitHub Actions workflow files |
| `notifications` | Your inbox and watched repositories |
| `user` | Your profile, emails, follows, blocked users, and billing |
| `admin:org` | Organizations: members, teams, invitations, and settings |
| `gist` | Creating and editing gists |
| `project` | Project boards |
| `write:packages` | Packages and restoring package versions |
| `delete:packages` | Deleting packages |
| `delete_repo` | Deleting repositories |
| `admin:org_hook` | Organization webhooks |
| `admin:public_key` | SSH keys for Git access |
| `admin:ssh_signing_key` | SSH keys for signing commits |
| `admin:gpg_key` | GPG keys for signing commits |
| `admin:repo_hook` | Repository webhooks |
| `codespace` | Codespaces |
| `read:audit_log` | Organization audit logs |
| `copilot` | Copilot settings |

You can uncheck any scopes you'd rather not grant (such as `delete_repo`), and the app will let you know which features are unavailable
without them. Treat your token like a password: anyone who has it can perform every action its scopes allow on your behalf.

### Using your own OAuth app

The `bgm.oauthClientId` value in `gradle.properties` belongs to this project. If you publish your own build, register your own OAuth
app:

1. Open [github.com/settings/applications/new](https://github.com/settings/applications/new) (**Settings → Developer settings → OAuth
   Apps → New OAuth App**). Any name, homepage URL, and callback URL will work, since the app uses Device Flow and never calls the
   callback URL.
2. Check **Enable Device Flow** and register the app.
3. Copy the **Client ID**, set `bgm.oauthClientId` in `gradle.properties`, and rebuild. The client ID is not secret, and no client
   secret is required. Leaving `bgm.oauthClientId` empty disables OAuth and leaves only personal access token sign-in.

## Releases

Publishing a GitHub Release with a version tag such as `v1.2.3` triggers the [build workflow](.github/workflows/build.yml), which
builds both the `.apk` and `.ipa` with that version and attaches them to the release.

The workflow signs the `.apk` using the `ANDROID_KEYSTORE` (Base64-encoded keystore with alias `release`) and
`ANDROID_KEYSTORE_PASSWORD` repository secrets. Keep a safe backup of this keystore: Android rejects updates signed with a different
key.

## Security and privacy

Tokens are stored encrypted using the Android Keystore on Android and the Keychain on iOS, excluded from backups, and sent only to the
GitHub host associated with each account. The app contains no analytics or tracking.

## Development

BGM is built with Kotlin Multiplatform and Compose Multiplatform, so Android and iOS share the same core app behind a thin native shell.

See [AGENTS.md](AGENTS.md) for the module structure, project guidelines, and testing workflow. Live-data screen tests run through
`node tools/api-proxy.mjs`, a local read-only proxy backed by your GitHub CLI (`gh`) sign-in.

To verify that all shared modules compile for iOS without opening Xcode, run:

```sh
./gradlew compileIos -Pbgm.enableIos=true
```

## License

BGM is available under the [MIT License](LICENSE). It includes third-party work under these licenses:

- [Mona Sans](licenses/MonaSans-OFL.txt): SIL Open Font License
- [Octicons](licenses/Octicons-MIT.txt), Primer design tokens, and [github-markdown-css](licenses/github-markdown-css-MIT.txt): MIT
  License
- [MathJax](licenses/MathJax-Apache-2.0.txt): Apache License 2.0

"GitHub" is a trademark of GitHub, Inc.

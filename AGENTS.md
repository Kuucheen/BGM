# Working on BGM

An unofficial GitHub mobile app that aims to do everything github.com does, in GitHub's own design. It is written with
Kotlin Multiplatform and Compose Multiplatform for Android and iOS: everything except `androidApp` and `iosApp` is shared.

## Modules

| Module | What is in it |
|---|---|
| `androidApp` | The Android app: activity, manifest, icon, background work |
| `iosApp` | The iOS app: Xcode project, icon, scripts, widgets. Its Kotlin part is in `shared/src/iosMain` |
| `shared` | The app itself: navigation, tabs, theme, list of features (`Features.kt`) |
| `core/common` | Formatting of numbers, dates and sizes |
| `core/network` | `GitHubClient` for GraphQL and REST, errors, response cache, GitHub's GraphQL schema |
| `core/data` | Accounts, tokens, settings, drafts, recent items, file downloads |
| `core/navigation` | `Route` (every screen of the app), `Navigator`, translation of github.com links |
| `core/designsystem` | Primer: colors, type, Octicons, components |
| `core/ui` | `ScreenModel`, `Loader`, `Pager`, `PagedList`, `RepoScaffold`, `FormPage`, `titleText`, `rememberCopy`, `CalendarMonth`, `ImageSizes` (keeps places free for images), rows for repositories, people and issues |
| `core/markup` | GitHub flavored Markdown: READMEs, comments and editing |
| `core/code` | Source code and diffs with syntax highlighting |
| `core/conversation` | What issues, pull requests and discussions share: comments, timeline, pickers, forms from `.github/ISSUE_TEMPLATE` |
| `core/testing` | Runs screens in tests and takes screenshots |
| `feature/*` | One module per area. Features never depend on each other, only on `core` |

`feature/social` is the smallest complete feature. Read it first and build others the same way.

## Rules

- Everything lives in `commonMain`. No `java.*` or `android.*` there. Platform code goes behind an interface in `core/data`.
- Get to other screens with `LocalNavigator.current.navigate(Route.…)`. All routes already exist in `Route.kt`.
- Talk to GitHub only through `GitHubClient`. Prefer GraphQL when it can do the job in one request, use REST for the rest.
  - GraphQL: put operations in `src/commonMain/graphql/*.graphql`. They are checked against the schema when compiling and
    generated into `<module package>.graphql`. The schema is `core/network/src/commonMain/graphql/schema.graphqls`; search it
    with grep instead of relying on memory, it changes often. Always select `id` on objects that are changed later.
  - REST: look endpoints up with `node tools/rest-docs.mjs <regex>` and `node tools/rest-docs.mjs GET '/path/{x}'`.
    Response classes are `@Serializable` with camelCase names (mapped to snake_case) that only contain what is used.
    Fields that can be missing or null need a nullable type **and** a default value.
- View models extend `ScreenModel`: `loader { github.cachedQuery(…) }` for one thing, `pager` for lists, `action { }` for
  changes. Update the screen immediately and undo that in `onError`; don't wait for a reload to show what the user did.
  Actions with `onError` and the same key wait for each other, a second one without `onError` is ignored as a double tap.
- Screens call `ShowMessages(model)` once, start with `RepoScaffold` (main tab of a repository) or `TopBar`, and handle
  loading, empty and error states. `LoadContent` and `PagedList` do that already.
- Offer actions only to people who may do them: use GitHub's `viewerCan…` and `viewerPermission` fields,
  or `rememberRepoHeader(repo)`. Ask with `ConfirmDialog` before anything destructive.
- Use only colors, type and components of the design system. No hard-coded colors, no Material look, icons from `Octicons`.
  Copy the wording, order and icons of github.com. Touch targets are at least 44dp. Give icon buttons a description.
- Pages GitHub has no API for open with `navigator.openInBrowser(…)`, labelled so the user knows it.
- Never log or display tokens, and never write secret values anywhere but into the request that stores them.

## READMEs

READMEs, wiki pages, release notes and Markdown files (`rememberReadme`) have to look exactly like on github.com. The apps show them
in a `WebView` or `WKWebView` with GitHub's own stylesheet; the code is in `core/markup/…/web`, and the page in
`core/markup/src/commonMain/composeResources/files/readme`. Comments (`GitHubHtml`) are drawn natively, which also is the fallback
where there is no browser. `markdown.css` and `formulas.js` are generated: `cd tools/readme && npm install && npm run generate`.

After changing anything there, compare it with the website. Both are drawn in the same browser at the width of a phone, and only
animations and videos may differ:

```sh
tools/build.sh :core:markup:jvmTest --tests '*ReadmePageLiveTest*' --rerun   # needs the proxy, see below
node tools/readme/compare.mjs dark                                          # or light; pictures in core/markup/build/readmes
```

Uploaded images have addresses that expire after five minutes, so compare right after writing the pages.

## Widgets

Both apps have the same widgets. `feature/widgets` lists them (`WidgetKind`) and decides what they say: `WidgetLoader` turns
answers of GitHub into a `WidgetContent`, and `WidgetStore` keeps that as files. The platforms only draw those files, Android with
Glance (`androidApp/…/widgets`) and iOS with SwiftUI (`iosApp/Widgets`, an app extension). `shared/…/app/widgets` loads new
content and hands over the colors of the theme. On iOS that always happens in the app, so the extension never sees a token. They
share a folder through the App Group in `AppGroup.entitlements`.

A new widget needs an entry in `WidgetKind.kt` and `WidgetKind.swift`, a case in `WidgetLoader`, a receiver with
`xml/widget_*.xml` in the Android app, a `Widget` in `BgmWidgets.swift` and an example in `SampleContent.kt`. `SwiftWidgetsTest`
tells when the two apps differ. The names of kinds and receivers are stored by the system for widgets people already have, so
never rename them.

- Icons come from `WidgetIcon`: `cd tools/primer && npm install && npm run generate` writes them for both apps.
- `tools/build.sh :androidApp:testDebugUnitTest --tests '*WidgetPreviewsTest*'` draws all widgets of Android into
  `androidApp/build/widgets`. Launchers show the pictures `widget_preview_*.png` before a widget is added, so copy them to
  `androidApp/src/main/res/drawable-nodpi`.

## App icon

The user can choose the color of the app's icon (Settings → App icon). `tools/app-icons.mjs` holds the shape and the colors and writes
everything that shows them: `AppIcon.kt`, the resources of the Android app, `Assets.xcassets` of the iOS app and `docs/logo.svg`. Never
edit those by hand; change the script and run `node tools/app-icons.mjs` (needs Chrome). A new color also needs an `activity-alias` in
`AndroidManifest.xml` and a line in `LauncherIcon.kt`. The icon in `docs/banner.png` has to be replaced by hand.

## Style

Small functions and files with one topic. Names that need no comment; comments only say why something is unusual.
KDoc on public API of `core` modules. No unused code, no `TODO`, no placeholders, no fake data. Lines up to 140 characters.

## Building and testing

```sh
tools/build.sh :feature:social:compileKotlinJvm     # fastest check while working
tools/build.sh :feature:social:jvmTest              # tests, including screenshots
tools/build.sh :androidApp:assembleDebug            # the app
tools/build.sh compileIos -Pbgm.enableIos=true      # everything for iOS, also works without a Mac
```

Always use `tools/build.sh`; it runs one build at a time, because several at once need more memory than most machines have,
and hides noise. Don't start emulators next to it unless you were asked to.

Screen tests show real data. Start `node tools/api-proxy.mjs` first: it answers through the GitHub CLI you are signed in
to and refuses everything that could change something. Then write tests like `SocialScreensLiveTest`, run them, and look at
`build/screenshots/*.png`. They are skipped when the proxy isn't running. Logic is covered by ordinary tests in `commonTest`.

To try the debug app on an emulator with real data but without a token, let it sign in through the proxy. Nothing can be changed
on GitHub that way:

```sh
adb reverse tcp:8787 tcp:8787
adb shell am broadcast -n io.github.kuucheen.bettergithub.debug/io.github.kuucheen.bettergithub.ProxySignInReceiver
```

The iOS app needs a Mac. `iosApp/screenshots.sh <folder>` starts it in a simulator, signs in through the proxy and takes pictures.
Pull requests that touch `iosApp` or `iosMain` do that on GitHub, see the artifact `ios-screenshots`. macOS runners use up ten times
the minutes of others, so check with `compileIos` first.

## Releases

Publish a release on GitHub with a tag such as `v1.2.3`. `.github/workflows/build.yml` immediately turns it back into a draft,
builds both apps with that version (about an hour because of iOS), uploads the `.apk`, the `.ipa` and the AltStore/SideStore source
(`tools/altstore-source.mjs`, for non-prereleases), and publishes the release again once complete. If a build fails, the release stays
a draft until the failed jobs are re-run. The `.apk` is signed with the key in the secrets `ANDROID_KEYSTORE` (the file in Base64,
with the alias `release`) and `ANDROID_KEYSTORE_PASSWORD`. Android refuses updates that are signed with another key.

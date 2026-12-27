# Building BGM

Android and iOS share the same core app, built with Kotlin Multiplatform and Compose Multiplatform. See [AGENTS.md](../AGENTS.md) for the
module structure, project guidelines, and testing workflow.

## Android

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

## iOS

Requires a Mac with Xcode 26 and a JDK. Open `iosApp/BetterGitHub.xcodeproj`, select your team under **Signing & Capabilities**, and
run the app, or build an unsigned `.ipa` for sideloading:

```sh
iosApp/build-ipa.sh BGM.ipa
```

To verify that all shared modules compile for iOS without opening Xcode, run:

```sh
./gradlew compileIos -Pbgm.enableIos=true
```

## Using your own OAuth app

The `bgm.oauthClientId` value in `gradle.properties` belongs to this project. If you publish your own build, register your own OAuth
app:

1. Open [github.com/settings/applications/new](https://github.com/settings/applications/new) (**Settings → Developer settings → OAuth
   Apps → New OAuth App**). Any name, homepage URL, and callback URL will work, since the app uses Device Flow and never calls the
   callback URL.
2. Check **Enable Device Flow** and register the app.
3. Copy the **Client ID**, set `bgm.oauthClientId` in `gradle.properties`, and rebuild. The client ID is not secret, and no client
   secret is required. Leaving `bgm.oauthClientId` empty disables OAuth and leaves only personal access token sign-in.

## Releases

Publishing a GitHub Release with a version tag such as `v1.2.3` triggers the [build workflow](../.github/workflows/build.yml), which
builds both the `.apk` and `.ipa` with that version and attaches them to the release.

The workflow signs the `.apk` using the `ANDROID_KEYSTORE` (Base64-encoded keystore with alias `release`) and
`ANDROID_KEYSTORE_PASSWORD` repository secrets. Keep a safe backup of this keystore: Android rejects updates signed with a different
key.

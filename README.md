# AeroPlayer

A modified fork of [PixelPlayerOSS](https://github.com/PixelPlayerHQ/PixelPlayerOSS) — an offline-first Android music player with self-hosted Navidrome/Subsonic and Jellyfin support, built with Jetpack Compose, Media3 and Room.

Upstream is GPL-3.0 and maintained by [@lostf1sh](https://github.com/lostf1sh). This fork keeps the same license and the same attribution; the changes below are what make it a separate app.

## What is different from upstream

| Item | Upstream | This fork |
| --- | --- | --- |
| App name | PixelPlayerOSS | AeroPlayer |
| applicationId / namespace | `com.lostf1sh.pixelplayeross` | `com.peach.aeroplayer` |
| Source package root | `app/src/main/java/com/peach/aeroplayer` | `app/src/main/java/com/peach/aeroplayer` |
| Update channel | PixelPlayerHQ GitHub releases + F-Droid | `Peach/AeroPlayer` GitHub releases |
| Version | upstream `gradle.properties` values | `0.1.0` / code `1` |

Because `applicationId` changed, this app installs alongside upstream and does not share its data. It also cannot update an upstream install, and vice versa.

## Build

Requirements: JDK 21, Android SDK platform matching `compileSdk` in `app/build.gradle.kts`, plus build-tools.

```powershell
pwsh -File tools/setup-android-sdk.ps1
.\gradlew.bat :app:assembleDebug "-Ppixelplayer.enableAbiSplits=false"
```

Output: `app/build/outputs/apk/debug/app-debug.apk` (debug applicationId `com.peach.aeroplayer.debug`).

Release build needs a keystore. Create `keystore.properties` in the repo root:

```properties
storeFile=aeroplayer.jks
storePassword=...
keyAlias=aeroplayer
keyPassword=...
```

```powershell
.\gradlew.bat :app:assembleRelease "-Ppixelplayer.enableAbiSplits=false"
```

## Rebranding again

`tools/rebrand.ps1` performs the whole identity change: package directories, `namespace`/`applicationId`, manifest actions, resource strings, proguard rules, Gradle files, CI workflows, F-Droid metadata file name, version fields and the in-app update source. It is re-runnable and detects the current identity.

```powershell
pwsh -File tools/rebrand.ps1 -AppName MyPlayer -PackageId com.example.myplayer -RepoSlug example/MyPlayer -VersionName 1.0.0 -VersionCode 1
```

## Upstream sync

`origin` is not set; the source clone points at upstream as `upstream`.

```sh
git remote add origin https://github.com/Peach/AeroPlayer.git
git fetch upstream
git merge upstream/main
```

Conflicts will land in files touched by the rebrand — take your identity, take upstream logic.

## Update checker

`AppReleaseSource` points at `api.github.com/repos/Peach/AeroPlayer/releases`. Until that repository publishes a release tagged `vX.Y.Z`, the in-app update check returns nothing. The F-Droid channel in the same class queries `com.peach.aeroplayer`, which does not exist on F-Droid; publish there or drop that channel.

## License

GPL-3.0-or-later, same as upstream. If you distribute an APK built from this tree you must also make the corresponding source available. `LICENSE`, `PRIVACY.md`, `SECURITY.md` and `THIRD_PARTY_NOTICES.md` are unchanged.

## Concert Studio

See [Concert Studio — build, usage, and limitations](docs/CONCERT_STUDIO.md) for the local concert editor, clip playlists, offline copies, and optional on-device Whisper lyrics.

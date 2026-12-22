---
name: upstream-sync-release
description: Standard operating procedure for checking upstream updates from gomeng-dev/stash-player-android, producing a conflict and phone/TV adaptation plan, executing verified merges and signed builds, and publishing phone and TV GitHub Releases with updates/channels.json.
---

# Stash Player Android — Upstream Sync, Dual-Platform Adaptation & Release SOP

This fork (`lzcy1326/stash-player-android`) tracks upstream `gomeng-dev/stash-player-android` (`upstream/main`) while maintaining customized mobile features and an independent Android TV flavor (`tvPreview` / `tvRelease`).

Always follow this three-stage human-in-the-loop workflow. Never skip user approval gates between stages.

---

## Stage 1: Read-Only Inspection & Merge Plan (No Workspace Edits)

Triggered by scheduled automation or when the user asks to check upstream updates.

1. Run `git fetch upstream --tags` and `git log HEAD..upstream/main --oneline --decorate`.
   - If `HEAD..upstream/main` is empty: report concisely that there are no new upstream commits and stop.
   - If running in a reused scheduled conversation and the exact `upstream/main` SHA was already analyzed and presented earlier in the conversation: state briefly that no newer commit arrived since that report and stop (do not repeat the full plan).
2. Inspect `git show --stat <range>` and full diff of new upstream commits.
3. Run non-destructive conflict preview: `git merge-tree --write-tree --name-only HEAD upstream/main`.
4. Audit impact on fork-only code (never rely on git conflicts alone; upstream signature/behavior changes can break unconflicted files):
   - **Mobile fork-only routes**: `PerformerDetailRoute.kt`, `StudioDetailRoute.kt`, `ServerTasksRoute.kt`, `SendServerToTv.kt`, `BottomNavigationEditorRoute.kt`, `PhoneUpdateCard.kt`.
   - **Android TV flavor** (`app/src/tvPreview/java/gomeng/dev/stashplayer/feature/tv/`): especially `StashTvActivity.kt`, `TvLibrary.kt`, `TvSceneDetail.kt`, `TvPlayer.kt`, `TvUpdateScreen.kt`, `TvServerPairingDialog.kt`.
   - **Shared network & preview**: `StashHttpClient.kt`, `ScenePreviewMedia.kt`, `StashPlayerController.kt`, `app/build.gradle.kts` (check extra dependencies such as `media3-datasource-okhttp`), `app/src/androidTest/` & `app/src/test/`.
5. Present a concise Chinese report containing:
   - Upstream version/commits & functional summary;
   - Predicted text conflicts and semantic adaptation points for both Phone and TV;
   - Proposed version numbers following the fork versioning rules below;
   - Clear recommendation and pause for user confirmation.

---

## Stage 2: Merge, Adapt, Test & Build Verification APKs (After User Approves Plan)

### Fork Invariants That MUST Be Preserved

1. **Independent Phone & TV Versioning** (`app/build.gradle.kts`):
   - Formula: `versionCode = upstreamCode * 1_000_000 + major * 10_000 + feature * 100 + fix`.
   - When syncing an upstream release (e.g. `1.15.2` -> `1.15.3`, `upstreamCode` 67 -> 68), bump only the upstream baseline and keep each platform's own `lzcy` patch version unless the user asks to bump `lzcy` versions too:
     - Phone (`defaultConfig`): `versionCode` / `versionName`
     - TV (`androidComponents.onVariants(tvRelease)`): `output.versionCode` / `output.versionName`
   - Keep `CHANGELOG.md` top entries updated for both `## 手机端 [...]` and `## 电视端 [...]` while retaining upstream changelog sections below.
2. **Network & DNS Priority** (`core/network/StashHttpClient.kt`):
   - Keep `StashHttpClient.shared` connection pool and `preferStashLocalIpv4ThenIpv6` DNS ordering:
     1. Private/LAN IPv4 (`10/8`, `172.16/12`, `192.168/16`, `100.64/10`, loopback, link-local)
     2. Private/ULA IPv6 (`fc00::/7`, loopback, link-local, site-local)
     3. Public IPv6
     4. Public IPv4
   - Combine with upstream `withStashOriginGuard(...)` across Coil (`StashPlayerApp`), `StashGraphQlClient`, `StashPlayerController`, and TV sprite/preview loaders.
3. **Android TV Adaptation & Temporary Pairing Isolation**:
   - Ensure `StashTvActivity` provides `LocalStashSession` / `LocalStashSessionOrNull` and keeps temporary ("仅本次生效") pairing isolated under `temp_<scope>` (`legacy = false`) so it never claims or pollutes persisted local storage.
   - Keep `TvPlayer` aligned with `StashPlayerController` (`profile` constructor, `playbackRequested`, `pause()`/`seekTo()`).
4. **Mobile Customizations**:
   - Preserve `android:largeHeap="true"` in `AndroidManifest.xml` alongside upstream backup exclusion rules.
   - Preserve custom bottom navigation (`navigationFeatures`), Server Tasks & single-scene identify (`identifyCurrentScene`), TV QR pairing, `SvgDecoder`, and `LocalStashSessionOrNull` fallback for standalone Compose UI tests (`PerformerDetailRoute`, `StudioDetailRoute`).

### Build & Verification Rules

- **JDK requirement**: Host default JDK may be JDK 25 which breaks AGP Lint (`AndroidLintWorkAction`). Always run Gradle with **JDK 21**:
  ```powershell
  $env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
  $env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
  .\gradlew.bat testDebugUnitTest assembleRelease assembleTvRelease
  ```
- Verify `app/build/outputs/apk/release/output-metadata.json` and `app/build/outputs/apk/tvRelease/output-metadata.json`.
- Copy signed APKs into `artifacts/verify-<upstreamVersion>/`:
  - `StashPlayer-Mobile-<phoneVersionName>.apk`
  - `StashPlayer-TV-<tvVersionName>.apk`
- Stage only tracked repository changes (never `.env`, keystores, or untracked scratch/artifacts files) and create a single clean Chinese `git commit`. **Do NOT push yet.**
- Report APK links and focused verification checklist; wait for user confirmation.

---

## Stage 3: Formal Release & Channel Sync (After User Confirms Verification Passed)

1. Compute lowercase SHA-256 hashes of both verified signed APKs.
2. Tag current `HEAD` and push `main` + both tags to `origin`:
   - `phone-v<phoneVersionName>`
   - `tv-v<tvVersionName>`
3. Create GitHub Releases explicitly targeting `-R lzcy1326/stash-player-android` (never rely on default repo, which may resolve to `upstream`):
   - TV release first (`--latest=false`):
     - Tag: `tv-v<tvVersionName>`
     - Title: `Stash Player TV <tvVersionName>`
     - Asset: `StashPlayer-TV-<tvVersionName>.apk`
   - Phone release second (`--latest`):
     - Tag: `phone-v<phoneVersionName>`
     - Title: `Stash Player 手机版 <phoneVersionName>`
     - Asset: `StashPlayer-Mobile-<phoneVersionName>.apk`
4. Only after both releases and assets succeed, update `updates/channels.json` with exact `versionName`, `versionCode`, `apkUrl`, `releaseUrl`, lowercase `sha256`, and concise Chinese `notes`.
5. Validate JSON syntax, commit `updates/channels.json` with a clear Chinese message (`更新通道：同步手机 <phoneVer> 与电视 <tvVer> 发布清单`), push `origin/main`, and verify with `gh release list -R lzcy1326/stash-player-android --limit 4`.

# Tasks

## 1. GitNexus 影响分析前置核验

- [x] 1.1 确认 `stash-player-android` 已完成 GitNexus 索引，并使用 GitNexus 对 `StashPlayerController.prepare`、`buildStashCaptionTracks`、`PlayerSubtitleOverlay` 与 `TvPlayer` 执行上游影响分析（`impact`），记录高风险调用点并确认所有受影响调用方已覆盖于后续任务中。

## 2. Stash 外挂字幕参数保真与客户端预拉取校验

- [x] 2.1 更新 `app/src/main/java/gomeng/dev/stashplayer/core/network/StashGraphQlParsers.kt` 中的 `buildStashCaptionTracks()`，保留 `languageCode` 与 `captionType` 原始大小写拼接到 `lang=` 与 `type=`（仅 `trim()` 并做 URL 编码），不丢弃 `language_code="00"` 轨道；运行 `.\gradlew.bat :app:testDebugUnitTest --tests "gomeng.dev.stashplayer.core.network.StashCaptionPrefetchTest"` 验证通过。
- [x] 2.2 新增 `app/src/main/java/gomeng/dev/stashplayer/core/network/StashCaptionPrefetcher.kt`：实现 `isValidWebVttPayload()` 与基于 `withStashOriginGuard` 的限时并发预拉取（单场景超时 2.5s），校验 HTTP 200、非空及去 BOM/空白后以 `WEBVTT` 开头后原子写入 `cacheDir/stash-captions/<scene>/` 并裁剪旧目录（上限 20 个场景），异常/404/500/空响应/超时轨道静默跳过；运行 `.\gradlew.bat :app:testDebugUnitTest --tests "gomeng.dev.stashplayer.core.network.StashCaptionPrefetchTest"` 验证通过。
- [x] 2.3 新增 `app/src/test/java/gomeng/dev/stashplayer/core/network/StashCaptionPrefetchTest.kt`（结合 `MockWebServer`），验证 `zh`/`00`/大写 `SRT` 参数保真、合法 WebVTT（含 UTF-8 BOM）落盘、404/500/空响应/非 WebVTT/超时静默隔离、同源 `ApiKey`/`Cookie` 鉴权头注入、跨源重定向凭据剥离以及更新后覆盖旧本地文件；运行 `.\gradlew.bat :app:testDebugUnitTest --tests "gomeng.dev.stashplayer.core.network.StashCaptionPrefetchTest"` 验证全部通过。

## 3. 确定性选轨策略与 Media3 双重标识绑定

- [x] 3.1 更新 `app/src/main/java/gomeng/dev/stashplayer/core/player/PlaybackFeaturePolicies.kt`，实现纯函数 `resolvePreferredStashCaptionTrack()`（`Auto` 按「系统语言 → 中文 → 首轨」；显式语言按「指定语言 → 首轨」；`Off` 返回 `null`；中文支持 `zh`/`chi`/`zho`/`chs`/`cht`，`00` 归为未指定语言）以及 `buildStashCaptionTrackId()` / `normalizedMediaLanguageOrNull()`；运行 `.\gradlew.bat :app:testDebugUnitTest --tests "gomeng.dev.stashplayer.core.player.SubtitleTrackSelectionPolicyTest"` 验证通过。
- [x] 3.2 新增 `app/src/test/java/gomeng/dev/stashplayer/core/player/SubtitleTrackSelectionPolicyTest.kt`，覆盖中文系统优先中文、英文系统含中日字幕时次优命中中文、仅有 `00` 字幕兜底、显式语言未命中兜底首轨、`Off` 禁用、`vtt` 优先于 `srt` 以及空轨道场景；运行 `.\gradlew.bat :app:testDebugUnitTest --tests "gomeng.dev.stashplayer.core.player.SubtitleTrackSelectionPolicyTest"` 验证全部通过。
- [x] 3.3 更新 `app/src/main/java/gomeng/dev/stashplayer/core/player/StashPlayerController.kt`：`stashCaptionMimeType()` 对 Stash 外挂字幕统一返回 `MimeTypes.TEXT_VTT`；构造 `SubtitleConfiguration` 时同时设置 `id` 与 `label` 为稳定 `trackId`、对命中轨设 `C.SELECTION_FLAG_DEFAULT`、对 `"00"` 传 `language = null`；在 `prepare()`、`applySubtitleLanguagePreference()`、`onTracksChanged()` 中幂等执行 `reconcileSubtitleTrackSelection()`（匹配 `id`、带前缀 `id` 或 `label` 并应用 `TrackSelectionOverride`）；在 `app/src/test/java/gomeng/dev/stashplayer/core/player/StashCaptionControllerPolicyTest.kt` 新增单测并运行 `.\gradlew.bat :app:testDebugUnitTest --tests "gomeng.dev.stashplayer.core.player.StashCaptionControllerPolicyTest"` 验证通过。

## 4. 手机端字幕接入修复与 Shorts 隔离

- [x] 4.1 更新 `app/src/main/java/gomeng/dev/stashplayer/feature/player/PlayerSubtitleOverlay.kt`，仅新增可选参数 `baseFontSizeSp: Float = 18f` 与 `bottomPadding: Dp = 40.dp`，保持手机端既有渲染外观零变动；运行 `.\gradlew.bat :app:compileDebugKotlin` 验证通过。
- [x] 4.2 更新 `app/src/main/java/gomeng/dev/stashplayer/feature/player/PlayerRoute.kt`：在场景流就绪后通过 `StashCaptionPrefetcher` 预拉取并缓存当前场景可用本地字幕轨，在首次起播、`retryPlaybackAt` 与切换候选流时透传该字幕轨列表，并在每次 `prepare` 前与 `subtitleLanguage == Off` 时清空 `subtitleCueText`（`onCues` 忽略 `Off` 滞后回调）；运行 `.\gradlew.bat :app:compileDebugKotlin` 验证通过。
- [x] 4.3 更新 `app/src/main/java/gomeng/dev/stashplayer/feature/shorts/ShortsPlaybackControllerPool.kt`，将 `controller.prepare(...)` 的 `captionTracks` 固定传入 `emptyList()`，避免短视频页产生无谓字幕预拉取与挂载；运行 `.\gradlew.bat :app:compileDebugKotlin` 验证通过。

## 5. TV 端字幕加载、防遮挡渲染与极简设置入口

- [x] 5.1 更新 `app/src/tvPreview/res/values/tv_strings.xml`、`values-zh/tv_strings.xml`、`values-en/tv_strings.xml`，新增 TV 端单按钮字幕切换极简文案（如 `字幕：自动`、`字幕：中文`、`字幕：关闭` 及其他已保存语言兜底显示）；运行 `.\gradlew.bat :app:compileTvPreviewKotlin` 验证通过。
- [x] 5.2 更新 `app/src/tvPreview/java/gomeng/dev/stashplayer/feature/tv/TvPlaybackSettings.kt`，增加单个极简 `TvButton` 循环切换字幕偏好（`自动` → `中文` → `关闭`，直接读写 `StashSettingsRepository.subtitleLanguage`）；补充 `nextTvSubtitleLanguagePreference()` 纯函数单测并运行 `.\gradlew.bat :app:testDebugUnitTest :app:compileTvPreviewKotlin` 验证通过。
- [x] 5.3 更新 `app/src/tvPreview/java/gomeng/dev/stashplayer/feature/tv/TvPlayer.kt`：场景流解析后调用 `StashCaptionPrefetcher` 预拉取并保存当前场景可用本地字幕轨，起播/重试/切源时清空旧 `subtitleCueText` 并透传；订阅共享字幕偏好并同步到 `controller`；在 `Player.Listener` 覆写 `onCues`（切场景重置，`Off` 屏蔽滞后回调）；在 `PlayerSurface` 之上、控制栏与弹窗之下渲染 `PlayerSubtitleOverlay`（`baseFontSizeSp = 22f`，`previewTarget != null` 时隐藏字幕，`showControls` 时 `bottomPadding = 136.dp`，纯观看态 `48.dp`）；运行 `.\gradlew.bat :app:compileTvPreviewKotlin` 验证通过。

## 6. 全端构建与集成验证

- [x] 6.1 运行 `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleTvPreview :app:compileTvReleaseKotlin`，确认手机端全量单元测试、Debug APK 以及 TV 端 `tvPreview` / `tvRelease` 编译全部通过且无回归。
- [x] 6.2 若连接真实 Stash 服务与手机/TV 设备，抽检含 `.zh.srt`、无语言后缀 `.srt`（`00`）、Web 端刚修改的字幕以及故意损坏/缺失字幕的场景，验证正常展示、坏字幕不中断视频、TV 快进预览隐藏与控制栏避让及遥控器单按钮即时开关。

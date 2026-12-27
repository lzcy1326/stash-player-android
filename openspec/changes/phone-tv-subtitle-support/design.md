# Design

## Context

动机与问题背景见 `proposal.md`，外部可观测行为契约见 `specs/stash-caption-playback/spec.md` 与 `specs/tv-subtitle-playback/spec.md`。

经对 `stashapp/stash` 上游源码（`internal/api/routes_scene.go`、`pkg/file/video/caption.go`）、`androidx/media` 1.8.1 源码（`DefaultMediaSourceFactory.java`、`SubtitleExtractor.java`、`SubripParser.java`）以及本仓库代码核验，关键技术约束如下：

1. **Stash 服务端字幕接口事实**：
   - `caption.go` 仅按标准 ISO 语言代码识别 `{basename}.{lang}.{ext}`；无语言后缀的 `{basename}.{ext}` 存为 `language_code = "00"`（非空字符串），`caption_type` 保留原扩展名大小写（如 `srt`、`SRT`、`vtt`）；Stash 必返回 `paths.caption` 且扫描期已去重。
   - `routes_scene.go` 的 `Caption` 处理器按 `lang == caption.LanguageCode && ext == caption.CaptionType` 做**大小写敏感精确匹配**（不匹配时返回 200 空响应体；文件缺失时返回 500），命中后经 `astisub.OpenFile` + `WriteToWebVTT` 恒定输出 WebVTT（时间轴毫秒用 `.`）与 `Content-Type: text/vtt`。
2. **Media3 1.8.1 外挂字幕加载事实**：
   - `DefaultMediaSourceFactory` 默认 `parseSubtitlesDuringExtraction = true`，外挂字幕走 `ProgressiveMediaSource` + `SubtitleExtractor`，**不走** `SingleSampleMediaSource(treatLoadErrorsAsEndOfStream = true)`。
   - 若远程 `/caption` 接口返回 404/500、空响应体或损坏文本，`SubtitleExtractor` 会抛出 `ParserException` 向上传播为 `PlaybackException`，直接中断视频主播放（手机端还会触发候选源轮询失败直至报错页）。
3. **客户端现状**：
   - 手机端（`PlayerRoute.kt`）与 TV 端（`TvPlayer.kt`，`tvRelease` 复用 `tvPreview` 源码）共用 `StashPlayerController`、`StashGraphQlClient`、`StashSettingsRepository` 与 `PlayerSurface`（内置 `PlayerView.subtitleView` 已固定 `View.GONE`，统一由 Compose 层 `PlayerSubtitleOverlay` 渲染）。
   - `ShortsPlaybackControllerPool.kt` 目前也传递了 `stream.captionTracks`，但 Shorts 页面并不渲染字幕。

## Goals / Non-Goals

**Goals:**
- 彻底修复 `.srt` / `.vtt` 与无语言后缀（`"00"`）外挂字幕在手机端与 TV 端的加载、选轨与渲染。
- 通过客户端预拉取校验与本地文件挂载，在 Media3 1.8.1 架构下从根源隔离坏字幕/空响应/超时错误，并消除视频 `SimpleCache` 导致的陈旧字幕缓存。
- 建立单一纯函数真相源，实现「系统语言 → 中文 → 第一条字幕」的确定性自动选轨，并支持播放中即时切换偏好。
- 补齐 TV 端字幕渲染、控制栏避让/快进预览隐藏与极简遥控器单按钮切换，同时避免 Shorts 无谓预拉取字幕。

**Non-Goals:**
- 不引入第三方字幕解析库，继续使用 Media3 原生 `WebvttParser` 与 `CueGroup` 回调。
- 不修改 `DefaultMediaSourceFactory` 的 `experimentalParseSubtitlesDuringExtraction` 开关，也不自定义绕过 `SimpleCache` 的路由 `DataSource.Factory`（本地文件天然不进视频 HTTP 缓存）。
- 不重构手机端 `PlayerSubtitleOverlay` 现有视觉样式，不新增独立 TV DataStore 键，不在列表/详情页加字幕标识。

## Decisions

### 1. Stash 字幕参数保真（`StashGraphQlParsers.kt`）

- **决策**：`buildStashCaptionTracks(profile, captionBaseUrl, captions)` 保留 `languageCode` 与 `captionType` 的原始大小写（仅 `trim()`）经 UTF-8 URL 编码拼接为 `lang=` 与 `type=`，不再调用 `.lowercase()` 破坏大写扩展名（如 `.SRT`）与服务端的精确匹配。
- **精简项**：保留既有 `paths.caption` 为空即返回空列表的逻辑（Stash 必返回 `paths.caption`、无 `#fragment`、扫描期已去重），不添加无依据的回退拼接或客户端去重。

### 2. 客户端预拉取、WebVTT 校验与本地临时文件挂载（`StashCaptionPrefetcher`）

- **决策**：在 `core/network` 新增轻量组件 `StashCaptionPrefetcher`：
  - 使用 `StashHttpClient.shared.withStashOriginGuard(origin, profile.authHeadersFor(origin.toString()))`（与 `StashPlayerController` 同源安全策略完全一致）；
  - 针对场景的非空 `captionTracks`，在 `Dispatchers.IO` 并发拉取，单场景整体施加 `withTimeoutOrNull(2_500L)` 上限（局域网单条字幕通常 5~30ms，无字幕场景直接跳过 0ms）；
  - 每条响应执行纯函数校验 `isValidWebVttPayload(bytes)`：HTTP 200、字节非空、去除 UTF-8 BOM (`\uFEFF`) 及前导空白后以 `WEBVTT` 开头（后接空白、换行或 EOF）；
  - 校验通过后写入 `File(context.cacheDir, "stash-captions/${sceneKey}/track_${index}.vtt")`（按场景覆盖写入，并在写入前清理超过上限的旧场景子目录，如最多保留最近 20 个场景），生成带 `localUri = Uri.fromFile(file)` 的已就绪 `StashCaptionTrack` 列表；
  - 任何 HTTP 非 200、IO 异常、非 `WEBVTT` 内容或超时的单条轨道均静默跳过（仅记录脱敏 Debug 日志），返回其余可用轨道或空列表，绝不向调用方抛错（`CancellationException` 除外）；
  - `StashPlayerController` 对已预拉取的本地文件字幕统一以 `MimeTypes.TEXT_VTT` 构建 `MediaItem.SubtitleConfiguration`。
- **为何优于“路由 DataSource 直接传远程 URL”**：
  - 直接传远程 URL 无法避免 Media3 1.8.1 `SubtitleExtractor` 在 404/500/空响应时抛出 `ParserException` 中断视频播放；
  - 客户端预拉取校验同时一次性解决了 **错误隔离** 与 **绕过 1GB `SimpleCache` 防陈旧缓存** 两个问题，且无须修改 `StashPlayerController` 的 `CacheDataSource` 链路。
- **起播延迟与切换权衡**：
  - 只要 `stream.captionTracks` 非空就在起播前执行限时预拉取（即使当前偏好为 `Off` 也仅耗局域网数毫秒，或在 `Off` 时跳过并于开启时按需预拉取）；为避免用户在播放中从 `Off` 切到开启时重新 `prepare` 导致画面黑屏闪断，采取“有字幕即限时预拉取（超时 2.5s 保护）”策略，保证切换零黑屏。
- **安全与鉴权反例真值表**：

| 认证模式 | 请求目标 | 预期行为 |
|---|---|---|
| `None` | 同源 HTTP/HTTPS `/caption` | 不附带鉴权头，预拉取并校验落盘 |
| `ApiKey` | 同源 HTTP/HTTPS `/caption` | `withStashOriginGuard` 注入 `ApiKey` 头；本地文件仅含字幕正文，不含凭据 |
| `SessionCookie` | 同源 HTTP/HTTPS `/caption` | `withStashOriginGuard` 注入 `Cookie` 头；本地文件仅含字幕正文，不含凭据 |
| 任意模式 | 跨源重定向或非同源 URL | `withStashOriginGuard` 剥离 `ApiKey` / `Cookie` / `Authorization`，禁用 HTTP↔HTTPS 跨协议重定向 |

### 3. 单一真相源选轨策略与双重标识轨道绑定

- **决策**：
  - 在 `PlaybackFeaturePolicies.kt` 中收归纯函数 `resolvePreferredStashCaptionTrack(tracks, preference, locale)`：
    1. `preference == Off` 或 `tracks.isEmpty()` → 返回 `null`；
    2. 语言归类：
       - 中文系：`zh`、`chi`、`zho`（优先）以及中文用户常见的 `chs`、`cht`（次优），排除易与他语种冲突的 `sc`/`tc`；
       - 其他语言：`en`/`eng`、`ja`/`jpn`/`jp`、`ko`/`kor`/`kr`、`ru`/`rus`、`es`/`spa` 按基础语言码匹配；
       - `00`（Stash 无语言后缀）归类为未指定语言（`normalizedMediaLanguageOrNull()` 返回 `null`），仅参与首轨兜底；
    3. 匹配顺序：
       - `Auto`：**系统语言（`locale.language`） → 中文 → 第一条可用字幕**；
       - 显式语言（如 `Chinese` / `English` / `Japanese` 等）：**指定语言 → 第一条可用字幕**；
       - 同优先级内 `vtt` 优先于 `srt`，否则保持原顺序。
  - 在 `StashPlayerController` 中收归唯一状态面（`activeCaptionTracks`、`subtitlePreference`、`subtitleLocale`）：
    - 为每条轨道生成确定性标识 `trackId = "stash-caption:$index:${track.languageCode}:${track.captionType}"`；
    - 构造 `MediaItem.SubtitleConfiguration` 时**同时设置** `.setId(trackId)`、`.setLabel(trackId)`、`.setMimeType(MimeTypes.TEXT_VTT)`、`.setLanguage(track.normalizedMediaLanguageOrNull())`、`.setSelectionFlags(if (track == preferred) C.SELECTION_FLAG_DEFAULT else 0)`；
    - 在 `prepare()`、`applySubtitleLanguagePreference()`、`onTracksChanged()` 中幂等执行 `reconcileSubtitleTrackSelection()`：
      - `Off`：`setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)` + `clearOverridesOfType(C.TRACK_TYPE_TEXT)`；
      - 开启且存在命中轨：在 `player.currentTracks` 的 `C.TRACK_TYPE_TEXT` 组中匹配 `format.id == targetId || format.id?.endsWith(":$targetId") == true || format.label == targetId`（双重保险，不依赖 Media3 内部是否给 ID 加前缀），找到且受支持即设置 `TrackSelectionOverride`；同时确保 `setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)` 与 `setIgnoredTextSelectionFlags(0)`；
      - 与当前 `player.trackSelectionParameters` 相等时跳过赋值，避免重复触发 `onTracksChanged`。

### 4. 手机端、Shorts 与 TV 端接入边界

- **手机端（`PlayerRoute.kt`）**：
  - 在 `stream` 就绪后调用 `StashCaptionPrefetcher.prefetch(context, profile, stream.sceneId, stream.captionTracks)` 得到本地就绪字幕轨列表（切流与重试时直接复用该场景已预拉取列表，避免重复请求）；
  - `retryPlaybackAt` 补传预拉取后的 `captionTracks`；
  - 每次 `prepare`、重试、切流前及 `subtitleLanguage == Off` 时立即清空 `subtitleCueText = null`；`onCues` 中若当前偏好为 `Off` 则忽略回调。
- **短视频（`ShortsPlaybackControllerPool.kt`）**：
  - 调用 `controller.prepare(...)` 时固定传入 `captionTracks = emptyList()`，确保 Shorts 不做字幕预拉取、不挂载字幕轨。
- **TV 端（`TvPlayer.kt`、`TvPlaybackSettings.kt`、`PlayerSubtitleOverlay.kt`）**：
  - `TvPlayer` 在解析 `media` 后调用同一 `StashCaptionPrefetcher.prefetch(...)` 并在重试/切源时复用结果透传给 `controller.prepare(...)`；
  - 订阅 `settingsRepository` 的 `subtitleLanguage`、`subtitleFontScale`、`subtitlePosition`、`subtitleTextAlignment`，监听 `onCues`（切场景自动重置，`Off` 时清空并屏蔽滞后回调）；
  - `PlayerSubtitleOverlay` 仅新增可选参数 `baseFontSizeSp: Float = 18f` 与 `bottomPadding: Dp = 40.dp`，保持手机端既有样式零变动；
  - `TvPlayer` 在 `PlayerSurface` 之上、控制栏与弹窗之下渲染 `PlayerSubtitleOverlay`：
    - `previewTarget != null`（快进/长按拖动预览卡约 220dp 高）时**隐藏字幕**；
    - `showControls`（底部控制栏约 110dp 高）可见时 `bottomPadding = 136.dp`；
    - 纯观看态 `bottomPadding = 48.dp`，`baseFontSizeSp = 22f`。
  - `TvPlaybackSettings` 增加单个 `TvButton` 循环切换（风格与现有「画面：适应」一致）：`字幕：自动` → `字幕：中文` → `字幕：关闭`（若持久化值为其他语言，显示该语言并在点击后按循环切至 `自动`），零额外说明文字。

### 5. 关键失效矩阵推演

| 失效/边界场景 | 处理机制 |
|---|---|
| 字幕接口 404/500、空响应（如大小写不匹配）或损坏文本 | `StashCaptionPrefetcher` 校验拦截，不交付 Media3，视频主播放 100% 不受影响 |
| 弱网或 Stash 转码慢导致字幕拉取卡顿 | 单场景总超时 `2_500ms`，超时后仅挂载已返回轨道或无字幕起播，不无限阻塞 |
| 起播/切集快速退出触发协程取消 | `CancellationException` 透传，在途 OkHttp 请求取消，不写残缺文件（先写 `.tmp` 再原子重命名或写入完成才返回） |
| Web 端覆盖更新同名 `.srt`/`.vtt` 文件 | 每次进入场景直接预拉取并覆盖本地 `.vtt` 临时文件，不经 1GB 视频 `SimpleCache` |
| `Off` 切换后收到异步滞后的 `onCues` | UI 侧按当前 `subtitleLanguage` 闸门拦截并立清 `subtitleCueText` |
| 手机/TV 切集、重试、切换清晰度候选流 | 所有 `prepare` 入口复用已校验本地字幕轨并在 `prepare` 前清零 `subtitleCueText` |
| 英文系统 TV 盒子 + 中日双语字幕（无英文字幕） | `Auto` 按「系统语言(en)→中文(zh)→首轨」自动命中中文 |

## Risks / Trade-offs

- **权衡：有字幕场景起播前增加一次预拉取 RTT** → 局域网 NAS 环境单次 10KB 字幕响应通常 < 30ms；无字幕场景 0ms 跳过；弱网受 2.5s 超时兜底保护，换取 100% 坏字幕错误隔离与零陈旧缓存。
- **风险：本地缓存目录 `cacheDir/stash-captions` 长期累积文件** → 写入新场景时按最后修改时间裁剪旧场景目录（上限 20 个场景），占用空间恒定在数 MB 以内且属于 Android `cacheDir` 可被系统自动回收。
- **风险：Media3 `Format.id` 内部拼接前缀导致单字段匹配失效** → 同时设置 `id` 与 `label` 并做 `id == target || id.endsWith(":$target") || label == target` 匹配，彻底规避内部格式变更风险。

## Migration Plan

- 纯客户端增量改动，复用既有 `StashSettingsRepository` 键值，无数据库或配置迁移。
- 实施前先使用 GitNexus 对 `StashPlayerController.prepare`、`buildStashCaptionTracks`、`PlayerSubtitleOverlay`、`TvPlayer` 执行 `impact` 影响分析。
- 实施后运行 Windows Gradle 命令 `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleTvPreview :app:compileTvReleaseKotlin` 验证全端构建与测试通过。

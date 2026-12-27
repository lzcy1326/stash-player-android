# Proposal

## Why

用户已在 Stash Web 端 / NAS 媒体库维护了大量外挂字幕文件（以 `.zh.srt` 与无语言后缀 `.srt` / `.vtt` 为主），但当前 Android 客户端在两端均无法可靠展示：

1. **手机端（`app/src/main`）虽有部分字幕代码，但存在阻断性缺陷**：
   - Stash 服务端 `/scene/{id}/caption?lang=...&type=...`（`routes_scene.go`）会将 `.srt` 转码为 WebVTT（时间戳用点号 `.`）并以 `Content-Type: text/vtt` 返回，而客户端 `stashCaptionMimeType()` 将 `srt` 误映射为 `MimeTypes.APPLICATION_SUBRIP`（要求逗号 `,`），导致 Media3 无法解析出任何字幕；
   - Media3 1.8.1 默认在加载阶段解析外挂字幕（`parseSubtitlesDuringExtraction = true`），若直接将远程 `/caption` URL 按 `text/vtt` 交给 Media3，一旦遇到空响应（如 `type` 大小写不匹配）、HTTP 404/500（文件已删但 Stash 未重扫）或损坏内容，会抛出播放错误直接阻断视频主播放；
   - 无语言后缀字幕在 Stash 中存为 `language_code = "00"`，客户端未设置默认选中标记与兜底规则导致无法自动启用；同时字幕与视频共用 1GB `SimpleCache` 会造成 Web 端更新字幕后长期命中陈旧缓存，`PlayerRoute.retryPlaybackAt` 也漏传了 `captionTracks`。
2. **TV 端（`app/src/tvPreview`，亦被 `tvRelease` 复用）完全未接入字幕能力**：`TvPlayer` 未向 `StashPlayerController.prepare` 传递 `captionTracks`，未订阅字幕偏好，未监听 `onCues` 或渲染 `PlayerSubtitleOverlay`，`TvPlaybackSettings` 也缺少字幕切换入口。

## What Changes

- **修复 Stash 外挂字幕参数保真**：在 `StashGraphQlParsers` 中原样保留 `language_code` 与 `caption_type` 大小写（如 `00`、`zh`、`srt`、`SRT`、`vtt`）拼接到 `lang=` 与 `type=` 查询参数，严格匹配 Stash 服务端的精确校验。
- **App 侧预拉取校验并落盘本地 WebVTT 文件（同时解决错误隔离与陈旧缓存）**：
  - 起播前由客户端使用同源鉴权守卫（`withStashOriginGuard`）并发、限时（约 2.5 秒）拉取场景外挂字幕，仅将「HTTP 200 + 内容非空 + 去 BOM/前导空白后以 `WEBVTT` 开头」的字幕写入应用本地缓存目录，再以本地 `file://` URI 与 `MimeTypes.TEXT_VTT` 挂载给 Media3；
  - 校验失败、HTTP 404/500、空响应或超时的字幕轨自动丢弃，绝不阻断视频主播放；且因不经过 1GB 视频 `SimpleCache`，Web 端更新字幕后下次播放即时生效。
- **统一确定性选轨策略（单一真相源）**：
  - 偏好为 `Auto` 时按 **「系统语言 → 中文（`zh`/`chi`/`zho`/`chs`/`cht`）→ 第一条可用字幕（含 `00`）」** 选中；
  - 偏好为显式语言时按 **「指定语言 → 第一条可用字幕」** 选中；偏好为 `Off` 时禁用文本轨并立即清空当前字幕；
  - 构造 `SubtitleConfiguration` 时同时写入稳定 `id` 与 `label` 并对命中轨道设置 `C.SELECTION_FLAG_DEFAULT`，播放中切换偏好通过 `TrackSelectionOverride` 即时生效。
- **修复手机端生命周期并保持 Shorts 零额外开销**：
  - 补齐 `PlayerRoute.retryPlaybackAt` 的 `captionTracks` 透传；在切流、重试、切集与关闭字幕时立即清空残留 `subtitleCueText` 并拦截 `Off` 后的滞后 `onCues`；
  - `ShortsPlaybackControllerPool` 改为传入空字幕列表，避免不渲染字幕的短视频流产生额外预拉取与起播延迟。
- **补齐 TV 端完整字幕播放与极简开关**：
  - `TvPlayer` 接入预拉取字幕挂载、共享字幕偏好订阅、`onCues` 监听与 `PlayerSubtitleOverlay` 渲染（客厅基础字号 `22sp`，控制栏显示时底部抬升避让，快进预览卡片出现时隐藏字幕防止遮挡）；
  - `TvPlaybackSettings` 增加单按钮循环切换控件（`字幕：自动` / `字幕：中文` / `字幕：关闭`，复用 `StashSettingsRepository.subtitleLanguage`），遥控器操作极简直白。
- **不在本次范围（Out of Scope）**：
  - 不在手机端/TV 端播放器控制栏新增复杂的实时样式编辑器、字体色/描边配置或内封字幕（MKV/MP4 内嵌轨道）独立管理界面；
  - 不修改手机端现有字幕浮层的整体视觉样式；
  - 不在列表卡片或详情页新增「有字幕」角标与服务端筛选器；
  - 不为 Shorts 增加字幕展示。

## Capabilities

### New Capabilities
- `stash-caption-playback`: Stash 外挂字幕参数保真、客户端同源鉴权预拉取与 WebVTT 校验落盘、系统语言→中文→首轨兜底的确定性选轨策略，以及手机端播放生命周期保障。
- `tv-subtitle-playback`: Android TV 播放器外挂字幕加载、控制栏避让与快进预览隐藏渲染，以及遥控器极简单按钮字幕偏好切换能力。

### Modified Capabilities
<!-- 无既有 OpenSpec capability 变更 -->

## Impact

- **核心网络与字幕预拉取层**：`core/network/StashGraphQlParsers.kt`、新增 `core/network/StashCaptionPrefetcher.kt`（或同包文件）
- **共享播放器与策略层**：`core/player/StashPlayerController.kt`、`core/player/PlaybackFeaturePolicies.kt`
- **手机端播放与短视频层**：`feature/player/PlayerRoute.kt`、`feature/player/PlayerSubtitleOverlay.kt`、`feature/shorts/ShortsPlaybackControllerPool.kt`
- **TV 端播放与设置层**：`app/src/tvPreview/java/gomeng/dev/stashplayer/feature/tv/TvPlayer.kt`、`TvPlaybackSettings.kt` 及 `app/src/tvPreview/res/values*/tv_strings.xml`（`tvRelease` 复用 `tvPreview` 源码与资源）
- **测试覆盖**：新增 `app/src/test` 单元测试覆盖 Stash 字幕参数保真、预拉取校验与错误隔离、选轨优先级、轨道匹配与 TV/手机端状态清理；不引入新增第三方依赖。

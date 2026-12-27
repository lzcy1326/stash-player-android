# Spec Delta

## Purpose

规范 Stash 服务端外挂字幕轨道的参数保真解析、同源鉴权预拉取与 WebVTT 校验落盘、系统语言优先→中文→首轨兜底的确定性选轨以及手机端播放器字幕生命周期与 Shorts 隔离行为。

## ADDED Requirements

### Requirement: 保留原始参数解析 Stash 场景外挂字幕轨道
系统 SHALL 解析 Stash 场景返回的外挂字幕条目（含无语言后缀对应的 `language_code="00"`），并保留原始 `language_code` 与 `caption_type` 大小写拼接到 `paths.caption` 查询串。

#### Scenario: 包含标准语言码的 SRT 或 VTT 字幕
- **WHEN** Stash 场景返回 `paths.caption` 以及 `language_code="zh"`、`caption_type="srt"` 的字幕条目
- **THEN** 系统保留该字幕轨道并构造包含 `lang=zh&type=srt` 的完整字幕请求 URL

#### Scenario: 无语言后缀字幕（Stash 返回 00）
- **WHEN** Stash 场景返回 `language_code="00"`、`caption_type="srt"` 的外挂字幕条目
- **THEN** 系统保留该字幕轨道并在请求 URL 中原样传递 `lang=00&type=srt`，同时在轨道语言匹配时将其视为未指定语言轨道

#### Scenario: 大写扩展名或大小写混合的字幕类型
- **WHEN** Stash 场景返回 `caption_type="SRT"` 或 `language_code="ZH"`
- **THEN** 系统在请求 URL 中保留原始大小写以匹配 Stash 服务端精确比对，不在拼接查询参数前强行改写大小写

### Requirement: 客户端同源鉴权预拉取、WebVTT 校验与本地挂载
系统 MUST 在将 Stash 外挂字幕交给播放引擎前，通过带同源鉴权守卫的限时请求拉取并校验响应为非空 WebVTT 内容后写入本地缓存文件，再以 `text/vtt` MIME 类型挂载本地文件，确保异常字幕不中断视频播放且 Web 端更新即时生效。

#### Scenario: 合法 SRT 或 VTT 字幕通过校验并按 WebVTT 挂载
- **WHEN** 同源 Stash `/caption` 接口在超时内返回 HTTP 200 且响应内容（忽略 UTF-8 BOM 与前导空白）以 `WEBVTT` 开头
- **THEN** 客户端将其写入本地临时目录覆盖旧文件，并以本地文件 URI 与 `text/vtt` MIME 类型交给播放引擎解析展示

#### Scenario: 需要 API Key 或 Cookie 鉴权的 Stash 服务器
- **WHEN** 客户端向同源 Stash 服务器预拉取外挂字幕
- **THEN** 请求自动携带当前服务器配置的 `ApiKey` 或 `Cookie` 鉴权头并成功获取字幕

#### Scenario: 字幕预拉取触发跨源重定向
- **WHEN** 字幕请求被重定向至与当前 Stash 服务器不同协议、主机或端口的地址
- **THEN** 系统剥离 `ApiKey`、`Cookie` 与 `Authorization` 等敏感请求头并阻止不安全的跨协议降级

#### Scenario: 字幕接口返回错误、空内容、非法格式或超时
- **WHEN** 某条外挂字幕预拉取返回 HTTP 404/500、空响应体、非 `WEBVTT` 内容或超过预拉取时限
- **THEN** 客户端跳过该异常字幕轨道而不交给播放引擎，视频画面与音频正常起播不受任何影响

#### Scenario: 用户在 Stash Web 端更新已有字幕文件
- **WHEN** 用户在 Stash Web 端修改某场景字幕文件并重新进入该场景播放
- **THEN** 客户端直接向 Stash 预拉取最新字幕并覆盖本地临时文件，不命中视频磁盘缓存中的旧版本

### Requirement: 系统语言优先、中文次优与首轨兜底的确定性选轨
当字幕偏好未设为关闭时，系统 SHALL 确定性选择最优可用外挂字幕：自动模式按「系统语言 → 中文 → 首个可用字幕」依次匹配，显式语言模式按「指定语言 → 首个可用字幕」匹配；关闭模式 SHALL 禁用文本轨并立即清空当前字幕。

#### Scenario: 自动模式下系统语言匹配可用字幕
- **WHEN** 字幕偏好为自动（Auto），系统语言为中文且场景包含 `zh`（或 `chi`/`zho`/`chs`/`cht`）字幕轨道
- **THEN** 系统确定性选中中文外挂字幕轨道

#### Scenario: 自动模式下非中文系统但无系统语言字幕且存在中文字幕
- **WHEN** 字幕偏好为自动（Auto），设备系统语言为英文，场景包含中文与日文外挂字幕但无英文字幕
- **THEN** 系统按次优规则确定性选中中文外挂字幕轨道

#### Scenario: 仅存在无语言后缀（00）或非偏好语言字幕
- **WHEN** 字幕偏好未关闭，且场景仅提供 `language_code="00"` 字幕或其他语言字幕
- **THEN** 系统自动回退选中首个可用外挂字幕轨道并正常渲染字幕

#### Scenario: 用户将字幕偏好设为关闭或播放中实时切换
- **WHEN** 用户在播放前或播放中将字幕偏好设为关闭，或在多条已挂载字幕间切换语言偏好
- **THEN** 切换至关闭时系统立即禁用文本轨并清空屏幕残留字幕；切换至开启或其他语言时立即生效对应轨道选择

### Requirement: 手机端播放生命周期一致性与短视频隔离
手机端播放器在重试播放、切换视频源或切换场景时 SHALL 保持外挂字幕挂载并及时清理旧字幕文本；短视频播放池 SHALL 不挂载或预拉取外挂字幕。

#### Scenario: 手机端播放失败后点击重试或切换候选流
- **WHEN** 手机端播放器执行重试播放或切换清晰度/候选流
- **THEN** 播放器重新加载时继续挂载该场景校验通过的外挂字幕，并先清空上一帧残留字幕文本

#### Scenario: 手机端切换至无字幕场景
- **WHEN** 手机端从有字幕场景切换至无字幕场景
- **THEN** 上一场景的字幕文本被立即清空，不会跨场景残留显示

#### Scenario: 短视频流起播包含外挂字幕的场景
- **WHEN** 短视频播放池准备播放带有 Stash 外挂字幕的场景
- **THEN** 短视频播放池不执行字幕预拉取也不向播放引擎挂载字幕轨道，避免无谓起播延迟

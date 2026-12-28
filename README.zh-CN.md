# Stash Android Player · LZCY 个人版

**在手机上按演员和厂商找片，在电视上用遥控器浏览、播放和续看同一个 Stash 媒体库。**

LZCY 个人版基于 [Stash Android Player 上游项目](https://github.com/gomeng-dev/stash-player-android)，保留原生 Android 客户端的核心功能，增加独立的 Android TV 版，并改进手机端的浏览和播放体验。手机和电视都直接连接你自己的 Stash 服务器。

[发行页](https://github.com/lzcy1326/stash-player-android/releases) · [更新日志](CHANGELOG.md)

[English](README.md) · [한국어](README.ko.md) · [繁體中文](README.zh-TW.md)

> [!IMPORTANT]
> **维护路线公告（2026-12）：停止跟随上游大版本更新，转为独立演进**
>
> 本项目（LZCY 个人版）将长期基于当前稳定的 **`v1.15.2` 基线（`1.15.2-lzcy1.8.0` 起）** 独立维护，**后续不再跟随上游 `v1.16` / `v1.17+` 大版本进行全量合并**。
>
> **为什么做这个决定：**
> 1. **上游架构大幅重写，迁移成本与收益严重倒挂**：上游自 `v1.17.0` 起改动超过 350 个文件，全面切换为 MIUIX 界面并一次性激进升级至 Gradle 9.9 / AGP 9.5 / Kotlin 2.5 / Navigation3 / Room3 / Coil 3。这不仅与本版大量手机端定制和独立 Android TV 版（Material3）形成结构性割裂，还大幅增加了长期维护与稳定性风险。
> 2. **实际体验依旧不理想**：在亲自安装体验上游 `v1.17.x` 新版后，整体交互、排版和日常使用体验仍然很差——甚至连基础的简体中文翻译问题（机翻生硬、部分文案残留韩文等）都尚未妥善处理；同时上游依然缺少独立 Android TV 版、演员/厂商独立浏览页、自定义底部导航、任务中心与单部刮削、卡片视频预览硬解、国内加速更新通道等核心功能。
> 3. **真正有价值的底层改动完全可以单独吸收**：逐项分析上游源码后，新版本中真正具备实用价值的底层改进（例如硬解失败自动回退软解、跨源重定向凭据安全加固、Keystore 凭据加密等）逻辑高度独立、体量很小，无需为了这些特性被迫吞下整套 MIUIX 换皮与底层架构重构。
>
> **后续计划：**
> - 本项目将继续围绕**手机端 + Android TV 端**的真实使用体验独立迭代，保持现有架构稳定、轻快和双端一致；
> - 后续仍会关注上游动态，但**只会挑选真正有价值的修复或特性单独实现/移植**，不再追随上游大版本；
> - 使用过程中遇到任何问题，或有希望新增/优化的功能，欢迎随时提交 [Issue](https://github.com/lzcy1326/stash-player-android/issues) 反馈。

## 相比上游，个人版有哪些改进？

### 独立 Android TV 版

- **用遥控器逛片库。** 影片、演员和厂商都有独立入口，可以搜索、查看详情、浏览关联影片。大屏首页和影片详情展示大幅背景图，列表按屏幕列数分页，退出播放后回到原影片卡片。
- **用遥控器找准播放位置。** 左右键短按跳转，长按查看进度和 Stash 缩略图预览。影片页支持继续观看，也可以从搜索历史重新搜索或收藏常用搜索词。
- **手机扫码配对。** 电视显示二维码后，用已经连好 Stash 的手机版扫码确认，即可发送服务器配置，省去用遥控器手输地址和密钥。
- **共享电视可启用 PIN。** 设置四位 PIN 后，启动或返回应用时需要验证。

截图均使用演示片库。电视画面为英文界面，手机画面为简体中文界面。

<p align="center">
  <img src="docs/assets/readme/screenshots/lzcy-tv-home.png" alt="电视版影片首页，大幅推荐背景下方显示影片列表" width="880">
  <br><sub>电视影片首页</sub>
</p>

| 影片详情 | 搜索历史与星标收藏 |
| --- | --- |
| <img src="docs/assets/readme/screenshots/lzcy-tv-details.png" alt="电视版影片详情，在大幅背景图上显示影片资料和播放入口" width="420"> | <img src="docs/assets/readme/screenshots/lzcy-tv-search-history.png" alt="电视版搜索历史，常用搜索词 lake 已加星收藏" width="420"> |

### 手机端更方便找片和播放

- **演员和厂商有独立浏览页。** 支持搜索、筛选和排序，可从资料页直接浏览并播放关联影片。支持同步演员和厂商的收藏、评分到 Stash，浏览厂商影片时也可包含子厂商。
- **底部导航按习惯排列。** 默认提供首页、探索、演员、厂商、队列和设置。可以在「设置 → 界面 → 底部导航」选择常用入口并拖动排序，短视频和图库也可以加回。
- **首页更容易发现新内容。** 续播卡片下可浏览最近发布的影片、最近添加的演员和厂商。影片卡片显示番号和发行日期，扫一眼就能区分条目。
- **优化横竖屏的播放操作。** 调整了横屏亮度和音量手势、进度预览和播放器控件；从上次进度开始播放时，会显示续播位置和「从头播放」入口。

| 演员浏览 | 厂商浏览 | 底部导航编辑 |
| --- | --- | --- |
| <img src="docs/assets/readme/screenshots/lzcy-mobile-performers.png" alt="手机版演员列表，可搜索、筛选和排序" width="220"> | <img src="docs/assets/readme/screenshots/lzcy-mobile-studios.png" alt="手机版厂商列表，显示厂商和子厂商" width="220"> | <img src="docs/assets/readme/screenshots/lzcy-mobile-navigation.png" alt="手机版底部导航设置，可添加、移除或重新排列入口" width="220"> |

### 简体中文界面更好读

重新梳理了探索、图库、播放器和设置里的简体中文文案，让筛选条件、播放状态和操作提示更容易看懂。比如图片方向从「景观 / 肖像」改为「横屏 / 竖屏」，图库里的「表演者」改为「演员」，播放器音量提示从「卷」改为「音量」。

## 下载与安装

手机和电视分别发布独立 APK，可在 [发行页](https://github.com/lzcy1326/stash-player-android/releases) 下载最新版本，详细改动见 [更新日志](CHANGELOG.md)。

| 设备 | 发行页 |
| --- | --- |
| Android 手机或平板 | [前往发行页下载 `StashPlayer-Mobile-*.apk`](https://github.com/lzcy1326/stash-player-android/releases) |
| Android TV | [前往发行页下载 `StashPlayer-TV-*.apk`](https://github.com/lzcy1326/stash-player-android/releases) |

- **手机**：下载手机版 APK 后打开安装。已安装同一签名的 LZCY 手机正式版可以覆盖更新。若已安装使用不同签名的同包名上游版，先备份数据，再卸载上游版并安装个人版。
- **电视**：使用设备支持的 APK 安装方式安装电视包。已安装同一签名的电视正式版可以覆盖更新。早期 TV MVP 预览版使用不同包名，切换到正式版后需重新配置服务器。

需要 Android 10 或更高版本，以及设备能访问的 Stash 服务器。搜索、列表和媒体均通过你的服务器提供。

## 首次连接

1. 在手机或电视上打开 Stash Player，输入设备可访问的 Stash 地址，例如 `http://192.168.0.10:9999`。
2. 选择服务器使用的认证方式。手机版支持无认证、API Key 或用户名和密码登录。电视可手动填写地址和 API Key，也可接收手机发送的配置。
3. 测试连接，成功后保存设置。电视扫码时，请让两台设备连接同一局域网，并在手机上确认发送。

<details>
<summary>更多手机版截图</summary>

部分截图来自早期版本，底部导航以安装版本和个人设置为准。

<p align="center">
  <img src="docs/assets/readme/screenshots/01-home.png" alt="手机首页和续播入口" width="220">
  <img src="docs/assets/readme/screenshots/02-explore.png" alt="探索页的搜索、筛选和影片卡片" width="220">
  <img src="docs/assets/readme/screenshots/06-player-controls.png" alt="手机播放器的进度、倍速和全屏控制" width="220">
</p>

<p align="center">
  <img src="docs/assets/readme/screenshots/03-shorts.png" alt="短视频列表" width="220">
  <img src="docs/assets/readme/screenshots/04-queue.png" alt="队列和稍后观看" width="220">
  <img src="docs/assets/readme/screenshots/05-watch-page.png" alt="观看页和影片资料" width="220">
</p>
<p align="center">
  <img src="docs/assets/readme/screenshots/07-images.png" alt="图片页的搜索和筛选" width="220">
  <img src="docs/assets/readme/screenshots/08-photo-viewer.png" alt="照片欣赏模式" width="220">
</p>

</details>

## 其他常用功能

- 手机「探索」支持搜索、筛选、排序、随机播放和批量选择，也能保存常用筛选条件。
- 手机「队列」可保存最多 10 个播放队列并恢复进度。手机搜索框显示最近 50 条搜索词，收藏不计入上限。
- 手机播放器支持手势定位、长按倍速、播放源切换、字幕、锁定和画中画。
- 手机还可浏览短视频、图库和图片，并使用「稍后观看」、本地收藏和播放历史。

## 隐私与使用说明

- 服务器配置、本地列表和搜索历史保存在设备上。应用直接连接你的 Stash 服务器，无需注册本项目账号，不向本项目上传媒体库元数据。
- 演员和厂商的收藏与评分会写回 Stash。本地影片列表、影片收藏和搜索词保存在各自设备上。
- 缩略图进度预览依赖 Stash 已生成的预览图。没有预览图时仍可按时间定位。
- 删除影片时，确认窗口默认勾选删除原始文件。如需保留原文件，请在确认前取消勾选。「跳过删除确认」默认关闭，开启后单个或批量删除都会立即执行，包含原始文件。

## 反馈与开发

[问题反馈](https://github.com/lzcy1326/stash-player-android/issues) · [开发说明](DEVELOPMENT.md) · [手机与电视发布规则](FORK_VERSIONING.md)

项目采用 MIT 许可证。[查看许可证](LICENSE)

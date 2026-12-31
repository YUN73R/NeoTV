<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="NeoTV Logo" />
  <h1>NeoTV</h1>
  <p><strong>极简视界，精彩无限</strong></p>
  <p>
    <img src="https://img.shields.io/badge/Platform-Android%20TV-3DDC84?logo=android&logoColor=white" alt="Android TV" />
    <img src="https://img.shields.io/badge/Kotlin-2.x-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin" />
    <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
    <img src="https://img.shields.io/badge/License-MIT-blue.svg" alt="License MIT" />
  </p>
</div>

<img src="./app/src/main/res/drawable-nodpi/player_brand.png" style="height:40px" height="40" />

## NeoTV

NeoTV 是一个面向 **Android TV / 电视盒子** 的免费影视聚合应用，使用 **Kotlin + Jetpack Compose for TV** 原生开发。界面与交互参考极光 TV：海报推荐、豆瓣影视信息、多源聚合播放、电视直播、收藏与历史、主题配色，并针对遥控器方向键与焦点做了完整适配。

> 本项目内容均来自网络公开接口，不存储、不上传、不分发任何视频文件，仅用于学习与技术研究。

<details>
  <summary>点击查看项目封面图</summary>
  <img align="center" src="./app/src/main/res/drawable-nodpi/splash_start.png" alt="项目截图" style="max-width:100%">
</details>

## ✨ 功能特性

### 首页 / 推荐
- 顶部品牌栏 + 频道导航，遥控器焦点上下左右平滑移动，支持跨行循环与回到页面顶部。
- 「豆瓣热播」海报行与 Banner 轮播，卡片展示评分角标、年份 / 地区 / 类型等信息。
- **发现推荐**：按分类（电影 / 剧集 / 综艺等）、类型、地区、年代、排序多维筛选；突破豆瓣接口单次约 500 条的限制，采用多子查询 + 年代分桶分页，可持续加载。
- **片库盲盒**：片库页分类行「电影 / 电视剧 / 综艺」后紧接「试试手气」胶囊（骰子图标），随机挑选一部影片直接打开详情，避免连续重复，返回后焦点回到入口。

### 搜索与详情
- 顶部搜索框支持键盘输入、发起搜索与结果网格展示。
- 详情页展示海报、评分、简介、风格标签，异步聚合查询各播放源，边查边显示命中线路。
- 支持选集（剧集 / 多线路），优先 m3u8，兼容 mp4 线路。
- **无源空态**：不使用任何占位测试流；全部播放源都未匹配到时，播放源区显示「已查询 N 个源，暂未找到《片名》的可用播放源」，选集区显示「暂无可选剧集，未匹配到可用播放源」。

### 播放器
- 基于 **AndroidX Media3 ExoPlayer**，支持 HLS (m3u8) 与渐进式视频。
- 遥控器交互：
  - 按返回键先隐藏控制层，再按一次退出播放器；
  - 控制按钮聚焦仅显示主题色背景，不额外画边框；
  - 进度条聚焦加粗并高亮时间，支持快进 / 快退；
  - 倍速切换（最右侧倍速按钮，按确认键循环），并按影片记住上次倍速；
  - 控制条右侧胶囊：线路、倍速、画面比例（适应 / 4:3 / 16:9 / 铺满，全局记忆）、跳过片头片尾（纯图标，已设置变色）、睡眠定时；
  - 控制条左侧胶囊：**选集**（5 列网格弹窗，当前集高亮并默认聚焦、自动滚动，当前集再选直接关面板）、**连播模式**（连播 / 循环 / 播完当前三态切换并全局记忆；单集影片自动隐藏选集，仅在循环 / 播完当前间切换）；
  - 跳过片头片尾按影片记忆（0 / 15 / 30 / 45 / 60 / 90 秒）：起播落在片头区间自动跳过，片尾剩余到设定秒数自动结束并清续播进度，与自然播完共用同一套结束逻辑；
  - 控制条隐藏时左右键快退 / 快进 10 秒（不唤出控制条）；控制条显示时左右键只移动焦点不跳进度；
  - 续播提示：存在上次进度时显示「上次看到 xx:xx，继续观看」与「从头开始」，5 秒无操作自动消失；
  - 暂停 / 播放、缓冲提示、切换线路或选集均可在遥控器上完成。
- 开始播放后才写入历史记录，历史保存播放进度与当前选集，退出播放器不会重复请求片源。

### 去广告（HLS 广告分片过滤）
部分聚合源会在点播 HLS 播放列表里插入独立的赌博广告分片。NeoTV 在播放器数据源层对播放列表文本做拦截与重写，**播放前即剔除广告段**，用户无感知：

- **过滤规则**（保守，宁可漏删也不误删正片）：
  1. 分片地址含 `/adjump/` 的广告分片（暴风系源）；
  2. 被两个 `#EXT-X-DISCONTINUITY` 夹住、组内同目录且目录与前后正片分片不同的短分片组（总时长 ≤ 90 秒、≤ 20 片，覆盖换日期目录插播的源）。
- **删除广告分片时同步移除包裹它的 `DISCONTINUITY` 标记**，避免留下空的分段标记；前后正片分片在流上本就连续，直接拼接不产生黑屏或卡顿。
- **只处理点播（含 `#EXT-X-ENDLIST` 的媒体列表）**：master 多码率列表、直播 m3u8、ts / mp4 等分片请求全部原样透传，不额外发请求、不代理流量。
- **无命中即透传**，不影响正常源；剔除后播放器总时长按去广告后的净时长显示，起播略快且少下载广告流量。
- **已知影响**：升级前按含广告时间记录的历史进度，在去广告线路续播时可能偏移（最多为被删广告总时长，例如暴风源 3 处 × 25.7 秒 ≈ 77 秒）；新记录的进度准确。

实现见 `player/HlsAdFilter.kt`（播放列表重写）与 `player/AdFilteringDataSource.kt`（数据源拦截），在 `player/PlayerManager.kt` 中包在 `DefaultDataSource` 外层。

### 收藏 / 历史
- 收藏与历史分 Tab 展示；卡片长按确认键或按遥控器菜单键可视删除按钮，支持单条删除与清空。
- 删除确认后不会误触进入相邻卡片详情页。
- 历史页顶部统计条：本月已看、最常看类型、累计观看时长（按月 / 总累计）。

### 电视直播
- **多直播源管理**：内置「IPTV」（公开源）与「动态源」（宝盒直播聚合）两个预设源，另可添加任意自定义 m3u / m3u8 / TVBox txt 源。
- 源列表一行两个卡片，点选即切换频道列表，切换后进直播页就是新源频道并从第一个频道开始；自定义源长按确认键删除，预设源不可删。
- 支持 m3u/m3u8（`#EXTINF` + `group-title`）与 TVBox txt（`频道名,地址` + `#genre#`）两种订阅格式，同名频道自动合并为多线路备用地址。
- 频道面板：左侧分组、右侧频道，焦点项始终保持居中；频道按左键回到当前分组、分组按右键回到当前频道、切换分组后第一个频道获焦。
- 播放器支持 https→http 跨协议 302 重定向（虎牙等直播流），无需浏览器即可播放。
- 不使用占位测试频道：所有直播源都不可用时直播页显示「暂无直播频道」空态，可在直播源管理中切换公开源或添加自定义源。

### 音乐（QQ 音乐）
- 首页：**推荐歌单**（模糊底卡片、横向滚动、焦点居中）、**新歌速递**（三列网格）、**精选 MV**（16:9 卡片）、**排行榜**（毛玻璃面板）；新歌 / MV 两块限高、块内滚动。
- 全屏播放器：旋转唱片封面、同步歌词、可拖动进度条、播放队列抽屉、播放模式切换（列表循环 / 单曲循环 / 随机）、播放 MV、专辑 / 歌手快捷入口。
- 专辑 / 歌手 / 榜单详情页与独立搜索页；底部迷你播放条，退出后保留队列与进度，下次进入可续播。
- 曲库、歌单、榜单、搜索与 MV 均来自 QQ 音乐公开免登录接口，无需登录。

### 设置
- **6 套主题配色**：主色 / 辅助色 / 背景统一由主题系统管理，切换后立即生效并本地保存。
- **播放源管理**：展示 19 个内置聚合源；支持添加自定义 CMS 播放源。
- **直播源管理**：多源列表（内置 + 自定义），添加时填写「名称 + 地址」，点选切换、长按删除。
- **手机扫码填写**：「添加直播源」与「添加自定义播放源」弹窗均显示二维码与临时局域网地址，手机扫码后在浏览器粘贴长链接一键发送到电视并自动回填；电视端临时服务随弹窗关闭而停止，无需新增依赖或登录。
- **检查更新**：从内置地址读取 `version.json`，发现新版本后在 App 内下载 APK 并调起安装，全程不打开浏览器（详见下方「发布与更新」）。
- **网络诊断**：显示本机 IP，并发探测豆瓣、片源等关键接口连通性，并可一键清理图片缓存。
- **关于**：版本信息与免责声明弹窗。
- 所有文本输入均使用弹窗 / 明确输入态，列表滚动时不会误触键盘。

### 焦点与遥控器
- 全局统一的焦点视觉：渐变边框（白高光 → 主强调色 → 辅助色 → 白高光）、缩放与光晕。
- 方向键越界拦截、焦点记忆、自动将焦点项滚动到可视区中央。
- 页面顶部回滚：焦点回到首行或继续按上键时，列表平滑回到顶部。

## 🛠️ 技术栈

| 分类 | 选型 |
| --- | --- |
| 语言 | Kotlin |
| UI | Jetpack Compose、Material 3、Compose for TV (`androidx.tv:tv-material`) |
| 播放器 | AndroidX Media3 ExoPlayer（含 HLS 扩展） |
| 网络 | OkHttp、Gson、协程并发 / Flow |
| 图片 | Coil Compose（豆瓣海报带 Referer） |
| 构建 | Gradle Wrapper + Android Gradle Plugin，JDK 17 |
| 最低系统 | Android 7.0 (API 24)，Target SDK 35 |
| 音乐数据 | QQ 音乐免登录公开接口（歌单 / 榜单 / 搜索 / MV） |

## 🧩 项目结构

```text
NeoTV/
├── app/
│   ├── build.gradle.kts               # 模块配置、依赖、版本号
│   └── src/main/
│       ├── AndroidManifest.xml        # TV / 普通桌面启动入口、网络权限
│       ├── java/com/neotv/app/
│       │   ├── MainActivity.kt        # 入口 Activity、开屏与全局按键分发
│       │   ├── config/
│       │   │   └── AppConfig.kt       # 豆瓣接口、内置播放源、直播预设源、更新地址、代理
│       │   ├── data/
│       │   │   ├── AppStore.kt        # 本地偏好、主题、收藏、历史、自定义源、直播源
│       │   │   ├── DoubanApi.kt       # 豆瓣 rexxar 接口
│       │   │   ├── RecommendPager.kt  # 推荐分页（突破 500 条限制）
│       │   │   ├── MediaRepository.kt # 影视详情 / 搜索
│       │   │   ├── PlaySourceRepository.kt # 多源并发检索与解析
│       │   │   ├── LiveRepository.kt  # 直播频道 / m3u + TVBox txt 解析
│       │   │   ├── MusicRepository.kt # QQ 音乐接口（推荐歌单 / 新歌 / MV / 榜单 / 搜索 / 播放链接）
│       │   │   └── UpdateManager.kt   # App 内自更新：读 version.json、下载 APK、调起安装
│       │   ├── focus/                 # 焦点边界状态与焦点记忆
│       │   ├── model/                 # 影视、推荐、观看记录数据模型
│       │   ├── player/
│       │   │   ├── PlayerManager.kt          # ExoPlayer 管理
│       │   │   ├── HlsAdFilter.kt            # HLS 播放列表广告分片过滤规则
│       │   │   └── AdFilteringDataSource.kt  # 数据源层拦截 m3u8 并重写
│       │   ├── theme/                 # 6 套主题、设计规范、焦点常量
│       │   └── ui/
│       │       ├── NeoTVApp.kt        # 页面路由与全局状态
│       │       ├── MusicScreen.kt     # 音乐首页 / 搜索 / 榜单 / 迷你播放条
│       │       ├── MusicPlayerView.kt # 全屏播放器（唱片、歌词、控制条、队列、播放模式）
│       │       ├── MusicCatalogView.kt# 专辑 / 歌手 / 歌单详情
│       │       ├── MusicMvView.kt     # MV 播放页
│       │       ├── CinemaBackdrop.kt  # 影院氛围底图与毛玻璃底
│       │       ├── HomeScreen.kt      # 首页
│       │       ├── RecommendScreen.kt # 发现推荐
│       │       ├── SearchScreen.kt    # 搜索
│       │       ├── DetailScreen.kt    # 详情与选集
│       │       ├── PlayerScreen.kt    # 播放器与控制层
│       │       ├── PlayerEpisodePanel.kt # 选集弹窗
│       │       ├── PlayerSkipPanel.kt # 跳过片头片尾弹窗
│       │       ├── NetworkDiagDialog.kt # 网络诊断弹窗
│       │       ├── LibraryScreen.kt   # 收藏 / 历史
│       │       ├── LiveScreen.kt      # 直播
│       │       ├── SettingsScreen.kt  # 设置 / 关于 / 弹窗输入
│       │       ├── FocusWidgets.kt    # 统一可聚焦组件 FocusableItem
│       │       └── TvScroll.kt        # 电视焦点滚动、回顶工具
│       └── res/                       # 图标、启动图、Banner、颜色与主题
├── gradle/wrapper/                    # Gradle Wrapper
├── build.gradle.kts                   # 全局构建配置
├── settings.gradle.kts
├── gradle.properties
├── version.json                       # 版本清单（发布更新时改这里，见「发布与更新」）
├── publish-release.sh                 # 一键发布脚本（Git Bash 运行，需能访问平台 API）
├── app/neotv-release.jks              # 本地正式版签名密钥（已 gitignore，不随仓库分发）
├── CHANGELOG.md                       # 版本更新记录
├── LICENSE
└── README.md
```

## 📦 环境要求

- Android Studio（建议使用支持 AGP 与 Compose 的最新稳定版）
- **JDK 17**（项目使用 `jvmTarget = 17`）
- Android SDK：`compileSdk = 36`、`targetSdk = 35`、`minSdk = 24`
- 可选：Android TV 模拟器或支持 ARM / x86 的电视盒子 / MuMu 模拟器

> 项目自带 Gradle Wrapper（Gradle 9.3.1），无需手动安装 Gradle。

## 🚀 快速开始

### 1. 克隆项目

```bash
git clone https://github.com/YUN73R/NeoTV.git
cd NeoTV
```

### 2. 配置本地 SDK 与 JDK

在项目根目录创建 `local.properties`（该文件已被 `.gitignore` 忽略）：

```properties
sdk.dir=C\:\\Users\\你的用户名\\AppData\\Local\\Android\\Sdk
```

`gradle.properties` 中带有一行本机 JDK 路径配置：

```properties
org.gradle.java.home=C:\\Program Files\\Eclipse Adoptium\\jdk-17.0.19.10-hotspot
```

请将其改为你自己的 **JDK 17** 路径，或删除这一行并确保环境变量 `JAVA_HOME` 指向 JDK 17。

### 3. 构建正式包（Release APK）

Windows / Linux / macOS：

```bash
./gradlew assembleRelease
```

正式包产物位置：

```text
app/build/outputs/apk/release/neotv-<versionName>-<versionCode>.apk
```

> 发布到 Release 时附件名统一改为 `app-release.apk`（与 `version.json` 的 `apkUrl` 末尾一致）。
>
> 正式包通过 `ndk.abiFilters` 仅打包 ARM 架构（`arm64-v8a` / `armeabi-v7a`），不包含 x86 / x86_64 原生库。

> 说明：项目已在 `app/build.gradle.kts` 配置正式签名（`app/neotv-release.jks`，别名 `neotv`）。密钥文件和口令均**不进仓库**，打包前需在本机 `~/.gradle/gradle.properties`（或环境变量 `NEOTV_STORE_PASSWORD` / `NEOTV_KEY_PASSWORD`）配置：
>
> ```properties
> neotv.storePassword=你的仓库口令
> neotv.keyPassword=你的密钥口令
> ```
>
> 未配置时 `assembleDebug` 正常，`assembleRelease` 会因空口令失败以避免误发未签名包。若构建时报 lint 依赖缺失（离线环境），构建配置中已关闭 release 的 lintVital 检查。
>
> **请妥善保管 `neotv-release.jks` 与口令**：以后每次更新都必须用同一个密钥签名，否则用户安装新版会因签名不一致而失败（`INSTALL_FAILED_UPDATE_INCOMPATIBLE`）。

### 4. 安装到设备

确保已开启 ADB 调试并连接设备：

```bash
adb install -r app/build/outputs/apk/release/neotv-*.apk
```

多设备时指定序列号：

```bash
adb devices
adb -s <设备序列号> install -r app/build/outputs/apk/release/app-release.apk
```

如果需要用于本地调试的 Debug 包，可执行 `./gradlew assembleDebug`，产物位于 `app/build/outputs/apk/debug/app-debug.apk`。
也可以直接在 Android Studio 中点击 Run 运行到 TV 模拟器或真机。

## ⚙️ 配置说明

### 自定义播放源

在「设置 → 播放源 → 添加自定义播放源」中填写：

- **名称**：用于展示的名称
- **接口地址**：CMS 采集接口根地址，不要带 `/api.php`

接口约定（与内置源一致）：

```text
搜索：{api}/api.php/provide/vod/?ac=videolist&wd={关键词}
```

- 返回 JSON 的 `list[].vod_douban_id` 用于与豆瓣条目对齐；
- `list[].vod_play_url` 使用 `$$$` 分隔线路、`#` 分隔集数、`$` 分隔「集名,播放地址」；
- 查询时会与内置 19 个聚合源并发搜索，支持直连与代理双通道，谁先返回可用线路即采用。

### 直播源

在「设置 → 直播源」中管理，一行两个卡片：

- **内置源**：`IPTV`（公开直播源）、`动态源`（宝盒直播聚合），点选即切换，不可删除；
- **添加自定义源**：点「+ 添加直播源」，填写**名称**和完整地址（m3u / m3u8 / TVBox txt 均可），保存后自动加入列表并切到该源；
- **删除自定义源**：聚焦该源卡片，长按确认键；
- 每次换源后进直播页即显示新源频道，并从第一个频道开始播放。

### 版本号

- 当前版本在 `app/build.gradle.kts` 的 `versionCode` / `versionName` 中维护；
- 更新检查逻辑见下方「发布与更新」。

## 🚩 发布与更新

### 更新机制总览

App 的「检查更新」是**内置地址、对用户不可见**的，用户只需点「设置 → 检查更新」。整体链路：

```text
App 内置 UPDATE_INFO_URL（version.json 直链）
        │
        ├─ 读取 version.json → 比较 versionCode
        │     ├─ 有新版：弹窗显示更新说明 + 「立即更新」
        │     └─ 无新版：提示已是最新版本
        │
        └─ 点「立即更新」→ 下载 apkUrl 指定的 APK → 调起系统安装器
```

- **版本清单地址**：`AppConfig.UPDATE_INFO_URL`，内置常量，用户看不到也不用填。
- **版本清单文件**：项目根目录 `version.json`，需上传到清单地址指向的位置。
- **APK**：上传到 Releases 附件（`version.json` 的 `apkUrl` 指向该附件直链）。

### version.json 格式

```json
{
  "versionCode": 3,
  "versionName": "1.2.0",
  "apkUrl": "https://gitee.com/YUN73R/NeoTV/releases/download/v1.2.0/app-release.apk",
  "changelog": "1. 本次更新内容\n2. 另一条更新内容"
}
```

| 字段 | 说明 |
| --- | --- |
| `versionCode` | 整数，**必须等于本次发布 APK 的 versionCode**（即 `app/build.gradle.kts` 里的值）。用户装完 APK 后就是这个版本，只有相等才不会重复提示更新。**发版时递增**。 |
| `versionName` | 展示给用户的版本号，如 `1.0.0`，与 `app/build.gradle.kts` 保持一致 |
| `apkUrl` | APK 直链；写完整 http(s) URL 直接用，写相对文件名则相对 version.json 所在目录解析 |
| `changelog` | 更新说明，弹窗里展示，用 `\n` 换行 |

> ⚠️ **最常见的坑**：`version.json` 的 `versionCode` 必须 **等于**（不是大于）APK 里的值。
> 若写成更大：用户装完 APK 后仍是旧 code，检查更新会永远提示"有新版本"→ 下载同一个包 → 死循环。
> 判断更新的逻辑是：`version.json.versionCode > 用户手机上 APK 的 versionCode`。装完新版后两者相等，就不再提示。

### 当前仓库的配置（GitHub 源 + Gitee 镜像）

- **GitHub** `YUN73R/NeoTV` 是**源仓库**，维护代码、`version.json`；
- **Gitee** `YUN73R/NeoTV` 是 GitHub 的**同步镜像**（自动或手动同步；若未自动跟进，用 `~/.gitee_token` 直接 `git push https://gitee.com/YUN73R/NeoTV.git main` 并核对 tag）；
- App 内置更新地址：`https://gitee.com/YUN73R/NeoTV/raw/main/version.json`（Gitee 国内可达）；
- APK 放在 **Gitee Releases 附件**（标签 `v<versionName>`，文件名 `app-release.apk`），`version.json` 的 `apkUrl` 指向该直链。

完整版本记录见 [CHANGELOG.md](CHANGELOG.md)。

> **为什么 APK 放 Releases 而不是仓库根目录？**
> Gitee 免费版对 raw 直链的大文件（APK 约 12MB）会返回 `403 large file require login`，匿名下载不了；Release 附件直链可以免登录下载。所以 `version.json`（小文件）走 raw，APK 走 Release 附件。

### 发版铁律（先记住这三条）

1. **versionCode 两处相等**：`app/build.gradle.kts` 的 `versionCode` = `version.json` 的 `versionCode`，且每次发版 +1。
2. **标签三处一致**：`version.json` 的 `apkUrl` 里的标签 = Gitee Release 的标签 = `v<versionName>`；附件文件名统一 `app-release.apk`。
3. **先传包后推送**：先把 APK 传到 Release，再 `git push` version.json（顺序反了会有短暂 404）。

### 发一个新版本的完整流程（照着勾）

以发 **v1.2.0（versionCode=3）** 为例：

- [ ] **1. 改 APK 版本号** — 文件 `app/build.gradle.kts`（注意是 `app/` 目录下那个，不是根目录的）：
      ```kotlin
      defaultConfig {
          versionCode = 3        // 递增
          versionName = "1.2.0"
      }
      ```

- [ ] **2. 改版本清单** — 文件 `version.json`（项目根目录），三个字段都要改：
      ```json
      {
        "versionCode": 3,
        "versionName": "1.2.0",
        "apkUrl": "https://gitee.com/YUN73R/NeoTV/releases/download/v1.2.0/app-release.apk",
        "changelog": "1. 本次更新内容\n2. 另一条"
      }
      ```
      ⚠️ `versionCode` 必须与第 1 步**相等**；`apkUrl` 里的 `v1.2.0` 就是第 4 步要建的 Release 标签。

- [ ] **3. 打包** — 在项目根目录执行：
      ```bash
      ./gradlew assembleRelease
      ```
      产物：`app/build/outputs/apk/release/neotv-<versionName>-<versionCode>.apk`（已签名，可直接安装）。

- [ ] **4. 上传 APK 到 Gitee Release** — 网页操作 `https://gitee.com/YUN73R/NeoTV/releases`：
      - 新建 Release，标签填 `v1.2.0`（与 `apkUrl` 一致）；
      - 附件上传第 3 步的产物，**文件名保持 `app-release.apk`**（与 `apkUrl` 末尾一致）。
      - 若是更新已有版本的包：先删旧附件再传新的。

- [ ] **5. 推送到 GitHub** — 源仓库，Gitee 镜像会自动同步：
      ```bash
      git add app/build.gradle.kts version.json
      git commit -m "release: v1.2.0"
      git push
      ```
      等片刻确认 `https://gitee.com/YUN73R/NeoTV/raw/main/version.json` 已同步为新内容。
      > 若 Gitee 配置为「手动镜像」，需到 Gitee 仓库镜像管理点同步，或用 `~/.gitee_token` 直接 `git push https://gitee.com/YUN73R/NeoTV.git main`，并确认 tag `v<versionName>` 与 GitHub 一致。

- [ ] **6. 验证** — 装旧版点「设置 → 检查更新」→ 应弹 v1.2.0 → 下载安装 → 装完后再检查应提示"已是最新版本"（不再循环）。

### 版本号对照表（一眼看懂三者关系）

| 位置 | 本次值 | 作用 |
| --- | --- | --- |
| `app/build.gradle.kts` → `versionCode` | 3 | APK 装到用户手机后的真实版本 |
| `version.json` → `versionCode` | 3 | App 判断有无新版的依据（**必须等于上一行**） |
| `version.json` → `apkUrl` 标签 | `v1.2.0` | 决定去哪个 Release 下载 |
| Gitee Release 标签 | `v1.2.0` | **必须等于上一行** |
| Gitee Release 附件名 | `app-release.apk` | **必须等于 apkUrl 末尾的文件名** |

> 装完后"是否还提示更新"的判断：`version.json.versionCode > 手机里 APK 的 versionCode`。
> 相等 = 不提示（正确）；version.json 更大 = 一直提示（死循环，检查上面表格哪行没对齐）。

### 一键发布脚本（可选）

`publish-release.sh` 可用 Git Bash 一键创建 Release 并上传 APK，无需浏览器手动传：

```bash
# Git Bash 里执行（不是 PowerShell）
bash publish-release.sh github    # 发布到 GitHub Releases
bash publish-release.sh gitee     # 发布到 Gitee Releases
```

- 版本号、tag（`v<versionName>`）、更新说明都从 `version.json` 读取；
- APK 按 `version.json` 精确匹配 `app/build/outputs/apk/release/neotv-<versionName>-<versionCode>.apk`，再以 `app-release.apk` 上传；
- GitHub token 从 git 凭据读取，Gitee token 从环境变量 `GITEE_TOKEN` 或 `~/.gitee_token` 读取；
- 需能访问对应平台 API（`api.github.com` / `gitee.com/api/v5`）；网络不通时脚本会明确提示，不会静默失败。

> Windows 上 `.sh` 脚本要用 **Git Bash** 运行；在 PowerShell 里直接 `.\publish-release.sh` 会弹出「选择应用打开」对话框。

> **关于「ping 通但脚本报网络不通」**：若本机走代理且代理对 HTTPS 做了中间人（MITM），Windows 版 curl（schannel）会因 `CRYPT_E_NO_REVOCATION_CHECK`（无法检查证书吊销）握手失败，curl 返回 000，看起来像网络不通。脚本已自动探测并对此类 curl 加 `--ssl-no-revoke` 参数解决。若你的 curl 不支持该参数，脚本会自动不加。手动排查时可用 `curl -v https://api.github.com` 看具体报错。

### 换成自己的更新地址

1. 把 `version.json` 和 APK 放到自己的公开仓库 / 服务器；
2. 改 `AppConfig.UPDATE_INFO_URL` 为 `version.json` 的直链；
3. 改 `version.json` 的 `apkUrl` 为 APK 直链；
4. 重新打包正式版。

## 🎨 交互与开发约定

- 所有可聚焦项统一使用 `FocusableItem`，不要在业务页面单独写 `clickable` + `focusable`。
- 焦点视觉统一走 `TvFocus` 与 `NovaDimens` 常量，不在页面里散落硬编码数值。
- 列表页使用 `TvScroll.kt` 的居中滚动与 `TopScrollController`，保证焦点项始终落在可视区安全范围内。
- 主题配色统一读取 `NovaTheme.palette` 中的 `accent` / `accentEnd` / `secondary`，不要固定写死颜色值。
- 涉及输入框的交互需管理软键盘显示生命周期，返回键优先收键盘 / 关闭弹层，不直接退出页面。

## ⚠️ 免责声明

- NeoTV 仅作为影视信息检索与播放工具，**不存储、不上传、不分发任何视频内容**。
- 应用展示的影视信息与评分来自豆瓣公开页面接口；播放线路与直播流均来自第三方公开接口或用户自行配置的源。
- 所有内容均来自网络，仅供学习与研究使用，不得用于商业用途。如有侵权，请联系相应内容提供方处理。
- 使用本项目产生的一切后果由使用者自行承担，开发者不对使用者的任何行为负责；请遵守当地法律法规。

## 📄 开源协议

本项目基于 [MIT License](LICENSE) 开源。

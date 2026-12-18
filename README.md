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

<div style="display: flex; align-items: center;gap: 10px;height: 60px"><img src="./app/src/main/res/drawable-nodpi/player_brand.png" style="height:40px" /><span style="font-size: 22px; font-weight: 600; margin-left: 8px">NeoTV<span></div>

NeoTV 是一个面向 **Android TV / 电视盒子** 的免费影视聚合应用，使用 **Kotlin + Jetpack Compose for TV** 原生开发。界面与交互参考极光 TV：海报推荐、豆瓣影视信息、多源聚合播放、电视直播、收藏与历史、主题配色，并针对遥控器方向键与焦点做了完整适配。

> 本项目内容均来自网络公开接口，不存储、不上传、不分发任何视频文件，仅用于学习与技术研究。

<details>
  <summary>点击查看项目封面图</summary>
  <img align="center" src="./app/src/main/res/drawable-xhdpi/banner.png" alt="项目截图" style="max-width:600px">
</details>

## ✨ 功能特性

### 首页 / 推荐
- 顶部品牌栏 + 频道导航，遥控器焦点上下左右平滑移动，支持跨行循环与回到页面顶部。
- 「豆瓣热播」海报行与 Banner 轮播，卡片展示评分角标、年份 / 地区 / 类型等信息。
- **发现推荐**：按分类（电影 / 剧集 / 综艺等）、类型、地区、年代、排序多维筛选；突破豆瓣接口单次约 500 条的限制，采用多子查询 + 年代分桶分页，可持续加载。

### 搜索与详情
- 顶部搜索框支持键盘输入、发起搜索与结果网格展示。
- 详情页展示海报、评分、简介、风格标签，异步聚合查询各播放源，边查边显示命中线路。
- 支持选集（剧集 / 多线路），优先 m3u8，兼容 mp4 线路。

### 播放器
- 基于 **AndroidX Media3 ExoPlayer**，支持 HLS (m3u8) 与渐进式视频。
- 遥控器交互：
  - 按返回键先隐藏控制层，再按一次退出播放器；
  - 控制按钮聚焦仅显示主题色背景，不额外画边框；
  - 进度条聚焦加粗并高亮时间，支持快进 / 快退；
  - 倍速切换（最右侧倍速按钮，按确认键循环）；
  - 续播提示：存在上次进度时显示「上次看到 xx:xx，继续观看」与「从头开始」，5 秒无操作自动消失；
  - 暂停 / 播放、缓冲提示、切换线路或选集均可在遥控器上完成。
- 开始播放后才写入历史记录，历史保存播放进度与当前选集，退出播放器不会重复请求片源。

### 收藏 / 历史
- 收藏与历史分 Tab 展示；卡片长按确认键或按遥控器菜单键可视删除按钮，支持单条删除与清空。
- 删除确认后不会误触进入相邻卡片详情页。

### 电视直播
- 内置公开测试直播频道，支持自定义 m3u / m3u8 直播源地址。
- 设置页修改 m3u 地址以弹窗填写，留空保存可恢复默认测试频道。

### 设置
- **6 套主题配色**：主色 / 辅助色 / 背景统一由主题系统管理，切换后立即生效并本地保存。
- **播放源管理**：展示 19 个内置聚合源；支持添加自定义 CMS 播放源；favicon 式小色板预览当前主题。
- **直播 m3u 地址**配置。
- **关于**：检查更新（查询 GitHub Releases）、关于我们、版本信息与免责声明弹窗。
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

## 🧩 项目结构

```text
NeoTV/
├── app/
│   ├── build.gradle.kts               # 模块配置、依赖、版本号
│   └── src/main/
│       ├── AndroidManifest.xml        # TV / 普通桌面启动入口、网络权限
│       ├── java/com/neotv/demo/
│       │   ├── MainActivity.kt        # 入口 Activity、开屏与全局按键分发
│       │   ├── config/
│       │   │   └── AppConfig.kt       # 豆瓣接口、内置 19 个播放源、代理、测试流
│       │   ├── data/
│       │   │   ├── AppStore.kt        # 本地偏好、主题、收藏、历史、自定义源
│       │   │   ├── DoubanApi.kt       # 豆瓣 rexxar 接口
│       │   │   ├── RecommendPager.kt  # 推荐分页（突破 500 条限制）
│       │   │   ├── MediaRepository.kt # 影视详情 / 搜索
│       │   │   ├── PlaySourceRepository.kt # 多源并发检索与解析
│       │   │   └── LiveRepository.kt  # 直播频道 / m3u 解析
│       │   ├── focus/                 # 焦点边界状态与焦点记忆
│       │   ├── model/                 # 影视、推荐、观看记录数据模型
│       │   ├── player/
│       │   │   └── PlayerManager.kt   # ExoPlayer 管理
│       │   ├── theme/                 # 6 套主题、设计规范、焦点常量
│       │   └── ui/
│       │       ├── NeoTVApp.kt        # 页面路由与全局状态
│       │       ├── HomeScreen.kt      # 首页
│       │       ├── RecommendScreen.kt # 发现推荐
│       │       ├── SearchScreen.kt    # 搜索
│       │       ├── DetailScreen.kt    # 详情与选集
│       │       ├── PlayerScreen.kt    # 播放器与控制层
│       │       ├── LibraryScreen.kt   # 收藏 / 历史
│       │       ├── LiveScreen.kt      # 直播
│       │       ├── SettingsScreen.kt  # 设置 / 关于 / 弹窗输入
│       │       ├── FocusWidgets.kt    # 统一可聚焦组件 FocusableItem
│       │       └── TvScroll.kt        # 电视焦点滚动、回顶工具
│       └── res/                       # 图标、启动图、Banner、颜色与主题
├── gradle/wrapper/                    # Gradle Wrapper
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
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
git clone <你的仓库地址>/NeoTV.git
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
app/build/outputs/apk/release/app-release.apk
```

> 说明：当前项目未配置正式签名，执行 `assembleRelease` 默认会生成未签名包 `app/build/outputs/apk/release/app-release-unsigned.apk`；使用 Android Studio 或 `signingConfigs` 配置正式签名后，产物即为 `app-release.apk`。未签名包需要先签名才能安装到设备。

### 4. 安装到设备

确保已开启 ADB 调试并连接设备：

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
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

### 直播 m3u 地址

在「设置 → 直播 m3u 地址 → 设置 / 修改 m3u 地址」中填写完整 m3u / m3u8 订阅地址并保存。留空保存则恢复使用内置公开测试频道。

### 版本号与检查更新

- 当前版本在 `app/build.gradle.kts` 的 `versionName` / `versionCode` 中维护。
- 「设置 → 关于 → 检查更新」会请求 GitHub 仓库 `YUN73R/neotv` 的最新 Release 并比较版本号；如需指向自己的仓库，请修改 `SettingsScreen.kt` 中的 `fetchLatestRelease()` 地址。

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

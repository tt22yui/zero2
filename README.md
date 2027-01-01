# zero2

一个用 Kotlin + Compose 写的 Android TV 启动器。横向单排图标、焦点始终居中，背景是一条由「你装了哪些应用」决定的色带。

**中文** | [English](README.en.md)

![Android 6.0+](https://img.shields.io/badge/Android-6.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin 2.1](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)
![Compose BOM 2024.12](https://img.shields.io/badge/Compose-BOM%202024.12-4285F4)
![minSdk 23](https://img.shields.io/badge/minSdk-23-lightgrey)

替代电视盒子自带桌面用。装在盒子上设成默认 Home，遥控器左右选应用，Enter 打开。当前最新版本见 [Releases](https://github.com/tt22yui/zero2/releases)。

---

## 特性

- **单排布局**：一行图标横向排开，焦点项放大 14% 并衬 8% 透明白底圆角选框，非焦点压暗到 74%。焦点位置固定居中，列表在下面滚；应用不足一屏时整行水平居中、不滚动。
- **背景是纯函数**：色带只由「已安装应用的图标主色集合」决定。用哪个应用、用得多少、焦点在哪，都不影响背景的颜色与排列——顺序变了背景也逐像素不变。
- **真实应用列表**：走 `PackageManager` 查 launcher activity，图标解码成 Bitmap，主色在 IO 线程抽。不是预设名单。
- **frecency 排序**：常用应用往前推，半衰期 14 天，同分按拼音再按包名。只在回到桌面那一刻重排，打开应用时顺序不动。计数与最近使用时间落在 `SharedPreferences`（`zero2_prefs` 的 `frecency` 键），进程被杀、重启或换包安装后顺序不退回拼音。
- **应用列表落盘缓存**：扫描结果写到 `filesDir/app_cache/`（索引 + 图标原始像素），冷启动第一帧直接读缓存把桌面画出来，不再先闪加载动画；每次回到桌面仍会后台重扫校正，未更新的包复用图标与主色，开机 `BOOT_COMPLETED` 也会后台预热一次。
- **自适应图标**：三层（背景 / 前景 / 单色）+ API 23~25 回落 + 320×180 电视横幅。
- **尺寸跟随屏宽**：所有尺寸按 `屏宽dp / 1920` 换算，不同 dpi 的盒子上屏宽占比一致，不会出现「换个盒子一屏少两个图标」。
- **遥控器与鼠标都能用**：方向键走位，Enter 打开，鼠标悬停即聚焦。
- **有电池才显示电量**：右上角显示电池图标与百分比，充电中图标内叠一个小雷电，低电量（≤15%）变红；只有确认设备真的有电池才显示，电视盒子不显示也不占位。
- **空桌面也有样子**：一个可启动应用都没有时，正中是「种子」——一格 176 虚线框嵌四块白块 + 名字占位条，下面跟说明文案。空列表完全静止；只有首次扫描时的「正在读取应用」才带波浪与省略号动画。
- **零多余依赖**：只有 Compose、core-ktx、coroutines。不引 leanback，焦点逻辑自己写。

## 快速开始

### 环境要求

| 项 | 版本 |
| --- | --- |
| JDK | 17 |
| Android SDK | `platforms/android-36`，build-tools 35 或 36 |
| Gradle | 无需安装，wrapper 8.11.1 随仓库提供 |

SDK 路径不要写进仓库，用环境变量或 `local.properties`（两者都已在 `.gitignore` 里）：

```bash
export JAVA_HOME=<JDK 17 目录>
export ANDROID_HOME=<Android SDK 目录>
# 或者：echo "sdk.dir=<Android SDK 目录>" > local.properties
```

### 构建

```bash
./gradlew :app:assembleDebug --console=plain
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

第一次构建要拉 Compose 依赖，慢是正常的。`compileSdk = 36` 会有「未经测试的 compileSdk」告警，`gradle.properties` 里已用 `android.suppressUnsupportedCompileSdk=36` 消掉。

### 测试

```bash
./gradlew :app:testDebugUnitTest
```

十个单元测试钉住了最容易悄悄坏掉的约定：

- `BackdropArtTest` —— 背景的色标序列、签名、逐像素结果都只是「颜色多重集」的函数，与输入排列无关；增删一个应用必须让签名改变。
- `TokensTest` —— `Tokens.forScreenWidthDp` 的换算在 1080p @ 240dpi 下与旧的「写死 1.5」逐 token 等价。
- `BatteryTest` —— 「设备真带电池」的判定：真手机（报出合理电池电压）算有电池，只插电却上报 `present=true` 与非零主板温度的盒子被拒；内核 `/sys/class/power_supply` 无电池类型时直接隐藏；充电态（充电 / 已充满 / 任一供电来源）的判定。
- `EmptyStateTest` —— 加载中波浪与省略号的相位：峰值 / 回落关键帧位置准确，所有时刻都落在取值区间内。
- `AppCacheCodecTest` —— 应用缓存索引的编解码：逐字段往返一致（含转义字符），坏行与错误版本头（含旧版 v1）直接跳过。
- `IconSizingTest` —— 图标解码档位：按屏幕物理宽度在 192 / 256 / 384 / 512 中选最小够用的一档，覆盖焦点放大 1.14 倍。
- `VersionLineTest` —— 底部落款文案：右下版本行不带 debug 后缀；左下 DEBUG 行格式 `DEBUG 模式 IP：x.x.x.x`，取不到地址写「未连接」，两段颜色分开。
- `LocalIpTest` —— DEBUG 行 IP 的选取：Wi-Fi / 以太网优先于蜂窝与隧道，站点本地地址再加一档，跳过回环与链路本地地址。
- `FrecencyCodecTest` —— frecency 记录编解码：逐字段往返一致，旧版本头与坏行（非法分数、负时间、零次数）直接跳过。
- `FrecencyTest` —— frecency 计分与恢复：首次打开记 1 分、隔一个半衰期再打开先衰减再 +1；靠回调快照重建后次数与排序值不变；常用应用排在未用应用之前，同分按拼音；脏的初始记录被忽略。

### 安装到电视

盒子需要开启 adb 调试：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk

# 设为默认桌面（二选一，看系统版本）
adb shell cmd package set-home-activity com.tiantian.zero2/.MainActivity   # Android 10+
adb shell pm set-home-activity com.tiantian.zero2/.MainActivity            # 更老的系统
```

也可以在电视上打开应用，按提示选择「始终使用」。

> debug 包与 release 包签名不同，**不能互相覆盖安装**。换包前先 `adb uninstall com.tiantian.zero2`：隐藏集合与 frecency 计数都存在应用数据里，也会一起没掉。

## 交互

| 按键 | 行为 |
| --- | --- |
| `←` / `→` | 焦点左右移动，列表跟着滚，焦点项居中；应用不足一屏时整行居中、不滚动 |
| `Enter` / `OK` / `DPAD_CENTER` | 短按打开当前焦点应用；长按打开操作栏 |
| `MENU` | 打开当前焦点应用的操作栏 |
| 鼠标悬停 / 点击 | 聚焦 / 打开应用 |
| 鼠标右键 / 长按 | 打开操作栏 |
| 触屏左滑 / 右滑 | 轨道跟手移动，松手吸附到相邻应用；一次最多跨 3 格，滑不到半格不算 |
| 触屏轻点 | 打开应用；操作栏打开时点胶囊执行动作，点其它地方收起操作栏 |
| 触屏长按应用 | 按下轻微回弹，按住弹出操作栏 |

操作栏是应用的上下文菜单，`MENU` 键、遥控器长按 `OK`、鼠标右键、鼠标/触屏长按都通向它：隐藏、卸载，末项「显示已隐藏」列出被隐藏的应用供恢复。图标的先后不由用户手动指定——它就是使用频率的排序结果。**它是顶部的一条横带**，不是贴着鼠标往下长的那种下拉框：电视上没有鼠标，视线常落在画面上部，遥控器也只有方向键，所以动作横排、左右键选，`↑` / `↓` / `MENU` / 返回键退出；触屏点空白处或点别的图块同样收起。横带**不铺底色**——背景在那个位置照原样透出来，可读性由胶囊自己那层淡黑和标题的文字阴影承担。打开期间应用行高亮也收起，屏幕上同一时刻只留一个焦点。隐藏集合写在 `SharedPreferences`（`zero2_prefs`），重启后仍然生效；隐藏改变可见集合，背景因此重画是允许的。卸载走 `ACTION_DELETE`，由系统弹确认框，launcher 不静默删别人的包。

右上角在设备真有电池时显示电量（图标 + 百分比，≤15% 变红）；充电中（状态为充电 / 已充满，或任意供电来源插着）在电池体中央叠一个小雷电，并把填充压暗到 38%，满电时白闪电也能看清；无电池的盒子不显示，也不占位。判定不只看 `present`：要求合理范围内的电池电压，并核对内核 `/sys/class/power_supply` 有没有电池类型（目录不可读时退回广播判据）。温度不作证据——只插电的盒子也会报出非零的主板温度，挡掉这类 `present=true`、电压 0 的假电池。它是只读状态，不参与焦点，操作栏打开时收起。

系统设置没有独立入口，它就是桌面列表里的一个普通应用（`com.android.settings` 带 launcher 入口，照常出现在这一行里）；桌面上只剩应用行一个焦点区，没有右上角齿轮，`↑` / `↓` 不再切换焦点。右下角是一行版本字 `零桌面·zero2 by tiantian vX.Y.Z`（正式 / 测试包一致），debug 包左下角另有一行 `DEBUG 模式 IP：x.x.x.x`（Wi-Fi / 以太网 IPv4，每 3 秒刷新，没有可用地址时写「未连接」）；左上角的品牌字与左下角的时钟日期都不画了。

一个可启动的应用都没有时显示空状态：启动扫描期间四块白块依次起伏成波浪、名字条呼吸、省略号渐显；扫描结束仍为空就切成静态的「种子」（虚线框 + 四块白块 + 名字占位条）配说明文案。**空列表不挂任何循环动画**——静下来的一屏如果还在动，会被当成还在加载。

应用列表会落盘缓存（`filesDir/app_cache/`：`index.txt` 索引 + `icons/<包名>.bin` 原始 ARGB 像素）。冷启动在 `setContent` 之前同步读一次快照，第一帧就是带应用的桌面；随后 `onResume` 的完整扫描覆盖校正，`lastUpdateTime` 没变且磁盘上图标分辨率够用的包直接复用图标与主色，结果真变了才原子重写缓存；索引头升到 `v2`，旧版 192px 缓存自动失效重扫。`BOOT_COMPLETED` 接收器在开机后后台预热一次（`BootReceiver`，`goAsync`），进程被回收后再进桌面也能读到最新快照。图标存原始像素而非 PNG：主线程冷启动要同步解，十几张 PNG 在老机上解码近一秒，原始像素只是一次 `createBitmap` 拷贝。图标按屏幕物理宽度解码为 192 / 256 / 384 / 512 见方（1080p 是 192，4K 是 384），由 `Drawable.draw` 统一渲染，自适应图标前后景自己合成、低密度位图也按自身 density 缩放；低于该分辨率的旧缓存会在重扫时补写。

两侧渐隐只在「还能继续滚」的那一侧出现：滚到最左，左边的暗角自动消失，不留无意义的黑边。

## 设计

尺寸照 1920×1080 的画布定义，运行期按 `dpPerDesignPx = screenWidthDp / 1920` 换算成 dp。下表的数值是**设计像素**，实际 dp = 设计 px × 该系数。1080p @ 240dpi 时系数是 0.667，@ 320dpi 时是 0.5——图块跟着缩，屏宽占比不变。

| 项 | 取值 |
| --- | --- |
| 单元格 | 256 × 284（图标 160 居中，名字在下两行） |
| 图标 | 160，圆角 31 |
| 轨道留白 | 左右各 120 |
| 焦点态 | 放大 1.14 + 单元格 8% 透明白底圆角选框；无描边与光晕，名称不加粗、阴影不变 |
| 非焦点 | 压暗到 0.74 |
| 名称 | 32，最多两行，行宽 224，超出省略 |
| 两端渐隐 | 宽 150，`#080A0E` 85% → 透明 |
| 操作栏 | 顶部横带 152 高，**不铺底色**（背景照原样透出）；动作胶囊 56 高、左右各 34、项间距 20，常态玻璃蓝 `rgba(14,22,34,.62)` + 白 42% 描边，聚焦 `rgba(18,36,58,.86)` + 青描边 + 柔光；标题 27 号、72% 白 + 70% 黑文字阴影 |
| 版本行 | 右下角 20 号、40% 白，文字 `零桌面·zero2 by tiantian vX.Y.Z`（运行期读 versionName，正式 / 测试包一致），距右 112、距底 62 |
| DEBUG 行 | 仅 debug 包（`FLAG_DEBUGGABLE`）左下角 20 号：「DEBUG 模式」青色 `#7FEAFF`，` IP：x.x.x.x` 70% 白；距左 112、距底 62，与版本行镜像；IP 每 3 秒刷新，取不到写「未连接」；`INTERNET` 权限只放在 debug 源集 |
| 电量 | 右上角：图标 58×30、描边 3、文字 30 号（等宽数字）；≤15% 用 `#FF6B6B`，其余 74% 白；充电中体内叠高 0.76 图标高的雷电、填充透明度 ×0.38；无电池不占位；距顶 56、距右 64 |
| 空状态 | 种子框 176 圆角 34（白 17% 虚线，内底白 5%→1.5% 径向）；四块白块 30×30 圆角 8 间距 11（静止白 28%）；名字条 140×16 距框 24；文案主行 40/500（白 90%）、副行 26（白 46%） |
| 画布底色 | `#0D1016` |

### 背景为什么是「可见应用集合」的函数

屏幕底色是这台机器的长相。一个会随使用频率变化的家会让人不安——早上开机是暖的、晚上变成青的，用户第一反应不是「好智能」，而是「我是不是换了台设备」。图标顺序变是功能，底色变是性格。

所以只有五种情况允许重画背景：装应用、卸应用、隐藏应用、恢复隐藏、某个应用换了图标主色。名单没变时，背景不是「看起来一样」，是**同一个位图对象**，连淡入都不放。

做法（`app/src/main/java/com/tiantian/zero2/ui/Backdrop.kt`）：

1. 每个图标抽一个主色：32×32 抽样，剔掉透明、近灰、近黑、近白的像素后取平均；没有可用像素时退回整图平均，再没有用 `#2E2E38`。
2. 只压亮度、封顶饱和度，色相原样保留：`L = 0.21`、`S ≤ 0.55`、`H` 不动。压 HSV 的 V 会把暖色压成棕色，所以压 HSL 的 L。
3. 色标**按色相排序**铺成横带——这是「与使用顺序无关」的全部秘密：列表怎么重排，进来的颜色集合一样，排完的序列就一样。
4. **签名 = 色相排序后各色的 hex 拼串**。签名相同就复用上一张图，不同才重画并做 550ms 交叠淡入。

在 400×225 上逐像素计算（smoothstep 过渡、中心提亮、垂直衰减、加性光晕、掺 10% `#11141C`），再盒式模糊两遍、放大 1.12 铺满。

**边界**：色相排序不会消除所有跳变。一台机器上装的都是紫色应用，背景就是一片紫——这是它的长相，不是 bug。它只是把「多处互补色硬碰」合并成「一处同色系内的起伏」。

### 图标

图标就是桌面的缩略：深底 + 一条色带 + 一排纯白圆角块 + 一个焦点框。白块一律纯白，不取各应用的品牌色——快照只记形状和位置，不记配色。

| 层 | 文件 | 内容 |
| --- | --- | --- |
| background | `drawable/ic_launcher_background.xml` | 深底 + 色带（y 40..72，55% 不透明，铺满整宽） |
| foreground | `drawable/ic_launcher_foreground.xml` | 四块 13.5×13.5 + 焦点框圈住第二块 |
| monochrome | `drawable/ic_launcher_monochrome.xml` | 只留白块与焦点框（API 33+ 主题图标） |

两个必须踩住的点：

- **色带不能用矢量渐变**。`VectorDrawable` 的 `<gradient>` 要 API 24+，工程 `minSdk 23`，6.0 的盒子会通胀失败、图标变空。改用 `layer-list` + `<shape><gradient>`（`GradientDrawable` 从 API 1 就有）。
- **几何只有一份**。API 23~25 的回落图标直接 `<item android:drawable="@drawable/ic_launcher_foreground"/>` 复用前景层，不另画一套坐标。

白块全部落在 66dp 安全区内，OEM 换任何遮罩都不会切到。代价是四块挤在 66dp 里每块只有 13.5dp，缩到 24px 必然糊成一条虚线——这是四条腿的物理上限，不是画法问题；电视上图标从 48dp 起跳，不受影响。

横幅 `drawable/tv_banner.xml` 是 320×180，按 16:9 重排成 5 块、焦点框落在正中（4 块在 320 宽里只占中间 41%，两边各空三分之一，构图会散）。矢量图里画不了文字，应用名交给 launcher 自己渲染。

## 发布与签名

debug 包用的是 SDK 自动生成的 keystore，**每台机器生成的不一样**——换台电脑构建的包装不上去，只能先卸载。要给别的机器装或分发，就得自己签。

签名材料两样，都不入库：

| 东西 | 放在哪 | 说明 |
| --- | --- | --- |
| `*.jks` keystore | 仓库外 | 私钥。**丢了就永远无法再升级这个应用**，只能换包名重来 |
| `keystore.properties` | 仓库根（gitignored） | `storeFile` / `storePassword` / `keyAlias` / `keyPassword` |

```bash
keytool -genkeypair -v -keystore zero2-release.jks -storetype PKCS12 \
  -alias zero2 -keyalg RSA -keysize 2048 -validity 36500 \
  -dname "CN=zero2, OU=AndroidTV, O=zero2, C=CN"

./gradlew :app:assembleRelease
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

`validity 36500` 是 100 年——应用商店要求有效期足够长，别设短了。

**`keystore.properties` 缺失时 `assembleRelease` 不会失败**，只是产出未签名包，新克隆的机器和 CI 都能跑通。

推 `vX.Y.Z` 标签会触发 GitHub Actions：单测 → 出包 → `apksigner` 验签 → 改名为 `zero2-<versionName>.apk` → 挂到 Release。手动触发只出 Artifact 不发布。改名放在流水线而非 Gradle，因为 AGP 8.9 的 `VariantOutput` 没有 `outputFileName` 接口——**本地 `assembleRelease` 仍是 `app-release.apk`，这是预期行为**。

## 项目结构

```
zero2/
├── AGENTS.md                    # AI 编码助手的入口：红线、提交信息、文案口径、踩过的坑
├── ai/skills/release.md         # 发布（定版）流程
├── app/
│   ├── build.gradle.kts         # com.tiantian.zero2 / minSdk 23 / targetSdk 34 / compileSdk 36
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── res/             # 图标三层 + 回落 + 横幅 + strings/themes/colors
│       │   └── java/com/tiantian/zero2/
│       │       ├── MainActivity.kt        # 壳层：版本行 / DEBUG 行、按键、启动应用、重排时机
│       │       ├── data/InstalledApps.kt  # PackageManager 查询 + 图标解码 + 主色抽样（复用旧图标）
│       │       ├── data/AppPrefs.kt       # 隐藏集合（SharedPreferences）
│       │       ├── data/FrecencyStore.kt  # frecency 计数落盘（SharedPreferences）
│       │       ├── data/AppCache.kt       # 应用列表磁盘缓存（索引 + 原始像素图标）
│       │       ├── data/BootReceiver.kt   # 开机预热缓存（BOOT_COMPLETED）
│       │       ├── data/Battery.kt        # 电量读取与「真带电池」判定
│       │       ├── data/LocalIp.kt        # 本机局域网 IPv4 枚举与选取（DEBUG 行用）
│       │       └── ui/
│       │           ├── Theme.kt           # 设计 token 与屏宽换算
│       │           ├── Backdrop.kt        # 色标 / 色相排序 / 签名 / 绘制 + 淡入
│       │           ├── HomeRow.kt         # 单排 + 焦点 + 滚动 + 边缘渐隐
│       │           ├── EmptyState.kt      # 空状态种子 + 加载波浪
│       │           ├── BatteryIndicator.kt# 右上角电量图标与百分比
│       │           └── Frecency.kt        # 排序（半衰期 14 天）
│       ├── debug/AndroidManifest.xml # 仅 debug：DEBUG 行读网卡 IP 所需的 INTERNET 权限
│       └── test/                # BackdropArtTest / TokensTest / BatteryTest / EmptyStateTest / AppCacheCodecTest / IconSizingTest / VersionLineTest / LocalIpTest / FrecencyCodecTest / FrecencyTest
├── .github/workflows/release.yml
├── settings.gradle.kts          # 单 module
├── build.gradle.kts             # AGP 8.9.1 / Kotlin 2.1.10
└── gradle/ gradlew gradlew.bat
```

设计稿在 `prototype/`（单文件 HTML，可直接双击打开），**该目录不入库**——所以克隆下来只有代码，README 与注释里出现的取值就是完整依据。

## 已知限制

- **没有打开动画**：Enter 直接 `startActivity`，没有图标从图块飞到大屏中央的过渡。
- **操作栏是纯文字胶囊**：没有图标，也不支持拖动排序；隐藏的应用只能在「显示已隐藏」里逐个恢复。
- **焦点是「单一焦点节点 + 自己算索引」**：遥控器手感稳，代价是没有 Compose 默认的焦点搜索，也没有逐项的读屏语义。
- **背景位图在主线程生成**：400×225 逐像素 + 两遍模糊约 7ms，装/卸应用触发重画那一下有掉一帧的风险。
- **滚动时整排逐帧重组**：两侧渐隐在组合期读 `scroll.value`，360ms 滚动动画内每帧都让整排 `AppCell` 全量重组。弱盒子上「滚动一顿一顿」的嫌疑来源，尚未在真机确认。
- 一个包有多个 launcher activity 时只取第一个；应用名固定两行；只按 16:9 布局。

## 路线图

| # | 项 | 说明 |
| --- | --- | --- |
| 1 | 打开动画 | 量出图块位置，图标从图块飞到大屏中央再 `startActivity` |
| 2 | frecency 持久化 | **已实现**：`FrecencyStore` 把 `pkg → score\|lastUsedMs\|launches` 写到 `zero2_prefs` 的 `frecency` 键，每次打开应用后写回快照，冷启动读回 |
| 3 | 操作栏 | **已实现**：`MENU` / 长按 `OK` / 右键 / 鼠标长按打开，隐藏 / 卸载 / 恢复隐藏，隐藏集合走 `AppPrefs` 落盘 |
| 4 | 背景色标持久化 | 冷启动不必重新取色，开机就是昨天那个天色 |
| 5 | V2 / V3 | 应用超过三十个时单排要滚很远，先量真实机器上的数量再定 |
| 6 | 开机启动 | **已实现**：`BOOT_COMPLETED` 预热应用缓存（`BootReceiver` → `AppCache`），冷启动第一帧直接读快照 |
| 7 | 在线升级 | 自建下载通道，先定升级清单格式与签名校验 |
| 8 | 背景生成挪到后台 | `produceState` + `Dispatchers.Default`，注意淡入时序与首帧 |
| 9 | 滚动期不重组 | 渐隐改为绘制期读动画值，`AppCell` 的 lambda 加 `remember`，给 `AppEntry` 稳定的 `equals` |

## 许可证

本项目暂未附带许可证文件。

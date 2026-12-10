# zero2 · Android TV 启动器

用 Kotlin + Compose 写的 Android TV 桌面。这一轮先落地原型里的 **V1「带」**：横向单排、焦点居中、背景是一条由应用名单决定的色带。

原型先行，代码跟上：视觉与交互先在 `prototype/*.html` 里定，定完再落 Compose。这个仓库现在只有 V1，V2（网格）、V3（分栏）还停在原型。

> **`prototype/` 不入库**（`.gitignore` 已忽略）。它是本机的设计稿目录，App 不依赖其中任何文件；克隆下来只有代码。下文提到原型文件的地方，都是指向那份本机稿子——定稿的数值和取值理由都写在正文里，只看 README 也能改代码。

---

## 背景就是「你装了什么」

这一条是整台机器的地基，其余设计都从它推出来。

**语义**：背景是「当前可见应用**集合**」的函数。只有集合本身——装了哪些应用、各自图标什么颜色——进这个函数。使用频率不进，排序不进，焦点不进，时间不进。

**推论**：

- 用了一次应用，图标顺序可能变（frecency 会把它往前推），但**背景必须逐像素不变**。
- 只有四种情况允许背景重画：装应用、卸应用、隐藏应用、恢复隐藏的应用；再加上第五种：应用图标换了个主色。
- 名单没变时，背景不是「看起来一样」，是**同一个位图对象**，连淡入都不放。

**为什么这么较真**：屏幕底色是这台机器的「长相」。一个会随使用频率变化的家会让人不安——早上开机是暖的、晚上变成青的，用户第一反应不是「好智能」，而是「我是不是换了台设备」。图标顺序变是功能，底色变是性格。

**怎么做到的**（`app/src/main/java/com/tiantian/zero2/ui/Backdrop.kt`）：

1. 每个图标抽一个主色：32×32 抽样，剔掉透明、近灰（色度 < 26）、近黑（最亮通道 < 40）、近白（最暗通道 > 232）的像素，剩下取平均；一个彩色像素都没有时退回整图平均，再没有用 `#2E2E38`。
2. **只压亮度、封顶饱和度，色相原样保留**：`L = 0.21`、`S ≤ 0.55`、`H` 不动。压 HSV 的 V 会把暖色压成棕色，所以压 HSL 的 L。
3. **色标按色相排序**铺成横带。这一步是「与使用顺序无关」的全部秘密：无论列表怎么重排，进来的颜色集合一样，排完的序列就一样。
4. 相邻色标 smoothstep 过渡（段内接近纯色、段末才柔化）、每段中心提亮 `0.16`、垂直方向中间 1.0 到上下 0.60、中央一层二维高斯加性光晕 `+12`（中心 `(0.5, 0.55)`）、最后往 `#11141C` 掺 `10%`。
5. 在 400×225 上逐像素算，再盒式模糊（半径 5、两遍，约等于原型 `blur(22px)` 在 1920 宽屏上的效果），放大 `1.12` 倍铺满。
6. **签名 = 色相排序后各色值的 hex 拼串**。签名相同就直接复用上一张图；不同才重画，并做 550ms 两层交叠淡入。

**边界（诚实说）**：色相排序不会消除所有跳变。一台机器上装的都是紫色应用，背景就是一片紫，这是它的长相，不是 bug。它只是把「多处互补色硬碰」合并成「一处同色系内的起伏」。`prototype/extreme.html` 就是拿这个极端情况做对照的。

---

## 现在能跑什么

- 声明成桌面：`MAIN` + `HOME` + `DEFAULT`，可设为默认桌面；另外带一个 `LEANBACK_LAUNCHER` 入口，方便第一次在电视上把它选成默认。
- 读真实应用：`PackageManager.queryIntentActivities(ACTION_MAIN + CATEGORY_LAUNCHER)`，过滤掉自己，按包名去重；图标走 `ResolveInfo.loadIcon(pm)` → `Drawable` → `Bitmap`（自适应图标能正常画出来），取色在 IO 线程。manifest 里声明了 `<queries>`，否则 targetSdk 30+ 的包可见性过滤会让首次安装只看到两三个应用。
- 背景：按原型的思路重写了一遍，签名缓存生效；但**垂直衰减与光晕的实现与原型不同**（代码把暗角抬得更高 0.60、指数 1.5，光晕从乘法 `×1.18` 改成加性 `+12`，半径 0.42/0.34）——具体数值见下面「设计 token」表，以代码为准。
- 单排 + 焦点：左右走位、焦点项 `1.14` 放大 + 2px 白描边 + 10% 白底、非焦点压暗 `0.74`、轨道滚动让焦点居中、两端按 `scroll / maxScroll` 决定渐隐要不要出现。
- 排序：frecency，`score = 衰减到当下的值 + 1`，半衰期 14 天；同分按拼音，再同按包名。**只在回到桌面时重排**，打开应用的那一刻顺序一动不动。
- Enter 打开应用，`ActivityNotFoundException` / `SecurityException` 会被兜住并给一句提示。
- 应用数为 0 时不崩，屏幕中间写一句「没有找到可启动的应用」。
- 鼠标也能用：悬停即聚焦、点击即打开（评审时不必记按键）。

## 还不能跑什么

- **没有打开动画**。Enter 直接 `startActivity`，没有共享元素从图块飞到大屏中央那段。原型里有（`flyFromTile`），Compose 里成本高，这一版先不猜。
- **frecency 不持久化**。进程被杀就归零，冷启动顺序退化为按拼音。接口按最终形态留好了（`ui/Frecency.kt` 的 `record` / `rank` / `order`）。
- **没有操作栏**。原型里 M 键调出的「置顶 / 隐藏 / 卸载 / 增加」，这一版按 MENU 只弹一句「操作栏未实现」。
- 隐藏、卸载、开机启动、在线升级：都没做。
- **焦点是「单一焦点节点 + 自己算索引」**，不是每项一个 `focusable()`。遥控器手感由自己算，稳；代价是没有 Compose 默认的焦点搜索结果，也没有读屏软件能理解的逐项语义。
- 背景跨进程不缓存。每次冷启动重算一次 400×225（毫秒级），省掉一份要维护的持久化状态；代价是「图标主色变了」要到下次启动才反映出来。
- 同一个包有多个 launcher activity 时只取第一个（按包名去重）。
- 名字固定两行、超出省略；没有长按菜单、没有排序明细面板（原型按 D 看的那个）。
- 只按 16:9 布局。4:3 或竖屏不会崩，因为尺寸按屏宽换算；但留白比例没调过。
- **背景位图在主线程生成**。400×225 逐像素 + 两遍模糊，实测约 7ms，弱盒子估 30ms 以上；装/卸应用触发重画那一下有掉一帧的风险。这轮不挪线程（会引入异步 state，得同时改淡入的时序），留在路线图里。
- **滚动时整排在逐帧重组**。`HomeRow.kt` 两侧渐隐的 `animateFloatAsState` 的 targetValue 组合期读 `scroll.value`，360ms 的滚动动画里每一帧都会让整排 `AppCell` 全量重组；`AppCell` 的 lambda 每次新建、`AppEntry` 又带 `Bitmap?` 无法 skip。这是弱盒子上「滚动一顿一顿」的嫌疑来源，**尚未在真机验证**，路线图第 9 条。
- V2（网格）、V3（分栏）没落地。

---

## 交互（遥控器）

| 按键 | 行为 |
| --- | --- |
| `←` / `→` | 焦点左右移动，列表跟着滚，焦点项始终居中 |
| `Enter` / `OK` / `DPAD_CENTER` | 打开当前焦点应用 |
| `MENU` | 弹一句「操作栏未实现」 |
| 鼠标悬停 | 聚焦到该图块 |
| 鼠标点击 | 打开该应用 |

两端渐隐只在「还能继续滚」的那一侧出现：滚到最左，左边那条暗角自动消失，不留无意义的黑边。

---

## 构建

需要 JDK 17 与 Android SDK（`platforms/android-36`、build-tools 35 或 36）。Gradle wrapper 8.11.1 随仓库提供，不需要另外装 Gradle。这两个路径用环境变量指，别写进仓库：

```bash
export JAVA_HOME=<JDK 17 目录>
export ANDROID_HOME=<Android SDK 目录>

./gradlew :app:assembleDebug --console=plain
```

也可以在根目录放一份 `local.properties`（已被 `.gitignore` 忽略）写 `sdk.dir=<Android SDK 目录>`，效果一样。

产物：

```
app/build/outputs/apk/debug/app-debug.apk
```

装到电视上（盒子开了 adb）：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
# 设成默认桌面（二选一，看盒子的系统版本）
adb shell cmd package set-home-activity com.tiantian.zero2/.MainActivity   # Android 10+
adb shell pm set-home-activity com.tiantian.zero2/.MainActivity            # 更老的系统
```

第一次构建要下 Compose 依赖，慢是正常的；之后走缓存。`compileSdk = 36` 会有「未经测试的 compileSdk」告警，`gradle.properties` 里已用 `android.suppressUnsupportedCompileSdk=36` 消掉。

包名固定 `com.tiantian.zero2`，**刻意不是** `com.tiantian.zero`——同名不同签名会让覆盖安装直接失败，没必要跟自己抢这个位置。

### release 包与签名

`assembleDebug` 用的是 SDK 自动生成的 debug keystore：能装能用，但**每台机器生成的都不一样**，换台电脑构建出来的包装不上去（只能先卸载）。要给别的机器装、或者将来上架，就得自己签。

签名材料两样，**都不入库**：

| 东西 | 放在哪 | 说明 |
| --- | --- | --- |
| `*.jks` keystore | 仓库外，本机自定 | 私钥。**丢了就永远无法再升级这个应用**，只能换包名重来 |
| `keystore.properties` | 仓库根（已 `.gitignore`） | 四项：`storeFile` / `storePassword` / `keyAlias` / `keyPassword` |

```properties
# keystore.properties（不要提交）
storeFile=/绝对/路径/zero2-release.jks
storePassword=***
keyAlias=zero2
keyPassword=***
```

生成 keystore（密码自己定，并和上面两处一致）：

```bash
keytool -genkeypair -v -keystore zero2-release.jks -storetype PKCS12 \
  -alias zero2 -keyalg RSA -keysize 2048 -validity 36500 \
  -dname "CN=zero2, OU=AndroidTV, O=zero2, C=CN"
```

`validity 36500` 是 100 年——Google 要求有效期至少到 2033 年之后，别设短了。

```bash
./gradlew :app:assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

**`keystore.properties` 不存在时 `assembleRelease` 不会失败**，只是产出未签名包——新克隆的机器和 CI 都能跑通，不会卡在配置阶段。

CI 出的包不叫 `app-release.apk`：`.github/workflows/release.yml` 在验签之后把它改名成
`zero2-<versionName>.apk` 再上传，所以 Release 页里下下来是 `zero2-0.1.4.apk` 这种带版本号的名字。
改名放在流水线而不在 Gradle，是因为 AGP 8.9 的 `VariantOutput` 只暴露 `versionCode` /
`versionName` / `enabled`，没有 `outputFileName`；走 `SingleArtifact.APK` 的 transform 又会把
产物挪进中间目录，路径更不稳。**本地 `assembleRelease` 仍然是 `app-release.apk`，这是预期行为。**

> ⚠️ debug 包与 release 包签名不同，**不能互相覆盖安装**。换包前先 `adb uninstall com.tiantian.zero2`，桌面上的排序/频次会一起没掉（frecency 还没做持久化）。

---

## 目录结构

```
zero2/
├── README.md
├── AGENTS.md                       # AI 与人的入口：三条红线 + 已踩过的坑
├── ai/skills/release.md            # 发布（定版）流程：版本号、tag、不推送的默认
├── settings.gradle.kts             # 单 module，仓库 google + mavenCentral
├── build.gradle.kts                # AGP 8.9.1 / Kotlin 2.1.10 / compose 编译器插件同版本
├── gradle.properties               # useAndroidX、jvmargs、kotlin.code.style
├── local.properties                # sdk.dir（不入库）
├── gradlew / gradlew.bat / gradle/wrapper/
├── (prototype/)                    # 本机设计稿目录，**不入库**，见上方说明
│                                   #   index / v1-row / v2-grid / v3-rail / extreme
│                                   #   icons / icons-simple / icons-v3 / icons-snapshot / icons-check
└── app/
    ├── build.gradle.kts            # com.tiantian.zero2 / minSdk 23 / targetSdk 34 / compileSdk 36
    └── src/main/
        ├── AndroidManifest.xml     # HOME + DEFAULT + LEANBACK_LAUNCHER
        ├── res/
        │   ├── drawable/           # ic_launcher_{background,foreground,monochrome} + tv_banner(_mark)
        │   ├── mipmap-anydpi/      # ic_launcher：API 23~25 回落（圆角方图，无遮罩）
        │   ├── mipmap-anydpi-v26/  # ic_launcher：自适应图标，三层
        │   └── values/             # strings / themes（系统主题，不引 appcompat）/ colors
        └── java/com/tiantian/zero2/
            ├── MainActivity.kt     # 壳层：时钟、按键、启动应用、重排时机
            ├── data/
            │   └── InstalledApps.kt  # PackageManager 查询 + 图标转 Bitmap + 主色抽样
            └── ui/
                ├── Theme.kt        # 设计 token（设计 px × 屏宽系数 = dp，CompositionLocal 提供）
                ├── Backdrop.kt     # 色标 / 色相排序 / 签名 / 绘制 + 淡入
                ├── HomeRow.kt      # 单排 + 焦点 + 滚动 + 边缘渐隐
                └── Frecency.kt     # 排序（半衰期 14 天，暂不持久化）
```

根目录的 `_band.mjs` / `_c.mjs` / `_h.mjs` / `_css.mjs` / `_band.svg` 是配色实验脚本与产物，与 App 无关。

---

## 设计 token

尺寸照抄原型画布 **1920×1080**，但换算不写死密度：`dpPerDesignPx = screenWidthDp / 1920`。
1080p @ 240dpi → `1280/1920 = 0.667`（等于原型那句「1dp = 1.5px」）；1080p @ 320dpi → `960/1920 = 0.5`，图块跟着缩，**屏宽占比不变**。
早先写死 `1.5` 会在 320dpi 的盒子上把图块放大 33%，一屏从七个掉到五个。下表里的数值都是**原型设计像素**，实际 dp = 设计 px × 那个系数（`ui/Theme.kt` 的 `Tokens.forScreenWidthDp`）。

| 项 | 取值 | 说明 |
| --- | --- | --- |
| 单元格 | 272×300 | 图标 176 居中，名字在下面两行 |
| 图标 | 176，圆角 34 | 圆角约为边长的 19% |
| 轨道留白 | 左右各 120 | 首个图块不全贴边 |
| 焦点态 | 放大 1.14 + 2px 白描边 + 10% 白底 | 描边与白底都做淡入淡出 |
| 非焦点 | 压暗到 0.74 | 用压暗代替缩小，避免整屏在动 |
| 名称 | 32，最多两行，行宽 236 | 超出省略号 |
| 两端渐隐 | 宽 150，`#080A0E` 85% → 透明 | 只在还能滚的那一侧出现 |
| 图标投影 | 10（≈ 原型 `0 10px 26px rgba(0,0,0,.36)`） | 只在图标块周围，不投到名字上 |
| 时钟 | 92 / 细体（Light），右下 110·112 | 日期 24、58% 白 |
| 水印 | 20，40% 白 | 右下角，版本号运行期从 PackageManager 读，不写死 |
| 画布底色 | `#0D1016` | 窗口背景，也是 Compose 首帧之前那一层 |
| 背景位图 | 400×225 | 逐像素算完再放大，省一张大图 |
| 背景色标 | L 0.21 / S ≤ 0.55 / 掺 `#11141C` 10% | 只压亮度、封顶饱和度、色相不动 |
| 背景节奏 | 段内 smoothstep + 每段中心 +0.16 | 不然整条带会糊成一片渐变 |
| 背景垂直 | 中间 1.0 → 上下 0.60 | `0.60 + 0.40 × (1 - |2y-1|^1.5)` |
| 背景光晕 | 高斯 `exp(-(gx²+gy²)) × 12`，中心 (0.5, 0.55)，半径 0.42 / 0.34 | 加性，图标区不死黑 |
| 背景柔化 | 盒式模糊半径 5、两遍 + 放大 1.12 | ≈ 原型 `blur(22px) scale(1.12)` |
| 背景换色 | 550ms 交叠淡入 | 签名变了才放，名单没变一次都不放 |

> 注意一处偏差：`prototype/index.html` 的「三版共用」表里，背景那行还写着 320×180、S 0.46、L 0.23、掺 22%——那是 Round 1 的旧值。V1 页面（`v1-row.html` 的 `paintBackdrop`）后来定稿成 0.21 / 0.55 / 10%，代码跟的是后者，位图尺寸取 400×225。README 里的数字以代码为准。

---

## 图标与横幅

图标就是桌面的缩略：**深底 + 一条色带 + 一排纯白圆角块 + 一个焦点框**。白块一律纯白，不取各应用品牌色——快照只记形状和位置，不记配色。四套方案的对比页在 `prototype/icons-snapshot.html`（A 压在带上 / B 图块在上带在下 / C 只有三个 / D 带焦点框），定的是 **D**。

三层结构（`res/mipmap-anydpi-v26/ic_launcher.xml`）：

| 层 | 文件 | 内容 |
| --- | --- | --- |
| background | `drawable/ic_launcher_background.xml` | 深底 + 色带（y 40..72，55% 不透明，铺满整宽） |
| foreground | `drawable/ic_launcher_foreground.xml` | 四块 13.5×13.5（x 21 / 38.5 / 56 / 73.5）+ 焦点框圈住第二块 |
| monochrome | `drawable/ic_launcher_monochrome.xml` | 只留白块和焦点框的蒙版（API 33+ 主题图标） |

两个必须踩住的点：

- **色带不能用矢量渐变**。`VectorDrawable` 的 `<gradient>`（`aapt:attr`）要 API 24+，工程 `minSdk 23`，6.0 的盒子会通胀失败。改用 `layer-list` + `<shape><gradient>`（`GradientDrawable` 从 API 1 就有），顺带把横幅的同一个坑一起绕掉。
- **几何只有一份**。回落图标（`mipmap-anydpi/ic_launcher.xml`，API 23~25 没有自适应图标）直接 `<item android:drawable="@drawable/ic_launcher_foreground"/>` 复用前景层，不另画一套。色带 y 40..72 落在圆角矩形的直边段内，不需要再裁圆角。

白块全部落在 **66dp 安全区**内（x 21..87、y 45.75..66.25），OEM 换任何遮罩都不会切到。代价是 4 块挤在 66dp 里每块只剩 13.5dp，缩到 24px 必然糊成一条虚线——这是四条腿的物理上限，不是画法问题；电视上图标从 48dp 起跳，不受影响。

横幅 `drawable/tv_banner.xml` 是 320×180，同一个 layer-list 结构（底色 + 色带 + `tv_banner_mark.xml`）。横幅按 16:9 重排成 **5 块、焦点框落在正中**：4 块在 320 宽里只占中间 41%，两边各空三分之一，构图会散；块数不是身份，「一排图块、一个在选中」这个排布才是。横幅没有烧字——矢量图里画不了文字，应用名交给 launcher 自己渲染。

> 视差要说实话：背景层和前景层分开后，系统施压时会有一点相对位移，形成前后层次；但「图标不动」做不到，自适应图标的视差是系统施加的，层内改不了。

---

## 原型（本机，不入库）

`prototype/` 是单文件 HTML，没有依赖，直接双击用浏览器开；TV 浏览器也能开。**这个目录不进仓库**，下面只是清单，方便换机器时知道自己丢了什么。建议几个文件并排开多个窗口，同一套键盘在版本之间来回按，比看截图准。

- `index.html` — 三版对比入口，附带设计约定表、frecency 方案取舍、NEXT 四步。**先看这个。**
- `v1-row.html` — 本轮落地的 V1「带」：横向单排、FLIP 重排、背景两层交叠淡入、共享元素打开动画、鼠标/键盘。按键：`←→` 移动、`Enter` 打开、`M` 操作栏、`D` 排序明细、`Esc` 返回、`H` 隐藏提示。带 hash 可以直接看某个状态：`#menu` / `#app` / `#sort`。
- `v2-grid.html` — 6 列 3 行宫格，一屏 18 个，四向走位。
- `v3-rail.html` — 左侧常驻时钟 + 分类，右侧只显示当前分类。
- `extreme.html` — 极端配色对照：同一组颜色、同一套参数，左边按名单顺序、右边按色相排序。
- `icons.html` / `icons-simple.html` / `icons-v3.html` / `icons-snapshot.html` — 四轮图标方案。前三轮（复杂 / 极简 / 纯几何）都被推翻，落地的是第四轮的「桌面快照」，四个变体里选了 D。看这页时注意：四个方案只定义一次几何、所有尺寸共用，24px 那格的模糊是真的模糊，没有为小图另画一套。
- `icons-check.html` — 图标验收页：把资源里的 pathData 逐字抄出来，套圆形 / 方圆 / 方三种遮罩各看一遍，再放 API 23~25 的回落和 320×180 横幅。改图标后先开这页量安全区。

---

## 路线图

1. **打开动画**：把 `flyFromTile` 那段搬过来——量出图块位置，图标从图块飞到大屏中央，再 `startActivity`。这是 V1 原型里唯一「明显比现在好」的地方。
2. **frecency 持久化**：`Frecency` 的 `records` 换成 SharedPreferences 存的一份 map，格式 `pkg → "score|lastUsedMs|launches"`。同时在「回到桌面」时把重心从重扫列表换成只重排。
3. **操作栏**（置顶 / 隐藏 / 卸载 / 增加）：需要 `ACTION_DELETE` 的卸载、本地隐藏名单，以及「置顶优先级高于算法」这条铁律。隐藏/恢复会改可见集合，于是背景会重画——这是允许的，也是必须的。
4. **背景色标持久化**：把色标序列 + 签名存起来，冷启动不必重新取色，视觉上「开机就是昨天那个天色」。
5. **V2 / V3 的取舍**：应用超过三十个时 V1 要横向滚很远。先量一下真实机器上有多少个可启动应用，再决定是换 V2 还是给 V1 加分页。
6. **开机启动**：`HOME` 已经声明，剩下的只是 `BOOT_COMPLETED` 预热取色，别让首帧空着。
7. **在线升级**：自己搭一条下载通道（不上架应用商店）比走商店省事，先定升级清单的格式和签名校验，再谈怎么下。
8. **背景生成挪到后台**：`BackdropArt.image()` 现在跑在 `remember{}` 里（主线程）。改成 `produceState` + `Dispatchers.Default` 出图，签名不变的判断仍然保留；淡入要等第一张图到位才放，注意别让首帧变成黑屏。
9. **滚动期不重组**：左右两侧的渐隐现在是组合期读 `scroll.value`，滚动 360ms 内整排逐帧重组。改成在绘制期读动画值——`Modifier.drawBehind { alpha = … }` 或 `graphicsLayer { }` 里直接读 `scroll.value`，或用 `derivedStateOf` 把读值收进一个只在越界时翻转的布尔量；同时给 `AppCell` 的 lambda 加 `remember` 缓存、给 `AppEntry` 一个稳定的 `equals`，让它能被 skip。

package com.tiantian.zero2.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 设计 token，全部照抄原型 `prototype/index.html` 的「三版共用的设计约定」表格，
 * 以及 V1 页面（`prototype/v1-row.html`）里实际使用的值。
 *
 * 单位换算**不写死密度**：原型画布是 1920×1080，这里的 [dpPerDesignPx] 是
 * 「屏幕宽（dp）÷ 1920」，也就是原型 1 个设计像素等于多少 dp。
 *
 * - 1080p @ 240dpi：screenWidthDp = 1280 → 1280/1920 = 0.6667 = 1/1.5，与最早那版完全一致
 * - 1080p @ 320dpi：screenWidthDp = 960  → 0.5，图块跟着缩小，**屏宽占比不变**
 *
 * 早先写死 `1.5` 的问题是：一旦设备是 320dpi，图块会大 33%，一屏从七个掉到五个。
 * 电视上「一屏能看几个」是设计意图，不是物理尺寸，所以按屏宽换算才对。
 *
 * 所有尺寸仍按「原型 px」的形式写出来，改原型时能一眼对上。
 */
@Immutable
data class Tokens(val dpPerDesignPx: Float) {

    private fun dp(designPx: Float) = (designPx * dpPerDesignPx).dp

    private fun sp(designPx: Float) = (designPx * dpPerDesignPx).sp

    /* --------------------------------------------------------------- 图块 */

    /** 单元格 272×300（原型 .item） */
    val cellWidth = dp(272f)
    val cellHeight = dp(300f)

    /** 单元格圆角 24 */
    val cellCorner = dp(24f)
    val cellShape = RoundedCornerShape(cellCorner)

    /** 图标 176、圆角 34 */
    val iconSize = dp(176f)
    val iconCorner = dp(34f)
    val iconShape = RoundedCornerShape(iconCorner)

    /** 图标投影：原型 `box-shadow: 0 10px 26px rgba(0,0,0,.36)` 的近似 */
    val iconShadow = dp(10f)

    /** 轨道左右留白 120 */
    val rowPadding = dp(120f)

    /**
     * 应用行相对屏幕几何中心上移 60。
     *
     * 纯几何居中时整排会显得偏下：屏幕底下压着时钟和版本行的视觉重量，上边只有一个
     * 小齿轮，几何中心与视觉中心差了半档。上移之后上下留白看着才接近。
     * 操作栏的起算位置也跟着这个值走，不然菜单和应用行之间会空出一截。
     */
    val rowOffsetY = dp(60f)

    /* --------------------------------------------------------------- 名称 */

    val nameMarginTop = dp(20f)
    val nameFontSize = sp(32f)

    /** 名字最多两行，每行 236 宽（原型 .item .nm 的 max-width） */
    val nameMaxWidth = dp(236f)

    /* --------------------------------------------------------------- 焦点 */

    /**
     * 焦点环（方案 C）：
     * 图标外先一圈 3px 白环、再一圈 3px 青环，青环外再叠几圈淡青描边当光晕。
     * 白环与青环的宽度是设计 px，随屏宽换算。
     */
    val focusBorder = dp(3f)

    /** 青环 3（#7FEAFF，不透明度见 [Tokens.FOCUS_CYAN_RING_ALPHA]） */
    val focusCyanRing = dp(3f)

    /* --------------------------------------------------------------- 边缘 */

    /** 两端渐隐宽度 150 */
    val edgeWidth = dp(150f)

    /* --------------------------------------------------------------- 品牌字 */

    /**
     * 左上角品牌字「零桌面 · ZERO2」：21 号加粗、字距 5、白 70%，距左 120、距顶 44。
     * 与右下角版本行一上一下，像菜单封面的落款。
     */
    val brandFontSize = sp(21f)
    val brandLetterSpacing = sp(5f)
    val brandStart = dp(120f)
    val brandTop = dp(44f)
    val brandDotGap = dp(6f)

    /* --------------------------------------------------------------- 底部信息 */

    /**
     * 时钟：92 号细体，**左下角**。左缘取 120，与应用行左缘（[rowPadding]）对齐 ——
     * 底部的两块信息各自贴住屏幕的一条边，左边是时间，右边是版本。
     */
    val clockFontSize = sp(92f)
    val clockDateFontSize = sp(24f)
    val clockStart = dp(120f)
    val clockDateSpacing = dp(12f)
    val clockFontSpacing = sp(2f)

    /**
     * 时钟块与版本行共用的底边。两块的底边如果各用各的偏移，看上去就会一高一低；
     * 只留这一个值，谁也别再单独加偏移。
     */
    val footerBottom = dp(62f)

    /** 版本行：20 号字，右下角 */
    val watermarkFontSize = sp(20f)
    val watermarkRight = dp(112f)

    /* --------------------------------------------------------------- 设置按钮 */

    /** 右上角设置按钮：方框 76、齿轮 40。聚焦时外圈画青色圆环 + 光晕，齿轮转 38° 并变青 */
    val settingsButtonSize = dp(76f)
    val settingsIconSize = dp(40f)

    /** 距顶 56、距右 64：与右下角的时钟同侧但上下分离，互不遮挡 */
    val settingsTop = dp(56f)
    val settingsEnd = dp(64f)

    /* --------------------------------------------------------------- 电池电量 */

    /**
     * 右上角电量：放在设置按钮左边，与齿轮垂直居中。
     * 只有确认设备带电池时才画（见 ui/BatteryIndicator.kt）。
     *
     * 图标 58×30、描边 3、百分比文字 30 号，体积与 40 的齿轮图标同一档。
     */
    val batteryIconWidth = dp(58f)
    val batteryIconHeight = dp(30f)
    val batteryStroke = dp(3f)
    val batteryFontSize = sp(30f)
    val batteryFontSpacing = sp(1f)
    val batteryTextGap = dp(12f)

    /** 电量显示与设置按钮之间的间隔 */
    val batteryGap = dp(28f)

    /* --------------------------------------------------------------- 空状态 */

    /**
     * 空桌面（方案 B「种子」）。只有「空列表」时才出现的静态画面：
     * 一格 176 的虚线框里嵌四块白块（启动器图标母题），下面是名字占位条与说明文案。
     *
     * 位置与几何都对齐应用行：种子框中心落在应用行的中心（屏幕中心上移 rowOffsetY），
     * 文案块起点相对屏幕几何中心下移 164（设计 y=704，行中心 480）。这样换 4:3 屏幕时
     * 整体仍跟着应用行走，不会与应用行脱节。
     */
    val emptyBoxSize = dp(176f)
    val emptyBoxCorner = dp(34f)
    val emptyDashWidth = dp(2f)

    /** 虚线的实/空长度（设计像素）：与原型 CSS `2px dashed` 的观感对齐 */
    val emptyDashOn = dp(7f)
    val emptyDashOff = dp(5f)

    /** 四块白块：30×30、圆角 8、间距 11 */
    val emptyBlockSize = dp(30f)
    val emptyBlockCorner = dp(8f)
    val emptyBlockShape = RoundedCornerShape(emptyBlockCorner)
    val emptyBlockGap = dp(11f)

    /** 名字占位条：140×16、圆角 8，距种子框 24 */
    val emptyNameWidth = dp(140f)
    val emptyNameHeight = dp(16f)
    val emptyNameCorner = dp(8f)
    val emptyNameShape = RoundedCornerShape(emptyNameCorner)

    /** 名字条距种子框 24（名字条中心 = 行中心 + 176/2 + 24 + 16/2 = +120） */
    val emptyNameTop = dp(24f)

    /** 文案块顶边相对屏幕几何中心下移 164（设计 y 704） */
    val emptyCopyOffsetY = dp(164f)

    val emptyMainFontSize = sp(40f)
    val emptyMainLetterSpacing = sp(2f)
    val emptySubFontSize = sp(26f)
    val emptyLetterSpacing = sp(1f)
    val emptySubTop = dp(16f)
    val emptyKeyHintTop = dp(26f)
    val emptyKeyFontSize = sp(22f)

    /** 键帽「↑」：38×34、圆角 8、描边 1.5、字 20，与提示文字间隔 10 */
    val emptyKbdWidth = dp(38f)
    val emptyKbdHeight = dp(34f)
    val emptyKbdCorner = dp(8f)
    val emptyKbdShape = RoundedCornerShape(emptyKbdCorner)
    val emptyKbdBorder = dp(1.5f)
    val emptyKbdFontSize = sp(20f)
    val emptyKbdGap = dp(10f)

    /** 加载文案里省略号三点：点与点间隔 4，主文案到第一个点 6（与原型一致） */
    val emptyDotGap = dp(4f)
    val emptyDotsLeading = dp(6f)

    /** 提示条（空列表 / 打不开应用时用它说话） */
    val hintFontSize = sp(26f)
    val hintPaddingH = dp(34f)
    val hintPaddingV = dp(16f)
    val hintBottom = dp(150f)

    /* --------------------------------------------------------------- 操作栏 */

    /**
     * 操作栏是**顶部横条**，不是 PC 那种贴着鼠标的下拉框。
     *
     * 电视的取用方式是遥控器 + 距离，顶部是视线最容易落到的位置，底部离人最远；
     * 而且横向排开正好对上左右键，不用先「往下找」。所以它占住顶部一条带：
     * 左边一行灰字说明这是对谁的操作，右边是横向排开的动作胶囊。
     *
     * 这条带**没有底色遮罩**：背景照原样透出来，桌面的天色不被切掉一块。
     * 白字的可读性由胶囊自己的玻璃蓝底 + 描边承担（[MENU_CHIP_REST_BG] /
     * [MENU_CHIP_FOCUS_BG]），标题不落在胶囊上，所以给它加一层黑色文字阴影。
     */
    val menuBandHeight = dp(152f)

    /** 单个动作：玻璃蓝胶囊 56 高，左右各留 34；描边 1.5 */
    val menuItemHeight = dp(56f)
    val menuItemPaddingH = dp(34f)
    val menuItemGap = dp(20f)
    val menuItemShape = RoundedCornerShape(percent = 50)
    val menuFontSize = sp(26f)
    val menuChipBorder = dp(1.5f)

    /** 标题（当前应用名 /「已隐藏」）：27 号压暗到 72%，宽度留到 380 就截断 */
    val menuTitleFontSize = sp(27f)
    val menuTitleMaxWidth = dp(380f)

    /** 标题与第一个动作之间的**额外**留白（项间距之上再加一档），拉出两组的分界 */
    val menuTitleGap = dp(8f)

    companion object {

        /** 原型画布宽度（设计像素） */
        const val DESIGN_WIDTH_PX = 1920f

        /** 拿不到窗口宽度时按 1080p @ 240dpi 兜底（screenWidthDp = 1280） */
        const val FALLBACK_SCREEN_WIDTH_DP = 1280

        /** 焦点放大 1.14、6% 白底；白环 + 青环 + 光晕画在图标外（见 [HomeRow]） */
        const val FOCUS_SCALE = 1.14f
        const val FOCUS_PLATE_ALPHA = 0.06f

        /** 焦点青：#7FEAFF —— 青环、光晕、聚焦的齿轮与操作栏胶囊共用 */
        val FOCUS_CYAN = Color(0xFF7FEAFF)

        /** 青环不透明度 95% */
        const val FOCUS_CYAN_RING_ALPHA = 0.95f

        /**
         * 焦点光晕：在青环外再叠几圈越来越宽、越来越淡的描边。
         * minSdk 23 没有模糊投影，用同心描边近似 `box-shadow 0 0 28px 4px` 的柔光效果。
         * 每项是（该圈总宽，设计 px / 相对透明度）。
         */
        val FOCUS_GLOW_LAYERS: List<Pair<Float, Float>> = listOf(
            8f to 0.22f,
            16f to 0.12f,
            26f to 0.07f,
            38f to 0.04f,
        )

        /** 非焦点压暗 0.74（用压暗代替缩小，避免整屏在动） */
        const val UNFOCUSED_ALPHA = 0.74f

        const val WATERMARK_ALPHA = 0.40f

        /** 电量显示与失焦时的设置按钮同一档透明度 */
        const val BATTERY_ALPHA = 0.74f

        /** 低电量阈值（含）与告警色 */
        const val BATTERY_LOW_PERCENT = 15
        val BATTERY_LOW_COLOR = Color(0xFFFF6B6B)

        /* ---- 空状态（方案 B「种子」）的透明度约定 ---- */

        /** 虚线框描边：白 17% */
        const val EMPTY_DASH_ALPHA = 0.17f

        /** 框内径向底：中心 5% → 边缘 1.5% */
        const val EMPTY_FILL_CENTER_ALPHA = 0.05f
        const val EMPTY_FILL_EDGE_ALPHA = 0.015f

        /** 四块白块：静止 28%；加载波浪时在 30% ~ 95% 之间起伏 */
        const val EMPTY_BLOCK_ALPHA = 0.28f
        const val EMPTY_BLOCK_WAVE_MIN = 0.30f
        const val EMPTY_BLOCK_WAVE_PEAK = 0.95f
        const val EMPTY_BLOCK_WAVE_FALL = 0.78f

        /** 名字占位条：白 9%；加载时整体在 40% ~ 100% 呼吸 */
        const val EMPTY_NAME_ALPHA = 0.09f
        const val EMPTY_NAME_PULSE_MIN = 0.40f

        /** 文案三档：主行 90%、副行 46%、键帽提示 34% */
        const val EMPTY_MAIN_ALPHA = 0.90f
        const val EMPTY_SUB_ALPHA = 0.46f
        const val EMPTY_HINT_ALPHA = 0.34f
        const val EMPTY_KBD_BORDER_ALPHA = 0.22f
        const val EMPTY_KBD_TEXT_ALPHA = 0.55f

        /** 主行文字阴影：黑 45%，blur 18、下偏 2（设计像素，按屏宽换算） */
        const val EMPTY_SHADOW_ALPHA = 0.45f
        const val EMPTY_SHADOW_BLUR_PX = 18f
        const val EMPTY_SHADOW_OFFSET_Y_PX = 2f

        /** 加载中文案省略号三点：静止 18% ↔ 亮 95% */
        const val EMPTY_DOT_DIM_ALPHA = 0.18f
        const val EMPTY_DOT_PEAK_ALPHA = 0.95f

        /** 加载波浪：单块位移 7（设计像素）、周期 1500ms、相邻错开 130ms */
        const val EMPTY_WAVE_OFFSET_PX = 7f
        const val EMPTY_WAVE_PERIOD_MS = 1500
        const val EMPTY_WAVE_STAGGER_MS = 130

        /** 加载时名字条呼吸周期、省略号周期与错开 */
        const val EMPTY_PULSE_PERIOD_MS = 1200
        const val EMPTY_DOT_PERIOD_MS = 1200
        const val EMPTY_DOT_STAGGER_MS = 180

        /**
         * 操作栏胶囊的玻璃蓝底：常态 rgba(14,22,34,.62)，聚焦态 rgba(18,36,58,.86)。
         * 顶部没有整条遮罩，可读性由胶囊自己的底色 + 描边承担，背景照原样透出来。
         */
        val MENU_CHIP_REST_BG = Color(0x9E0E1622)
        val MENU_CHIP_FOCUS_BG = Color(0xDB12243A)

        /** 胶囊常态描边：白 42% */
        const val MENU_CHIP_REST_BORDER_ALPHA = 0.42f

        /** 标题没有胶囊兜底：72% 白 + 一层黑色文字阴影 */
        const val MENU_TITLE_ALPHA = 0.72f
        const val MENU_TITLE_SHADOW_ALPHA = 0.70f

        /** 左上角品牌字：白 70%，中间「·」用青 85% */
        const val BRAND_ALPHA = 0.70f
        const val BRAND_DOT_ALPHA = 0.85f

        /** 窗口底色：色带画满之前的兜底，也是掺色标的基色 #11141C 的近邻 */
        val canvasBackground = Color(0xFF0D1016)

        /** 两端渐隐的颜色 */
        val edgeShade = Color(0xFF080A0E)

        /**
         * 由窗口宽度推出换算系数。屏宽不像电视（<320dp / >3840dp）时退回兜底值，
         * 免得一次异常配置把整屏尺寸算成 0。
         */
        fun forScreenWidthDp(screenWidthDp: Int): Tokens {
            val width = if (screenWidthDp in 320..3840) {
                screenWidthDp.toFloat()
            } else {
                FALLBACK_SCREEN_WIDTH_DP.toFloat()
            }
            return Tokens(width / DESIGN_WIDTH_PX)
        }
    }
}

/**
 * 当前的 token 集合。默认值只在没人 provide 的时候兜底（比如 Preview），
 * 真实运行由 `MainActivity` 按 `LocalConfiguration.current.screenWidthDp` 提供一次。
 */
val LocalTokens = staticCompositionLocalOf {
    Tokens.forScreenWidthDp(Tokens.FALLBACK_SCREEN_WIDTH_DP)
}

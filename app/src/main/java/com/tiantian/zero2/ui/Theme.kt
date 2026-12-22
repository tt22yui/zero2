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

    /** 2px 白描边（倍数与透明度是 density 无关的纯数值，见 companion） */
    val focusBorder = dp(2f)

    /* --------------------------------------------------------------- 边缘 */

    /** 两端渐隐宽度 150 */
    val edgeWidth = dp(150f)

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

    /** 右上角设置按钮：方框 76、齿轮 40、圆角 22 */
    val settingsButtonSize = dp(76f)
    val settingsIconSize = dp(40f)
    val settingsCorner = dp(22f)
    val settingsShape = RoundedCornerShape(settingsCorner)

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
     * 白字的可读性由胶囊自身的淡黑承担（[MENU_CHIP_REST_ALPHA]），
     * 标题不落在胶囊上，所以给它加一层文字阴影。
     */
    val menuBandHeight = dp(152f)

    /** 单个动作：胶囊 56 高，左右各留 40 */
    val menuItemHeight = dp(56f)
    val menuItemPaddingH = dp(40f)
    val menuItemGap = dp(20f)
    val menuItemShape = RoundedCornerShape(percent = 50)
    val menuFontSize = sp(28f)

    /** 标题（当前应用名 /「已隐藏」）：与动作同字号但压暗，宽度留到 380 就截断 */
    val menuTitleFontSize = sp(28f)
    val menuTitleMaxWidth = dp(380f)

    /** 标题与第一个动作之间的**额外**留白（项间距之上再加），拉出两组的分界 */
    val menuTitleGap = dp(24f)

    companion object {

        /** 原型画布宽度（设计像素） */
        const val DESIGN_WIDTH_PX = 1920f

        /** 拿不到窗口宽度时按 1080p @ 240dpi 兜底（screenWidthDp = 1280） */
        const val FALLBACK_SCREEN_WIDTH_DP = 1280

        /** 焦点放大 1.14、10% 白底、78% 白描边 */
        const val FOCUS_SCALE = 1.14f
        const val FOCUS_PLATE_ALPHA = 0.10f
        const val FOCUS_BORDER_ALPHA = 0.78f

        /** 非焦点压暗 0.74（用压暗代替缩小，避免整屏在动） */
        const val UNFOCUSED_ALPHA = 0.74f

        const val WATERMARK_ALPHA = 0.40f

        /** 电量显示与失焦时的设置按钮同一档透明度 */
        const val BATTERY_ALPHA = 0.74f

        /** 低电量阈值（含）与告警色 */
        const val BATTERY_LOW_PERCENT = 15
        val BATTERY_LOW_COLOR = Color(0xFFFF6B6B)

        /**
         * 操作栏胶囊的常驻底色：一层很淡的黑。
         *
         * 顶部没有整条遮罩了，白字直接压在彩色背景上会糊，所以让每颗胶囊自己带一点
         * 压暗 —— 只在字底下，不是整条带，背景的颜色和形状仍然看得见。
         * 0.18 是「看得出边界、又不显得是实心黑块」的位置。
         */
        const val MENU_CHIP_REST_ALPHA = 0.18f

        /** 标题没有胶囊兜底，靠一层柔和的黑影把字从背景里拔出来 */
        const val MENU_TITLE_SHADOW_ALPHA = 0.55f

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

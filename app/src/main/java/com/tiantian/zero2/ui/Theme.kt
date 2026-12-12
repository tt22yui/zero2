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

    /** 提示条（空列表 / 打不开应用时用它说话） */
    val hintFontSize = sp(26f)
    val hintPaddingH = dp(34f)
    val hintPaddingV = dp(16f)
    val hintBottom = dp(150f)

    /* --------------------------------------------------------------- 操作栏 */

    /**
     * 操作栏与应用格同一套焦点语言（白 10% 底 + 78% 白描边），只是尺寸小一档：
     * 宽 400、项高 64、圆角 20（项 12）、字号 28（应用名 32）。
     */
    val menuWidth = dp(400f)
    val menuItemHeight = dp(56f)
    val menuCorner = dp(20f)
    val menuItemCorner = dp(12f)
    val menuShape = RoundedCornerShape(menuCorner)
    val menuItemShape = RoundedCornerShape(menuItemCorner)

    /** 项内左右 36、菜单整体上下 12 */
    val menuPaddingH = dp(36f)
    val menuPaddingV = dp(12f)
    val menuFontSize = sp(28f)

    /** 应用行底边到菜单顶边的间距 */
    val menuGap = dp(24f)

    /** 菜单底部的分隔线（「显示已隐藏」与上面三项隔开） */
    val menuDivider = dp(1f)

    /** 菜单顶部的标题（当前应用名 / 「已隐藏」），比选项小一档、压暗 */
    val menuTitleFontSize = sp(22f)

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

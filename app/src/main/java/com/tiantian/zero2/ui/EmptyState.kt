package com.tiantian.zero2.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/**
 * 空状态（方案 B「种子」）。
 *
 * 桌面一个可启动的应用都没有时，不再是屏幕正中孤零零一行字，而是把「第一个位置」
 * 画出来：一格 176 的虚线礼物盒，里面嵌四块白块（启动器图标里那排白块的母题），
 * 下面跟着名字占位条和说明文案。
 *
 * 两种状态刻意分开对待：
 * - **加载中**（[loading] = true）：四块白块依次起伏成波浪、名字条呼吸、省略号渐显，
 *   明确告诉用户「还在扫描」；
 * - **空列表**（[loading] = false）：**完全静止**。不申请任何一个 infinite transition，
 *   没有循环动画也没有入场动画 —— 静下来的一屏如果还在动，会被当成「还在加载」。
 *
 * 几何都挂应用行的中心（屏幕中心上移 [Tokens.rowOffsetY]），换 4:3 或分屏时
 * 不会和应用行脱节。
 */
@Composable
fun EmptyState(loading: Boolean, modifier: Modifier = Modifier) {
    val tokens = LocalTokens.current
    val density = LocalDensity.current

    // 只有加载中才碰动画：空列表下这三个值就是常量，连 infinite transition 都不创建
    var waveT = 0f
    var barPulse = 1f
    var dotT = 0f
    if (loading) {
        val transition = rememberInfiniteTransition(label = "emptyLoading")
        waveT = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(Tokens.EMPTY_WAVE_PERIOD_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "waveT",
        ).value
        barPulse = transition.animateFloat(
            initialValue = Tokens.EMPTY_NAME_PULSE_MIN,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    Tokens.EMPTY_PULSE_PERIOD_MS,
                    easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f),
                ),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "barPulse",
        ).value
        dotT = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(Tokens.EMPTY_DOT_PERIOD_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "dotT",
        ).value
    }

    // 主行文字阴影的 blur / offset 是 px，得按屏宽系数换算，不能写死
    val mainShadowBlurPx = with(density) {
        (Tokens.EMPTY_SHADOW_BLUR_PX * tokens.dpPerDesignPx).dp.toPx()
    }
    val mainShadowOffsetYPx = with(density) {
        (Tokens.EMPTY_SHADOW_OFFSET_Y_PX * tokens.dpPerDesignPx).dp.toPx()
    }
    val mainStyle = TextStyle(
        shadow = Shadow(
            color = Color.Black.copy(alpha = Tokens.EMPTY_SHADOW_ALPHA),
            offset = Offset(0f, mainShadowOffsetYPx),
            blurRadius = mainShadowBlurPx,
        ),
    )

    BoxWithConstraints(modifier.fillMaxSize()) {
        // 种子框：中心 = 应用行中心（屏幕中心上移 rowOffsetY）
        SeedBox(
            loading = loading,
            waveT = waveT,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = -tokens.rowOffsetY),
        )

        // 名字占位条：中心 = 行中心下移 176/2 + 24 + 16/2
        NameBar(
            pulse = barPulse,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(
                    y = -tokens.rowOffsetY +
                        tokens.emptyBoxSize / 2f +
                        tokens.emptyNameTop +
                        tokens.emptyNameHeight / 2f,
                ),
        )

        // 文案块：顶边 = 屏幕几何中心下移 emptyCopyOffsetY（设计 y=704）
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = maxHeight / 2f + tokens.emptyCopyOffsetY),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (loading) {
                LoadingCopy(dotT = dotT, mainStyle = mainStyle)
            } else {
                IdleCopy(mainStyle = mainStyle)
            }
        }
    }
}

/**
 * 种子框：虚线圆角框 + 径向暗底 + 四块白块。
 * 虚线用 [PathEffect.dashPathEffect] 画描边（Compose 的 border 不支持 dashed）。
 */
@Composable
private fun SeedBox(loading: Boolean, waveT: Float, modifier: Modifier = Modifier) {
    val tokens = LocalTokens.current
    val density = LocalDensity.current
    val strokePx = with(density) { tokens.emptyDashWidth.toPx() }
    val dashOnPx = with(density) { tokens.emptyDashOn.toPx() }
    val dashOffPx = with(density) { tokens.emptyDashOff.toPx() }
    val cornerPx = with(density) { tokens.emptyBoxCorner.toPx() }

    Box(
        modifier = modifier
            .size(tokens.emptyBoxSize)
            .drawBehind {
                // 底：中心偏上（y 28%）的淡径向渐变
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = Tokens.EMPTY_FILL_CENTER_ALPHA),
                            Color.White.copy(alpha = Tokens.EMPTY_FILL_EDGE_ALPHA),
                        ),
                        center = Offset(size.width / 2f, size.height * 0.28f),
                        radius = size.width * 1.2f,
                    ),
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                )
                // 虚线描边：内缩半个线宽，避免被画布裁掉一半
                val inset = strokePx / 2f
                drawRoundRect(
                    color = Color.White.copy(alpha = Tokens.EMPTY_DASH_ALPHA),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(cornerPx - inset, cornerPx - inset),
                    style = Stroke(
                        width = strokePx,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashOnPx, dashOffPx)),
                    ),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(tokens.emptyBlockGap)) {
            repeat(4) { index ->
                val opacity = if (loading) {
                    emptyWaveAlpha(waveT, index)
                } else {
                    Tokens.EMPTY_BLOCK_ALPHA
                }
                val rise = if (loading) emptyWaveRise(waveT, index) else 0f
                Box(
                    modifier = Modifier
                        .size(tokens.emptyBlockSize)
                        .offset {
                            // rise ∈ [0,1]：0 在基线、1 抬到最高（-7 设计像素）
                            val dy = -Tokens.EMPTY_WAVE_OFFSET_PX * tokens.dpPerDesignPx * rise
                            IntOffset(0, dy.dp.roundToPx())
                        }
                        .background(
                            Color.White.copy(alpha = BLOCK_WHITE * opacity),
                            tokens.emptyBlockShape,
                        ),
                )
            }
        }
    }
}

/** 名字占位条；[pulse] 在加载时呼吸（静止为 1），直接乘在整体透明度上 */
@Composable
private fun NameBar(pulse: Float, modifier: Modifier = Modifier) {
    val tokens = LocalTokens.current
    Box(
        modifier = modifier
            .size(tokens.emptyNameWidth, tokens.emptyNameHeight)
            .alpha(pulse)
            .background(Color.White.copy(alpha = Tokens.EMPTY_NAME_ALPHA), tokens.emptyNameShape),
    )
}

/** 加载中文案：主行 + 三个轮流亮起的省略号 */
@Composable
private fun LoadingCopy(dotT: Float, mainStyle: TextStyle) {
    val tokens = LocalTokens.current
    val mainColor = Color.White.copy(alpha = Tokens.EMPTY_MAIN_ALPHA)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "正在读取应用",
            color = mainColor,
            fontSize = tokens.emptyMainFontSize,
            fontWeight = FontWeight.Medium,
            letterSpacing = tokens.emptyMainLetterSpacing,
            style = mainStyle,
            maxLines = 1,
            modifier = Modifier.alignByBaseline(),
        )
        Spacer(Modifier.width(tokens.emptyDotsLeading))
        repeat(3) { index ->
            Text(
                text = ".",
                color = mainColor.copy(alpha = emptyDotAlpha(dotT, index)),
                fontSize = tokens.emptyMainFontSize,
                fontWeight = FontWeight.Medium,
                style = mainStyle,
                maxLines = 1,
                modifier = Modifier
                    .alignByBaseline()
                    .padding(start = if (index == 0) 0.dp else tokens.emptyDotGap),
            )
        }
    }
}

/** 空列表文案：主行 + 副行 + 「↑ 打开系统设置」—— 全部静态，没有任何动画 */
@Composable
private fun IdleCopy(mainStyle: TextStyle) {
    val tokens = LocalTokens.current
    Text(
        text = "还没有可启动的应用",
        color = Color.White.copy(alpha = Tokens.EMPTY_MAIN_ALPHA),
        fontSize = tokens.emptyMainFontSize,
        fontWeight = FontWeight.Medium,
        letterSpacing = tokens.emptyMainLetterSpacing,
        style = mainStyle,
        textAlign = TextAlign.Center,
        maxLines = 1,
    )
    Text(
        text = "装好应用回到桌面，它会出现在这里",
        color = Color.White.copy(alpha = Tokens.EMPTY_SUB_ALPHA),
        fontSize = tokens.emptySubFontSize,
        letterSpacing = tokens.emptyLetterSpacing,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.padding(top = tokens.emptySubTop),
    )
    Row(
        modifier = Modifier.padding(top = tokens.emptyKeyHintTop),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.emptyKbdGap),
    ) {
        Box(
            modifier = Modifier
                .size(tokens.emptyKbdWidth, tokens.emptyKbdHeight)
                .border(
                    tokens.emptyKbdBorder,
                    Color.White.copy(alpha = Tokens.EMPTY_KBD_BORDER_ALPHA),
                    tokens.emptyKbdShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "↑",
                color = Color.White.copy(alpha = Tokens.EMPTY_KBD_TEXT_ALPHA),
                fontSize = tokens.emptyKbdFontSize,
                maxLines = 1,
            )
        }
        Text(
            text = "打开系统设置",
            color = Color.White.copy(alpha = Tokens.EMPTY_HINT_ALPHA),
            fontSize = tokens.emptyKeyFontSize,
            letterSpacing = tokens.emptyLetterSpacing,
            maxLines = 1,
        )
    }
}

/** 白块底色自身的不透明度（白 .92 × 相位透明度） */
private const val BLOCK_WHITE = 0.92f

/* ------------------------------------------------------------------ 波浪相位 */

/**
 * 单块白块的相位：把全局进度 [t]（0..1）减去本块错开量 [index]×130ms/1500ms，
 * 折回 0..1。与 CSS keyframes 的 animation-delay 效果一致。
 */
private fun wavePhase(t: Float, index: Int): Float {
    val delay = Tokens.EMPTY_WAVE_STAGGER_MS * index / Tokens.EMPTY_WAVE_PERIOD_MS.toFloat()
    val p = (t - delay) % 1f
    return if (p < 0f) p + 1f else p
}

/**
 * 纵向抬升：0 → 1（前 30%）→ 0（后 70%）。
 * 返回值乘 [Tokens.EMPTY_WAVE_OFFSET_PX] 取负就是向上位移。
 */
internal fun emptyWaveRise(t: Float, index: Int): Float {
    val p = wavePhase(t, index)
    return if (p < 0.30f) {
        p / 0.30f
    } else {
        (1f - (p - 0.30f) / 0.70f).coerceIn(0f, 1f)
    }
}

/** 透明度相位：30%（0.30）→ 30%（0.95）→ 55%（0.78）→ 100%（0.30） */
internal fun emptyWaveAlpha(t: Float, index: Int): Float {
    val p = wavePhase(t, index)
    return when {
        p < 0.30f -> lerp(Tokens.EMPTY_BLOCK_WAVE_MIN, Tokens.EMPTY_BLOCK_WAVE_PEAK, p / 0.30f)
        p < 0.55f -> lerp(Tokens.EMPTY_BLOCK_WAVE_PEAK, Tokens.EMPTY_BLOCK_WAVE_FALL, (p - 0.30f) / 0.25f)
        else -> lerp(Tokens.EMPTY_BLOCK_WAVE_FALL, Tokens.EMPTY_BLOCK_WAVE_MIN, (p - 0.55f) / 0.45f)
    }
}

/** 省略号单点透明度：0% / 100% 为 0.18，40% 升到 0.95 */
internal fun emptyDotAlpha(t: Float, index: Int): Float {
    val delay = Tokens.EMPTY_DOT_STAGGER_MS * index / Tokens.EMPTY_DOT_PERIOD_MS.toFloat()
    var p = (t - delay) % 1f
    if (p < 0f) p += 1f
    return if (p < 0.40f) {
        lerp(Tokens.EMPTY_DOT_DIM_ALPHA, Tokens.EMPTY_DOT_PEAK_ALPHA, p / 0.40f)
    } else {
        lerp(Tokens.EMPTY_DOT_PEAK_ALPHA, Tokens.EMPTY_DOT_DIM_ALPHA, (p - 0.40f) / 0.60f)
    }
}

private fun lerp(a: Float, b: Float, f: Float): Float = a + (b - a) * f.coerceIn(0f, 1f)

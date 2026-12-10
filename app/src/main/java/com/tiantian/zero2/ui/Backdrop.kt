package com.tiantian.zero2.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 背景 = 「你装了什么」。
 *
 * 这是整个桌面唯一的不可妥协的语义，落成三条硬规则：
 *
 * 1. **背景是「可见应用集合」的函数。** 色标只从图标主色来，按色相排序后铺成一条横带。
 *    与使用频率、与排序、与焦点、与时间全部无关。
 * 2. **用一次应用不改天色。** frecency 会改动列表顺序，但 [stopsOf] 先把色标按色相
 *    排序再算签名，所以「同一批应用、不同顺序」得到同一份色标、同一个签名。
 * 3. **名单没变就逐像素不变。** 签名相同直接复用上一张图（[remember] 命中），
 *    连淡入都不放。只有装 / 卸 / 隐藏 / 恢复应用，或应用图标主色变了，才允许重画。
 *
 * 为什么这么较真：屏幕底色是这台机器的「长相」。一个会随使用频率变化的家会让人不安。
 *
 * 边界（诚实）：色相排序不能消除所有跳变——一台机器上装的都是紫色应用，背景就是一片紫；
 * 它只是把「多处互补色硬碰」合并成「一处同色系内的起伏」。
 */
object BackdropArt {

    /** 只在 400×225 上逐像素算一次，再放大铺满；色带本来就平滑，省掉一张大图 */
    const val ART_W = 400
    const val ART_H = 225

    /** 色标统一压到这个亮度：电视上白字和图标才压得住 */
    const val STOP_L = 0.21f

    /** 饱和度封顶：偏高会压过图标本身的颜色 */
    const val STOP_S_CAP = 0.55f

    /** 往统一底色里掺 10%，整幅是一个色场，而不是一排色卡 */
    const val MIX_BASE = 0.10f

    /** 掺色的基色 #11141C */
    private const val BASE_R = 17
    private const val BASE_G = 20
    private const val BASE_B = 28

    /** 垂直方向：中间 1.0、上下 0.60 */
    private const val VERT_EDGE = 0.60f

    /** 每一段中心提亮 0.16，避免整条带糊成一片渐变 */
    private const val RHYTHM = 0.16f

    /** 二维高斯光晕：中心 (0.5, 0.55)，加性 +12 */
    private const val GLOW_RX = 0.42f
    private const val GLOW_RY = 0.34f
    private const val GLOW_ADD = 12f

    /**
     * 柔化：原型用 CSS `blur(22px)` + `scale(1.12)`，那是按 1920 宽的屏幕像素算的。
     * 在我们 400 宽的位图上，22 × 400/1920 ≈ 4.6，取半径 5、走两遍盒式模糊近似高斯。
     * 放大铺满时用双线性插值补上剩下的柔度，所以不需要 [androidx.compose.ui.Modifier.blur]
     * （那个还要 API 31+）。
     */
    private const val BLUR_RADIUS = 5
    private const val BLUR_PASSES = 2

    /* ------------------------------------------------------------ 色标构建 */

    /**
     * 图标主色 → 色标序列。
     *
     * 顺序 = 按色相排序（同色相按饱和度兜底，保证确定性）。这就是「色带与使用顺序无关」
     * 那一步：传进来的 [accents] 顺序怎么变，出来的 [IntArray] 都一样。
     *
     * 每个色标做两件事：只压亮度 L、封顶饱和度 S，色相 H 原样保留。这样暖色不会被压成棕色。
     */
    fun stopsOf(accents: List<Int>): IntArray {
        if (accents.isEmpty()) return IntArray(0)
        // 用 Pair<hsl, rgb> 而不是把 rgb 塞进 FloatArray：ARGB 值超出 Float 的精度范围，
        // 一旦变成 Float，签名就会因为末位抖动而不稳定。
        val keyed = accents
            .map { rgb -> hslOf(rgb) to rgb }
            .sortedWith(compareBy({ it.first[0] }, { it.first[1] }))
        return IntArray(keyed.size) { i ->
            val hsl = keyed[i].first
            val stop = colorOf(hsl[0], min(hsl[1], STOP_S_CAP), STOP_L)
            mixWithBase(stop)
        }
    }

    /**
     * 签名 = 排序后各色值的 hex 拼串。
     *
     * 因为 [stopsOf] 已经按色相排过序，这条串只跟「装了哪些应用、各自什么颜色」有关，
     * 与应用在屏幕上的先后无关 —— 这就是「用一次应用，背景逐像素不变」的判据。
     */
    fun signatureOf(stops: IntArray): String =
        stops.joinToString(separator = ",") { String.format(Locale.US, "%08X", it) }

    /** 图标衬底 / 占位色：图标自己有透明区时透出来的底 */
    fun plateOf(accent: Int): Color {
        val hsl = hslOf(accent)
        return Color(colorOf(hsl[0], min(hsl[1], STOP_S_CAP), 0.34f))
    }

    /* ------------------------------------------------------------ 绘图入口 */

    /** 色标 → 一张已经压暗、带节奏与光晕、并且已经模糊过的低分辨率位图 */
    fun image(stops: IntArray): ImageBitmap {
        val px = buildPixels(stops)
        boxBlur(px, ART_W, ART_H, BLUR_RADIUS, BLUR_PASSES)
        val bitmap = Bitmap.createBitmap(px, ART_W, ART_H, Bitmap.Config.ARGB_8888)
        return bitmap.asImageBitmap()
    }

    private fun buildPixels(stops: IntArray): IntArray {
        val w = ART_W
        val h = ART_H
        val n = stops.size
        val sr = FloatArray(n)
        val sg = FloatArray(n)
        val sb = FloatArray(n)
        for (i in 0 until n) {
            sr[i] = ((stops[i] shr 16) and 0xFF).toFloat()
            sg[i] = ((stops[i] shr 8) and 0xFF).toFloat()
            sb[i] = (stops[i] and 0xFF).toFloat()
        }
        val px = IntArray(w * h)
        for (j in 0 until h) {
            val y = j / (h - 1f)
            // 中间亮、上下暗：白字在角落、图标在中带，两端压暗才压得住
            val v = VERT_EDGE + (1f - VERT_EDGE) * (1f - abs(2f * y - 1f).pow(1.5f))
            val gy = (y - 0.55f) / GLOW_RY
            val gy2 = gy * gy
            for (i in 0 until w) {
                val x = i / (w - 1f)
                var cr: Float
                var cg: Float
                var cb: Float
                var rhythm = 0f
                if (n == 0) {
                    // 一个可启动的应用都没有：只剩基色，别让桌面变成空白窗口
                    cr = BASE_R.toFloat()
                    cg = BASE_G.toFloat()
                    cb = BASE_B.toFloat()
                } else if (n == 1) {
                    cr = sr[0]
                    cg = sg[0]
                    cb = sb[0]
                } else {
                    val t = x * (n - 1)
                    val idx = min(t.toInt(), n - 2)
                    var f = t - idx
                    // smoothstep：段内接近纯色，段末才柔和过渡，色带才有「一段段」的感觉
                    f = f * f * (3f - 2f * f)
                    cr = sr[idx] + (sr[idx + 1] - sr[idx]) * f
                    cg = sg[idx] + (sg[idx + 1] - sg[idx]) * f
                    cb = sb[idx] + (sb[idx + 1] - sb[idx]) * f
                    val u = x * (n - 1)
                    val seg = u - floor(u)
                    // 每段中心提亮：最饱和的位置正好落在图标背后最暗处
                    rhythm = (1f - abs(2f * seg - 1f)) * RHYTHM
                }
                val gx = (x - 0.5f) / GLOW_RX
                val glow = exp(-(gx * gx + gy2)) * GLOW_ADD
                val m = v + rhythm
                px[j * w + i] = argb(cr * m + glow, cg * m + glow, cb * m + glow)
            }
        }
        return px
    }

    private fun mixWithBase(color: Int): Int {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        val r2 = (r * (1f - MIX_BASE) + BASE_R * MIX_BASE).roundToInt().coerceIn(0, 255)
        val g2 = (g * (1f - MIX_BASE) + BASE_G * MIX_BASE).roundToInt().coerceIn(0, 255)
        val b2 = (b * (1f - MIX_BASE) + BASE_B * MIX_BASE).roundToInt().coerceIn(0, 255)
        return argb(r2.toFloat(), g2.toFloat(), b2.toFloat())
    }

    private fun argb(r: Float, g: Float, b: Float): Int {
        val ri = r.coerceIn(0f, 255f).toInt()
        val gi = g.coerceIn(0f, 255f).toInt()
        val bi = b.coerceIn(0f, 255f).toInt()
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    /* ------------------------------------------------------------ 盒式模糊 */

    /** 可分离盒式模糊：先横后纵各走一遍，[passes] 遍之后足够接近高斯 */
    private fun boxBlur(px: IntArray, w: Int, h: Int, radius: Int, passes: Int) {
        if (radius <= 0) return
        val tmp = IntArray(px.size)
        repeat(passes) {
            blurRows(px, tmp, w, h, radius)
            blurColumns(tmp, px, w, h, radius)
        }
    }

    private fun blurRows(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (y in 0 until h) {
            val row = y * w
            var sr = 0
            var sg = 0
            var sb = 0
            for (i in -r..r) {
                val p = src[row + i.coerceIn(0, w - 1)]
                sr += (p shr 16) and 0xFF
                sg += (p shr 8) and 0xFF
                sb += p and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val out = src[row + (x - r).coerceIn(0, w - 1)]
                val inc = src[row + (x + r + 1).coerceIn(0, w - 1)]
                sr += ((inc shr 16) and 0xFF) - ((out shr 16) and 0xFF)
                sg += ((inc shr 8) and 0xFF) - ((out shr 8) and 0xFF)
                sb += (inc and 0xFF) - (out and 0xFF)
            }
        }
    }

    private fun blurColumns(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = 2 * r + 1
        for (x in 0 until w) {
            var sr = 0
            var sg = 0
            var sb = 0
            for (i in -r..r) {
                val p = src[i.coerceIn(0, h - 1) * w + x]
                sr += (p shr 16) and 0xFF
                sg += (p shr 8) and 0xFF
                sb += p and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val out = src[(y - r).coerceIn(0, h - 1) * w + x]
                val inc = src[(y + r + 1).coerceIn(0, h - 1) * w + x]
                sr += ((inc shr 16) and 0xFF) - ((out shr 16) and 0xFF)
                sg += ((inc shr 8) and 0xFF) - ((out shr 8) and 0xFF)
                sb += (inc and 0xFF) - (out and 0xFF)
            }
        }
    }

    /* -------------------------------------------------------------- HSL */

    /** ARGB → [h(0..1), s(0..1), l(0..1)]。h 是色相角 / 360，s、l 按 HSL 定义归一化 */
    fun hslOf(color: Int): FloatArray {
        val r = ((color shr 16) and 0xFF) / 255f
        val g = ((color shr 8) and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val l = (max + min) / 2f
        var h = 0f
        var s = 0f
        if (max != min) {
            val d = max - min
            s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
            h = when (max) {
                r -> (g - b) / d + if (g < b) 6f else 0f
                g -> (b - r) / d + 2f
                else -> (r - g) / d + 4f
            }
            h /= 6f
        }
        return floatArrayOf(h, s, l)
    }

    /** HSL → ARGB，色相与饱和度原样保留时只改 L 就是「只压亮度」 */
    fun colorOf(h: Float, s: Float, l: Float): Int {
        val sat = s.coerceIn(0f, 1f)
        val lig = l.coerceIn(0f, 1f)
        if (sat == 0f) {
            val v = (lig * 255f).roundToInt()
            return argb(v.toFloat(), v.toFloat(), v.toFloat())
        }
        val q = if (lig < 0.5f) lig * (1f + sat) else lig + sat - lig * sat
        val p = 2f * lig - q
        fun hue(t0: Float): Float {
            var t = t0
            if (t < 0f) t += 1f
            if (t > 1f) t -= 1f
            return when {
                t < 1f / 6f -> p + (q - p) * 6f * t
                t < 1f / 2f -> q
                t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
                else -> p
            }
        }
        return argb(hue(h + 1f / 3f) * 255f, hue(h) * 255f, hue(h - 1f / 3f) * 255f)
    }
}

/**
 * 背景层。
 *
 * 调用方只递进来「当前可见应用的主色」（顺序随意），这里负责：
 * 算色标 → 算签名 → 签名变了才画新图 → 新旧两层交叠淡入。
 *
 * 注意 [remember] 的 key 是 `signature` 而不是 `stops` 数组：签名不变时连位图都不会重算，
 * 这才是「用一次应用不该换天色」的硬保证。
 */
@Composable
fun Backdrop(accents: List<Int>, modifier: Modifier = Modifier) {
    val stops = remember(accents) { BackdropArt.stopsOf(accents) }
    val signature = remember(stops) { BackdropArt.signatureOf(stops) }
    val layer = remember(signature) { BackdropArt.image(stops) }

    // shown = 已经铺满的那张；layer = 当前该显示的那张
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    val fade = remember { Animatable(1f) }

    LaunchedEffect(layer) {
        val current = shown
        when {
            current == null -> {
                shown = layer
                fade.snapTo(1f)
            }
            current !== layer -> {
                fade.snapTo(0f)
                fade.animateTo(1f, animationSpec = tween(FADE_MS))
                shown = layer
                fade.snapTo(1f)
            }
            // 同一张图：什么都不做，不放淡入
        }
    }

    val base = shown ?: layer
    Canvas(modifier) {
        drawArt(base, alpha = 1f)
        val fading = shown
        if (fading != null && fading !== layer) {
            drawArt(layer, alpha = fade.value)
        }
        // 极淡的暗角，把注意力收到中带（原型 .vignette 的近似）
        drawRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.00f to Color.Transparent,
                    0.26f to Color.Transparent,
                    1.00f to Color.Black.copy(alpha = 0.46f),
                ),
                center = Offset(size.width / 2f, size.height * 0.44f),
                radius = size.width * 0.62f,
            ),
        )
    }
}

/** 换天色时的淡入时长，和原型 `.backdrop` 的 `opacity .55s` 对齐 */
private const val FADE_MS = 550

/**
 * 把 400×225 的带子按 1.12 倍放大铺满（放大是为了让模糊后的边缘落在屏幕外），
 * 双线性插值补齐剩下的柔度。
 */
private fun DrawScope.drawArt(image: ImageBitmap, alpha: Float) {
    val dstW = size.width * 1.12f
    val dstH = size.height * 1.12f
    drawImage(
        image = image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset(
            ((size.width - dstW) / 2f).roundToInt(),
            ((size.height - dstH) / 2f).roundToInt(),
        ),
        dstSize = IntSize(dstW.roundToInt(), dstH.roundToInt()),
        alpha = alpha,
        filterQuality = FilterQuality.Medium,
    )
}

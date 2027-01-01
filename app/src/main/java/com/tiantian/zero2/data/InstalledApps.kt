package com.tiantian.zero2.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 一个可启动的应用。
 *
 * [accent] 是这个图标的主色（原始值，未做亮度/饱和度压制）；
 * 背景层把它压成色标，图标衬底用它，两边共用同一份，不再各算一次。
 *
 * [activityName] 与 [updatedAt] 只服务缓存：前者让落盘后的条目能重新找回入口，
 * 后者（`PackageInfo.lastUpdateTime`）是「图标 / 主色还能不能复用」的新鲜度判据。
 */
data class AppEntry(
    val packageName: String,
    val label: String,
    val icon: Bitmap?,
    val accent: Int,
    val launchIntent: Intent?,
    val activityName: String = "",
    val updatedAt: Long = 0L,
)

/**
 * 真实应用列表：PackageManager 查询 + 图标转 Bitmap + 主色抽样。
 *
 * 全部在 IO 线程做（图标解码 + 逐像素抽样是这里最贵的一段），主线程只收结果。
 * 取色刻意不用 androidx.palette：多一个依赖换不来更好结果，这里的规则是
 * 「剔掉透明 / 近灰 / 近黑 / 近白的像素，剩下取平均」—— 要的是图标的主色调，
 * 不是最亮的或最暗的那一格。
 */
object InstalledApps {

    /**
     * 图标解码边长的候选档位（上限与 [AppCache] 的 `ICON_MAX_SIDE` 一致）。
     *
     * 早期写死 192：1080p 屏上图标显示 160px、焦点放大 1.14 后要 182px，刚好够用；
     * 但 4K 屏同样按「屏宽 / 1920」换算，焦点态要 365px，192px 源图会被拉伸近一倍。
     * 现在按屏幕**物理像素宽度**挑最小够用的一档，1080p 仍是 192，2K 升到 256，4K 升到 384。
     */
    private val ICON_SIZES = intArrayOf(192, 256, 384, 512)

    /** 与 Tokens 保持一致的图标设计尺寸与焦点放大倍率 */
    private const val DESIGN_WIDTH_PX = 1920f
    private const val ICON_DESIGN_PX = 160f
    private const val FOCUS_SCALE = 1.14f

    /** 主色抽样边长：32×32 足够代表整体色调，又不用遍历整张图 */
    private const val SAMPLE = 32

    /** 色度低于这个值算「灰」，不参与主色 */
    private const val MIN_CHROMA = 26

    /** 太暗 / 太亮的像素会把主色拉偏，剔掉 */
    private const val MIN_MAX_CHANNEL = 40
    private const val MAX_MIN_CHANNEL = 232

    /** 连图标都拿不到时的兜底：一套中性深灰，不抢眼 */
    private val FALLBACK_ACCENT = 0xFF2E2E38.toInt()

    /**
     * 查询所有带 launcher 入口的应用，只过滤掉自己。
     *
     * 用 [Intent.CATEGORY_LAUNCHER] 而不是 LEANBACK_LAUNCHER：老盒子上电视应用
     * 不一定声明 leanback 分类，但一定有 launcher 入口；只要能在电视上点开，
     * 就该出现在桌面上。系统设置也是普通 launcher 应用，照常出现在这行里。
     *
     * [previous] 是上一份结果（内存里的旧列表或磁盘缓存读出来的快照）：同一个包
     * 若 `lastUpdateTime` 没变且手上图标的分辨率够用，就直接复用它的图标与主色，
     * 跳过自适应图标渲染和逐像素抽样 —— 重扫最贵的就是这两步。名字与入口每次仍从
     * PackageManager 取新的。分辨率不够（比如从 1080p 换到 4K 屏）会重新解码。
     */
    suspend fun load(
        context: Context,
        previous: List<AppEntry> = emptyList(),
    ): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val iconPx = iconSizeForScreenWidthPx(context.resources.displayMetrics.widthPixels)
        val cachedByPackage = previous.associateBy { it.packageName }
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(query, 0)
        } catch (e: Exception) {
            emptyList()
        }

        val seen = HashSet<String>(resolved.size)
        val result = ArrayList<AppEntry>(resolved.size)
        for (info in resolved) {
            val activityInfo = info.activityInfo ?: continue
            val appInfo = activityInfo.applicationInfo ?: continue
            val pkg = appInfo.packageName ?: continue
            if (pkg == context.packageName) continue
            if (!seen.add(pkg)) continue

            val label = try {
                info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
            } catch (e: Exception) {
                pkg
            }
            val updatedAt = lastUpdateTimeOf(pm, pkg)
            val cached = cachedByPackage[pkg]
            val icon: Bitmap?
            val accent: Int
            if (cached != null && updatedAt != 0L && cached.updatedAt == updatedAt &&
                cached.icon != null && cached.icon.width >= iconPx && cached.icon.height >= iconPx
            ) {
                icon = cached.icon
                accent = cached.accent
            } else {
                val drawable = try {
                    info.loadIcon(pm)
                } catch (e: Exception) {
                    null
                }
                icon = drawable?.let { toBitmap(it, iconPx) }
                accent = accentOf(icon)
            }

            result += AppEntry(
                packageName = pkg,
                label = label,
                icon = icon,
                accent = accent,
                launchIntent = launchIntentOf(pm, pkg, activityInfo.name),
                activityName = activityInfo.name,
                updatedAt = updatedAt,
            )
        }
        result
    }

    /** 包的最近更新时间；取不到返回 0，调用方会把它当作「不可复用」走重新解码 */
    private fun lastUpdateTimeOf(pm: PackageManager, pkg: String): Long = try {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(pkg, 0).lastUpdateTime
    } catch (e: Exception) {
        0L
    }

    /**
     * 优先用系统给的 launcher intent（它带好了 NEW_TASK / 清除栈顶等 flag），
     * 拿不到就用显式组件兜住 —— 有些盒子上的系统应用 getLaunchIntentForPackage 返回 null。
     */
    private fun launchIntentOf(pm: PackageManager, pkg: String, activityName: String): Intent? {
        val fromPm = try {
            pm.getLaunchIntentForPackage(pkg)
        } catch (e: Exception) {
            null
        }
        if (fromPm != null) return fromPm
        return explicitLaunchIntent(pkg, activityName)
    }

    /**
     * 不走 PackageManager 的显式入口：直接用包名 + activity 名拼出来。
     * 读磁盘缓存时用它，省掉每个包一次 binder 调用；后台重扫完成后会被系统 intent 替换。
     */
    internal fun explicitLaunchIntent(pkg: String, activityName: String): Intent? {
        if (pkg.isBlank() || activityName.isBlank()) return null
        return Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(pkg, activityName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /**
     * 按屏幕物理宽度挑图标解码边长：覆盖「160 设计 px × 焦点放大 1.14」所需的物理像素，
     * 取最小够用的一档；小屏不低于 192，超宽屏封顶 512。纯函数，供单测钉住档位。
     */
    internal fun iconSizeForScreenWidthPx(widthPx: Int): Int {
        if (widthPx <= 0) return ICON_SIZES.first()
        val needed = ICON_DESIGN_PX * (widthPx / DESIGN_WIDTH_PX) * FOCUS_SCALE
        return ICON_SIZES.firstOrNull { it >= needed } ?: ICON_SIZES.last()
    }

    /**
     * Drawable → Bitmap。统一走 [Drawable.draw]：自适应图标（API 26+）会自己合成前后景，
     * `BitmapDrawable` 也会按自身 density 缩放后再画，比直接取 `drawable.bitmap` 原始像素更准。
     */
    private fun toBitmap(drawable: Drawable, size: Int): Bitmap? {
        val bitmap = try {
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        } catch (e: Exception) {
            return null
        } catch (e: OutOfMemoryError) {
            return null
        }
        return try {
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            bitmap
        } catch (e: Exception) {
            // 少数配置（如 hardware bitmap）不能画到软件画布，退回原始像素缩放
            bitmap.recycle()
            if (drawable is BitmapDrawable) {
                val src = drawable.bitmap
                if (src != null && !src.isRecycled) {
                    try {
                        return Bitmap.createScaledBitmap(src, size, size, true)
                    } catch (_: Exception) {
                    }
                }
            }
            null
        } catch (e: OutOfMemoryError) {
            bitmap.recycle()
            null
        }
    }

    /**
     * 图标主色：32×32 抽样后剔掉透明 / 近灰 / 近黑 / 近白，剩下的取平均。
     * 一个彩色像素都没有时退回「全部不透明像素的平均」，再没有就用兜底色。
     */
    private fun accentOf(icon: Bitmap?): Int {
        if (icon == null || icon.isRecycled) return FALLBACK_ACCENT
        val small = try {
            Bitmap.createScaledBitmap(icon, SAMPLE, SAMPLE, true)
        } catch (e: Exception) {
            icon
        }
        val pixels = IntArray(SAMPLE * SAMPLE)
        try {
            small.getPixels(pixels, 0, SAMPLE, 0, 0, SAMPLE, SAMPLE)
        } catch (e: Exception) {
            if (small !== icon) small.recycle()
            return FALLBACK_ACCENT
        }
        if (small !== icon) small.recycle()

        var chromaR = 0L
        var chromaG = 0L
        var chromaB = 0L
        var chromaN = 0L
        var allR = 0L
        var allG = 0L
        var allB = 0L
        var allN = 0L

        for (p in pixels) {
            val alpha = (p ushr 24) and 0xFF
            if (alpha < 128) continue
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            allR += r
            allG += g
            allB += b
            allN++
            val max = maxOf(r, g, b)
            val min = minOf(r, g, b)
            if (max - min < MIN_CHROMA) continue
            if (max < MIN_MAX_CHANNEL) continue
            if (min > MAX_MIN_CHANNEL) continue
            chromaR += r
            chromaG += g
            chromaB += b
            chromaN++
        }

        if (chromaN > 0) {
            return rgbOf(chromaR / chromaN, chromaG / chromaN, chromaB / chromaN)
        }
        if (allN > 0) {
            return rgbOf(allR / allN, allG / allN, allB / allN)
        }
        return FALLBACK_ACCENT
    }

    private fun rgbOf(r: Long, g: Long, b: Long): Int =
        (0xFF shl 24) or ((r.toInt() and 0xFF) shl 16) or ((g.toInt() and 0xFF) shl 8) or (b.toInt() and 0xFF)
}

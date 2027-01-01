package com.tiantian.zero2.data

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 应用列表的磁盘缓存（`filesDir/app_cache/`）。
 *
 * 为什么需要它：冷启动时 PackageManager 查询很快，慢的是逐个渲染自适应图标再抽样主色
 * （老机器上十几秒都见过）。把上一次扫描结果落盘后，下一次进桌面把快照读出来直接画，
 * 后台再重扫校正 —— 首次进桌面不再只能盯着加载动画。
 *
 * 目录结构：
 * - `index.txt`：元数据，每行一个应用（包名 / 主色 / 更新时间 / 入口 / 名字），纯文本，
 *   编解码见 [AppCacheCodec]；
 * - `icons/<包名>.bin`：图标的原始 ARGB 像素（8 字节宽高头 + 像素），边长按屏幕物理宽度
 *   在 192 / 256 / 384 / 512 中选，见 `InstalledApps.iconSizeForScreenWidthPx`。
 *   不用 PNG：读的时候要在主线程冷启动前同步解出来，PNG 解码在老机上一次要几十毫秒，
 *   十几张就将近一秒；原始像素只要 memcpy 级别的一步 `createBitmap`，写盘也省掉压缩。
 *
 * 写入顺序是「先图标、后索引，最后清旧图标」：任何时刻崩溃，读到的索引引用的图标都还在。
 * 写盘串行（`@Synchronized`）；读取不加锁，宁可读到旧索引也不要阻塞主线程。
 */
object AppCache {

    private const val DIR = "app_cache"
    private const val ICON_DIR = "icons"
    private const val META = "index.txt"
    private const val ICON_EXT = "bin"

    /** 宽、高各 4 字节（小端） */
    private const val ICON_HEADER = 8

    /** 单边上限：挡住损坏头导致的超大分配 */
    private const val ICON_MAX_SIDE = 512

    /**
     * 读取上一次落盘的快照。没有缓存、文件损坏或单张图标解码失败都不抛异常：
     * 缺图标的条目 `icon = null`，整份损坏则退化成空列表（走正常扫描）。
     *
     * 不加锁：写入是「先图标后索引」的原子替换，读者最坏读到旧索引或个别图标解码失败，
     * 不会因为开机预热线程正在写盘而把主线程卡在锁上（主线程冷启动会同步调它）。
     */
    fun read(context: Context): List<AppEntry> {
        val root = File(context.filesDir, DIR)
        val metaFile = File(root, META)
        if (!metaFile.isFile) return emptyList()
        val text = try {
            metaFile.readText()
        } catch (e: Exception) {
            return emptyList()
        }
        val metas = AppCacheCodec.decode(text)
        if (metas.isEmpty()) return emptyList()

        val iconDir = File(root, ICON_DIR)
        val result = ArrayList<AppEntry>(metas.size)
        for (m in metas) {
            val bitmap = try {
                readIcon(File(iconDir, iconFileName(m.packageName)))
            } catch (e: Exception) {
                null
            }
            result += AppEntry(
                packageName = m.packageName,
                label = m.label,
                icon = bitmap,
                accent = m.accent,
                launchIntent = InstalledApps.explicitLaunchIntent(m.packageName, m.activityName),
                activityName = m.activityName,
                updatedAt = m.updatedAt,
            )
        }
        return result
    }

    /**
     * 把一份完整扫描结果落盘。图标按包名存原始像素；`updatedAt` 没变且分辨率够用的
     * 图标不重写，已不在列表里的旧图标顺手删掉。
     */
    @Synchronized
    fun write(context: Context, apps: List<AppEntry>) {
        val root = File(context.filesDir, DIR)
        val iconDir = File(root, ICON_DIR)
        if (!root.isDirectory && !root.mkdirs()) return
        if (!iconDir.isDirectory && !iconDir.mkdirs()) return

        // 旧索引里各包的 updatedAt：只有同版本缓存才可复用图标，v1 → v2 升级时全量重写
        val oldUpdatedAt = try {
            val metaFile = File(root, META)
            val text = if (metaFile.isFile) metaFile.readText() else ""
            if (text.startsWith(AppCacheCodec.HEADER + "\n")) {
                AppCacheCodec.decode(text).associate { it.packageName to it.updatedAt }
            } else {
                emptyMap()
            }
        } catch (e: Exception) {
            emptyMap()
        }

        val wantIcons = HashSet<String>()
        for (app in apps) {
            val icon = app.icon ?: continue
            val name = iconFileName(app.packageName)
            wantIcons += name
            val target = File(iconDir, name)
            // 包没更新时，只有磁盘上那张图的分辨率也够用才跳过重写：
            // 同一份 v2 缓存被搬到更高分辨率的屏幕上时，要用新边长补写一次
            if (target.isFile && oldUpdatedAt[app.packageName] == app.updatedAt) {
                val diskSide = iconFileSide(target)
                if (diskSide >= icon.width && diskSide >= icon.height) continue
            }

            val tmp = File(iconDir, "$name.tmp")
            try {
                val ok = writeIcon(tmp, icon)
                if (ok) {
                    if (target.exists()) target.delete()
                    if (!tmp.renameTo(target)) tmp.delete()
                } else {
                    tmp.delete()
                }
            } catch (e: Exception) {
                tmp.delete()
            }
        }

        // 清掉已卸载 / 已隐藏不掉的旧图标；.tmp 残留也一并清
        try {
            iconDir.listFiles()?.forEach { f ->
                if (f.name !in wantIcons) f.delete()
            }
        } catch (e: Exception) {
        }

        // 索引最后替换：读到新索引时它引用的图标都已经就位
        val text = AppCacheCodec.encode(apps)
        val metaFile = File(root, META)
        val tmpMeta = File(root, "$META.tmp")
        try {
            tmpMeta.writeText(text)
            if (metaFile.exists()) metaFile.delete()
            if (!tmpMeta.renameTo(metaFile)) {
                metaFile.writeText(text)
                tmpMeta.delete()
            }
        } catch (e: Exception) {
            tmpMeta.delete()
        }
    }

    private fun iconFileName(packageName: String) = "$packageName.$ICON_EXT"

    /** 只读文件头 8 字节拿边长；文件缺失或损坏返回 -1，让调用方重写 */
    private fun iconFileSide(file: File): Int = try {
        FileInputStream(file).use { input ->
            val head = ByteArray(ICON_HEADER)
            if (input.read(head) != ICON_HEADER) -1
            else {
                val buf = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
                val w = buf.int
                val h = buf.int
                if (w > 0 && w == h && w <= ICON_MAX_SIDE) w else -1
            }
        }
    } catch (e: Exception) {
        -1
    }

    /** 原始像素落盘：`宽(4) 高(4) 像素(宽×高×4)`，全部小端 */
    private fun writeIcon(file: File, icon: Bitmap): Boolean {
        val w = icon.width
        val h = icon.height
        if (w <= 0 || h <= 0 || w > ICON_MAX_SIDE || h > ICON_MAX_SIDE) return false
        val pixels = IntArray(w * h)
        icon.getPixels(pixels, 0, w, 0, 0, w, h)
        val buf = ByteBuffer.allocate(ICON_HEADER + w * h * 4).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(w)
        buf.putInt(h)
        buf.asIntBuffer().put(pixels)
        file.writeBytes(buf.array())
        return true
    }

    /** 读回原始像素并直接建位图；文件缺失或损坏返回 null */
    private fun readIcon(file: File): Bitmap? {
        if (!file.isFile) return null
        val bytes = file.readBytes()
        if (bytes.size < ICON_HEADER) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val w = buf.int
        val h = buf.int
        if (w <= 0 || h <= 0 || w > ICON_MAX_SIDE || h > ICON_MAX_SIDE) return null
        if (bytes.size != ICON_HEADER + w * h * 4) return null
        val pixels = IntArray(w * h)
        buf.asIntBuffer().get(pixels)
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }
}

/** 缓存索引里的一行元数据。 */
internal data class CachedAppMeta(
    val packageName: String,
    val label: String,
    val accent: Int,
    val activityName: String,
    val updatedAt: Long,
)

/**
 * 索引文件的纯文本编解码。
 *
 * 刻意不用 JSON 库，也不用 `android.util.Base64`：纯 Kotlin 实现，JVM 单测可以直接跑。
 * 格式：首行版本 `v2`，其后每行 `包名\t主色\t更新时间\t入口\t名字`；字段内的反斜杠、
 * 制表符、换行转义成 `\\` / `\t` / `\n` / `\r`。坏行跳过，不让一行脏数据毁掉整份缓存。
 * v2 与 v1 字段相同，升版本号是为了让旧版 192px 缓存失效重扫（图标改按屏宽选档）。
 */
internal object AppCacheCodec {

    internal const val HEADER = "v2"

    fun encode(apps: List<AppEntry>): String = buildString {
        append(HEADER).append('\n')
        for (a in apps) {
            append(esc(a.packageName)).append('\t')
            append(a.accent).append('\t')
            append(a.updatedAt).append('\t')
            append(esc(a.activityName)).append('\t')
            append(esc(a.label)).append('\n')
        }
    }

    fun decode(text: String): List<CachedAppMeta> {
        val lines = text.split('\n')
        if (lines.isEmpty() || lines[0] != HEADER) return emptyList()
        val result = ArrayList<CachedAppMeta>(lines.size - 1)
        for (i in 1 until lines.size) {
            val line = lines[i]
            if (line.isEmpty()) continue
            val parts = line.split('\t')
            if (parts.size != 5) continue
            val accent = parts[1].toIntOrNull() ?: continue
            val updatedAt = parts[2].toLongOrNull() ?: continue
            val pkg = unesc(parts[0])
            if (pkg.isEmpty()) continue
            result += CachedAppMeta(
                packageName = pkg,
                label = unesc(parts[4]),
                accent = accent,
                activityName = unesc(parts[3]),
                updatedAt = updatedAt,
            )
        }
        return result
    }

    private fun esc(s: String): String = buildString(s.length) {
        for (c in s) {
            when (c) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(c)
            }
        }
    }

    private fun unesc(s: String): String {
        if ('\\' !in s) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    '\\' -> { sb.append('\\'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    else -> { sb.append(c); i += 1 }
                }
            } else {
                sb.append(c)
                i += 1
            }
        }
        return sb.toString()
    }
}

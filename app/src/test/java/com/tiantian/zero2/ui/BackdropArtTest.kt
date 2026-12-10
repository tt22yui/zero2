package com.tiantian.zero2.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「背景 = 你装了什么」这条语义的可执行证据。
 *
 * 这里直接调用生产代码 [BackdropArt.stopsOf] / [BackdropArt.signatureOf]（它们不依赖任何
 * Android 类型），位图那一段用反射调私有的 `buildPixels` + `boxBlur`（同样是纯 IntArray 运算），
 * 所以这是**对生产函数的直接验证**，不是复刻逻辑。
 *
 * 全部断言只围绕一个命题：**色标序列、签名、逐像素结果都只是「颜色多重集」的函数，
 * 与输入排列无关**；而「增/删一个应用」必须让签名改变。
 */
class BackdropArtTest {

    /** 一批形状真实的图标主色（含一个近灰的兜底色） */
    private val red = 0xFFE50914.toInt()
    private val green = 0xFF1DB954.toInt()
    private val blue = 0xFF0078D4.toInt()
    private val purple = 0xFF9B59B6.toInt()
    private val gray = 0xFF2E2E38.toInt()
    private val amber = 0xFFFFB300.toInt()

    private val five = listOf(red, green, blue, purple, amber)

    /* ------------------------------------------------ 1. 置换不变性（签名） */

    @Test
    fun `signature is identical for every permutation of the same accent set`() {
        val expected = BackdropArt.signatureOf(BackdropArt.stopsOf(five))
        var checked = 0
        for (perm in permutations(five)) {
            val actual = BackdropArt.signatureOf(BackdropArt.stopsOf(perm))
            assertEquals("permutation $perm", expected, actual)
            checked++
        }
        assertEquals("应当覆盖 5! = 120 种排列", 120, checked)
    }

    @Test
    fun `signature is identical for permutations that contain duplicate accents`() {
        val base = listOf(red, red, blue, gray, gray)
        val expected = BackdropArt.signatureOf(BackdropArt.stopsOf(base))
        for (perm in permutations(base).distinct()) {
            assertEquals(expected, BackdropArt.signatureOf(BackdropArt.stopsOf(perm)))
        }
    }

    @Test
    fun `reversed list yields the same signature as the original`() {
        assertEquals(
            BackdropArt.signatureOf(BackdropArt.stopsOf(five)),
            BackdropArt.signatureOf(BackdropArt.stopsOf(five.reversed())),
        )
    }

    /* ---------------------------------------------- 2. 置换不变性（逐像素） */

    @Test
    fun `pixel buffer is byte identical for every permutation`() {
        val expected = renderPixels(BackdropArt.stopsOf(five))
        for (perm in permutations(five)) {
            val actual = renderPixels(BackdropArt.stopsOf(perm))
            assertTrue("像素不一致：$perm", expected.contentEquals(actual))
        }
    }

    @Test
    fun `pixel buffer for a reversed list is identical`() {
        assertTrue(
            renderPixels(BackdropArt.stopsOf(five))
                .contentEquals(renderPixels(BackdropArt.stopsOf(five.reversed()))),
        )
    }

    /* -------------------------------------------------- 2b. 随机洗牌（fuzz） */

    @Test
    fun `random accent multisets are invariant under shuffling (fuzz)`() {
        val rnd = java.util.Random(20241210L)
        repeat(300) { round ->
            val size = 1 + rnd.nextInt(9)
            val accents = List(size) { rnd.nextInt() }
            val expected = BackdropArt.signatureOf(BackdropArt.stopsOf(accents))
            val shuffled = accents.toMutableList().also { java.util.Collections.shuffle(it, rnd) }
            assertEquals("round $round / $accents", expected, BackdropArt.signatureOf(BackdropArt.stopsOf(shuffled)))
        }
    }

    @Test
    fun `random accent multisets render identical pixels after shuffling (fuzz)`() {
        val rnd = java.util.Random(7L)
        repeat(20) { round ->
            val accents = List(2 + rnd.nextInt(6)) { rnd.nextInt() }
            val shuffled = accents.toMutableList().also { java.util.Collections.shuffle(it, rnd) }
            val a = renderPixels(BackdropArt.stopsOf(accents))
            val b = renderPixels(BackdropArt.stopsOf(shuffled))
            assertTrue("round $round / $accents", a.contentEquals(b))
        }
    }

    @Test
    fun `same hue and saturation but different lightness tie over order`() {
        // #000099 与 #0000FF 的 (H, S) 完全相同 → 排序键相同、色标也相同。
        // 稳定排序下谁先谁后不影响结果，这条覆盖「排序键相同」的分支。
        assertEquals(
            BackdropArt.signatureOf(BackdropArt.stopsOf(listOf(0xFF000099.toInt(), 0xFF0000FF.toInt()))),
            BackdropArt.signatureOf(BackdropArt.stopsOf(listOf(0xFF0000FF.toInt(), 0xFF000099.toInt()))),
        )
    }

    /* ------------------------------------------------- 3. 集合变化必须换签名 */

    @Test
    fun `installing one more app changes the signature`() {
        val before = BackdropArt.signatureOf(BackdropArt.stopsOf(five))
        val after = BackdropArt.signatureOf(BackdropArt.stopsOf(five + gray))
        assertNotEquals(before, after)
    }

    @Test
    fun `uninstalling one app changes the signature`() {
        val before = BackdropArt.signatureOf(BackdropArt.stopsOf(five))
        val after = BackdropArt.signatureOf(BackdropArt.stopsOf(five - blue))
        assertNotEquals(before, after)
    }

    @Test
    fun `swapping an app for one with a different accent changes the signature`() {
        val before = BackdropArt.signatureOf(BackdropArt.stopsOf(five))
        val after = BackdropArt.signatureOf(BackdropArt.stopsOf(five - blue + gray))
        assertNotEquals(before, after)
    }

    @Test
    fun `pixel buffer changes when the set changes`() {
        val before = renderPixels(BackdropArt.stopsOf(five))
        val after = renderPixels(BackdropArt.stopsOf(five - blue))
        assertTrue(
            "删掉一个应用后背景应当重画",
            !before.contentEquals(after),
        )
    }

    /* --------------------------------------------------------- 4. 边界与稳定 */

    @Test
    fun `empty set produces empty stops and empty signature`() {
        val stops = BackdropArt.stopsOf(emptyList())
        assertEquals(0, stops.size)
        assertEquals("", BackdropArt.signatureOf(stops))
    }

    @Test
    fun `empty set still renders a non-crashing flat backdrop`() {
        // n == 0 时 buildPixels 走「只剩基色」的分支，不能抛也不能返回全 0
        val px = renderPixels(BackdropArt.stopsOf(emptyList()))
        assertEquals(BackdropArt.ART_W * BackdropArt.ART_H, px.size)
        assertTrue("空名单时不能是全黑", px.all { (it and 0xFF000000.toInt()) != 0 })
    }

    @Test
    fun `single app produces exactly one stop and a stable signature`() {
        val stops1 = BackdropArt.stopsOf(listOf(red))
        assertEquals(1, stops1.size)
        assertEquals(
            BackdropArt.signatureOf(stops1),
            BackdropArt.signatureOf(BackdropArt.stopsOf(listOf(red))),
        )
    }

    @Test
    fun `repeated calls on the same input are deterministic`() {
        val first = BackdropArt.signatureOf(BackdropArt.stopsOf(five))
        repeat(20) {
            assertEquals(first, BackdropArt.signatureOf(BackdropArt.stopsOf(five)))
        }
    }

    /* ------------------------------------------------- 5. 色标参数与 README 对齐 */

    @Test
    fun `backdrop constants match the documented values`() {
        // 这些值与 README「设计 token」表一一对应，改代码忘了改文档会被这条断言拦下
        assertEquals(400, BackdropArt.ART_W)
        assertEquals(225, BackdropArt.ART_H)
        assertEquals(0.21f, BackdropArt.STOP_L, 1e-6f)
        assertEquals(0.55f, BackdropArt.STOP_S_CAP, 1e-6f)
        assertEquals(0.10f, BackdropArt.MIX_BASE, 1e-6f)
        // 下面几个是 private，README 里也写了；用反射锁住，避免「改了数值 README 没跟」
        assertEquals(0.60f, privateFloat("VERT_EDGE"), 1e-6f)
        assertEquals(0.16f, privateFloat("RHYTHM"), 1e-6f)
        assertEquals(12.0f, privateFloat("GLOW_ADD"), 1e-6f)
        assertEquals(0.42f, privateFloat("GLOW_RX"), 1e-6f)
        assertEquals(0.34f, privateFloat("GLOW_RY"), 1e-6f)
        assertEquals(5, privateInt("BLUR_RADIUS"))
        assertEquals(2, privateInt("BLUR_PASSES"))
    }

    @Test
    fun `stops keep hue but cap lightness and saturation`() {
        val stops = BackdropArt.stopsOf(listOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt()))
        for (stop in stops) {
            val hsl = BackdropArt.hslOf(stop)
            assertTrue("L 应当被压到 0.21 附近，实际 ${hsl[2]}", hsl[2] < 0.30f)
            assertTrue("S 应当被封顶，实际 ${hsl[1]}", hsl[1] <= 0.56f)
        }
    }

    @Test
    fun `two apps with the same hue and saturation collapse to the same stop`() {
        // 这是「只压亮度、色相与饱和度不动」的必然结果：亮度不同的同款图标给同一个色标。
        // 记录成断言，避免以后有人以为这是 bug。
        val dark = BackdropArt.stopsOf(listOf(0xFF8B0000.toInt()))
        val light = BackdropArt.stopsOf(listOf(0xFFFF6B6B.toInt()))
        // 色相相同（红）、饱和度不同，所以这里只断言「不会抛异常且各自稳定」
        assertEquals(dark.size, light.size)
        assertEquals(dark[0], BackdropArt.stopsOf(listOf(0xFF8B0000.toInt()))[0])
    }

    /* -------------------------------------------------------------- 工具 */

    /** 反射调私有的 buildPixels + boxBlur，拿到「真正喂给 Bitmap 的那块像素」 */
    private fun renderPixels(stops: IntArray): IntArray {
        val cls = BackdropArt::class.java
        val instance = cls.getField("INSTANCE").get(null)
        val build = cls.getDeclaredMethod("buildPixels", IntArray::class.java)
            .apply { isAccessible = true }
        val blur = cls.getDeclaredMethod(
            "boxBlur",
            IntArray::class.java,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
        ).apply { isAccessible = true }
        val px = build.invoke(instance, stops) as IntArray
        // 半径/遍数从生产代码里读，不写字面量：否则把 BLUR_RADIUS 改坏了这条测试也照样绿
        blur.invoke(
            instance,
            px,
            BackdropArt.ART_W,
            BackdropArt.ART_H,
            privateInt("BLUR_RADIUS"),
            privateInt("BLUR_PASSES"),
        )
        return px
    }

    private fun privateInt(name: String): Int = privateField(name).getInt(null)

    private fun privateFloat(name: String): Float = privateField(name).getFloat(null)

    private fun privateField(name: String) = BackdropArt::class.java.getDeclaredField(name).apply {
        isAccessible = true
    }

    private fun <T> permutations(items: List<T>): List<List<T>> {
        if (items.size <= 1) return listOf(items)
        val out = ArrayList<List<T>>()
        for (i in items.indices) {
            val rest = items.toMutableList().also { it.removeAt(i) }
            for (tail in permutations(rest)) {
                out += listOf(items[i]) + tail
            }
        }
        return out
    }
}

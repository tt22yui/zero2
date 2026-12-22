package com.tiantian.zero2.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「设备是否真带电池」的判定证据。
 *
 * 这条判定直接决定右上角电量显不显示：真实手机必须显示，
 * 假装有电池的电视盒子（present=true 但电压/温度全 0）必须隐藏。
 */
class BatteryTest {

    @Test
    fun `real phone battery is recognized`() {
        // 红米 3 实测值：present=true, level=95/100, voltage=4274mV, temperature=231（23.1℃）
        assertTrue(isRealBattery(present = true, level = 95, scale = 100, voltage = 4274, temperature = 231))
    }

    @Test
    fun `box that only fakes present and level is rejected`() {
        assertFalse(isRealBattery(present = true, level = 100, scale = 100, voltage = 0, temperature = 0))
    }

    @Test
    fun `absent or malformed battery is rejected`() {
        assertFalse(isRealBattery(present = false, level = 95, scale = 100, voltage = 4274, temperature = 231))
        assertFalse(isRealBattery(present = true, level = -1, scale = 100, voltage = 4274, temperature = 231))
        assertFalse(isRealBattery(present = true, level = 101, scale = 100, voltage = 4274, temperature = 231))
        assertFalse(isRealBattery(present = true, level = 95, scale = 0, voltage = 4274, temperature = 231))
    }

    @Test
    fun `voltage or temperature alone is enough`() {
        assertTrue(isRealBattery(present = true, level = 50, scale = 100, voltage = 3800, temperature = 0))
        assertTrue(isRealBattery(present = true, level = 50, scale = 100, voltage = 0, temperature = -50))
    }

    @Test
    fun `level is converted to a 0-100 percent`() {
        assertEquals(95, levelToPercent(95, 100))
        assertEquals(100, levelToPercent(100, 100))
        assertEquals(0, levelToPercent(0, 100))
        assertEquals(33, levelToPercent(1, 3))
        assertEquals(50, levelToPercent(50, 100))
    }

    @Test
    fun `conversion clamps and tolerates bad scale`() {
        assertEquals(0, levelToPercent(5, 0))
        assertEquals(100, levelToPercent(150, 100))
        assertEquals(0, levelToPercent(-3, 100))
    }
}

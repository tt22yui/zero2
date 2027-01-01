package com.tiantian.zero2.data

import android.os.BatteryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * 「设备是否真带电池」的判定证据。
 *
 * 这条判定直接决定右上角电量显不显示：真实手机必须显示，
 * 只插电、却上报 present=true 与主板温度的电视盒子必须隐藏。
 */
class BatteryTest {

    @Test
    fun `real phone battery is recognized`() {
        // 红米 3 实测值：present=true, level=95/100, voltage=4274mV, temperature=231（23.1℃）
        assertTrue(
            isRealBattery(
                present = true, level = 95, scale = 100, voltage = 4274, temperature = 231,
            ),
        )
    }

    @Test
    fun `box that only fakes present and level is rejected`() {
        assertFalse(isRealBattery(present = true, level = 100, scale = 100, voltage = 0, temperature = 0))
    }

    @Test
    fun `box with non-zero temperature but zero voltage is rejected`() {
        // q201 盒子实测：present=true, level=100, voltage=0, temperature=424（42.4℃），AC powered
        // 温度来自主板/充电 IC，不是电池存在的证据
        assertFalse(isRealBattery(present = true, level = 100, scale = 100, voltage = 0, temperature = 424))
    }

    @Test
    fun `absent malformed or out-of-range voltage is rejected`() {
        assertFalse(isRealBattery(present = false, level = 95, scale = 100, voltage = 4274))
        assertFalse(isRealBattery(present = true, level = -1, scale = 100, voltage = 4274))
        assertFalse(isRealBattery(present = true, level = 101, scale = 100, voltage = 4274))
        assertFalse(isRealBattery(present = true, level = 95, scale = 0, voltage = 4274))
        assertFalse(isRealBattery(present = true, level = 100, scale = 100, voltage = 500))
        assertFalse(isRealBattery(present = true, level = 100, scale = 100, voltage = 50000))
    }

    @Test
    fun `voltage is the evidence and temperature is ignored`() {
        assertTrue(isRealBattery(present = true, level = 50, scale = 100, voltage = 3800, temperature = 0))
        assertTrue(isRealBattery(present = true, level = 50, scale = 100, voltage = 3800, temperature = -50))
    }

    @Test
    fun `sysfs without power supply rejects even a plausible broadcast`() {
        assertNull(
            resolveBatteryStatus(
                present = true,
                level = 100,
                scale = 100,
                voltage = 4274,
                sysfsHasBattery = false,
            ),
        )
        assertEquals(
            BatteryStatus(100),
            resolveBatteryStatus(
                present = true,
                level = 100,
                scale = 100,
                voltage = 4274,
                sysfsHasBattery = true,
            ),
        )
    }

    @Test
    fun `hasBatterySupply reads kernel power supply types`() {
        val dir = Files.createTempDirectory("zero2-power-supply").toFile()
        try {
            // 目录可读但为空：盒子没有暴露任何供电设备
            assertFalse(hasBatterySupply(dir)!!)

            val ac = File(dir, "ac").apply { mkdir() }
            File(ac, "type").writeText("AC\n")
            assertFalse(hasBatterySupply(dir)!!)

            val battery = File(dir, "battery").apply { mkdir() }
            File(battery, "type").writeText("Li-ion\n")
            assertTrue(hasBatterySupply(dir)!!)
        } finally {
            dir.deleteRecursively()
        }
        assertNull(hasBatterySupply(File(dir, "missing")))
    }

    @Test
    fun `charging comes from status or any power source`() {
        // 充电中 / 已充满
        assertTrue(isCharging(BatteryManager.BATTERY_STATUS_CHARGING, 0))
        assertTrue(isCharging(BatteryManager.BATTERY_STATUS_FULL, 0))
        // 状态在 NOT_CHARGING 但插着电（AC / USB / 无线）：仍算充电
        assertTrue(isCharging(BatteryManager.BATTERY_STATUS_NOT_CHARGING, BatteryManager.BATTERY_PLUGGED_AC))
        assertTrue(isCharging(BatteryManager.BATTERY_STATUS_UNKNOWN, BatteryManager.BATTERY_PLUGGED_USB))
        assertTrue(isCharging(BatteryManager.BATTERY_STATUS_DISCHARGING, BatteryManager.BATTERY_PLUGGED_WIRELESS))
        // 没插电、也没在充电
        assertFalse(isCharging(BatteryManager.BATTERY_STATUS_DISCHARGING, 0))
        assertFalse(isCharging(BatteryManager.BATTERY_STATUS_NOT_CHARGING, 0))
        assertFalse(isCharging(BatteryManager.BATTERY_STATUS_UNKNOWN, 0))
    }

    @Test
    fun `resolveBatteryStatus carries charging flag`() {
        val charging = resolveBatteryStatus(
            present = true,
            level = 60,
            scale = 100,
            voltage = 4100,
            status = BatteryManager.BATTERY_STATUS_CHARGING,
            plugged = BatteryManager.BATTERY_PLUGGED_USB,
            sysfsHasBattery = true,
        )
        assertEquals(BatteryStatus(60, charging = true), charging)

        val unplugged = resolveBatteryStatus(
            present = true,
            level = 60,
            scale = 100,
            voltage = 4100,
            status = BatteryManager.BATTERY_STATUS_DISCHARGING,
            plugged = 0,
            sysfsHasBattery = true,
        )
        assertEquals(BatteryStatus(60, charging = false), unplugged)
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

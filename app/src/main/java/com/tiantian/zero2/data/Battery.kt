package com.tiantian.zero2.data

import android.content.Intent
import android.os.BatteryManager
import java.io.File
import kotlin.math.roundToInt

/** 电池电量读数。只有确认设备真有电池时才存在（见 [parseBattery]）。 */
data class BatteryStatus(val percent: Int, val charging: Boolean = false)

private const val MIN_BATTERY_VOLTAGE_MV = 1000
private const val MAX_BATTERY_VOLTAGE_MV = 20000
private const val POWER_SUPPLY_DIR = "/sys/class/power_supply"

/**
 * 判断设备是否**真带电池**。
 *
 * 只看 `present` 不够：不少电视盒子的固件会假装有电池，上报 `present=true`、
 * `level=100`，甚至还带一个非零的主板/充电 IC 温度。温度不能当作电池存在的证据，
 * 真电池至少会报出合理范围内的电压（mV），所以这里只认电压。
 */
internal fun isRealBattery(
    present: Boolean,
    level: Int,
    scale: Int,
    voltage: Int,
    // 温度不参与判定：纯插线的盒子也会报非零主板温度
    @Suppress("UNUSED_PARAMETER") temperature: Int = 0,
): Boolean = present && scale > 0 && level in 0..scale &&
    voltage in MIN_BATTERY_VOLTAGE_MV..MAX_BATTERY_VOLTAGE_MV

/** 把 `level / scale` 折成 0~100 的百分比。 */
internal fun levelToPercent(level: Int, scale: Int): Int {
    if (scale <= 0) return 0
    return (level * 100f / scale).roundToInt().coerceIn(0, 100)
}

/**
 * 是否处于充电状态。广播的 `EXTRA_STATUS` 是充电 / 已充满，或有任意供电来源
 * （`EXTRA_PLUGGED` 非 0：AC、USB、无线）时都算——有些机器电量封顶后
 * 状态会在 CHARGING 与 NOT_CHARGING 之间跳，但插着电的语义没变。
 */
internal fun isCharging(status: Int, plugged: Int): Boolean =
    status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL ||
        plugged != 0

/** 结合内核 sysfs 与广播读数得出电量；任一证据明确否定电池就返回 null。 */
internal fun resolveBatteryStatus(
    present: Boolean,
    level: Int,
    scale: Int,
    voltage: Int,
    temperature: Int = 0,
    status: Int = BatteryManager.BATTERY_STATUS_UNKNOWN,
    plugged: Int = 0,
    sysfsHasBattery: Boolean? = null,
): BatteryStatus? {
    if (sysfsHasBattery == false) return null
    if (!isRealBattery(present, level, scale, voltage, temperature)) return null
    return BatteryStatus(
        percent = levelToPercent(level, scale),
        charging = isCharging(status, plugged),
    )
}

/**
 * 从 `ACTION_BATTERY_CHANGED` 的 intent 读出电量；设备没有真电池时返回 null。
 *
 * [sysfsHasBattery] 由 [hasBatterySupply] 提供；省略时在这里现场查一次。
 */
fun parseBattery(intent: Intent?, sysfsHasBattery: Boolean? = null): BatteryStatus? {
    if (intent == null) return null
    return resolveBatteryStatus(
        present = intent.getBooleanExtra(BatteryManager.EXTRA_PRESENT, false),
        level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
        scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1),
        voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0),
        temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0),
        status = intent.getIntExtra(
            BatteryManager.EXTRA_STATUS,
            BatteryManager.BATTERY_STATUS_UNKNOWN,
        ),
        plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0),
        sysfsHasBattery = sysfsHasBattery ?: hasBatterySupply(),
    )
}

/**
 * 内核层是否存在真正的电池供电设备：读 `/sys/class/power_supply/<设备>/type`，
 * 有 Battery / Li-ion 等类型才返回 true；目录可读但没有电池类型时返回 false，
 * 目录不存在或不可读时返回 null（退回广播判据）。
 */
fun hasBatterySupply(supplyDir: File = File(POWER_SUPPLY_DIR)): Boolean? {
    if (!supplyDir.isDirectory) return null
    val entries = supplyDir.listFiles() ?: return null
    return entries.any { entry ->
        if (!entry.isDirectory) return@any false
        val type = try {
            File(entry, "type").readText().trim().lowercase()
        } catch (_: Exception) {
            return@any false
        }
        type.contains("battery") ||
            type.contains("li-ion") ||
            type.contains("li-poly") ||
            type.contains("li-polymer") ||
            type.contains("lipo") ||
            type.contains("lifepo4") ||
            type.contains("nimh") ||
            type.contains("nicd")
    }
}

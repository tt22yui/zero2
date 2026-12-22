package com.tiantian.zero2.data

import android.content.Intent
import android.os.BatteryManager
import kotlin.math.roundToInt

/** 电池电量读数。只有确认设备真有电池时才存在（见 [parseBattery]）。 */
data class BatteryStatus(val percent: Int)

/**
 * 判断设备是否**真带电池**。
 *
 * 只看 `present` 不够：不少电视盒子的固件会假装有电池，上报 `present=true`、
 * `level=100`，但电压和温度全是 0。真电池至少会报出电压或温度，
 * 所以除了 `present` 与电量区间合法，还要求两者至少有一项非零。
 */
internal fun isRealBattery(
    present: Boolean,
    level: Int,
    scale: Int,
    voltage: Int,
    temperature: Int,
): Boolean = present && scale > 0 && level in 0..scale && (voltage > 0 || temperature != 0)

/** 把 `level / scale` 折成 0~100 的百分比。 */
internal fun levelToPercent(level: Int, scale: Int): Int {
    if (scale <= 0) return 0
    return (level * 100f / scale).roundToInt().coerceIn(0, 100)
}

/**
 * 从 `ACTION_BATTERY_CHANGED` 的 intent 读出电量；设备没有真电池时返回 null。
 */
fun parseBattery(intent: Intent?): BatteryStatus? {
    if (intent == null) return null
    val present = intent.getBooleanExtra(BatteryManager.EXTRA_PRESENT, false)
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
    val temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
    if (!isRealBattery(present, level, scale, voltage, temperature)) return null
    return BatteryStatus(levelToPercent(level, scale))
}

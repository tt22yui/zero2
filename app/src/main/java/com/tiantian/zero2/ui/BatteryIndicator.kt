package com.tiantian.zero2.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.core.content.ContextCompat
import com.tiantian.zero2.data.BatteryStatus
import com.tiantian.zero2.data.hasBatterySupply
import com.tiantian.zero2.data.parseBattery

/**
 * 右上角电量（图标 + 百分比）。
 *
 * 只在**确认设备带电池**时出现（判定见 [parseBattery]）：电视盒子没有电池，这里
 * 一帧都不画，也不占位置；手机上有电池才显示。读数来自 `ACTION_BATTERY_CHANGED`
 * 粘性广播，插拔电源或电量变化时自动刷新。充电中在电池体中央叠一个小雷电，
 * 同时把填充透明度压暗，免得满电时白底白闪电看不见。非交互控件，不参与焦点。
 */
@Composable
fun BatteryIndicator(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var status by remember { mutableStateOf<BatteryStatus?>(null) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                status = parseBattery(intent, hasBatterySupply())
            }
        }
        // 粘性广播：注册时直接返回当前电量，不用等下一次变化
        val sticky = ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        status = parseBattery(sticky, hasBatterySupply())
        onDispose { context.unregisterReceiver(receiver) }
    }

    val current = status ?: return
    val tokens = LocalTokens.current
    val low = current.percent <= Tokens.BATTERY_LOW_PERCENT
    val tint = if (low) Tokens.BATTERY_LOW_COLOR else Color.White
    val alpha = Tokens.BATTERY_ALPHA

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.size(tokens.batteryIconWidth, tokens.batteryIconHeight)) {
            val w = size.width
            val h = size.height
            val nubW = w * 0.075f
            val nubGap = w * 0.03f
            val bodyW = w - nubW - nubGap
            val stroke = tokens.batteryStroke.toPx()

            // 电池外框
            drawRoundRect(
                color = tint.copy(alpha = alpha),
                topLeft = Offset.Zero,
                size = Size(bodyW, h),
                cornerRadius = CornerRadius(h * 0.26f, h * 0.26f),
                style = Stroke(width = stroke),
            )
            // 右侧正极凸起
            val nubH = h * 0.4f
            drawRoundRect(
                color = tint.copy(alpha = alpha),
                topLeft = Offset(bodyW + nubGap, (h - nubH) / 2f),
                size = Size(nubW, nubH),
                cornerRadius = CornerRadius(nubW / 2f, nubW / 2f),
            )
            // 内部按百分比填充。充电时压暗一档，给叠在上面的白色雷电留对比
            val inset = stroke + h * 0.14f
            val innerW = bodyW - inset * 2f
            val innerH = h - inset * 2f
            val fillW = innerW * current.percent / 100f
            if (fillW > 0f) {
                val r = minOf(innerH * 0.22f, fillW / 2f)
                drawRoundRect(
                    color = tint.copy(alpha = if (current.charging) alpha * 0.38f else alpha),
                    topLeft = Offset(inset, inset),
                    size = Size(fillW, innerH),
                    cornerRadius = CornerRadius(r, r),
                )
            }
            // 充电中：电池体中央叠一个小雷电（常见状态栏画法）
            if (current.charging) {
                val boltH = h * 0.76f
                val boltW = boltH * 0.66f
                val cx = bodyW / 2f
                val cy = h / 2f
                fun bx(f: Float) = cx + f * boltW
                fun by(f: Float) = cy + f * boltH
                val bolt = Path().apply {
                    moveTo(bx(0.18f), by(-0.5f))
                    lineTo(bx(-0.38f), by(0.08f))
                    lineTo(bx(-0.02f), by(0.08f))
                    lineTo(bx(-0.18f), by(0.5f))
                    lineTo(bx(0.38f), by(-0.08f))
                    lineTo(bx(0.02f), by(-0.08f))
                    close()
                }
                drawPath(bolt, color = tint.copy(alpha = alpha))
            }
        }
        Text(
            text = "${current.percent}%",
            color = tint.copy(alpha = alpha),
            fontSize = tokens.batteryFontSize,
            letterSpacing = tokens.batteryFontSpacing,
            // 等宽数字，百分比变化时文字宽度不抖
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.padding(start = tokens.batteryTextGap),
        )
    }
}

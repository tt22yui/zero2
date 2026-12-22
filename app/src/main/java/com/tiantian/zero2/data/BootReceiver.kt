package com.tiantian.zero2.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.runBlocking

/**
 * 开机预热应用缓存。
 *
 * `BOOT_COMPLETED` 之后在后台线程完整扫一次应用并写盘（已落盘的图标直接复用，不重新
 * 渲染与取色）。这样哪怕桌面进程之后被系统回收，第一次进桌面读到的也是最新快照。
 *
 * 用 [goAsync] 换一段后台执行窗口，工作结束必须 `finish()`；预热失败什么也不做 ——
 * 它只是抢时间，真正的扫描仍由桌面每次 onResume 负责。
 *
 * 接收器在 Manifest 里 `exported="false"`：系统广播仍可送达，非系统来源发不进来。
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        val appContext = context.applicationContext
        Thread({
            try {
                val previous = AppCache.read(appContext)
                val fresh = runBlocking { InstalledApps.load(appContext, previous) }
                // 扫描异常时会返回空列表；这时别用空快照覆盖旧缓存
                if (fresh.isNotEmpty()) AppCache.write(appContext, fresh)
            } catch (e: Exception) {
                // 预热失败不影响桌面启动：下次打开时会重新扫描并落盘
            } finally {
                pending.finish()
            }
        }, "zero2-boot-prewarm").start()
    }
}

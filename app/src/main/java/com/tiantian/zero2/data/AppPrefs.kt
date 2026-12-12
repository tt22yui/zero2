package com.tiantian.zero2.data

import android.content.Context

/**
 * 桌面的用户偏好：隐藏集合。
 *
 * 只存包名，不存顺序 —— 顺序完全归 [Frecency][com.tiantian.zero2.ui.Frecency] 管，
 * 这里只回答一件事：「谁不在桌面上」。
 *
 * 隐藏必须落盘：只放内存的话，重启后被隐藏的应用重新冒出来，用户会认为功能坏了。
 * 数据量是几十个包名，同步读足够，不必走协程。
 */
class AppPrefs(context: Context) {

    private val sp = context.applicationContext
        .getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /**
     * 被隐藏的包名：不进可见集合。
     *
     * 隐藏会改变「可见应用集合」，背景因此重画是允许的 —— 背景本来就是
     * 可见集合的纯函数，集合变了它就该变。
     */
    var hidden: Set<String>
        get() = sp.getStringSet(KEY_HIDDEN, null)?.toSet().orEmpty()
        set(value) {
            sp.edit().putStringSet(KEY_HIDDEN, value.toSet()).apply()
        }

    companion object {
        private const val FILE = "zero2_prefs"
        private const val KEY_HIDDEN = "hidden"
    }
}

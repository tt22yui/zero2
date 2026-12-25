package com.tiantian.zero2

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.ViewConfiguration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tiantian.zero2.R
import com.tiantian.zero2.data.AppCache
import com.tiantian.zero2.data.AppEntry
import com.tiantian.zero2.data.AppPrefs
import com.tiantian.zero2.data.InstalledApps
import com.tiantian.zero2.ui.Backdrop
import com.tiantian.zero2.ui.BatteryIndicator
import com.tiantian.zero2.ui.EmptyState
import com.tiantian.zero2.ui.Frecency
import com.tiantian.zero2.ui.HomeRow
import com.tiantian.zero2.ui.LocalTokens
import com.tiantian.zero2.ui.Tokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * 桌面本体。
 *
 * 生命周期与排序有一个刻意的耦合：**只有「回到桌面」才重排**。
 * [onResume] 里把 [reloadSignal] 加一，Compose 侧据此重新读应用列表并重排；
 * 打开应用的那一刻只更新 frecency 分数，画面顺序一动不动 —— 原型里那条
 * 「别在眼前重排」就是这么落下来的。
 */
class MainActivity : ComponentActivity() {

    private val reloadSignal = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 第一帧之前同步读一次磁盘快照（上一次会话或开机预热落下的）：有缓存就直接把桌面
        // 画出来，不再闪一段「正在读取应用」。它只是旧数据，紧接着的 onResume 会完整重扫校正。
        // 读不到（首装 / 文件损坏）就是空列表，首帧走加载动画。
        val warm = try {
            AppCache.read(applicationContext)
        } catch (e: Exception) {
            emptyList()
        }
        setContent {
            // 尺寸换算系数只跟「屏宽多少 dp」有关，与 dpi 无关：
            // 1080p@240dpi → 1280dp → 0.667（等于原来的 ÷1.5）；1080p@320dpi → 960dp → 0.5。
            // 屏宽一变（换分辨率 / 4:3 盒子 / 分屏），token 跟着重算。
            val screenWidthDp = LocalConfiguration.current.screenWidthDp
            val tokens = remember(screenWidthDp) { Tokens.forScreenWidthDp(screenWidthDp) }
            CompositionLocalProvider(LocalTokens provides tokens) {
                HomeScreen(reloadSignal = reloadSignal.intValue, initialApps = warm)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 从别的应用回来、或首次进入：重新扫一遍应用列表（装/卸应用也就自然反映出来）
        reloadSignal.intValue += 1
    }
}

/** 一个提示最多挂多久 */
private const val HINT_MS = 2200L

/** 长按 OK 的判定状态。普通对象而非 State：按键路径上改它不该触发重组 */
private class OkPressState {
    var pressed = false
    var longFired = false
    var timer: Job? = null
}

@Composable
private fun HomeScreen(reloadSignal: Int, initialApps: List<AppEntry>) {
    val context = LocalContext.current
    val tokens = LocalTokens.current
    val frecency = remember { Frecency() }
    val prefs = remember { AppPrefs(context) }

    var apps by remember { mutableStateOf(initialApps) }
    var loaded by remember { mutableStateOf(initialApps.isNotEmpty()) }
    var orderVersion by remember { mutableIntStateOf(0) }
    var focusedPackage by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }
    // 同一句文案连着触发两次时 key 不变，LaunchedEffect 不会重启、计时器就偷懒了。
    // 用一个自增 nonce 让「每次提示」都是一次新事件。
    var hintNonce by remember { mutableIntStateOf(0) }
    val showHint: (String) -> Unit = { message ->
        hint = message
        hintNonce += 1
    }

    // 隐藏是落盘的偏好：初始化只读一次，之后每个动作改完立刻写回
    var hidden by remember { mutableStateOf(prefs.hidden) }

    // 操作栏。menuApp == null 表示关闭；menuMode 决定菜单装的是「当前应用的三个动作」
    // 还是「已隐藏列表」。菜单没有独立的焦点节点，仍是同一个 focusRequester 上的键处理，
    // 只是把状态从「应用行 / 设置」暂时切成菜单内部。
    var menuApp by remember { mutableStateOf<AppEntry?>(null) }
    var menuMode by remember { mutableStateOf(MenuMode.APP) }
    var menuIndex by remember { mutableIntStateOf(0) }

    val closeMenu: () -> Unit = {
        menuApp = null
        menuMode = MenuMode.APP
        menuIndex = 0
    }

    // 焦点只有一档：应用行 或 右上角设置。单一焦点节点不变，这里用布尔记当前在哪。
    // 上键去设置、下键回应用行；在设置上左右横移也视为回到应用行浏览（焦点交还应用），
    // 这样横移后按 OK 打开的就是移动到的那个应用，不会「移着应用、开着设置」。
    var settingsFocused by remember { mutableStateOf(false) }
    val openSettings: () -> Unit = {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            showHint("这台设备没有系统设置页面")
        } catch (e: SecurityException) {
            showHint("没有权限打开系统设置")
        } catch (e: Exception) {
            showHint("打不开系统设置（${e.javaClass.simpleName}）")
        }
    }

    // 菜单是针对「某个应用」的，所以带的是 AppEntry 而不是包名：
    // 标题要用它的显示名，而且打开期间它一定还在可见集合里
    val openMenu: (AppEntry) -> Unit = { entry ->
        settingsFocused = false
        menuApp = entry
        menuMode = MenuMode.APP
        menuIndex = 0
    }

    // 读真实应用列表：取色与图标解码都在 IO 线程（见 InstalledApps.load）。
    // 传入上一份列表，未更新的包直接复用图标与主色，只重新查 PackageManager。
    LaunchedEffect(reloadSignal) {
        val previous = apps
        val snapshot = try {
            InstalledApps.load(context, previous)
        } catch (e: kotlinx.coroutines.CancellationException) {
            // 下一次 onResume（或组合离开）会取消这次扫描。取消必须原样抛出去：
            // 若在这里吞掉，下面就会把空列表写进 apps，和新一次扫描的结果赛跑 ——
            // 从设置按 HOME 回到桌面时两个 reloadSignal 挨得近，就会偶发
            // 「没有找到可启动的应用」。
            throw e
        } catch (e: Exception) {
            // 真正的读取失败：留着上一版列表，别让屏幕假装一个应用都没有
            null
        }
        if (snapshot != null) {
            apps = snapshot
            orderVersion++
            // 结果真的变了才落盘；写入不跟着本次 effect 被取消（原子替换由 AppCache 保证）
            if (!sameApps(snapshot, previous)) {
                withContext(NonCancellable + Dispatchers.IO) {
                    try {
                        AppCache.write(context, snapshot)
                    } catch (e: Exception) {
                    }
                }
            }
        }
        loaded = true
    }

    // 排序：先按隐藏集合筛掉不可见的，剩下的完全交给 frecency。
    // 顺序只回答「用得最多、最近用过的排前面」，没有人工插入的档位
    val ordered = remember(apps, orderVersion, hidden) {
        frecency.order(apps.filter { it.packageName !in hidden })
    }

    // 已隐藏的应用：按扫描顺序排，给「显示已隐藏」那张列表用
    val hiddenApps = remember(apps, hidden) {
        apps.filter { it.packageName in hidden }
    }

    // 背景的输入只有「可见应用的主色」，与顺序无关；这里 memo 一下避免每帧重算色标
    val accents = remember(ordered) { ordered.map { it.accent } }

    val focusIndex = remember(ordered, focusedPackage) {
        val index = ordered.indexOfFirst { it.packageName == focusedPackage }
        if (index >= 0) index else 0
    }

    // 重排之后把焦点还给「同一个应用」；焦点原本那个应用被卸载/隐藏了才回到第一个
    LaunchedEffect(ordered) {
        if (ordered.isNotEmpty() && ordered.none { it.packageName == focusedPackage }) {
            focusedPackage = ordered.first().packageName
        }
    }

    val move: (Int) -> Unit = { delta ->
        if (ordered.isNotEmpty()) {
            val next = (focusIndex + delta).coerceIn(0, ordered.size - 1)
            focusedPackage = ordered[next].packageName
        }
    }

    // 打开应用：参数是 AppEntry 而不是下标，重排/卸载都不会让「打开」打错人
    val launchEntry: (AppEntry) -> Unit = { entry ->
        val intent = entry.launchIntent
        if (intent == null) {
            showHint("打不开：${entry.label}")
        } else {
            try {
                context.startActivity(intent)
                // 一次打开 = 一次使用。这里只记分，不重排（重排发生在回到桌面的 onResume）
                frecency.record(entry.packageName)
            } catch (e: ActivityNotFoundException) {
                showHint("打不开：${entry.label}")
            } catch (e: SecurityException) {
                showHint("没有权限打开：${entry.label}")
            } catch (e: Exception) {
                showHint("打不开：${entry.label}（${e.javaClass.simpleName}）")
            }
        }
    }

    val launchFocused: () -> Unit = {
        val entry = ordered.getOrNull(focusIndex)
        if (entry == null) {
            showHint("没有可启动的应用")
        } else {
            launchEntry(entry)
        }
    }

    /* ------------------------------------------------------------- 操作栏动作 */

    // 隐藏：从可见集合里剔除，顺序由 ordered 那边统一算，这里不碰列表本身
    val hideApp: (AppEntry) -> Unit = { entry ->
        val pkg = entry.packageName
        val from = ordered.indexOfFirst { it.packageName == pkg }
        val remaining = ordered.filter { it.packageName != pkg }
        hidden = hidden + pkg
        prefs.hidden = hidden
        // 藏起来的正好是当前焦点时，焦点交给它的邻居，别让整行「跳回第一个」
        if (focusedPackage == pkg) {
            focusedPackage = if (remaining.isEmpty()) null
            else remaining[from.coerceIn(0, remaining.lastIndex)].packageName
        }
        closeMenu()
        showHint("已隐藏：${entry.label}")
    }

    val restoreApp: (AppEntry) -> Unit = { entry ->
        val pkg = entry.packageName
        val rest = hiddenApps.size - 1
        hidden = hidden - pkg
        prefs.hidden = hidden
        if (rest <= 0) {
            // 恢复完最后一个，这张列表就空了，菜单没有可指的项
            closeMenu()
        } else {
            menuIndex = menuIndex.coerceAtMost(rest - 1)
        }
        showHint("已恢复：${entry.label}")
    }

    // 卸载交给系统的确认框（ACTION_DELETE）：launcher 自己删不了别人的包，
    // 也不该静默删。卸载完成回到桌面时 onResume 会重扫，应用自然从行里消失
    val uninstallApp: (AppEntry) -> Unit = { entry ->
        closeMenu()
        try {
            context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${entry.packageName}")))
        } catch (e: ActivityNotFoundException) {
            showHint("这台设备不支持卸载：${entry.label}")
        } catch (e: Exception) {
            showHint("卸载失败：${entry.label}（${e.javaClass.simpleName}）")
        }
    }

    // 菜单项按当前模式现算，不做 remember：动作依赖本轮的状态
    val menuItems: List<MenuAction> = when {
        menuApp == null -> emptyList()
        menuMode == MenuMode.HIDDEN -> hiddenApps.map { entry ->
            MenuAction(label = entry.label) { restoreApp(entry) }
        }
        else -> {
            val app = menuApp!!
            listOf(
                MenuAction("隐藏") { hideApp(app) },
                MenuAction("卸载") { uninstallApp(app) },
                MenuAction("显示已隐藏（${hiddenApps.size}）") {
                    if (hiddenApps.isEmpty()) {
                        showHint("没有已隐藏的应用")
                    } else {
                        menuMode = MenuMode.HIDDEN
                        menuIndex = 0
                    }
                },
            )
        }
    }

    val menuFocus = if (menuItems.isEmpty()) 0 else menuIndex.coerceIn(0, menuItems.lastIndex)

    val menuTitle = when {
        menuApp == null -> ""
        menuMode == MenuMode.HIDDEN -> "已隐藏（${hiddenApps.size}）"
        else -> menuApp!!.label
    }

    // 操作栏在顶部横着排，位置与菜单有几项无关，所以这里不需要算高度或起点 ——
    // 它自己占住顶部那条带，内容窄了居中、宽了自己横向滚动（见 [AppActionMenu]）

    LaunchedEffect(hint, hintNonce) {
        if (hint != null) {
            kotlinx.coroutines.delay(HINT_MS)
            hint = null
        }
    }

    // 长按 OK 弹操作栏：Compose 的按键回调只有 KeyDown/KeyUp，没有现成的长按事件。
    // 又因为「打开应用」一旦在 KeyDown 就执行便无法撤销，所以 OK 的确认统一放到 KeyUp：
    // 按下先起计时器，先抬键是短按（打开应用/选菜单项），先到时限是长按（弹操作栏）。
    val scope = rememberCoroutineScope()
    val okPress = remember { OkPressState() }
    val longPressMs = ViewConfiguration.getLongPressTimeout().toLong()
    // 计时器到点时读最新的焦点与菜单状态：长按期间仍可用方向键改焦点
    val onOkLongPress by rememberUpdatedState {
        if (menuApp == null) {
            val entry = ordered.getOrNull(focusIndex)
            if (entry == null) showHint("没有可操作的应用") else openMenu(entry)
        }
        // 菜单已经开着就不重复打开，免得把用户选到一半的菜单重置
    }

    val focusRequester = remember { FocusRequester() }
    // 抢焦点的正确时机是「布局完成之后」：LaunchedEffect 在首帧有可能早于节点附着，
    // 那样 requestFocus 会抛 IllegalStateException，遥控器就再也不响应了。
    // 屏幕里没有别的可聚焦控件，焦点拿到一次就不会丢，所以只需要拿一次。
    var focusTaken by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Tokens.canvasBackground)
            .onGloballyPositioned {
                if (!focusTaken) {
                    focusTaken = true
                    runCatching { focusRequester.requestFocus() }
                }
            }
            .focusRequester(focusRequester)
            .onKeyEvent { event ->
                val isOk = event.key == Key.DirectionCenter ||
                    event.key == Key.Enter ||
                    event.key == Key.NumPadEnter

                if (isOk) {
                    when (event.type) {
                        KeyEventType.KeyDown -> {
                            // 只有首次按下才起计时器。系统长按会连发 repeat，
                            // 若每次重复都重置计时器，长按就永远到不了时限。
                            if (event.nativeKeyEvent.repeatCount == 0) {
                                okPress.timer?.cancel()
                                okPress.pressed = true
                                okPress.longFired = false
                                okPress.timer = scope.launch {
                                    delay(longPressMs)
                                    okPress.longFired = true
                                    onOkLongPress()
                                }
                            }
                            true
                        }

                        KeyEventType.KeyUp -> {
                            okPress.timer?.cancel()
                            okPress.timer = null
                            if (!okPress.pressed) return@onKeyEvent false
                            okPress.pressed = false
                            if (okPress.longFired) {
                                // 长按已经弹了菜单，抬键不能再把应用打开
                                okPress.longFired = false
                                true
                            } else {
                                if (menuApp != null) {
                                    menuItems.getOrNull(menuFocus)?.onClick?.invoke()
                                } else if (settingsFocused) {
                                    openSettings()
                                } else {
                                    launchFocused()
                                }
                                true
                            }
                        }

                        else -> false
                    }
                } else if (event.type == KeyEventType.KeyDown) {
                    if (menuApp != null) {
                        // 菜单横排在顶部：左右选，上下/MENU/BACK 都退出（回到应用行）。
                        // 其余键一律吞掉，避免在浮层上误触发底下的桌面
                        when (event.key) {
                            Key.DirectionLeft -> {
                                menuIndex = (menuFocus - 1).coerceAtLeast(0)
                                true
                            }

                            Key.DirectionRight -> {
                                menuIndex = (menuFocus + 1).coerceAtMost(menuItems.lastIndex.coerceAtLeast(0))
                                true
                            }

                            Key.Menu, Key.Back, Key.DirectionUp, Key.DirectionDown -> {
                                closeMenu()
                                true
                            }

                            else -> true
                        }
                    } else {
                        when (event.key) {
                            Key.DirectionUp -> {
                                settingsFocused = true
                                true
                            }

                            Key.DirectionDown -> {
                                settingsFocused = false
                                true
                            }

                            Key.DirectionLeft -> {
                                // 横移 = 回到应用行浏览：焦点先交还应用，OK 才不会误开设置
                                settingsFocused = false
                                move(-1)
                                true
                            }

                            Key.DirectionRight -> {
                                settingsFocused = false
                                move(1)
                                true
                            }

                            Key.Menu -> {
                                val entry = ordered.getOrNull(focusIndex)
                                if (entry == null) showHint("没有可操作的应用") else openMenu(entry)
                                true
                            }

                            else -> false
                        }
                    }
                } else {
                    false
                }
            }
            .focusable(),
    ) {
        // 背景 = 你装了什么
        Backdrop(accents = accents, modifier = Modifier.fillMaxSize())

        // 左上角品牌字「零桌面 · ZERO2」：与右下角版本行一上一下，像封面的落款
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = tokens.brandStart, top = tokens.brandTop),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "零桌面",
                color = Color.White.copy(alpha = Tokens.BRAND_ALPHA),
                fontSize = tokens.brandFontSize,
                fontWeight = FontWeight.Bold,
                letterSpacing = tokens.brandLetterSpacing,
            )
            Text(
                text = "·",
                color = Tokens.FOCUS_CYAN.copy(alpha = Tokens.BRAND_DOT_ALPHA),
                fontSize = tokens.brandFontSize,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = tokens.brandDotGap),
            )
            Text(
                text = "ZERO2",
                color = Color.White.copy(alpha = Tokens.BRAND_ALPHA),
                fontSize = tokens.brandFontSize,
                fontWeight = FontWeight.Bold,
                letterSpacing = tokens.brandLetterSpacing,
            )
        }

        // 横向单排
        HomeRow(
            apps = ordered,
            focusIndex = focusIndex,
            // 焦点在操作栏或设置上时收起应用行高亮，屏幕上同一时刻只留一个「有焦点」的控件
            focusVisible = menuApp == null && !settingsFocused,
            onFocusChange = { entry ->
                // 菜单是浮层：打开期间鼠标划过底下的格子不改变焦点归属
                if (menuApp == null) {
                    focusedPackage = entry.packageName
                    // 鼠标移回应用格也意味着焦点离开设置，OK 应打开这个应用
                    settingsFocused = false
                }
            },
            onLaunch = { entry ->
                // 菜单打开时点别的格子只关菜单，不顺手把应用拉起来
                if (menuApp != null) closeMenu() else launchEntry(entry)
            },
            onContextMenu = { entry -> openMenu(entry) },
            modifier = Modifier.fillMaxSize(),
        )

        // 加载中 / 一个应用都没有：加载中给波浪与呼吸，空列表只留静态的「种子」—— 
        // 空列表不挂任何循环动画，动起来会让人以为还在加载
        if (!loaded || ordered.isEmpty()) {
            EmptyState(loading = !loaded, modifier = Modifier.fillMaxSize())
        }

        ClockOverlay(Modifier.fillMaxSize())

        // 右上角设置按钮：焦点态与应用格同款（放大 + 白描边 + 10% 白底）。
        // 操作栏占据顶部同一条带时把它收起来 —— 菜单是模态的，键都在菜单里走，
        // 齿轮压在遮罩下只会显得脏
        if (menuApp == null) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = tokens.settingsEnd, top = tokens.settingsTop),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 只有确认设备带电池才显示电量；没有电池的盒子这里不占位，
                // 设置按钮位置与之前完全一致
                BatteryIndicator(modifier = Modifier.padding(end = tokens.batteryGap))
                SettingsButton(
                    focused = settingsFocused,
                    onClick = { openSettings() },
                    onFocus = { settingsFocused = true },
                )
            }
        }

        // 操作栏：顶部横条，盖在应用行与时钟之上，但提示条仍在它上面
        if (menuApp != null) {
            AppActionMenu(
                title = menuTitle,
                items = menuItems,
                focusIndex = menuFocus,
                onHoverItem = { menuIndex = it },
            )
        }

        if (hint != null) {
            Text(
                text = hint.orEmpty(),
                color = Color.White,
                fontSize = tokens.hintFontSize,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = tokens.hintBottom)
                    .background(Color(0xFF12141A).copy(alpha = 0.92f), tokens.cellShape)
                    .padding(
                        horizontal = tokens.hintPaddingH,
                        vertical = tokens.hintPaddingV,
                    ),
            )
        }
    }
}

/**
 * 操作栏（顶部横条）。
 *
 * 形态按电视来、不按 PC 来：PC 的右键菜单贴着鼠标往下长，电视没有鼠标，视线常落在
 * 画面上部，遥控器又只有方向键。所以动作横排占住顶部一条带：左边一行灰字说明
 * 「这是对谁的操作」，右边是横着排开的名字。焦点语言与应用格同一套（10% 白底 +
 * 78% 白描边），只是套在胶囊上，不另造高亮样式。
 *
 * **这条带不铺底色**：早先是整条向下渐隐的近黑遮罩，90% 的不透明度等于把桌面顶部切掉
 * 一块，背景那条天色到这儿就断了。现在背景照原样透出来，可读性由胶囊自己的玻璃蓝底
 * （[Tokens.MENU_CHIP_REST_BG] / [Tokens.MENU_CHIP_FOCUS_BG]）承担；标题不落在胶囊上，
 * 所以给它一层黑色文字阴影。
 *
 * 动作多到放不下（「已隐藏」列表很长时）就横向滚动，焦点项靠 bringIntoView 自己滚进来。
 */
@Composable
private fun AppActionMenu(
    title: String,
    items: List<MenuAction>,
    focusIndex: Int,
    onHoverItem: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalTokens.current
    val scroll = rememberScrollState()
    // 阴影的模糊半径是 px，得跟着屏宽换算，不能写死 —— 320dpi 上会糊成一团
    val titleShadowPx = with(LocalDensity.current) { tokens.menuFontSize.toPx() } * 0.22f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = tokens.rowPadding)
            .height(tokens.menuBandHeight),
        contentAlignment = Alignment.Center,
    ) {
        // 内容窄时整组居中；宽到放不下时自己横向滚动（scrollable 会把宽度夹到约束内）
        Row(
            modifier = Modifier.horizontalScroll(scroll),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(tokens.menuItemGap),
        ) {
            if (title.isNotEmpty()) {
                Text(
                    text = title,
                    color = Color.White.copy(alpha = Tokens.MENU_TITLE_ALPHA),
                    fontSize = tokens.menuTitleFontSize,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = Tokens.MENU_TITLE_SHADOW_ALPHA),
                            offset = Offset(0f, titleShadowPx * 0.3f),
                            blurRadius = titleShadowPx,
                        ),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = tokens.menuTitleMaxWidth)
                        .padding(end = tokens.menuTitleGap),
                )
            }
            items.forEachIndexed { index, item ->
                MenuChip(
                    label = item.label,
                    focused = index == focusIndex,
                    onClick = item.onClick,
                    onHover = { onHoverItem(index) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MenuChip(
    label: String,
    focused: Boolean,
    onClick: () -> Unit,
    onHover: () -> Unit,
) {
    val tokens = LocalTokens.current
    // 焦点过渡：底色、描边、光晕一起从「常态玻璃蓝」过渡到「聚焦态」
    val focus by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(160),
        label = "menuFocus",
    )
    val background = lerp(Tokens.MENU_CHIP_REST_BG, Tokens.MENU_CHIP_FOCUS_BG, focus)
    val borderColor = lerp(
        Color.White.copy(alpha = Tokens.MENU_CHIP_REST_BORDER_ALPHA),
        Tokens.FOCUS_CYAN,
        focus,
    )

    // 横向滚动时装得下的项有限，焦点移到看不见的项要把它滚进来
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(focused) {
        if (focused) bring.bringIntoView()
    }

    Box(
        modifier = Modifier
            .height(tokens.menuItemHeight)
            // 胶囊外的青色光晕（同心描边）：drawBehind 在 clip 之前，外扩部分不会被裁掉
            .drawBehind {
                if (focus <= 0f) return@drawBehind
                for ((widthDesign, layerAlpha) in Tokens.FOCUS_GLOW_LAYERS) {
                    val w = (widthDesign * tokens.dpPerDesignPx).dp.toPx()
                    drawRoundRect(
                        color = Tokens.FOCUS_CYAN.copy(alpha = layerAlpha * focus),
                        topLeft = Offset(-w / 2f, -w / 2f),
                        size = Size(size.width + w, size.height + w),
                        cornerRadius = CornerRadius((size.height + w) / 2f),
                        style = Stroke(w),
                    )
                }
            }
            .clip(tokens.menuItemShape)
            .background(background, tokens.menuItemShape)
            .border(tokens.menuChipBorder, borderColor, tokens.menuItemShape)
            .bringIntoViewRequester(bring)
            .pointerInput(label) {
                detectTapGestures(onTap = { onClick() })
            }
            // 鼠标悬停即选中，和应用格、齿轮同一套手感
            .pointerInput(label) {
                awaitPointerEventScope {
                    while (true) {
                        if (awaitPointerEvent().type == PointerEventType.Enter) onHover()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = tokens.menuFontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = tokens.menuItemPaddingH),
        )
    }
}

/** 菜单当前装的是「当前应用的三个动作」还是「已隐藏列表」 */
private enum class MenuMode { APP, HIDDEN }

private data class MenuAction(val label: String, val onClick: () -> Unit)

/**
 * 右上角设置按钮。
 *
 * 方案 C 的焦点语言：拿到焦点时外圈浮出青色圆环 + 光晕，齿轮转 38° 并转为青色；
 * 失焦回到 74% 白。不再放大、不套方框，整个画面同一时刻只有图标一处青色光环。
 *
 * 鼠标悬停即聚焦、点击直达；遥控器走 [HomeScreen] 的上下键切换焦点区，这里只负责画和手势。
 */
@Composable
private fun SettingsButton(
    focused: Boolean,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalTokens.current
    val focus by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(200),
        label = "settingsFocus",
    )
    val tint = lerp(Color.White.copy(alpha = Tokens.UNFOCUSED_ALPHA), Tokens.FOCUS_CYAN, focus)

    Box(
        modifier = modifier
            .size(tokens.settingsButtonSize)
            .drawBehind {
                if (focus <= 0f) return@drawBehind
                val ring = tokens.focusCyanRing.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                // 焦点底：圆内铺一层 10% 青
                drawCircle(
                    color = Tokens.FOCUS_CYAN.copy(alpha = 0.10f * focus),
                    radius = size.minDimension / 2f - ring,
                    center = center,
                )
                // 青色圆环：贴住按钮外沿
                drawCircle(
                    color = Tokens.FOCUS_CYAN.copy(alpha = Tokens.FOCUS_CYAN_RING_ALPHA * focus),
                    radius = size.minDimension / 2f - ring / 2f,
                    center = center,
                    style = Stroke(ring),
                )
                // 光晕：圆环外逐圈变宽变淡
                for ((widthDesign, layerAlpha) in Tokens.FOCUS_GLOW_LAYERS) {
                    val w = (widthDesign * tokens.dpPerDesignPx).dp.toPx()
                    drawCircle(
                        color = Tokens.FOCUS_CYAN.copy(alpha = layerAlpha * focus),
                        radius = size.minDimension / 2f + w / 2f,
                        center = center,
                        style = Stroke(w),
                    )
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onClick() })
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        if (awaitPointerEvent().type == PointerEventType.Enter) onFocus()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_settings),
            contentDescription = "系统设置",
            tint = tint,
            modifier = Modifier
                .size(tokens.settingsIconSize)
                .graphicsLayer { rotationZ = 38f * focus },
        )
    }
}

/**
 * 底部信息：左边时间（大号细体 + 日期），右边版本行。
 *
 * 两块各自贴住屏幕的一条边，但**共用同一个底边**（[Tokens.footerBottom]），所以放进
 * 同一个 Row 靠 `Alignment.Bottom` 对齐 —— 两处独立的 bottom padding 在字号不同时
 * 会差出几个像素，看上去就是「一高一低」。版本号运行期从 PackageManager 读，不写死。
 */
@Composable
private fun ClockOverlay(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val tokens = LocalTokens.current
    var now by remember { mutableStateOf(Calendar.getInstance()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Calendar.getInstance()
            kotlinx.coroutines.delay(1000L)
        }
    }
    val versionName = remember {
        try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        } catch (e: Exception) {
            ""
        }
    }

    val hour = now.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
    val minute = now.get(Calendar.MINUTE).toString().padStart(2, '0')
    val year = now.get(Calendar.YEAR)
    val month = now.get(Calendar.MONTH) + 1
    val day = now.get(Calendar.DAY_OF_MONTH)
    val weekday = WEEK_CN[now.get(Calendar.DAY_OF_WEEK) - 1]

    Row(
        modifier = modifier.padding(
            start = tokens.clockStart,
            end = tokens.watermarkRight,
            bottom = tokens.footerBottom,
        ),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.Start) {
            Text(
                text = "$hour:$minute",
                color = Color.White,
                fontSize = tokens.clockFontSize,
                fontWeight = FontWeight.Light,
                letterSpacing = tokens.clockFontSpacing,
            )
            Text(
                text = "${year}年${month}月${day}日 周$weekday",
                color = Color.White.copy(alpha = 0.58f),
                fontSize = tokens.clockDateFontSize,
                modifier = Modifier.padding(top = tokens.clockDateSpacing),
            )
        }
        Text(
            text = "零桌面·zero2 by tiantian v$versionName",
            color = Color.White.copy(alpha = Tokens.WATERMARK_ALPHA),
            fontSize = tokens.watermarkFontSize,
        )
    }
}

private val WEEK_CN = charArrayOf('日', '一', '二', '三', '四', '五', '六')

/**
 * 两次扫描结果是否等价：只比会影响画面的字段（包名、名字、主色、入口、更新时间、
 * 有无图标），不比 Bitmap 引用或 Intent 结构 —— 决定要不要重写磁盘缓存。
 */
private fun sameApps(a: List<AppEntry>, b: List<AppEntry>): Boolean {
    if (a === b) return true
    if (a.size != b.size) return false
    for (i in a.indices) {
        val x = a[i]
        val y = b[i]
        if (x.packageName != y.packageName ||
            x.label != y.label ||
            x.accent != y.accent ||
            x.activityName != y.activityName ||
            x.updatedAt != y.updatedAt ||
            (x.icon == null) != (y.icon == null)
        ) {
            return false
        }
    }
    return true
}

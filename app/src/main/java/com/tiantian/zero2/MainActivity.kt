package com.tiantian.zero2

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tiantian.zero2.R
import com.tiantian.zero2.data.AppEntry
import com.tiantian.zero2.data.AppPrefs
import com.tiantian.zero2.data.InstalledApps
import com.tiantian.zero2.ui.Backdrop
import com.tiantian.zero2.ui.Frecency
import com.tiantian.zero2.ui.HomeRow
import com.tiantian.zero2.ui.LocalTokens
import com.tiantian.zero2.ui.Tokens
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
        setContent {
            // 尺寸换算系数只跟「屏宽多少 dp」有关，与 dpi 无关：
            // 1080p@240dpi → 1280dp → 0.667（等于原来的 ÷1.5）；1080p@320dpi → 960dp → 0.5。
            // 屏宽一变（换分辨率 / 4:3 盒子 / 分屏），token 跟着重算。
            val screenWidthDp = LocalConfiguration.current.screenWidthDp
            val tokens = remember(screenWidthDp) { Tokens.forScreenWidthDp(screenWidthDp) }
            CompositionLocalProvider(LocalTokens provides tokens) {
                HomeScreen(reloadSignal = reloadSignal.intValue)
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

@Composable
private fun HomeScreen(reloadSignal: Int) {
    val context = LocalContext.current
    val tokens = LocalTokens.current
    val frecency = remember { Frecency() }
    val prefs = remember { AppPrefs(context) }

    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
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

    // 置顶 / 隐藏是落盘的偏好：初始化只读一次，之后每个动作改完立刻写回
    var pinned by remember { mutableStateOf(prefs.pinned) }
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

    // 读真实应用列表：取色与图标解码都在 IO 线程（见 InstalledApps.load）
    LaunchedEffect(reloadSignal) {
        val list = try {
            InstalledApps.load(context)
        } catch (e: Exception) {
            emptyList()
        }
        apps = list
        loaded = true
        orderVersion++
    }

    // 排序：先按隐藏集合筛掉不可见的，再 frecency 降序，最后把置顶区提到最前。
    // 置顶区内部保持 frecency 顺序 —— 置顶只回答「谁在前排」，不另造一套排序规则。
    val ordered = remember(apps, orderVersion, pinned, hidden) {
        val visible = apps.filter { it.packageName !in hidden }
        val sorted = frecency.order(visible)
        sorted.filter { it.packageName in pinned } + sorted.filter { it.packageName !in pinned }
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

    // 置顶：只是把包名记进 pinned，顺序由 ordered 那边统一算，这里不碰列表本身
    val togglePin: (AppEntry) -> Unit = { entry ->
        val pkg = entry.packageName
        pinned = if (pkg in pinned) pinned - pkg else pinned + pkg
        prefs.pinned = pinned
        closeMenu()
        showHint(if (pkg in pinned) "已置顶：${entry.label}" else "已取消置顶：${entry.label}")
    }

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

    // 菜单项按当前模式现算，不做 remember：label 依赖 pinned，动作依赖本轮的状态
    val menuItems: List<MenuAction> = when {
        menuApp == null -> emptyList()
        menuMode == MenuMode.HIDDEN -> hiddenApps.map { entry ->
            MenuAction(label = entry.label) { restoreApp(entry) }
        }
        else -> {
            val app = menuApp!!
            listOf(
                MenuAction(if (app.packageName in pinned) "取消置顶" else "置顶") { togglePin(app) },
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

    // 操作栏从「应用行底边 + 间距」往下长，最多用到屏幕底部留 12 的余量；
    // 项目多过一屏时靠滚动 + bringIntoView 保证焦点项可见。
    // 早先用「Center 对齐 + offset(y = cellHeight/2 + gap)」定位，但 offset 移动的是
    // 菜单**中心**而不是顶边 —— 菜单高度一变，实际间距就跟着变，菜单项多的时候会压到
    // 应用名上。所以这里改成从屏幕顶边量出菜单顶边，与菜单有几项无关。
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val menuTop = screenHeightDp.dp / 2f - tokens.rowOffsetY + tokens.cellHeight / 2f + tokens.menuGap
    val maxMenuHeight = (screenHeightDp.dp - menuTop - 12.dp).coerceAtLeast(120.dp)

    LaunchedEffect(hint, hintNonce) {
        if (hint != null) {
            kotlinx.coroutines.delay(HINT_MS)
            hint = null
        }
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
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false

                if (menuApp != null) {
                    // 菜单打开时，方向键只在菜单项之间走；MENU/BACK/左右都退出菜单。
                    // 其余键一律吞掉，避免在浮层上误触发底下的桌面
                    when (event.key) {
                        Key.DirectionUp -> {
                            menuIndex = (menuFocus - 1).coerceAtLeast(0)
                            true
                        }

                        Key.DirectionDown -> {
                            menuIndex = (menuFocus + 1).coerceAtMost(menuItems.lastIndex.coerceAtLeast(0))
                            true
                        }

                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            menuItems.getOrNull(menuFocus)?.onClick?.invoke()
                            true
                        }

                        Key.Menu, Key.Back -> {
                            closeMenu()
                            true
                        }

                        Key.DirectionLeft, Key.DirectionRight -> {
                            // 左右退出菜单 = 回到应用行继续浏览，和「横移就是浏览」一致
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

                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (settingsFocused) openSettings() else launchFocused()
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
            }
            .focusable(),
    ) {
        // 背景 = 你装了什么
        Backdrop(accents = accents, modifier = Modifier.fillMaxSize())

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

        // 加载中 / 一个应用都没有：别让屏幕看着像挂了
        if (!loaded || ordered.isEmpty()) {
            Text(
                text = if (!loaded) "正在读取应用…" else "没有找到可启动的应用",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = tokens.hintFontSize,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        ClockOverlay(Modifier.fillMaxSize())

        // 右上角设置按钮：焦点态与应用格同款（放大 + 白描边 + 10% 白底）
        SettingsButton(
            focused = settingsFocused,
            onClick = { if (menuApp != null) closeMenu() else openSettings() },
            onFocus = { if (menuApp == null) settingsFocused = true },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = tokens.settingsEnd, top = tokens.settingsTop),
        )

        // 操作栏：盖在应用行与时钟之上，但提示条仍在它上面
        if (menuApp != null) {
            AppActionMenu(
                title = menuTitle,
                items = menuItems,
                focusIndex = menuFocus,
                showDividerAfter = if (menuMode == MenuMode.APP) 2 else -1,
                maxHeight = maxMenuHeight,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = menuTop),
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
 * 操作栏（上下文菜单）。
 *
 * 视觉沿用应用格那一套焦点语言 —— 焦点项 10% 白底 + 78% 白描边，只是缩了一档，
 * 不另造一套高亮样式。标题行说明「这是对哪个应用的操作」，本身不是可聚焦项，
 * 所以「屏幕上同一时刻只有一个焦点控件」的约定仍然成立。
 */
@Composable
private fun AppActionMenu(
    title: String,
    items: List<MenuAction>,
    focusIndex: Int,
    showDividerAfter: Int,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalTokens.current
    val scroll = rememberScrollState()

    Box(
        modifier = modifier
            .width(tokens.menuWidth)
            .background(Color(0xFF12141A).copy(alpha = 0.94f), tokens.menuShape)
            .padding(tokens.menuPaddingV),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .verticalScroll(scroll),
        ) {
            if (title.isNotEmpty()) {
                Text(
                    text = title,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = tokens.menuTitleFontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(
                        horizontal = tokens.menuPaddingH,
                        vertical = tokens.menuPaddingV / 2,
                    ),
                )
            }
            items.forEachIndexed { index, item ->
                MenuRow(
                    label = item.label,
                    focused = index == focusIndex,
                    onClick = item.onClick,
                )
                if (index == showDividerAfter && index < items.lastIndex) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = tokens.menuPaddingH,
                                vertical = tokens.menuPaddingV / 2,
                            )
                            .height(tokens.menuDivider)
                            .background(Color.White.copy(alpha = 0.10f)),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MenuRow(
    label: String,
    focused: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalTokens.current
    val plateAlpha by animateFloatAsState(
        targetValue = if (focused) Tokens.FOCUS_PLATE_ALPHA else 0f,
        animationSpec = tween(140),
        label = "menuPlate",
    )
    val borderAlpha by animateFloatAsState(
        targetValue = if (focused) Tokens.FOCUS_BORDER_ALPHA else 0f,
        animationSpec = tween(140),
        label = "menuBorder",
    )
    val textAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0.82f,
        animationSpec = tween(160),
        label = "menuText",
    )

    // 菜单项可能多到超出一屏（隐藏列表很长时），焦点移动到不可见项要把它滚进来
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(focused) {
        if (focused) bring.bringIntoView()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(tokens.menuItemHeight)
            .clip(tokens.menuItemShape)
            .background(Color.White.copy(alpha = plateAlpha))
            .border(tokens.focusBorder, Color.White.copy(alpha = borderAlpha), tokens.menuItemShape)
            .bringIntoViewRequester(bring)
            .pointerInput(label) {
                detectTapGestures(onTap = { onClick() })
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = textAlpha),
            fontSize = tokens.menuFontSize,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = tokens.menuPaddingH),
        )
    }
}

/** 菜单当前装的是「当前应用的三个动作」还是「已隐藏列表」 */
private enum class MenuMode { APP, HIDDEN }

private data class MenuAction(val label: String, val onClick: () -> Unit)

/**
 * 右上角设置按钮。
 *
 * 视觉复用 [Tokens] 的焦点约定：拿到焦点放大 [Tokens.FOCUS_SCALE]、白描边、10% 白底，
 * 失焦压暗到 [Tokens.UNFOCUSED_ALPHA]——和应用格是同一套语言，不另造样式。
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
    val scale by animateFloatAsState(
        targetValue = if (focused) Tokens.FOCUS_SCALE else 1f,
        animationSpec = tween(200, easing = CubicBezierEasing(0.2f, 0.7f, 0.3f, 1f)),
        label = "settingsScale",
    )
    val plateAlpha by animateFloatAsState(
        targetValue = if (focused) Tokens.FOCUS_PLATE_ALPHA else 0f,
        animationSpec = tween(160),
        label = "settingsPlate",
    )
    val borderAlpha by animateFloatAsState(
        targetValue = if (focused) Tokens.FOCUS_BORDER_ALPHA else 0f,
        animationSpec = tween(160),
        label = "settingsBorder",
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else Tokens.UNFOCUSED_ALPHA,
        animationSpec = tween(240),
        label = "settingsAlpha",
    )

    Box(
        modifier = modifier
            .size(tokens.settingsButtonSize)
            .graphicsLayer { scaleX = scale; scaleY = scale }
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
        // 焦点底（内容之下）
        Box(
            Modifier
                .matchParentSize()
                .background(Color.White.copy(alpha = plateAlpha), tokens.settingsShape),
        )
        Icon(
            painter = painterResource(R.drawable.ic_settings),
            contentDescription = "系统设置",
            tint = Color.White.copy(alpha = contentAlpha),
            modifier = Modifier.size(tokens.settingsIconSize),
        )
        // 焦点描边（内容之上）
        Box(
            Modifier
                .matchParentSize()
                .border(
                    tokens.focusBorder,
                    Color.White.copy(alpha = borderAlpha),
                    tokens.settingsShape,
                ),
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

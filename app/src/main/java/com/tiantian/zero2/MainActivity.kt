package com.tiantian.zero2

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.tiantian.zero2.R
import com.tiantian.zero2.data.AppEntry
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

    // 排序：frecency 降序，同分按拼音，再同按包名
    val ordered = remember(apps, orderVersion) { frecency.order(apps) }

    // 背景的输入只有「可见应用的主色」，与顺序无关；这里 memo 一下避免每帧重算色标
    val accents = remember(ordered) { ordered.map { it.accent } }

    val focusIndex = remember(ordered, focusedPackage) {
        val index = ordered.indexOfFirst { it.packageName == focusedPackage }
        if (index >= 0) index else 0
    }

    // 重排之后把焦点还给「同一个应用」；焦点原本那个应用被卸载了才回到第一个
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
                        showHint("操作栏未实现（见 README 路线图）")
                        true
                    }

                    else -> false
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
            // 焦点在设置上时收起应用行高亮，屏幕上同一时刻只留一个「有焦点」的控件
            focusVisible = !settingsFocused,
            onFocusChange = { entry ->
                focusedPackage = entry.packageName
                // 鼠标移回应用格也意味着焦点离开设置，OK 应打开这个应用
                settingsFocused = false
            },
            onLaunch = launchEntry,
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
            onClick = openSettings,
            onFocus = { settingsFocused = true },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = tokens.settingsEnd, top = tokens.settingsTop),
        )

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
 * 右下角：时钟 + 日期，以及版本水印。
 *
 * 两块各自锚在原型里的位置上（时钟底 112px、水印底 62px），所以不能塞进同一个 Column：
 * 那样水印的位置会把整块往上顶。版本号运行期从 PackageManager 读，不写死。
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

    Box(modifier) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = tokens.clockRight, bottom = tokens.clockBottom),
            horizontalAlignment = Alignment.End,
        ) {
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
            text = "zero2 · v$versionName · 原型 V1",
            color = Color.White.copy(alpha = Tokens.WATERMARK_ALPHA),
            fontSize = tokens.watermarkFontSize,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = tokens.watermarkRight, bottom = tokens.watermarkBottom),
        )
    }
}

private val WEEK_CN = charArrayOf('日', '一', '二', '三', '四', '五', '六')

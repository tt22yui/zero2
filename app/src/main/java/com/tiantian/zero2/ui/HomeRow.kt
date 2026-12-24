package com.tiantian.zero2.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.tiantian.zero2.data.AppEntry
import kotlin.math.roundToInt

/**
 * V1「带」：横向单排。
 *
 * 三件与原型一一对应的事：
 * 1. 焦点项放大 1.14 + 2px 白描边 + 10% 白底，非焦点压暗 0.74（压暗代替缩小）；
 * 2. 轨道横向滚动，让焦点项始终居中；两端按 `scroll / maxScroll` 决定渐隐要不要出现；
 * 3. 图块宽度、留白、行高等尺寸全部来自 [LocalTokens]（按屏宽换算，见 [Tokens]）。
 *
 * 焦点状态由外部持有（[focusIndex]），这样重排之后焦点还能跟着同一个应用走。
 * [focusVisible] 为 false 时（焦点在操作栏或右上角设置上）只收起高亮，滚动位置保持不动，
 * 让屏幕上同一时刻只有一个控件显示焦点。
 *
 * [onContextMenu] 是操作栏的入口：遥控器 MENU 键与长按 OK、鼠标右键、鼠标长按四条路
 * 都汇到这里，具体弹什么由调用方决定。
 */
@Composable
fun HomeRow(
    apps: List<AppEntry>,
    focusIndex: Int,
    onFocusChange: (AppEntry) -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onContextMenu: (AppEntry) -> Unit,
    focusVisible: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (apps.isEmpty()) return
    val density = LocalDensity.current
    val tokens = LocalTokens.current

    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewportPx = with(density) { maxWidth.toPx() }
        val cellPx = with(density) { tokens.cellWidth.toPx() }
        val padPx = with(density) { tokens.rowPadding.toPx() }

        val trackPx = padPx * 2f + cellPx * apps.size
        val maxScroll = (trackPx - viewportPx).coerceAtLeast(0f)
        // 焦点项中心对准视口中心，两端夹住：与原型 layout() 同一套算式
        val target = (padPx + focusIndex * cellPx + cellPx / 2f - viewportPx / 2f)
            .coerceIn(0f, maxScroll)

        // 初值就是目标值：冷启动不能从 0 滚到焦点位，那会在开机第一帧表演一段横移
        val scroll = remember { Animatable(target) }
        LaunchedEffect(target) {
            scroll.animateTo(
                targetValue = target,
                animationSpec = tween(
                    durationMillis = SCROLL_MS,
                    easing = CubicBezierEasing(0.22f, 0.61f, 0.36f, 1f),
                ),
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset {
                    // 横向跟滚动，纵向整体上移一档（见 [Tokens.rowOffsetY]）
                    IntOffset(-scroll.value.roundToInt(), -tokens.rowOffsetY.roundToPx())
                }
                .width(with(density) { trackPx.toDp() })
                .height(tokens.cellHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(tokens.rowPadding))
            apps.forEachIndexed { index, app ->
                AppCell(
                    app = app,
                    focused = focusVisible && index == focusIndex,
                    // 回调传的是 AppEntry 而不是下标：重排之后下标会变，指针手势的
                    // pointerInput 还锁着旧下标，传下标就会把焦点送错图块
                    onClick = { onLaunch(app) },
                    onHover = { onFocusChange(app) },
                    onContextMenu = { onContextMenu(app) },
                )
            }
            Spacer(Modifier.width(tokens.rowPadding))
        }

        // 已经滚到头的那一侧不再压暗，省得画面左右各挂一条没意义的黑边
        val leftAlpha by animateFloatAsState(
            targetValue = if (scroll.value > 2f) 1f else 0f,
            animationSpec = tween(SCROLL_MS),
            label = "edgeLeft",
        )
        val rightAlpha by animateFloatAsState(
            targetValue = if (scroll.value < maxScroll - 2f) 1f else 0f,
            animationSpec = tween(SCROLL_MS),
            label = "edgeRight",
        )

        Box(
            Modifier
                .align(Alignment.CenterStart)
                .width(tokens.edgeWidth)
                .fillMaxHeight()
                .alpha(leftAlpha)
                .background(
                    Brush.horizontalGradient(
                        listOf(Tokens.edgeShade.copy(alpha = 0.85f), Color.Transparent),
                    ),
                ),
        )
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(tokens.edgeWidth)
                .fillMaxHeight()
                .alpha(rightAlpha)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Tokens.edgeShade.copy(alpha = 0.85f)),
                    ),
                ),
        )
    }
}

@Composable
private fun AppCell(
    app: AppEntry,
    focused: Boolean,
    onClick: () -> Unit,
    onHover: () -> Unit,
    onContextMenu: () -> Unit,
) {
    val tokens = LocalTokens.current
    val scale by animateFloatAsState(
        targetValue = if (focused) Tokens.FOCUS_SCALE else 1f,
        animationSpec = tween(durationMillis = 200, easing = CubicBezierEasing(0.2f, 0.7f, 0.3f, 1f)),
        label = "cellScale",
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else Tokens.UNFOCUSED_ALPHA,
        animationSpec = tween(durationMillis = 240),
        label = "cellAlpha",
    )
    val plateAlpha by animateFloatAsState(
        targetValue = if (focused) Tokens.FOCUS_PLATE_ALPHA else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "cellPlate",
    )
    val borderAlpha by animateFloatAsState(
        targetValue = if (focused) Tokens.FOCUS_BORDER_ALPHA else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "cellBorder",
    )

    val iconImage = remember(app.icon) { app.icon?.asImageBitmap() }
    val plate = remember(app.accent) { BackdropArt.plateOf(app.accent) }

    Box(
        modifier = Modifier
            .width(tokens.cellWidth)
            .height(tokens.cellHeight)
            .zIndex(if (focused) 1f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            // 鼠标右键：放在 tap 手势之前，先把 Secondary 的 Press 消费掉，
            // 免得松手时被判成一次 onTap（右键等于「打开应用」就糟了）
            .pointerInput(app.packageName) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            event.changes.forEach { it.consume() }
                            onContextMenu()
                        }
                    }
                }
            }
            .pointerInput(app.packageName) {
                detectTapGestures(
                    onTap = { onClick() },
                    // 鼠标长按等同右键。遥控器长按 OK 不产生指针事件，走的是
                    // MainActivity 里的按键计时器，和 MENU 键汇到同一个 openMenu。
                    onLongPress = { onContextMenu() },
                )
            }
            // 鼠标悬停即聚焦（评审时不必记按键也能走一遍；遥控器不走这条路）
            .pointerInput(app.packageName) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Enter) onHover()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // 焦点底（在内容之下）
        Box(
            Modifier
                .matchParentSize()
                .background(Color.White.copy(alpha = plateAlpha), tokens.cellShape),
        )

        Column(
            modifier = Modifier.alpha(contentAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(tokens.iconSize)
                    .shadow(elevation = tokens.iconShadow, shape = tokens.iconShape)
                    .clip(tokens.iconShape)
                    .background(plate),
            ) {
                if (iconImage != null) {
                    Image(
                        bitmap = iconImage,
                        contentDescription = app.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.height(tokens.nameMarginTop))
            Text(
                text = app.label,
                color = Color.White,
                fontSize = tokens.nameFontSize,
                fontWeight = FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.62f),
                        offset = Offset(0f, 2f),
                        blurRadius = 8f,
                    ),
                ),
                modifier = Modifier.width(tokens.nameMaxWidth),
            )
        }

        // 焦点描边（在内容之上，压住图标的边缘）
        Box(
            Modifier
                .matchParentSize()
                .border(tokens.focusBorder, Color.White.copy(alpha = borderAlpha), tokens.cellShape),
        )
    }
}

/** 轨道滚动时长，与原型 `.track` 的 `transform .36s` 对齐 */
private const val SCROLL_MS = 360

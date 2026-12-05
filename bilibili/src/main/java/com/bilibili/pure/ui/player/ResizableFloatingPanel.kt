package com.bilibili.pure.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilibili.pure.R
import com.bilibili.pure.data.local.ShadowPanelLayoutStore
import kotlin.math.roundToInt

/** 与 ShadowingPanel 一致的深色字幕背景 */
private val PANEL_BG_COLOR = Color(0xF20B0B0B)

/**
 * 可自由移动/缩放的浮动面板（横屏影子跟读用）。
 * 顶部拖动条移动位置，右下角「◢」柄自由缩放。
 *
 * 触摸结构的关键点：
 * 1. 浮动画板根（BoxWithConstraints）只做布局、**不挂任何 pointer 节点**；手势只挂在
 *    「面板内容 Box（offset + size）」上。这样 Compose 同父兄弟 hit-test 时：
 *    - 点面板区域 → 面板 Box 命中 → 浮动画板外层无 pointer 节点 → 视为 share=false
 *      → 下层 PlayerContent 里的 PlayerView（AndroidView）被截断，面板内点击不会漏给视频；
 *    - 点面板外 → 浮动画板没有任何 pointer 命中 → PlayerView 正常接收点击（唤控制条/暂停）。
 *    这同时避开两种相反的问题：整屏手势层会把画面点击全部吞掉；而外层占位 pointer filter
 *    （share=true）又会让面板内点击穿透给视频（点面板却视频在互动）。
 * 2. 手势挂在会随 offset 移动的面板上，局部坐标会被自身位移抵消，因此把每次事件的局部坐标
 *    加上面板当前 root 原点（onGloballyPositioned 跟踪）换算成 root 坐标后再算位移。
 */
@Composable
fun ResizableFloatingPanel(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val maxW = with(density) { maxWidth.roundToPx() }
        val maxH = with(density) { maxHeight.roundToPx() }
        val minW = with(density) { 160.dp.roundToPx() }
        val minH = with(density) { 110.dp.roundToPx() }
        val edgeMargin = with(density) { 24.dp.roundToPx() }
        val barH = with(density) { 32.dp.roundToPx() }
        val cornerSize = with(density) { 30.dp.roundToPx() }

        // 无保存记录时：默认半屏大小（保证字幕可见），放在右下侧（带 24dp 边距）；
        // 之后沿用保存过的位置与大小（跨启动保留，并按当前屏幕严格钳制）
        val saved = ShadowPanelLayoutStore.landscapeRect()
        val initW = (saved?.w ?: (maxW * 0.5).toInt())
            .coerceIn(minW, maxW)
        val initH = (saved?.h ?: (maxH * 0.55).toInt())
            .coerceIn(minH, maxH)
        val initX = (saved?.x ?: ((maxW - initW - edgeMargin).coerceAtLeast(0)))
            .coerceIn(0, (maxW - initW).coerceAtLeast(0))
        val initY = (saved?.y ?: ((maxH - initH - edgeMargin).coerceAtLeast(0)))
            .coerceIn(0, (maxH - initH).coerceAtLeast(0))

        // 以屏幕尺寸为 key：横竖屏切换/分屏不重建 Activity（configChanges 由 Activity 接管），
        // 若用裸 remember，x/y/w/h 会保留旧屏按旧宽度算出的初值。尺寸一变就按新屏幕重新初始化。
        var x by remember(maxW, maxH) { mutableIntStateOf(initX) }
        var y by remember(maxW, maxH) { mutableIntStateOf(initY) }
        var w by remember(maxW, maxH) { mutableIntStateOf(initW) }
        var h by remember(maxW, maxH) { mutableIntStateOf(initH) }

        // w/h 状态单位是像素，Compose 的 .width/.height 需要 dp，先换算
        val wDp = (w / density.density).dp
        val hDp = (h / density.density).dp

        // 面板内容区左上角在 root 的坐标：把 pointer 的局部坐标换算成 root 坐标，
        // 规避「面板自身随 offset 移动导致局部坐标抵消」导致的拖不动。
        var panelOrigin by remember { mutableStateOf(IntOffset.Zero) }

        Box(
            modifier = Modifier
                .offset { IntOffset(x, y) }
                .width(wDp)
                .height(hDp)
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInRoot()
                    panelOrigin = IntOffset(pos.x.roundToInt(), pos.y.roundToInt())
                }
                // 以屏幕尺寸为 key：横竖屏切换后 remember(maxW,maxH) 会重建 x/y/w/h，
                // 手势协程也必须随之重启，否则会一直读写旋转前那组状态，导致面板拖不动
                .pointerInput(maxW, maxH) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val o = panelOrigin
                        val rx = down.position.x + o.x
                        val ry = down.position.y + o.y
                        val mode = when {
                            rx >= x && rx <= x + w && ry >= y && ry <= y + barH -> 1
                            rx >= x + w - cornerSize && rx <= x + w &&
                                ry >= y + h - cornerSize && ry <= y + h -> 2
                            else -> 0
                        }
                        if (mode == 0) {
                            // 不在拖动条/缩放柄上：不消费，交给面板内的字幕/按钮交互
                            return@awaitEachGesture
                        }
                        down.consume()

                        val startX = x
                        val startY = y
                        val startW = w
                        val startH = h
                        val downX = rx
                        val downY = ry
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: break
                            if (!change.pressed) break
                            val o2 = panelOrigin
                            val curX = change.position.x + o2.x
                            val curY = change.position.y + o2.y
                            val dx = (curX - downX).roundToInt()
                            val dy = (curY - downY).roundToInt()
                            if (mode == 1) {
                                // 移动：按下时的面板位置 + 相对按下点的位移
                                x = (startX + dx)
                                    .coerceIn(0, (maxW - w).coerceAtLeast(0))
                                y = (startY + dy)
                                    .coerceIn(0, (maxH - h).coerceAtLeast(0))
                            } else {
                                // 缩放：右下角跟手
                                var nw = (startW + dx)
                                    .coerceIn(minW, maxW)
                                    .coerceAtMost(maxW - startX)
                                var nh = (startH + dy)
                                    .coerceIn(minH, maxH)
                                    .coerceAtMost(maxH - startY)
                                w = nw
                                h = nh
                                x = x.coerceIn(0, (maxW - w).coerceAtLeast(0))
                                y = y.coerceIn(0, (maxH - h).coerceAtLeast(0))
                            }
                        }
                        ShadowPanelLayoutStore.saveLandscape(x, y, w, h)
                    }
                }
        ) {
            content()

            // 顶部拖动条（视觉，手势由面板 Box 处理）
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(wDp)
                    .height(32.dp)
                    .background(Color(0xAA2A2A2A)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.str_rfp_hold_to_drag),
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 11.sp
                )
            }

            // 右下角缩放柄（视觉，手势由面板 Box 处理）
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(30.dp)
                    .background(Color(0x88000000)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "◢",
                    color = Color.White,
                    fontSize = 14.sp
                )
            }
        }
    }
}

/**
 * 竖屏跟读面板：顶部「↕」条上下拖拽改变面板高度，
 * 面板位于视频下方，视频区自动让出空间。
 */
@Composable
fun VerticalResizePanel(
    modifier: Modifier = Modifier,
    minHeight: Dp = 100.dp,
    initialHeight: Dp = 210.dp,
    content: @Composable BoxScope.() -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val minH = with(density) { minHeight.roundToPx() }
        // 上限取可用高度的 62%，避免把视频区完全挤掉
        val maxH = (with(density) { maxHeight.roundToPx() } * 0.62).toInt().coerceAtLeast(minH)
        // 沿用上次保存的高度；首次用默认 210dp
        val defaultH = with(density) { initialHeight.roundToPx() }
        val initH = (ShadowPanelLayoutStore.portraitHeight() ?: defaultH).coerceIn(minH, maxH)
        // 以可用高度为 key：横竖屏切换不重建 Activity，窗口高度变化（横屏→竖屏）时
        // 若用裸 remember 会保留按旧高度算出的初值，重新初始化并按新范围钳制。
        var h by remember(maxH) { mutableIntStateOf(initH) }
        val hDp = (h / density.density).dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(hDp)
        ) {
            // 顶部调节条：颜色与字幕面板背景一致，拖拽调整面板高度。
            // 与横屏浮动面板一致：用 onGloballyPositioned 把触摸点换算成 root 坐标，
            // 并以按下瞬间的高度/位置为基准计算位移。若用局部坐标累加改高度，
            // 面板会随高度变化而上下移动，产生“手指追不上/来回抖动”的反馈振荡。
            var handleOriginY by remember { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
                    .background(PANEL_BG_COLOR)
                    .onGloballyPositioned { coords ->
                        handleOriginY = coords.positionInRoot().y
                    }
                    // 高度变化（旋转/分屏）后 remember(maxH) 会重建 h，手势协程同步重启
                    .pointerInput(maxH) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val startRootY = down.position.y + handleOriginY
                            val startH = h
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: break
                                if (!change.pressed) break
                                change.consume()
                                val rootY = change.position.y + handleOriginY
                                val dy = rootY - startRootY
                                h = (startH - dy.roundToInt()).coerceIn(minH, maxH)
                            }
                            ShadowPanelLayoutStore.savePortraitHeight(h)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                // 居中小把手，低调可见
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.25f))
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                content()
            }
        }
    }
}

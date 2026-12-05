package com.bilibili.pure.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilibili.pure.R
import com.bilibili.pure.data.local.OccluderLayoutStore
import kotlin.math.roundToInt

private val OCCLUDER_COLORS = listOf(
    0xFF000000.toInt(), 0xFF111111.toInt(), 0xFF3A3A3A.toInt(),
    0xFF1565C0.toInt(), 0xFF6A1B9A.toInt(), 0xFFC62828.toInt()
)

/**
 * 遮挡条：拖动移动，右下角大手柄调整大小。
 *
 * 手势判定用**遮挡块本地坐标**（在手柄区域内即缩放，否则移动）；
 * 位移用**屏幕根坐标**实时换算（配合 onGloballyPositioned 的 LayoutCoordinates），
 * 不存在横/竖屏差异，也不存在“块随手指移动→局部坐标漂移”问题。
 */
@Composable
fun SubtitleOccluderOverlay(
    enabled: Boolean,
    colorArgb: Int,
    opacity: Float
) {
    if (!enabled) return

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val maxW = with(density) { maxWidth.roundToPx() }
        val maxH = with(density) { maxHeight.roundToPx() }

        val barH = with(density) { 60.dp.roundToPx() }
        val minW = with(density) { 80.dp.roundToPx() }
        val minH = with(density) { 24.dp.roundToPx() }
        val defaultW = (maxW * 0.9f).toInt()
        val defaultX = ((maxW - defaultW) / 2f).toInt()
        val defaultY = (maxH - barH - with(density) { 36.dp.roundToPx() }).coerceAtLeast(0)

        // 沿用上次的位置与大小（横/竖屏各记一份），并按当前容器严格钳制，
        // 避免换屏幕/分屏后停在屏幕外；没有记录时用默认值。
        val landscape = maxW >= maxH
        val saved = OccluderLayoutStore.rect(landscape)
        val initW = (saved?.w ?: defaultW).coerceAtLeast(minW).coerceAtMost(maxW)
        val initH = (saved?.h ?: barH).coerceAtLeast(minH).coerceAtMost(maxH)
        val initX = (saved?.x ?: defaultX).coerceIn(0, (maxW - initW).coerceAtLeast(0))
        val initY = (saved?.y ?: defaultY).coerceIn(0, (maxH - initH).coerceAtLeast(0))

        // 以容器尺寸为 key：横竖屏切换/分屏改变容器尺寸时按新容器重新初始化
        var x by remember(maxW, maxH) { mutableIntStateOf(initX) }
        var y by remember(maxW, maxH) { mutableIntStateOf(initY) }
        var w by remember(maxW, maxH) { mutableIntStateOf(initW) }
        var h by remember(maxW, maxH) { mutableIntStateOf(initH) }
        var containerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
        var occluderCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

        // 记录遮挡条所在整层容器的屏幕原点（不可见，仅供坐标换算）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { containerCoords = it }
        ) {}

        Box(
            modifier = Modifier
                .offset { IntOffset(x, y) }
                .width(with(density) { w.toDp() })
                .height(with(density) { h.toDp() })
                .background(Color(colorArgb).copy(alpha = opacity))
                .onGloballyPositioned { occluderCoords = it }
                .pointerInput(maxW, maxH) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val lx = down.position.x
                        val ly = down.position.y
                        // 右下角 44dp 区域内为“调整大小”手柄
                        val handle = with(density) { 44.dp.roundToPx() }
                        val resize = lx >= w - handle && ly >= h - handle
                        down.consume()

                        val o0 = occluderCoords?.localToRoot(Offset.Zero) ?: Offset.Zero
                        val downRootX = o0.x + lx
                        val downRootY = o0.y + ly
                        val startX = x
                        val startY = y
                        val startW = w
                        val startH = h

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val oCur = occluderCoords?.localToRoot(Offset.Zero) ?: o0
                            val curX = change.position.x + oCur.x
                            val curY = change.position.y + oCur.y
                            val dx = (curX - downRootX).roundToInt()
                            val dy = (curY - downRootY).roundToInt()
                            change.consume()

                            if (!resize) {
                                x = (startX + dx).coerceIn(0, (maxW - w).coerceAtLeast(0))
                                y = (startY + dy).coerceIn(0, (maxH - h).coerceAtLeast(0))
                            } else {
                                w = (startW + dx).coerceIn(minW, (maxW - startX).coerceAtLeast(minW))
                                h = (startH + dy).coerceIn(minH, (maxH - startY).coerceAtLeast(minH))
                                x = startX.coerceIn(0, (maxW - w).coerceAtLeast(0))
                                y = startY.coerceIn(0, (maxH - h).coerceAtLeast(0))
                            }
                        }
                        // 手势结束：记住这次的位置与大小（横/竖屏分开存）
                        OccluderLayoutStore.save(landscape, x, y, w, h)
                    }
                }
        ) {
            // 右下角缩放手柄：只有三角标示，底色与遮挡区域完全一致
            // （不再叠白色半透明层，否则这一块的颜色/透明度跟整体对不上）；
            // 大命中区仍由上面 pointerInput 按 44dp 判定，与这个视觉容器无关。
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(with(density) { 40.dp }),
                contentAlignment = Alignment.BottomEnd
            ) {
                // 缩放手柄的提示，只是「这里有手柄」的暗示：
                // 压低不透明度并缩小字号，避免在遮挡块上抢眼（命中区仍是 44dp，不受影响）
                Text(
                    "◢",
                    color = Color.White.copy(alpha = 0.28f),
                    fontSize = 10.sp,
                    modifier = Modifier.padding(3.dp)
                )
            }
        }
    }
}

/** 遮挡条设置对话框：开关、颜色、不透明度。保存时通过 [onSave] 回传并由调用方持久化。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OccluderSettingsDialog(
    enabled: Boolean,
    colorArgb: Int,
    opacity: Float,
    onSave: (enabled: Boolean, colorArgb: Int, opacity: Float) -> Unit,
    onDismiss: () -> Unit
) {
    var curEnabled by remember { mutableStateOf(enabled) }
    var curColor by remember { mutableIntStateOf(colorArgb) }
    var curOpacity by remember { mutableFloatStateOf(opacity) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.str_occluder_title)) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.str_occluder_enable), modifier = Modifier.weight(1f))
                    Switch(checked = curEnabled, onCheckedChange = { curEnabled = it })
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.str_occluder_color), style = MaterialTheme.typography.bodySmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OCCLUDER_COLORS.forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .clickable { curColor = c },
                            contentAlignment = Alignment.Center
                        ) {
                            if (curColor == c) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.str_occluder_opacity), style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = curOpacity,
                    onValueChange = { curOpacity = it },
                    valueRange = 0.2f..1f
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(curEnabled, curColor, curOpacity)
                onDismiss()
            }) { Text(stringResource(R.string.str_occluder_done)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.str_occluder_cancel)) }
        }
    )
}

package com.bilibili.pure.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import com.bilibili.pure.BilibiliApp

private val LightColorScheme = lightColorScheme()

private val DarkColorScheme = darkColorScheme()

/** 与 Compose 主题一致的窗口背景色（用于系统栏，避免沿用资源限定符的旧深浅）。 */
fun bilibiliBackgroundColor(darkTheme: Boolean): Int =
    (if (darkTheme) DarkColorScheme else LightColorScheme).background.toArgb()

@Composable
fun BilibiliPureTheme(
    // 跟随宿主 App 的暗黑设置（Activity onResume 时刷新），而非只看系统深浅
    darkTheme: Boolean = BilibiliApp.isDarkTheme,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}

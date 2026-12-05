package com.bilibili.pure.ui.settings

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bilibili.pure.R
import com.bilibili.pure.data.asr.SubtitleGenManager
import com.bilibili.pure.data.local.AppSettings
import com.bilibili.pure.data.local.MediaCache
import com.bilibili.pure.data.update.UpdateChecker
import com.bilibili.pure.data.update.UpdateDownloader
import com.bilibili.pure.data.update.UpdateInfo
import com.bilibili.pure.ui.player.HostSettingsNavigator
import com.bilibili.pure.util.formatFileSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface UpdateUiState {
    object Idle : UpdateUiState
    object Checking : UpdateUiState
    object Latest : UpdateUiState
    data class Available(val info: UpdateInfo) : UpdateUiState
    data class Downloading(
        val downloaded: Long,
        val total: Long,
        val speedBytesPerSec: Long,
        val isPaused: Boolean
    ) : UpdateUiState
    object InstallPermissionNeeded : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

private class SpeedTicker(
    var lastBytes: Long,
    var lastNanos: Long,
    var lastEmitNanos: Long,
    var speedBytesPerSec: Long
)

private val SectionShape = RoundedCornerShape(16.dp)

private fun formatMb(bytes: Long): String = String.format("%.1f MB", bytes / 1024f / 1024f)

/** 缓存上限（MB）→ 显示文本。 */
private fun formatLimitMb(mb: Int): String = formatFileSize(mb.toLong() * 1024 * 1024)

/** 优先字幕来源 → 显示名。 */
private fun subtitlePriorityLabel(context: Context, value: String): String = when (value) {
    AppSettings.SUBTITLE_PRIORITY_LOCAL -> context.getString(R.string.str_settings_priority_local)
    AppSettings.SUBTITLE_PRIORITY_REALTIME -> context.getString(R.string.str_settings_priority_realtime)
    else -> context.getString(R.string.str_settings_priority_online)
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    leadingIcon: ImageVector? = null,
    trailing: @Composable () -> Unit = {},
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        trailing()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit = {}) {
    var wifiOnlyPlayback by remember { mutableStateOf(AppSettings.wifiOnlyPlayback) }
    var wifiOnlyDownload by remember { mutableStateOf(AppSettings.wifiOnlyDownload) }
    var autoFullscreen by remember { mutableStateOf(AppSettings.autoFullscreen) }
    var subtitlePriority by remember { mutableStateOf(AppSettings.subtitlePriority) }
    var showPriorityDialog by remember { mutableStateOf(false) }
    var cacheLimitMb by remember { mutableStateOf(AppSettings.cacheLimitMb) }
    var cacheSizeBytes by remember { mutableStateOf(0L) }
    var showCacheLimitDialog by remember { mutableStateOf(false) }
    var showClearCacheDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val checker = remember { UpdateChecker() }
    val downloader = remember { UpdateDownloader(context.applicationContext) }
    var updateState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    var paused by remember { mutableStateOf(false) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    val ticker = remember { SpeedTicker(0, 0, 0, 0) }

    LaunchedEffect(Unit) {
        cacheSizeBytes = withContext(Dispatchers.IO) { MediaCache.totalSizeBytes(context) }
    }

    fun startCheck() {
        updateState = UpdateUiState.Checking
        scope.launch {
            checker.checkLatest().onSuccess { info ->
                updateState = if (checker.isNewerVersion(info.tagName)) {
                    UpdateUiState.Available(info)
                } else {
                    UpdateUiState.Latest
                }
            }.onFailure {
                updateState = UpdateUiState.Error(context.getString(R.string.str_settings_network_error))
            }
        }
    }

    fun startDownload(info: UpdateInfo) {
        paused = false
        updateState = UpdateUiState.Downloading(
            downloaded = 0,
            total = info.apkSize,
            speedBytesPerSec = 0,
            isPaused = false
        )
        ticker.lastBytes = 0
        ticker.lastNanos = 0
        ticker.lastEmitNanos = 0
        ticker.speedBytesPerSec = 0
        downloadJob = scope.launch {
            downloader.download(
                url = info.apkUrl,
                isPaused = { paused },
                progress = { d, t ->
                    val now = System.nanoTime()
                    val dtSec = (now - ticker.lastNanos) / 1_000_000_000.0
                    if (dtSec > 0.0) {
                        ticker.speedBytesPerSec =
                            ((d - ticker.lastBytes) / dtSec).toLong().coerceAtLeast(0L)
                    }
                    ticker.lastBytes = d
                    ticker.lastNanos = now
                    if (now - ticker.lastEmitNanos >= 200_000_000L || d >= t) {
                        ticker.lastEmitNanos = now
                        updateState = UpdateUiState.Downloading(
                            downloaded = d,
                            total = t,
                            speedBytesPerSec = ticker.speedBytesPerSec,
                            isPaused = false
                        )
                    }
                }
            ).onSuccess { file ->
                updateState = UpdateUiState.Idle
                if (downloader.hasInstallPermission()) {
                    downloader.install(file)
                } else {
                    updateState = UpdateUiState.InstallPermissionNeeded
                }
            }.onFailure { e ->
                if (e is CancellationException) {
                    updateState = UpdateUiState.Idle
                } else {
                    updateState = UpdateUiState.Error(
                        context.getString(R.string.str_settings_download_failed, e.message ?: "")
                    )
                }
            }
        }
    }

    fun togglePause() {
        val current = updateState as? UpdateUiState.Downloading ?: return
        if (paused) {
            paused = false
            ticker.lastBytes = current.downloaded
            ticker.lastNanos = System.nanoTime()
            ticker.lastEmitNanos = 0
            ticker.speedBytesPerSec = 0
        } else {
            paused = true
        }
        updateState = current.copy(isPaused = !current.isPaused)
    }

    fun cancelDownload() {
        paused = true
        downloadJob?.cancel()
        updateState = UpdateUiState.Idle
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.str_settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.str_settings_back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            SectionTitle(stringResource(R.string.str_settings_network_section))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SectionShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                SettingsRow(
                    title = stringResource(R.string.str_settings_wifi_playback_title),
                    subtitle = stringResource(R.string.str_settings_wifi_playback_subtitle),
                    leadingIcon = Icons.Outlined.Wifi,
                    trailing = {
                        Switch(
                            checked = wifiOnlyPlayback,
                            onCheckedChange = {
                                wifiOnlyPlayback = it
                                AppSettings.wifiOnlyPlayback = it
                            }
                        )
                    }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 54.dp)
                )
                SettingsRow(
                    title = stringResource(R.string.str_settings_wifi_download_title),
                    subtitle = stringResource(R.string.str_settings_wifi_download_subtitle),
                    leadingIcon = Icons.Outlined.FileDownload,
                    trailing = {
                        Switch(
                            checked = wifiOnlyDownload,
                            onCheckedChange = {
                                wifiOnlyDownload = it
                                AppSettings.wifiOnlyDownload = it
                            }
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            SectionTitle(stringResource(R.string.str_settings_playback_section))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SectionShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                SettingsRow(
                    title = stringResource(R.string.str_settings_auto_fullscreen_title),
                    subtitle = stringResource(R.string.str_settings_auto_fullscreen_subtitle),
                    leadingIcon = Icons.Outlined.Fullscreen,
                    trailing = {
                        Switch(
                            checked = autoFullscreen,
                            onCheckedChange = {
                                autoFullscreen = it
                                AppSettings.autoFullscreen = it
                            }
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            SectionTitle(stringResource(R.string.str_settings_subtitle_section))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SectionShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                SettingsRow(
                    title = stringResource(R.string.str_settings_priority_title),
                    subtitle = stringResource(R.string.str_settings_priority_subtitle),
                    leadingIcon = Icons.Outlined.Subtitles,
                    trailing = {
                        Text(
                            text = subtitlePriorityLabel(context, subtitlePriority),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = { showPriorityDialog = true }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            SectionTitle(stringResource(R.string.str_settings_offline_model_section))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SectionShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                SettingsRow(
                    title = stringResource(R.string.str_settings_sherpa_model_title),
                    subtitle = stringResource(R.string.str_settings_sherpa_model_subtitle),
                    leadingIcon = Icons.Outlined.FileDownload,
                    onClick = { HostSettingsNavigator.openSherpaModels(context) }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            SectionTitle(stringResource(R.string.str_settings_cache_section))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SectionShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                SettingsRow(
                    title = stringResource(R.string.str_settings_cache_limit_title),
                    subtitle = stringResource(R.string.str_settings_cache_limit_subtitle),
                    leadingIcon = Icons.Outlined.Storage,
                    trailing = {
                        Text(
                            text = formatLimitMb(cacheLimitMb),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = { showCacheLimitDialog = true }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 54.dp)
                )
                SettingsRow(
                    title = stringResource(R.string.str_settings_cache_clear_title),
                    subtitle = stringResource(
                        R.string.str_settings_cache_usage, formatFileSize(cacheSizeBytes)
                    ),
                    leadingIcon = Icons.Outlined.DeleteSweep,
                    trailing = {
                        Text(
                            text = stringResource(R.string.str_settings_cache_clear_action),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = { showClearCacheDialog = true }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            SectionTitle(stringResource(R.string.str_settings_about_section))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SectionShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Text(
                    text = stringResource(R.string.str_settings_about_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    when (val s = updateState) {
        UpdateUiState.Idle -> Unit

        UpdateUiState.Checking -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.str_settings_check_update)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(stringResource(R.string.str_settings_checking))
                }
            },
            confirmButton = {}
        )

        UpdateUiState.Latest -> AlertDialog(
            onDismissRequest = { updateState = UpdateUiState.Idle },
            title = { Text(stringResource(R.string.str_settings_check_update)) },
            text = {
                Text(
                    stringResource(
                        R.string.str_settings_latest_version,
                        UpdateChecker.CURRENT_VERSION
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { updateState = UpdateUiState.Idle }) {
                    Text(stringResource(R.string.str_settings_got_it))
                }
            }
        )

        is UpdateUiState.Available -> {
            val notes = s.info.releaseNotes.trim()
            Dialog(
                onDismissRequest = { updateState = UpdateUiState.Idle },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .widthIn(max = 600.dp),
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(top = 20.dp, bottom = 12.dp)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.str_settings_new_version,
                                s.info.tagName
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(
                                R.string.str_settings_current_version,
                                UpdateChecker.CURRENT_VERSION
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                        if (notes.isNotBlank()) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                            )
                            Text(
                                text = notes,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .padding(horizontal = 24.dp)
                                    .heightIn(max = 420.dp)
                                    .verticalScroll(rememberScrollState())
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 16.dp, top = 16.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { updateState = UpdateUiState.Idle }) {
                                Text(stringResource(R.string.str_settings_later))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(onClick = { startDownload(s.info) }) {
                                Text(stringResource(R.string.str_settings_update_now))
                            }
                        }
                    }
                }
            }
        }

        is UpdateUiState.Downloading -> {
            val fraction = if (s.total > 0) {
                (s.downloaded.toFloat() / s.total.toFloat()).coerceIn(0f, 1f)
            } else 0f
            val percent = if (s.total > 0) (s.downloaded * 100 / s.total).toInt() else 0
            val speedMbPerSec = s.speedBytesPerSec / 1024f / 1024f
            AlertDialog(
                onDismissRequest = {},
                title = { Text(stringResource(R.string.str_settings_download_update)) },
                text = {
                    Column {
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (s.total > 0) {
                                    stringResource(
                                        R.string.str_settings_downloaded,
                                        formatMb(s.downloaded),
                                        formatMb(s.total)
                                    )
                                } else {
                                    stringResource(
                                        R.string.str_settings_downloading,
                                        formatMb(s.downloaded)
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (s.total > 0) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$percent%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                s.isPaused -> stringResource(R.string.str_settings_paused)
                                s.speedBytesPerSec > 0 -> String.format("%.2f MB/s", speedMbPerSec)
                                else -> "0.00 MB/s"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Row {
                        TextButton(onClick = { togglePause() }) {
                            Text(
                                if (s.isPaused) stringResource(R.string.str_settings_resume)
                                else stringResource(R.string.str_settings_pause)
                            )
                        }
                        TextButton(onClick = { cancelDownload() }) {
                            Text(stringResource(R.string.str_settings_cancel))
                        }
                    }
                }
            )
        }

        UpdateUiState.InstallPermissionNeeded -> AlertDialog(
            onDismissRequest = { updateState = UpdateUiState.Idle },
            title = { Text(stringResource(R.string.str_settings_install_permission_title)) },
            text = { Text(stringResource(R.string.str_settings_install_permission_message)) },
            confirmButton = {
                TextButton(onClick = {
                    updateState = UpdateUiState.Idle
                    downloader.openInstallPermissionSettings()
                }) { Text(stringResource(R.string.str_settings_go_settings)) }
            },
            dismissButton = {
                TextButton(onClick = { updateState = UpdateUiState.Idle }) {
                    Text(stringResource(R.string.str_settings_cancel))
                }
            }
        )

        is UpdateUiState.Error -> AlertDialog(
            onDismissRequest = { updateState = UpdateUiState.Idle },
            title = { Text(stringResource(R.string.str_settings_update_failed)) },
            text = { Text(s.message) },
            confirmButton = {
                TextButton(onClick = { startCheck() }) {
                    Text(stringResource(R.string.str_settings_retry))
                }
            },
            dismissButton = {
                TextButton(onClick = { updateState = UpdateUiState.Idle }) {
                    Text(stringResource(R.string.str_settings_back))
                }
            }
        )
    }

    if (showPriorityDialog) {
        AlertDialog(
            onDismissRequest = { showPriorityDialog = false },
            title = { Text(stringResource(R.string.str_settings_priority_title)) },
            text = {
                Column {
                    listOf(
                        AppSettings.SUBTITLE_PRIORITY_ONLINE to
                            stringResource(R.string.str_settings_priority_online_label),
                        AppSettings.SUBTITLE_PRIORITY_LOCAL to
                            stringResource(R.string.str_settings_priority_local_label),
                        AppSettings.SUBTITLE_PRIORITY_REALTIME to
                            stringResource(R.string.str_settings_priority_realtime_label)
                    ).forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    subtitlePriority = value
                                    AppSettings.subtitlePriority = value
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (subtitlePriority == value) "●" else "○")
                            Spacer(Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.str_settings_priority_dialog_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPriorityDialog = false }) {
                    Text(stringResource(R.string.str_settings_done))
                }
            }
        )
    }

    if (showCacheLimitDialog) {
        AlertDialog(
            onDismissRequest = { showCacheLimitDialog = false },
            title = { Text(stringResource(R.string.str_settings_cache_limit_title)) },
            text = {
                Column {
                    AppSettings.CACHE_LIMIT_OPTIONS.forEach { mb ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    cacheLimitMb = mb
                                    AppSettings.cacheLimitMb = mb
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (cacheLimitMb == mb) "●" else "○")
                            Spacer(Modifier.width(8.dp))
                            Text(formatLimitMb(mb))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.str_settings_cache_limit_dialog_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showCacheLimitDialog = false }) {
                    Text(stringResource(R.string.str_settings_done))
                }
            }
        )
    }

    if (showClearCacheDialog) {
        AlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            title = { Text(stringResource(R.string.str_settings_cache_clear_title)) },
            text = { Text(stringResource(R.string.str_settings_cache_clear_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showClearCacheDialog = false
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) { MediaCache.clearAll(context) }
                        cacheSizeBytes = withContext(Dispatchers.IO) {
                            MediaCache.totalSizeBytes(context)
                        }
                        Toast.makeText(
                            context,
                            context.getString(
                                R.string.str_settings_cache_cleared, formatFileSize(freed)
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }) {
                    Text(stringResource(R.string.str_settings_cache_clear_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheDialog = false }) {
                    Text(stringResource(R.string.str_settings_cancel))
                }
            }
        )
    }

}
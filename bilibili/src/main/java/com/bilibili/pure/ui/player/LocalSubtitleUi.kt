package com.bilibili.pure.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bilibili.pure.R
import com.bilibili.pure.data.asr.engine.AsrEngineRegistry
import com.bilibili.pure.data.local.AppSettings
import com.bilibili.pure.util.formatFileSize

/** 对话框内的一行模型选项。 */
private data class AsrOption(
    /** 模型语言（zh / en / zh_en / es …），用于「先选语言再选模型」。 */
    val lang: String,
    val engineId: String,
    val engineName: String,
    val modelId: String,
    val displayName: String,
    val sizeBytes: Long,
    val installed: Boolean,
    /** true 时未下载也可直接开始生成（生成任务内自动下载）。 */
    val autoDownload: Boolean,
    /** 离线模型：只能用于生成字幕/逐句重识别，不能用于实时字幕。 */
    val offline: Boolean,
    val downloading: Boolean,
    val downloadMessage: String?
)

/** 汇总所有已注册引擎的模型选项（生成 / 实时 / 逐句识别共用）。 */
@Composable
private fun rememberAsrOptions(): List<AsrOption> {
    val context = LocalContext.current
    val registryRevision by AsrEngineRegistry.modelsRevision.collectAsState()
    val hostDownload by AsrEngineRegistry.downloadState.collectAsState()

    val engines = remember(registryRevision) { AsrEngineRegistry.engines() }
    return remember(registryRevision, hostDownload) {
        engines.flatMap { engine ->
            engine.models().map { model ->
                val downloading = hostDownload?.engineId == engine.id &&
                    hostDownload?.modelId == model.id
                AsrOption(
                    lang = model.lang,
                    engineId = engine.id,
                    engineName = engine.displayName,
                    modelId = model.id,
                    displayName = model.displayName,
                    sizeBytes = model.sizeBytes,
                    installed = engine.isReady(context, model.id),
                    autoDownload = model.autoDownload,
                    offline = !model.streaming,
                    downloading = downloading,
                    downloadMessage = if (downloading) hostDownload?.message else null
                )
            }
        }
    }
}


/** 模型语言显示名（模型对话框的语言选择用）。 */
@Composable
private fun langLabel(lang: String): String = when (lang) {
    "zh" -> stringResource(R.string.str_subui_lang_zh)
    "en" -> "English"
    "zh_en" -> stringResource(R.string.str_subui_lang_zh_en)
    "zh_en_ja_ko_yue" -> stringResource(R.string.str_subui_lang_zh_en_ja_ko_yue)
    "es" -> "Español"
    "ja" -> "日本語"
    "ko" -> "한국어"
    "fr" -> "Français"
    "de" -> "Deutsch"
    else -> lang
}

/** 语言选择：先选语言，下面的模型列表只显示该语言的模型。 */
@Composable
private fun AsrLanguageRow(
    languages: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        languages.forEachIndexed { i, lang ->
            if (i > 0) Spacer(Modifier.width(6.dp))
            val active = lang == selected
            val shape = RoundedCornerShape(50)
            // 选中=浅色调容器；未选中=透明+描边，避免深色 surfaceVariant 在深色主题下压成一块深底
            Text(
                text = langLabel(lang),
                fontSize = 12.sp,
                color = if (active) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .clip(shape)
                    .background(
                        if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
                    )
                    .then(
                        if (active) Modifier
                        else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    )
                    .clickable { onSelect(lang) }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

/** 当前应选中的语言：优先记住的，其次当前模型的，最后第一个。 */
private fun initialPickLang(
    pool: List<AsrOption>,
    currentEngineId: String,
    currentModelId: String
): String {
    val languages = pool.map { it.lang }.filter { it.isNotBlank() }.distinct()
    val saved = AppSettings.asrPickerLang
    if (saved.isNotBlank() && saved in languages) return saved
    val current = pool.find { it.engineId == currentEngineId && it.modelId == currentModelId }?.lang
    if (current != null && current in languages) return current
    return languages.firstOrNull().orEmpty()
}

/** 模型单选列表：按引擎分组，选中项打点。 */
@Composable
private fun AsrOptionList(
    options: List<AsrOption>,
    selectedEngineId: String,
    selectedModelId: String,
    onSelect: (AsrOption) -> Unit
) {
    // 模型较多时对话框放不下：给列表一个高度上限并允许滚动，避免「看不全」
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 320.dp)
            .verticalScroll(rememberScrollState())
    ) {
        var lastEngine = ""
        options.forEach { option ->
            if (option.engineName != lastEngine) {
                lastEngine = option.engineName
                Text(
                    text = option.engineName,
                    fontSize = 11.sp,
                    color = Color(0xFFAAAAAA),
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                )
            }
            val checked = option.engineId == selectedEngineId && option.modelId == selectedModelId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(option) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (checked) "●" else "○")
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (option.offline) {
                            stringResource(R.string.str_subui_offline_suffix, option.displayName)
                        } else {
                            option.displayName
                        }
                    )
                    Text(
                        text = when {
                            option.downloading -> option.downloadMessage ?: stringResource(R.string.str_subui_downloading)
                            option.installed -> stringResource(R.string.str_subui_downloaded)
                            else -> stringResource(R.string.str_subui_need_download_fmt, formatFileSize(option.sizeBytes))
                        },
                        fontSize = 11.sp,
                        color = Color(0xFF888888)
                    )
                }
            }
        }
    }
}

/**
 * 生成离线字幕前的确认对话框：只列出**已下载**的模型（未下载的到宿主设置页下载后再选）。
 */
@Composable
fun SubtitleGenerateDialog(
    onDismiss: () -> Unit,
    onConfirm: (engineId: String, modelId: String) -> Unit,
    onOpenHostSettings: (modelId: String) -> Unit
) {
    val allOptions = rememberAsrOptions()
    val options = remember(allOptions) { allOptions.filter { it.installed } }
    if (options.isEmpty()) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.str_subui_generate_title)) },
            text = { Text(stringResource(R.string.str_subui_no_downloaded_model)) },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.str_subui_got_it)) } }
        )
        return
    }

    val languages = remember(options) {
        options.map { it.lang }.filter { it.isNotBlank() }.distinct()
    }
    var lang by remember(options) {
        mutableStateOf(initialPickLang(options, AppSettings.asrEngineId, AppSettings.asrModelName))
    }
    // 只列当前语言的模型；切换语言后自动选中该语言下的首个模型
    val langOptions = remember(options, lang) { options.filter { it.lang == lang } }
    var selectedKey by remember(options, lang) {
        val pick = langOptions.find {
            it.engineId == AppSettings.asrEngineId && it.modelId == AppSettings.asrModelName
        } ?: langOptions.first()
        mutableStateOf(pick.engineId to pick.modelId)
    }
    val selected = langOptions.find { it.engineId == selectedKey.first && it.modelId == selectedKey.second }
        ?: langOptions.first()
    val needsHostDownload = !selected.installed && !selected.autoDownload

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.str_subui_generate_title)) },
        text = {
            Column {
                Text(stringResource(R.string.str_subui_language), fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                AsrLanguageRow(
                    languages = languages,
                    selected = lang,
                    onSelect = {
                        lang = it
                        AppSettings.asrPickerLang = it
                    }
                )
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.str_subui_recognition_model), fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                AsrOptionList(
                    options = langOptions,
                    selectedEngineId = selected.engineId,
                    selectedModelId = selected.modelId,
                    onSelect = { selectedKey = it.engineId to it.modelId }
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = when {
                        selected.downloading -> selected.downloadMessage ?: stringResource(R.string.str_subui_downloading)
                        selected.installed -> stringResource(R.string.str_subui_model_ready)
                        selected.autoDownload ->
                            stringResource(
                                R.string.str_subui_auto_download_fmt,
                                formatFileSize(selected.sizeBytes)
                            )
                        else ->
                            stringResource(R.string.str_subui_model_not_downloaded)
                    },
                    fontSize = 12.sp,
                    color = Color(0xFF888888)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.str_subui_bg_hint),
                    fontSize = 12.sp,
                    color = Color(0xFF888888)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (needsHostDownload) {
                    onOpenHostSettings(selected.modelId)
                } else {
                    onConfirm(selected.engineId, selected.modelId)
                }
            }) {
                Text(
                    stringResource(
                        if (needsHostDownload) R.string.str_subui_go_download
                        else R.string.str_subui_start_generate
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.str_subui_cancel)) }
        }
    )
}

/**
 * 选择识别模型（实时字幕 / 逐句重识别共用）。只列出**已下载**的模型；
 * 未下载的到宿主设置页下载后再选。选择会被记住，下次默认用它。
 */
@Composable
fun AsrModelPickerDialog(
    title: String,
    selectedEngineId: String,
    selectedModelId: String,
    /** true 只列流式模型（实时字幕必须流式）。 */
    streamingOnly: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (engineId: String, modelId: String) -> Unit,
    onOpenHostSettings: (modelId: String) -> Unit
) {
    val allOptions = rememberAsrOptions()
    val options = remember(allOptions, streamingOnly) {
        allOptions.filter { it.installed && (!streamingOnly || !it.offline) }
    }
    if (options.isEmpty()) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = {
                Text(
                    if (streamingOnly) stringResource(R.string.str_subui_streaming_only)
                    else stringResource(R.string.str_subui_no_downloaded_model)
                )
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.str_subui_got_it)) } }
        )
        return
    }
    val languages = remember(options) {
        options.map { it.lang }.filter { it.isNotBlank() }.distinct()
    }
    var lang by remember(options) {
        mutableStateOf(initialPickLang(options, selectedEngineId, selectedModelId))
    }
    // 只列当前语言的模型；切换语言后自动选中该语言下的首个模型
    val langOptions = remember(options, lang) { options.filter { it.lang == lang } }
    var selectedKey by remember(options, lang) {
        val pick = langOptions.find {
            it.engineId == selectedEngineId && it.modelId == selectedModelId
        } ?: langOptions.first()
        mutableStateOf(pick.engineId to pick.modelId)
    }
    val selected = langOptions.find { it.engineId == selectedKey.first && it.modelId == selectedKey.second }
        ?: langOptions.first()
    val needsHostDownload = !selected.installed && !selected.autoDownload

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(stringResource(R.string.str_subui_language), fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                AsrLanguageRow(
                    languages = languages,
                    selected = lang,
                    onSelect = {
                        lang = it
                        AppSettings.asrPickerLang = it
                    }
                )
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.str_subui_recognition_model), fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                AsrOptionList(
                    options = langOptions,
                    selectedEngineId = selected.engineId,
                    selectedModelId = selected.modelId,
                    onSelect = { selectedKey = it.engineId to it.modelId }
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = when {
                        selected.downloading -> selected.downloadMessage ?: stringResource(R.string.str_subui_downloading)
                        selected.installed -> stringResource(R.string.str_subui_model_ready)
                        selected.autoDownload -> stringResource(
                            R.string.str_subui_will_auto_download_fmt,
                            formatFileSize(selected.sizeBytes)
                        )
                        else -> stringResource(R.string.str_subui_model_not_downloaded)
                    },
                    fontSize = 12.sp,
                    color = Color(0xFF888888)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (needsHostDownload) {
                    onOpenHostSettings(selected.modelId)
                } else {
                    onConfirm(selected.engineId, selected.modelId)
                }
            }) {
                Text(
                    stringResource(
                        if (needsHostDownload) R.string.str_subui_go_download
                        else R.string.str_subui_confirm
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.str_subui_cancel)) }
        }
    )
}

/** 本地字幕管理：列出当前视频的全部本地字幕，多选删除。 */
@Composable
fun LocalSubtitleManageDialog(
    items: List<LocalSubtitleItem>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onToggleAll: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.str_subui_manage_title)) },
        text = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleAll() },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = items.isNotEmpty() && selected.size == items.size,
                        onCheckedChange = { onToggleAll() }
                    )
                    Text(stringResource(R.string.str_subui_select_all_fmt, items.size), fontSize = 13.sp)
                }
                items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(item.id) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.id in selected,
                            onCheckedChange = { onToggle(item.id) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, fontSize = 13.sp)
                            Text(
                                text = stringResource(R.string.str_subui_cue_count_fmt, item.cueCount),
                                fontSize = 11.sp,
                                color = Color(0xFF888888)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDelete, enabled = selected.isNotEmpty()) {
                Text(
                    stringResource(
                        if (selected.isEmpty()) R.string.str_subui_delete
                        else R.string.str_subui_delete_count_fmt,
                        selected.size
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.str_subui_cancel)) }
        }
    )
}

/**
 * 下载在线字幕：列出当前视频的在线字幕轨（CC / AI），勾选后下载成本地「在线」轨。
 * 「已下载」只是提示，勾上再下等于按 B 站最新内容覆盖刷新。
 */
@Composable
fun OnlineSubtitleDownloadDialog(
    items: List<OnlineSubtitleItem>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onToggleAll: () -> Unit,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.str_subui_download_online_title)) },
        text = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleAll() },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = items.isNotEmpty() && selected.size == items.size,
                        onCheckedChange = { onToggleAll() }
                    )
                    Text(stringResource(R.string.str_subui_select_all_fmt, items.size), fontSize = 13.sp)
                }
                items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(item.lan) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.lan in selected,
                            onCheckedChange = { onToggle(item.lan) }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, fontSize = 13.sp)
                            if (item.downloaded) {
                                Text(
                                    text = stringResource(R.string.str_subui_downloaded),
                                    fontSize = 11.sp,
                                    color = Color(0xFF888888)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDownload, enabled = selected.isNotEmpty()) {
                Text(
                    stringResource(
                        if (selected.isEmpty()) R.string.str_subui_download
                        else R.string.str_subui_download_count_fmt,
                        selected.size
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.str_subui_cancel)) }
        }
    )
}

/** 逐句重识别进行中：进度 + 取消。 */
@Composable
fun SubtitlePatchProgressDialog(
    message: String,
    percent: Int,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.str_subui_re_recognize_title)) },
        text = {
            Column {
                Text(if (message.isEmpty()) stringResource(R.string.str_subui_recognizing) else message)
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (percent.coerceIn(0, 100)) / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.str_subui_cancel)) }
        }
    )
}

/**
 * 编辑该句：右划字幕直接进入这里，文本可手动修改后保存；
 * 「识别」按钮才会跑语音重识别（识别完成后仍回到这里，可再修改）；
 * 「合并」把这一句（文本与时间段）并进上一句或下一句 —— 内容为空时也走这里。
 * 时间微调在「字幕时间轴」页里做（跟读面板 → ⋯ → 时间轴）。
 *
 * [canRecognize] 为 false 时隐藏「识别」：导入 / 在线下载的字幕只能改文本，
 * 没有对应的识别来源（不是本地模型跑出来的）。
 */
@Composable
fun SubtitlePatchConfirmDialog(
    original: String,
    text: String,
    onTextChange: (String) -> Unit,
    onRecognize: () -> Unit,
    onMerge: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    canRecognize: Boolean = true
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.str_subui_edit_title)) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.str_subui_original),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF888888)
                )
                Text(original, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    label = { Text(stringResource(R.string.str_subui_subtitle_text_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSave) { Text(stringResource(R.string.str_subui_save)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onMerge) { Text(stringResource(R.string.str_subui_merge)) }
                if (canRecognize) {
                    TextButton(onClick = onRecognize) {
                        Text(stringResource(R.string.str_subui_recognize))
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.str_subui_cancel)) }
            }
        }
    )
}

/**
 * 选择合并方向：这一句会并入上一句（文本接在它后面、终点延到本句结尾）
 * 或并入下一句（文本接在它前面、起点提前到本句开头）。
 * 没有相邻句的那一侧置灰，用户点「取消」退回编辑对话框。
 */
@Composable
fun SubtitleMergeCueDialog(
    /** 该句是否还有文本：空句只并时间段，文案要说清它会连句子一起删掉。 */
    hasText: Boolean,
    canMergePrev: Boolean,
    canMergeNext: Boolean,
    onMergePrev: () -> Unit,
    onMergeNext: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.str_subui_merge_title)) },
        text = {
            Text(
                stringResource(
                    if (hasText) R.string.str_subui_merge_message
                    else R.string.str_subui_blank_merge_message
                )
            )
        },
        confirmButton = {
            TextButton(onClick = onMergePrev, enabled = canMergePrev) {
                Text(stringResource(R.string.str_subui_merge_prev))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onMergeNext, enabled = canMergeNext) {
                    Text(stringResource(R.string.str_subui_merge_next))
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.str_subui_cancel)) }
            }
        }
    )
}

/** 对话框里的小按钮（紧凑，避免 AlertDialog 宽度不够）。 */
@Composable
private fun ActionChip(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp)
    )
}

/** 识别进行中的悬浮进度条（播放页内显示，可取消）。 */
@Composable
fun SubtitleGenProgressChip(
    gen: SubtitleGenUi,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xE60B0B0B))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            strokeWidth = 2.dp,
            color = Color(0xFFFFC83D)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (gen.message.isEmpty()) {
                stringResource(R.string.str_subui_recognizing_percent_fmt, gen.percent)
            } else {
                gen.message
            },
            color = Color.White,
            fontSize = 12.sp
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.str_subui_cancel),
            color = Color(0xFFFFC83D),
            fontSize = 12.sp,
            modifier = Modifier.clickable(onClick = onCancel)
        )
    }
}

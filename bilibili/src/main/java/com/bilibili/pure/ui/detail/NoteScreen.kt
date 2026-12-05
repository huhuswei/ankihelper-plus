package com.bilibili.pure.ui.detail

import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.bilibili.pure.R
import com.bilibili.pure.data.model.NoteArticle
import com.bilibili.pure.data.repository.BilibiliRepository
import com.bilibili.pure.ui.common.StatChip
import com.bilibili.pure.ui.search.formatCount
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DESKTOP_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

private fun String.escapeHtml(): String = this
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")

private fun String.fixPic(): String = when {
    startsWith("//") -> "https:$this"
    startsWith("http://") -> "https:${removePrefix("http:")}"
    else -> this
}

private val BV_PATTERN = Regex("BV[0-9A-Za-z]{10}")

/** 笔记优先使用 top_video_info；专栏没有该字段时从正文里找 BV 号。 */
private fun NoteArticle.relatedVideoBvid(): String? =
    topVideoInfo?.bvid?.takeIf { it.isNotBlank() }
        ?: BV_PATTERN.find(content)?.value

private fun sanitizeNoteContent(html: String): String {
    var out = html
    out = out.replace(Regex("(?is)<script[\\s\\S]*?</script>"), "")
    out = out.replace(Regex("(?is)<style[\\s\\S]*?</style>"), "")
    // 把懒加载 data-src 提升为 src（兼容两种属性顺序），并丢弃占位 src
    out = out.replace(
        Regex("(?i)(<img[^>]*?)\\ssrc=\"[^\"]*\"([^>]*?)data-src=\"([^\"]*)\""),
        "$1 src=\"$3\"$2"
    )
    out = out.replace(
        Regex("(?i)(<img[^>]*?)data-src=\"([^\"]*)\"([^>]*?)\\ssrc=\"[^\"]*\""),
        "$1 src=\"$2\"$3"
    )
    // 去掉内联固定宽度/样式，避免提前换行
    out = out.replace(Regex("(?i)\\sstyle=\"[^\"]*\""), " ")
    out = out.replace(Regex("(?i)\\swidth=\"[^\"]*\""), " ")
    out = out.replace(Regex("(?i)\\sheight=\"[^\"]*\""), " ")
    return out
}

private class NoteJsBridge(
    private val onOpenPre: (String) -> Unit,
    private val onContentHeight: (Int) -> Unit
) {
    @JavascriptInterface
    fun openPre(text: String) {
        Handler(Looper.getMainLooper()).post { onOpenPre(text) }
    }

    /** 正文 WebView 高度自适应，由页面在加载/图片加载完成后上报。 */
    @JavascriptInterface
    fun setContentHeight(height: Int) {
        if (height <= 0) return
        Handler(Looper.getMainLooper()).post { onContentHeight(height) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteScreen(
    cvid: String,
    onBack: () -> Unit,
    onPlay: (bvid: String) -> Unit = {}
) {
    val repository = remember { BilibiliRepository() }
    val context = LocalContext.current
    var state by remember { mutableStateOf<NoteLoadState>(NoteLoadState.Loading) }
    var fullscreenPre by remember { mutableStateOf<String?>(null) }

    val bgHex = "#%06X".format(0xFFFFFF and MaterialTheme.colorScheme.surface.toArgb())
    val fgHex = "#%06X".format(0xFFFFFF and MaterialTheme.colorScheme.onSurface.toArgb())
    val bgArgb = MaterialTheme.colorScheme.surface.toArgb()

    LaunchedEffect(cvid) {
        val id = cvid.toLongOrNull()
        if (id == null || id == 0L) {
            state = NoteLoadState.Error(context.getString(R.string.str_note_invalid_id))
            return@LaunchedEffect
        }
        repository.getArticleView(id)
            .onSuccess { state = NoteLoadState.Success(it) }
            .onFailure {
                state = NoteLoadState.Error(
                    it.message ?: context.getString(R.string.str_note_load_failed)
                )
            }
    }

    BackHandler(enabled = true) { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.str_note_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.str_note_back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        when (val s = state) {
            is NoteLoadState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            is NoteLoadState.Error -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        s.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            is NoteLoadState.Success -> {
                NoteContent(
                    article = s.article,
                    modifier = Modifier.fillMaxSize().padding(padding),
                    bgHex = bgHex,
                    fgHex = fgHex,
                    bgArgb = bgArgb,
                    onPlay = onPlay,
                    onOpenPre = { fullscreenPre = it }
                )
            }
        }
    }

    fullscreenPre?.let { code ->
        Dialog(
            onDismissRequest = { fullscreenPre = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 56.dp, start = 12.dp, end = 12.dp, bottom = 12.dp),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = false
                            settings.domStorageEnabled = false
                            settings.defaultTextEncodingName = "utf-8"
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            setBackgroundColor(bgArgb)
                            webViewClient = WebViewClient()
                            val overlayHtml = buildString {
                                append("<!DOCTYPE html><html><head><meta charset='utf-8'>")
                                append("<meta name='viewport' content='width=device-width, initial-scale=1'>")
                                append("<style>html,body{margin:0;padding:0;background:$bgHex;color:$fgHex;}")
                                append("pre{white-space:pre;word-break:normal;font-family:monospace;font-size:14px;line-height:1.5;}</style>")
                                append("</head><body><pre>")
                                append(code.escapeHtml())
                                append("</pre></body></html>")
                            }
                            loadDataWithBaseURL(
                                "https://www.bilibili.com",
                                overlayHtml,
                                "text/html",
                                "utf-8",
                                null
                            )
                        }
                    },
                    update = { /* no-op */ }
                )
                IconButton(
                    onClick = { fullscreenPre = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.str_note_close),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/** 与 [DetailScreen] 保持一致的详情布局：封面、标题、作者行+播放、统计、日期、摘要、正文。 */
@Composable
private fun NoteContent(
    article: NoteArticle,
    modifier: Modifier,
    bgHex: String,
    fgHex: String,
    bgArgb: Int,
    onPlay: (String) -> Unit,
    onOpenPre: (String) -> Unit
) {
    // 笔记有 banner_url；专栏的 banner_url 为空，封面在 image_urls 里
    val banner = remember(article) {
        article.bannerUrl?.takeIf { it.isNotBlank() } ?: article.imageUrls?.firstOrNull()
    }
    val relatedBvid = remember(article) { article.relatedVideoBvid() }
    val bodyHtml = remember(article, bgHex, fgHex) {
        buildNoteBodyHtml(article.content, bgHex, fgHex)
    }
    val author = article.author
    val stats = article.stats
    val publishDate = remember(article.publishTime) {
        if (article.publishTime > 0) {
            SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                .format(Date(article.publishTime * 1000))
        } else ""
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!banner.isNullOrBlank()) {
            item {
                AsyncImage(
                    model = banner.fixPic(),
                    contentDescription = article.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentScale = ContentScale.Crop
                )
            }
        }

        item {
            SelectionContainer {
                Text(
                    text = article.title,
                    style = MaterialTheme.typography.headlineSmall
                )
            }
        }

        if (author != null || relatedBvid != null) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (author != null) {
                        AsyncImage(
                            model = author.face.fixPic(),
                            contentDescription = author.name,
                            modifier = Modifier.size(40.dp),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        SelectionContainer {
                            Text(
                                text = author.name,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (relatedBvid != null) {
                        Button(onClick = { onPlay(relatedBvid) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.str_detail_play))
                        }
                    }
                }
            }
        }

        if (stats != null && (stats.view > 0 || stats.like > 0)) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (stats.view > 0) {
                        StatChip(
                            stringResource(R.string.str_note_stat_view),
                            formatCount(stats.view.toLong())
                        )
                    }
                    if (stats.like > 0) {
                        StatChip(
                            stringResource(R.string.str_note_stat_like),
                            formatCount(stats.like.toLong())
                        )
                    }
                }
            }
        }

        if (publishDate.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.str_detail_publish_date, publishDate),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        article.summary?.takeIf { it.isNotBlank() }?.let { summary ->
            item { ExpandableSummary(summary) }
        }

        item {
            key(bgHex) {
                NoteBodyWebView(
                    html = bodyHtml,
                    bgArgb = bgArgb,
                    onOpenPre = onOpenPre
                )
            }
        }
    }
}

@Composable
private fun ExpandableSummary(text: String) {
    var expanded by remember { mutableStateOf(false) }
    var isTruncated by remember { mutableStateOf(false) }

    Column {
        SelectionContainer {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) isTruncated = it.hasVisualOverflow }
            )
        }
        if (isTruncated) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(
                    if (expanded) stringResource(R.string.str_detail_collapse)
                    else stringResource(R.string.str_detail_expand_all)
                )
            }
        }
    }
}

/** 正文 WebView：高度由页面内容决定，跟随外层 LazyColumn 一起滚动。 */
@Composable
private fun NoteBodyWebView(
    html: String,
    bgArgb: Int,
    onOpenPre: (String) -> Unit
) {
    var contentHeight by remember(html) { mutableIntStateOf(0) }

    AndroidView(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (contentHeight > 0) contentHeight.dp else 320.dp),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = false
                settings.defaultTextEncodingName = "utf-8"
                settings.setSupportZoom(false)
                settings.builtInZoomControls = false
                settings.displayZoomControls = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.userAgentString = DESKTOP_UA
                setBackgroundColor(bgArgb)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                addJavascriptInterface(
                    NoteJsBridge(
                        onOpenPre = onOpenPre,
                        onContentHeight = { contentHeight = it }
                    ),
                    "NoteApp"
                )
                webViewClient = WebViewClient()
                loadDataWithBaseURL(
                    "https://www.bilibili.com",
                    html,
                    "text/html",
                    "utf-8",
                    null
                )
            }
        },
        update = { /* html 不变，避免重复加载 */ }
    )
}

/** 只渲染正文；封面/标题/作者/统计等由 Compose 头部负责，保证与视频详情样式一致。 */
private fun buildNoteBodyHtml(content: String, bgHex: String, fgHex: String): String {
    val sb = StringBuilder()
    sb.append("<!DOCTYPE html><html><head><meta charset='utf-8'>")
    sb.append("<meta name='viewport' content='width=device-width, initial-scale=1'>")
    sb.append("<style>")
    sb.append("html, body { width:100% !important; max-width:100% !important; min-width:0 !important; margin:0 !important; padding:0 !important; overflow-x:hidden !important; background:$bgHex; color:$fgHex; }")
    sb.append("* { max-width:100% !important; min-width:0 !important; box-sizing:border-box !important; }")
    sb.append("div, p, section, article, figure, figcaption, table, ul, ol, blockquote, h1, h2, h3, h4, h5, h6, pre, code { width:auto !important; max-width:100% !important; min-width:0 !important; float:none !important; margin-left:0 !important; margin-right:0 !important; white-space:normal !important; display:block !important; }")
    sb.append("pre { white-space:pre !important; overflow-x:auto !important; }")
    sb.append("code { white-space:pre-wrap !important; word-break:break-word !important; overflow-wrap:break-word !important; }")
    sb.append("img { display:block !important; width:100% !important; max-width:100% !important; height:auto !important; }")
    sb.append("body { padding:0; font-size:16px; line-height:1.7; font-family:-apple-system,Segoe UI,Roboto,sans-serif; word-break:break-word; }")
    sb.append("a { color:#5ab0f6; }")
    sb.append("</style></head><body>")
    sb.append(sanitizeNoteContent(content))
    sb.append("<script>")
    sb.append("function reportHeight(){NoteApp.setContentHeight(Math.ceil(document.documentElement.scrollHeight));}")
    sb.append("window.addEventListener('load',reportHeight);")
    sb.append("document.querySelectorAll('img').forEach(function(img){img.addEventListener('load',reportHeight);img.addEventListener('error',reportHeight);});")
    sb.append("setTimeout(reportHeight,150);setTimeout(reportHeight,600);")
    sb.append("document.querySelectorAll('pre').forEach(function(el){el.style.cursor='pointer';el.addEventListener('click',function(e){e.stopPropagation();NoteApp.openPre(el.textContent);});});")
    sb.append("</script>")
    sb.append("</body></html>")
    return sb.toString()
}

private sealed class NoteLoadState {
    object Loading : NoteLoadState()
    data class Success(val article: NoteArticle) : NoteLoadState()
    data class Error(val message: String) : NoteLoadState()
}

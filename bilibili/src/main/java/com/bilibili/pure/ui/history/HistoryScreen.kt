package com.bilibili.pure.ui.history

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.bilibili.pure.R
import com.bilibili.pure.data.model.HistoryItem
import com.bilibili.pure.ui.common.DismissSelectionCard
import android.content.Context
import android.widget.Toast
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** B站历史记录里没有 bvid 的内容类型；oid 就是可打开的内容 id（笔记/专栏均为 cvid）。 */
private const val BUSINESS_NOTE = "note"
private const val BUSINESS_ARTICLE = "article"

/**
 * 历史条目点击路由：笔记走笔记页，视频走详情页，其余不支持的类型给出提示。
 * 不能把空 bvid 传给 [com.bilibili.pure.ui.navigation.Routes.detail]，那里会抛异常。
 */
private fun openHistoryItem(
    context: Context,
    item: HistoryItem,
    onVideoClick: (bvid: String) -> Unit,
    onNoteClick: (cvid: String) -> Unit
) {
    when {
        (item.business == BUSINESS_NOTE || item.business == BUSINESS_ARTICLE) && item.aid > 0L ->
            onNoteClick(item.aid.toString())
        item.bvid.isNotBlank() -> onVideoClick(item.bvid)
        else -> Toast.makeText(
            context,
            R.string.str_hist_unsupported_type,
            Toast.LENGTH_SHORT
        ).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onVideoClick: (bvid: String) -> Unit,
    onNoteClick: (cvid: String) -> Unit = {},
    viewModel: HistoryViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.loadHistory()
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val totalItems = listState.layoutInfo.totalItemsCount
            lastVisible >= totalItems - 3 && totalItems > 0 && uiState.hasMore && !uiState.isLoadingMore
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) viewModel.loadMore()
    }

    val displayItems by remember {
        derivedStateOf {
            if (uiState.searchQuery.isBlank()) uiState.items
            else uiState.searchResults
        }
    }

    val scope = rememberCoroutineScope()
    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 2 && displayItems.isNotEmpty() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.str_hist_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.str_hist_back))
                }
            }
        )

        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = { viewModel.setSearchQuery(it) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            placeholder = { Text(stringResource(R.string.str_hist_search_hint)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.setSearchQuery("") }) {
                        Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.str_hist_clear))
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            shape = RoundedCornerShape(24.dp)
        )

        when {
            uiState.isLoading && uiState.items.isEmpty() && uiState.searchQuery.isBlank() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            uiState.error != null && uiState.items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.str_hist_load_failed, uiState.error ?: ""))
                }
            }
            uiState.items.isEmpty() && uiState.searchQuery.isBlank() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.str_hist_empty))
                }
            }
            uiState.isSearchLoading && displayItems.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.str_hist_searching))
                    }
                }
            }
            uiState.searchQuery.isNotBlank() && displayItems.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.str_hist_no_match))
                }
            }
            else -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            displayItems,
                            key = { "${it.business.orEmpty()}|${it.bvid}|${it.aid}|${it.viewAt}" }
                        ) { item ->
                            HistoryCard(
                                item = item,
                                onClick = { openHistoryItem(context, item, onVideoClick, onNoteClick) }
                            )
                        }
                        if (uiState.isLoadingMore) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                    }

                    if (showScrollToTop) {
                        FloatingActionButton(
                            onClick = { scope.launch { listState.scrollToItem(0) } },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(16.dp),
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource(R.string.str_hist_back_to_top))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(
    item: HistoryItem,
    onClick: () -> Unit
) {
    val imageUrl = when {
        (item.pic ?: "").startsWith("//") -> "https:${item.pic}"
        (item.pic ?: "").startsWith("http://") -> "https:${item.pic?.removePrefix("http:")}"
        else -> item.pic ?: ""
    }

    val dateFormat = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
    val viewTime = remember(item.viewAt) { dateFormat.format(Date(item.viewAt * 1000)) }

    val pDuration = item.page?.duration?.takeIf { it > 0 }
    val effectiveDuration = pDuration ?: item.duration

    val progressFraction = if (effectiveDuration > 0) {
        (item.progress.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
    } else 0f

    // 笔记/专栏/直播等非视频条目没有播放进度，只显示业务类型
    val isVideo = item.business.isNullOrEmpty() || item.business == "archive"
    val typeLabel = when (item.business) {
        "note" -> stringResource(R.string.str_hist_type_note)
        "article" -> stringResource(R.string.str_hist_type_article)
        "live" -> stringResource(R.string.str_hist_type_live)
        "pgc" -> stringResource(R.string.str_hist_type_pgc)
        "cheese" -> stringResource(R.string.str_hist_type_cheese)
        else -> null
    }

    DismissSelectionCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(modifier = Modifier.padding(8.dp)) {
            AsyncImage(
                model = imageUrl,
                contentDescription = item.title,
                modifier = Modifier
                    .size(width = 140.dp, height = 88.dp),
                contentScale = ContentScale.Crop
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                SelectionContainer {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                SelectionContainer {
                    Text(
                        text = item.owner.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (typeLabel != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = typeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (item.videos > 1) {
                    val pageNum = item.page?.page ?: 1
                    val pageLabel = if (item.page?.part.isNullOrEmpty()) "P$pageNum" else "P$pageNum ${item.page?.part}"
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = pageLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isVideo) {
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    if (item.videos > 1 && pDuration != null) {
                        Text(
                            text = "${formatDuration(item.progress)} / ${formatDuration(pDuration)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "${formatDuration(item.progress)} / ${formatDuration(item.duration)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = viewTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatDuration(seconds: Long): String {
    val min = seconds / 60
    val sec = seconds % 60
    return "%d:%02d".format(min, sec)
}

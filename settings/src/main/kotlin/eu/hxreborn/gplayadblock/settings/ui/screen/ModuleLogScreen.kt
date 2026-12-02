@file:Suppress("ktlint:standard:function-naming")

package eu.hxreborn.gplayadblock.settings.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VerticalAlignBottom
import androidx.compose.material.icons.outlined.VerticalAlignTop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.hxreborn.gplayadblock.settings.R
import eu.hxreborn.gplayadblock.settings.log.LogEntry
import eu.hxreborn.gplayadblock.settings.log.ModuleLogState
import eu.hxreborn.gplayadblock.settings.ui.component.DetailScaffold
import kotlinx.coroutines.launch

private val levelFilters =
    listOf(
        'V' to R.string.log_filter_all,
        'W' to R.string.log_filter_warnings,
        'E' to R.string.log_filter_errors,
    )

private const val LEVEL_ORDER = "VDIWEF"
private const val ALL_LEVELS = 'V'
private const val VERBOSE_LEVEL_ALPHA = 0.5f
private val StripeWidth = 3.dp
private val HangingIndent = 12.sp

private fun rank(level: Char): Int = LEVEL_ORDER.indexOf(level).coerceAtLeast(0)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ModuleLogScreen(
    state: ModuleLogState,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var minLevel by rememberSaveable { mutableStateOf(ALL_LEVELS) }
    var wrap by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        // Poll while the screen is open so new lines appear without reopening the app.
        while (true) {
            onRefresh()
            kotlinx.coroutines.delay(3_000)
        }
    }
    val visible =
        remember(state.entries, query, minLevel) {
            val floor = rank(minLevel)
            state.entries.filter { entry ->
                rank(entry.level) >= floor &&
                    (query.isBlank() || entry.body.contains(query, ignoreCase = true))
            }
        }
    val context = LocalContext.current
    val copyLabel = stringResource(R.string.log_copy)
    val refreshLabel = stringResource(R.string.log_refresh)
    DetailScaffold(
        title = stringResource(R.string.module_log_title),
        onBack = onBack,
        actions = {
            IconToggleButton(
                checked = wrap,
                onCheckedChange = { wrap = it },
                shapes = IconButtonDefaults.toggleableShapes(),
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.WrapText,
                    contentDescription = stringResource(R.string.log_wrap),
                )
            }
            LevelMenu(minLevel) { minLevel = it }
            IconButton(
                shapes = IconButtonDefaults.shapes(),
                enabled = visible.isNotEmpty(),
                onClick = {
                    val text = visible.joinToString("\n") { it.raw() }
                    context.copyToClipboard("GPlay Adblock module log", text)
                },
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = copyLabel)
            }
            IconButton(onClick = onRefresh, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Outlined.Refresh, contentDescription = refreshLabel)
            }
            IconButton(onClick = onClear, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    Icons.Outlined.DeleteSweep,
                    contentDescription = stringResource(R.string.log_clear),
                )
            }
        },
    ) { contentPadding ->
        Column(Modifier.padding(contentPadding)) {
            LogSearchField(query = query, onQueryChange = { query = it })
            Text(
                text = stringResource(R.string.log_line_count, visible.size, state.entries.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier =
                    Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            ) {
                LogContent(
                    state = state,
                    visible = visible,
                    wrap = wrap,
                    onClearFilters = {
                        query = ""
                        minLevel = ALL_LEVELS
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    val clearLabel = stringResource(R.string.log_clear_search)
    SearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = {},
                expanded = false,
                onExpandedChange = {},
                placeholder = { Text(stringResource(R.string.log_search)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon =
                    if (query.isEmpty()) {
                        null
                    } else {
                        { ClearButton(clearLabel) { onQueryChange("") } }
                    },
            )
        },
        expanded = false,
        onExpandedChange = {},
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {}
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClearButton(
    label: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes()) {
        Icon(Icons.Outlined.Close, contentDescription = label)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LogContent(
    state: ModuleLogState,
    visible: List<LogEntry>,
    wrap: Boolean,
    onClearFilters: () -> Unit,
) {
    when {
        state.loading && state.entries.isEmpty() -> {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                LoadingIndicator()
            }
        }

        state.denied -> {
            Message(stringResource(R.string.log_root_denied))
        }

        state.entries.isEmpty() -> {
            Message(stringResource(R.string.log_empty))
        }

        visible.isEmpty() -> {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.Start) {
                Message(stringResource(R.string.log_filter_empty))
                TextButton(shapes = ButtonDefaults.shapes(), onClick = onClearFilters) {
                    Text(stringResource(R.string.log_clear_filters))
                }
            }
        }

        else -> {
            LogList(visible = visible, wrap = wrap)
        }
    }
}

@Composable
private fun LogList(
    visible: List<LogEntry>,
    wrap: Boolean,
) {
    val listState = rememberLazyListState()
    val expanded = remember { mutableStateSetOf<LogEntry>() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val showJump by remember {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    var followTail by remember { mutableStateOf(true) }
    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress) followTail = !listState.canScrollForward
    }
    LaunchedEffect(visible.size) {
        if (followTail && visible.isNotEmpty()) listState.scrollToItem(visible.lastIndex)
    }
    val consoleStyle =
        MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp)
    val bodyStyle =
        remember(wrap, consoleStyle) {
            if (wrap) {
                consoleStyle.copy(textIndent = TextIndent(restLine = HangingIndent))
            } else {
                consoleStyle
            }
        }
    val bottomPadding = if (showJump) 64.dp else 12.dp
    Box(Modifier.fillMaxWidth()) {
        SelectionContainer {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(top = 12.dp, bottom = bottomPadding),
            ) {
                items(visible) { entry ->
                    EntryRow(
                        entry = entry,
                        open = wrap || entry in expanded,
                        bodyStyle = bodyStyle,
                        onToggle = { if (!expanded.remove(entry)) expanded.add(entry) },
                        onCopy = { context.copyToClipboard("GPlay Adblock log line", entry.raw()) },
                    )
                }
            }
        }
        JumpButtons(
            visible = showJump,
            onTop = { scope.launch { listState.scrollToItem(0) } },
            onBottom = { scope.launch { listState.scrollToItem(visible.lastIndex) } },
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}

@Composable
private fun JumpButtons(
    visible: Boolean,
    onTop: () -> Unit,
    onBottom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val topLabel = stringResource(R.string.log_jump_top)
    val bottomLabel = stringResource(R.string.log_jump_bottom)
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter =
            fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec()),
        exit =
            fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                scaleOut(MaterialTheme.motionScheme.fastSpatialSpec()),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallFloatingActionButton(onClick = onTop) {
                Icon(Icons.Outlined.VerticalAlignTop, contentDescription = topLabel)
            }
            SmallFloatingActionButton(onClick = onBottom) {
                Icon(Icons.Outlined.VerticalAlignBottom, contentDescription = bottomLabel)
            }
        }
    }
}

private fun Context.copyToClipboard(
    label: String,
    text: String,
) {
    getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText(label, text))
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LevelMenu(
    minLevel: Char,
    onSelect: (Char) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, shapes = IconButtonDefaults.shapes()) {
            Icon(
                Icons.Outlined.FilterList,
                contentDescription = stringResource(R.string.log_filter_level),
                tint =
                    if (minLevel == ALL_LEVELS) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            levelFilters.forEachIndexed { index, (level, label) ->
                SelectableDropdownMenuItem(
                    selected = level == minLevel,
                    onClick = {
                        onSelect(level)
                        open = false
                    },
                    text = { Text(stringResource(label)) },
                    shapes = MenuDefaults.itemShape(index, levelFilters.size),
                    selectedLeadingIcon = {
                        Icon(
                            Icons.Outlined.Check,
                            contentDescription = null,
                            modifier = Modifier.size(MenuDefaults.LeadingIconSize),
                        )
                    },
                )
            }
        }
    }
}

private fun LogEntry.raw(): String = "$time $pid $level $body".trim()

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(
    entry: LogEntry,
    open: Boolean,
    bodyStyle: TextStyle,
    onToggle: () -> Unit,
    onCopy: () -> Unit,
) {
    val accent = levelColor(entry.level)
    val outline = MaterialTheme.colorScheme.outline
    val onSurface = MaterialTheme.colorScheme.onSurface
    val stripe = with(LocalDensity.current) { StripeWidth.toPx() }
    val line =
        remember(entry, accent, outline, onSurface) {
            buildAnnotatedString {
                val levelStyle = SpanStyle(color = accent, fontWeight = FontWeight.Bold)
                withStyle(levelStyle) { append(entry.level) }
                append(' ')
                if (entry.time.isNotEmpty()) {
                    withStyle(SpanStyle(color = outline)) { append(entry.time) }
                    append("  ")
                }
                withStyle(SpanStyle(color = onSurface)) { append(entry.body) }
            }
        }
    Text(
        line,
        style = bodyStyle,
        softWrap = open,
        maxLines = if (open) Int.MAX_VALUE else 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onToggle, onLongClick = onCopy)
                .drawBehind { drawRect(accent, size = Size(stripe, size.height)) }
                .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
    )
}

@Composable
private fun levelColor(level: Char): Color =
    when (level) {
        'E', 'F' -> MaterialTheme.colorScheme.error
        'W' -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outline.copy(alpha = VERBOSE_LEVEL_ALPHA)
    }

@Composable
private fun Message(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

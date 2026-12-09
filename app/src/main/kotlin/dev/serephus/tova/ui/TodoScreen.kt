package dev.serephus.tova.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.serephus.tova.BuildConfig
import dev.serephus.tova.R
import dev.serephus.tova.data.TaskStore
import dev.serephus.tova.model.BlockEdge
import dev.serephus.tova.model.DropTarget
import dev.serephus.tova.model.Item
import dev.serephus.tova.model.VisibleItem
import dev.serephus.tova.model.blockEdges
import dev.serephus.tova.model.descendantIds
import dev.serephus.tova.model.findItem
import dev.serephus.tova.model.flattenBottomToTop
import dev.serephus.tova.model.taskProgress
import dev.serephus.tova.ui.theme.LocalTovaColors
import dev.serephus.tova.ui.theme.TovaTheme

private const val MAX_INDENT_DEPTH = 8
private const val INDENT_WIDTH_DP = 18

@Composable
fun TodoApp() {
    val context = LocalContext.current
    val state = remember { TodoState(TaskStore(context)) }
    TodoScreen(state)
}

@Composable
fun TodoScreen(state: TodoState) {
    var draft by rememberSaveable { mutableStateOf("") }
    var pendingScrollId by rememberSaveable { mutableStateOf<String?>(null) }
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<Set<String>?>(null) }
    var drag by remember { mutableStateOf<DragUiState?>(null) }
    var infoDialog by remember { mutableStateOf<InfoDialog?>(null) }

    val visible = remember(state.items, state.collapsed) {
        state.items.flattenBottomToTop(state.collapsed)
    }
    val blockEdgesByItem = remember(visible) { visible.blockEdges() }
    val listState = rememberLazyListState()
    val rowBounds = remember { mutableMapOf<String, Rect>() }
    val focusManager = LocalFocusManager.current
    val composerFocus = remember { FocusRequester() }
    val haptics = LocalHapticFeedback.current
    val selectedItem = state.selectedItem
    val renamingItem = renamingId?.let { state.items.findItem(it) }
    val colors = MaterialTheme.colorScheme
    val headerColor = LocalTovaColors.current.headerBackground
    val rowSurface = if (state.sectionMode) {
        colors.surfaceContainerHigh
    } else {
        colors.surfaceContainer
    }

    val cancelRename: () -> Unit = {
        renamingId = null
        draft = ""
        focusManager.clearFocus()
    }

    LaunchedEffect(renamingId) {
        if (renamingId != null) {
            composerFocus.requestFocus()
        }
    }

    LaunchedEffect(renamingId, state.items) {
        val id = renamingId ?: return@LaunchedEffect
        if (state.items.findItem(id) == null) {
            cancelRename()
        }
    }

    LaunchedEffect(pendingScrollId, visible) {
        val id = pendingScrollId ?: return@LaunchedEffect
        val index = visible.indexOfFirst { it.item.id == id }
        if (index >= 0) {
            listState.animateScrollToItem(index)
            pendingScrollId = null
        }
    }

    BackHandler(enabled = state.sectionMode || state.selectedId != null || renamingId != null) {
        drag = null
        when {
            renamingId != null -> cancelRename()
            state.sectionMode -> state.exitSectionMode()
            else -> state.clearSelection()
        }
    }

    val computeTarget: (Offset, String) -> DropTarget? = { pointer, draggedId ->
        val dragged = state.items.findItem(draggedId)
        val forbidden = if (dragged == null) {
            setOf(draggedId)
        } else {
            dragged.descendantIds() + draggedId
        }
        val hovered = visible.firstOrNull { entry ->
            val bounds = rowBounds[entry.item.id] ?: return@firstOrNull false
            bounds.height > 0f && pointer.y >= bounds.top && pointer.y <= bounds.bottom
        }

        if (hovered == null || hovered.item.id in forbidden) {
            null
        } else {
            val bounds = rowBounds.getValue(hovered.item.id)
            val fraction = (pointer.y - bounds.top) / bounds.height
            when {
                hovered.item is Item.Group && fraction in 0.3f..0.7f ->
                    DropTarget.Into(hovered.item.id)

                // Root items are displayed bottom-up, so screen "above" maps
                // to later in data. Group children are displayed top-down.
                hovered.depth == 0 ->
                    if (fraction < 0.5f) {
                        DropTarget.After(hovered.item.id)
                    } else {
                        DropTarget.Before(hovered.item.id)
                    }

                fraction < 0.5f -> DropTarget.Before(hovered.item.id)
                else -> DropTarget.After(hovered.item.id)
            }
        }
    }

    val onDragStart: (String, Offset) -> Unit = { id, pointer ->
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        drag = DragUiState(id, computeTarget(pointer, id))
    }
    val onDragMove: (Offset) -> Unit = { pointer ->
        val current = drag
        if (current != null) {
            val target = computeTarget(pointer, current.itemId)
            if (target != current.target) {
                drag = current.copy(target = target)
            }
        }
    }
    val onDragEnd: () -> Unit = {
        val current = drag
        drag = null
        if (current?.target != null) {
            state.moveItem(current.itemId, current.target)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    val onDragCancel: () -> Unit = { drag = null }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.background,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            TopBar(
                title = if (state.sectionMode) {
                    if (state.sectionSelection.isEmpty()) {
                        stringResource(R.string.select_items)
                    } else {
                        pluralStringResource(
                            R.plurals.selected_count,
                            state.sectionSelection.size,
                            state.sectionSelection.size,
                        )
                    }
                } else {
                    stringResource(R.string.app_title)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .statusBarsPadding(),
            ) {
                if (state.sectionMode) {
                    val enabled = state.sectionSelection.isNotEmpty()
                    TopBarAction(
                        icon = Icons.Default.Check,
                        contentDescription = stringResource(R.string.complete),
                        enabled = enabled,
                        tint = colors.primary,
                        onClick = { state.batchSetDone(true) },
                    )
                    TopBarAction(
                        icon = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.mark_todo),
                        enabled = enabled,
                        onClick = { state.batchSetDone(false) },
                    )
                    TopBarAction(
                        icon = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.delete),
                        enabled = enabled,
                        tint = colors.error,
                        onClick = { pendingDelete = state.sectionSelection },
                    )
                    TopBarAction(
                        icon = Icons.Default.Close,
                        contentDescription = stringResource(R.string.exit_selection_mode),
                        onClick = state::exitSectionMode,
                    )
                } else {
                    if (selectedItem != null) {
                        if (selectedItem is Item.Task) {
                            TopBarPainterAction(
                                painter = painterResource(R.drawable.ic_folder),
                                contentDescription = stringResource(R.string.convert_to_group),
                                onClick = { state.convertToGroup(selectedItem.id) },
                            )
                        }
                        TopBarAction(
                            icon = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.rename),
                            onClick = {
                                renamingId = selectedItem.id
                                draft = selectedItem.title
                            },
                        )
                        TopBarAction(
                            icon = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.delete),
                            tint = colors.error,
                            onClick = { pendingDelete = setOf(selectedItem.id) },
                        )
                    }
                    OverflowMenu(onEntry = { infoDialog = it })
                }
            }

            if (visible.isEmpty()) {
                EmptyState(Modifier.weight(1f))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    reverseLayout = true,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 8.dp,
                    ),
                ) {
                    items(visible, key = { it.item.id }) { entry ->
                        val item = entry.item
                        val edge = blockEdgesByItem[item.id] ?: BlockEdge(isTop = true, isBottom = true)
                        val rowShape = when {
                            edge.isTop && edge.isBottom -> RoundedCornerShape(12.dp)
                            edge.isTop -> RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
                            edge.isBottom -> RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)
                            else -> RoundedCornerShape(0.dp)
                        }
                        val rowColor = nestedSurfaceColor(
                            base = rowSurface,
                            bright = colors.surfaceBright,
                            depth = entry.depth,
                        )

                        DisposableEffect(item.id) {
                            onDispose { rowBounds.remove(item.id) }
                        }

                        ItemRow(
                            item = item,
                            depth = entry.depth,
                            sectionMode = state.sectionMode,
                            surfaceColor = rowColor,
                            shape = rowShape,
                            isSelected = if (state.sectionMode) {
                                item.id in state.sectionSelection
                            } else {
                                item.id == state.selectedId
                            },
                            expanded = item is Item.Group && state.isExpanded(item.id),
                            dragging = drag?.itemId == item.id,
                            dropTarget = drag?.target,
                            onTap = {
                                if (renamingId != null) {
                                    cancelRename()
                                }
                                if (state.sectionMode) {
                                    state.toggleSectionSelection(item.id)
                                } else {
                                    state.select(item.id)
                                    if (item is Item.Group) {
                                        state.toggleGroup(item.id)
                                    }
                                }
                            },
                            onLongPress = {
                                if (!state.sectionMode) {
                                    cancelRename()
                                    focusManager.clearFocus()
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    state.enterSectionMode(item.id)
                                }
                            },
                            onToggleFold = {
                                if (item is Item.Group) {
                                    state.toggleGroup(item.id)
                                }
                            },
                            onSetTaskDone = { done -> state.setTaskDone(item.id, done) },
                            onDragStart = onDragStart,
                            onDragMove = onDragMove,
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragCancel,
                            modifier = Modifier
                                .animateItem()
                                .padding(top = if (edge.isTop) 6.dp else 0.dp)
                                .onGloballyPositioned {
                                    rowBounds[item.id] = it.boundsInRoot()
                                },
                        )
                    }
                }
            }

            if (state.sectionMode) {
                Spacer(Modifier.navigationBarsPadding())
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    Column {
                        val editingItem = renamingItem
                        if (editingItem != null) {
                            RenameChip(
                                title = editingItem.title,
                                onCancel = cancelRename,
                            )
                        } else if (draft.isNotBlank()) {
                            selectedItem?.let { item ->
                                AddTargetChip(
                                    item = item,
                                    onClear = state::clearSelection,
                                )
                            }
                        }
                        AddTaskBar(
                            value = draft,
                            editing = editingItem != null,
                            focusRequester = composerFocus,
                            onValueChange = { draft = it },
                            onSubmit = {
                                val editId = renamingId
                                if (editId != null) {
                                    if (draft.isNotBlank()) {
                                        state.rename(editId, draft)
                                        cancelRename()
                                    }
                                } else if (draft.isNotBlank()) {
                                    state.addTask(draft)?.let { id ->
                                        pendingScrollId = id
                                        draft = ""
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { ids ->
        DeleteDialog(
            count = ids.size,
            onDismiss = { pendingDelete = null },
            onConfirm = {
                if (renamingId != null) {
                    cancelRename()
                }
                state.deleteItems(ids)
                pendingDelete = null
            },
        )
    }

    infoDialog?.let { dialog ->
        AlertDialog(
            onDismissRequest = { infoDialog = null },
            containerColor = colors.surfaceContainerHigh,
            title = {
                Text(
                    text = stringResource(dialog.title),
                    style = MaterialTheme.typography.titleMedium,
                )
            },
            text = {
                Column {
                    Text(
                        text = stringResource(dialog.message),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (dialog.title == R.string.about) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(
                                R.string.version_label,
                                BuildConfig.VERSION_NAME,
                                BuildConfig.VERSION_CODE,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { infoDialog = null }) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }
}

private data class DragUiState(
    val itemId: String,
    val target: DropTarget?,
)

private fun nestedSurfaceColor(
    base: Color,
    bright: Color,
    depth: Int,
): Color = lerp(
    base,
    bright,
    (depth.coerceAtLeast(0) * 0.08f).coerceAtMost(0.55f),
)

private data class InfoDialog(
    @param:StringRes val title: Int,
    @param:StringRes val message: Int,
)

@Composable
private fun TopBar(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
private fun TopBarAction(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean = true,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    TopBarActionContent(enabled, tint, onClick) { color ->
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(21.dp),
            tint = color,
        )
    }
}

@Composable
private fun TopBarPainterAction(
    painter: Painter,
    contentDescription: String,
    enabled: Boolean = true,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    TopBarActionContent(enabled, tint, onClick) { color ->
        Icon(
            painter = painter,
            contentDescription = contentDescription,
            modifier = Modifier.size(21.dp),
            tint = color,
        )
    }
}

@Composable
private fun TopBarActionContent(
    enabled: Boolean,
    tint: Color?,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val color = tint ?: MaterialTheme.colorScheme.onSurfaceVariant
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(40.dp),
    ) {
        icon(if (enabled) color else color.copy(alpha = 0.35f))
    }
}

@Composable
private fun OverflowMenu(onEntry: (InfoDialog) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.more_options),
                modifier = Modifier.size(21.dp),
                tint = colors.onSurfaceVariant,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.settings)) },
                onClick = {
                    expanded = false
                    onEntry(InfoDialog(R.string.settings, R.string.settings_message))
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.about)) },
                onClick = {
                    expanded = false
                    onEntry(InfoDialog(R.string.about, R.string.about_message))
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.license)) },
                onClick = {
                    expanded = false
                    onEntry(InfoDialog(R.string.license, R.string.license_message))
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ItemRow(
    item: Item,
    depth: Int,
    sectionMode: Boolean,
    surfaceColor: Color,
    shape: Shape,
    isSelected: Boolean,
    expanded: Boolean,
    dragging: Boolean,
    dropTarget: DropTarget?,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onToggleFold: () -> Unit,
    onSetTaskDone: (Boolean) -> Unit,
    onDragStart: (String, Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val indent = 4 + depth.coerceAtMost(MAX_INDENT_DEPTH) * INDENT_WIDTH_DP
    val dropBefore = dropTarget == DropTarget.Before(item.id)
    val dropAfter = dropTarget == DropTarget.After(item.id)
    val dropInto = (dropTarget as? DropTarget.Into)?.groupId == item.id
    // Root rows are laid out bottom-up, so their before/after indicator flips.
    val lineAtTop = if (depth == 0) dropAfter else dropBefore
    val lineAtBottom = if (depth == 0) dropBefore else dropAfter

    if (item is Item.Task && !sectionMode) {
        SwipeTaskRow(
            done = item.done,
            onSetDone = onSetTaskDone,
            shape = shape,
            modifier = modifier,
        ) {
            RowContent(
                item = item,
                indent = indent,
                sectionMode = sectionMode,
                surfaceColor = surfaceColor,
                shape = shape,
                isSelected = isSelected,
                expanded = expanded,
                dragging = dragging,
                dropInto = dropInto,
                onTap = onTap,
                onLongPress = onLongPress,
                onToggleFold = onToggleFold,
                onSetTaskDone = onSetTaskDone,
                onDragStart = onDragStart,
                onDragMove = onDragMove,
                onDragEnd = onDragEnd,
                onDragCancel = onDragCancel,
            )
        }
    } else {
        Box(modifier = modifier) {
            RowContent(
                item = item,
                indent = indent,
                sectionMode = sectionMode,
                surfaceColor = surfaceColor,
                shape = shape,
                isSelected = isSelected,
                expanded = expanded,
                dragging = dragging,
                dropInto = dropInto,
                onTap = onTap,
                onLongPress = onLongPress,
                onToggleFold = onToggleFold,
                onSetTaskDone = onSetTaskDone,
                onDragStart = onDragStart,
                onDragMove = onDragMove,
                onDragEnd = onDragEnd,
                onDragCancel = onDragCancel,
            )
            if (lineAtTop) {
                DropLine(
                    modifier = Modifier.align(Alignment.TopStart),
                    indentDp = indent,
                )
            }
            if (lineAtBottom) {
                DropLine(
                    modifier = Modifier.align(Alignment.BottomStart),
                    indentDp = indent,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowContent(
    item: Item,
    indent: Int,
    sectionMode: Boolean,
    surfaceColor: Color,
    shape: Shape,
    isSelected: Boolean,
    expanded: Boolean,
    dragging: Boolean,
    dropInto: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onToggleFold: () -> Unit,
    onSetTaskDone: (Boolean) -> Unit,
    onDragStart: (String, Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val group = item as? Item.Group
    val groupProgress = group?.children?.taskProgress()
    val isDone = if (group == null) {
        item.done
    } else {
        groupProgress?.let { it.total > 0 && it.done == it.total } == true
    }
    val base = surfaceColor
    val selectedBackground = lerp(base, colors.primary, 0.18f)
    val background = when {
        dropInto -> lerp(selectedBackground, colors.primary, 0.24f)
        isSelected -> selectedBackground
        else -> base
    }
    val stateText = stringResource(if (isDone) R.string.task_done else R.string.task_open)
    val completeLabel = stringResource(R.string.complete)
    val todoLabel = stringResource(R.string.mark_todo)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (dragging) 0.35f else 1f)
            .clip(shape)
            .background(background, shape)
            .then(
                if (dropInto) {
                    Modifier.border(1.5.dp, colors.primary, shape)
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress,
            )
            .semantics {
                selected = isSelected
                stateDescription = stateText
                if (item is Item.Task) {
                    customActions = listOf(
                        CustomAccessibilityAction(completeLabel) {
                            onSetTaskDone(true)
                            true
                        },
                        CustomAccessibilityAction(todoLabel) {
                            onSetTaskDone(false)
                            true
                        },
                    )
                }
            }
            .padding(start = indent.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(22.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (group != null) {
                GroupIcon(done = isDone)
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = item.title,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 2.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (group != null) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (isDone) colors.onSurfaceVariant else colors.onSurface,
            textDecoration = if (isDone) TextDecoration.LineThrough else null,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        if (group != null) {
            val progress = groupProgress!!
            Text(
                text = if (progress.total == 0) {
                    stringResource(R.string.empty_group)
                } else {
                    "${progress.done}/${progress.total}"
                },
                modifier = Modifier.padding(start = 4.dp, end = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = if (isDone) colors.primary else colors.onSurfaceVariant,
            )
            if (group.children.isNotEmpty()) {
                val rotation by animateFloatAsState(
                    targetValue = if (expanded) 0f else -90f,
                    animationSpec = tween(durationMillis = 180),
                    label = "chevron",
                )
                IconButton(
                    onClick = onToggleFold,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(
                            if (expanded) R.string.collapse_group else R.string.expand_group,
                        ),
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(rotation),
                        tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
            }
        }

        if (sectionMode) {
            DragHandle(
                itemId = item.id,
                onDragStart = onDragStart,
                onDragMove = onDragMove,
                onDragEnd = onDragEnd,
                onDragCancel = onDragCancel,
            )
        }
    }
}

@Composable
private fun GroupIcon(done: Boolean) {
    Icon(
        painter = painterResource(R.drawable.ic_folder),
        contentDescription = stringResource(R.string.group),
        modifier = Modifier
            .offset(x = 2.dp)
            .size(20.dp),
        tint = if (done) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeTaskRow(
    done: Boolean,
    onSetDone: (Boolean) -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val doneState = rememberUpdatedState(done)
    val setDoneState = rememberUpdatedState(onSetDone)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            val targetDone = when (value) {
                SwipeToDismissBoxValue.StartToEnd -> true
                SwipeToDismissBoxValue.EndToStart -> false
                SwipeToDismissBoxValue.Settled -> null
            }
            if (targetDone != null && doneState.value != targetDone) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                setDoneState.value(targetDone)
            }
            // This is a swipe action, not a dismissal: always return the row.
            false
        },
        positionalThreshold = { distance -> distance * 0.28f },
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = true,
        backgroundContent = { SwipeActionBackground(dismissState.dismissDirection, shape) },
    ) {
        content()
    }
}

@Composable
private fun SwipeActionBackground(
    direction: SwipeToDismissBoxValue,
    shape: Shape,
) {
    val colors = MaterialTheme.colorScheme
    val toComplete = direction == SwipeToDismissBoxValue.StartToEnd
    val toTodo = direction == SwipeToDismissBoxValue.EndToStart
    val background = when {
        toComplete -> colors.primary
        toTodo -> colors.tertiary
        else -> Color.Transparent
    }
    val contentColor = if (toComplete) colors.onPrimary else colors.onTertiary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(background),
    ) {
        if (toComplete || toTodo) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp),
                horizontalArrangement = if (toComplete) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (toComplete) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = contentColor,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.complete),
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.mark_todo),
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = contentColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun DragHandle(
    itemId: String,
    onDragStart: (String, Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val handlePosition = remember { mutableStateOf(Offset.Zero) }
    val currentStart by rememberUpdatedState(onDragStart)
    val currentMove by rememberUpdatedState(onDragMove)
    val currentEnd by rememberUpdatedState(onDragEnd)
    val currentCancel by rememberUpdatedState(onDragCancel)

    Box(
        modifier = Modifier
            .size(30.dp)
            .onGloballyPositioned { handlePosition.value = it.positionInRoot() }
            .pointerInput(itemId) {
                detectDragGestures(
                    onDragStart = { offset ->
                        currentStart(itemId, handlePosition.value + offset)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        currentMove(handlePosition.value + change.position)
                    },
                    onDragEnd = { currentEnd() },
                    onDragCancel = { currentCancel() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_drag_handle),
            contentDescription = stringResource(R.string.move_item),
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        )
    }
}

@Composable
private fun DropLine(
    modifier: Modifier,
    indentDp: Int,
) {
    Box(
        modifier = modifier
            .padding(start = indentDp.dp, end = 8.dp)
            .fillMaxWidth()
            .height(2.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
    )
}

@Composable
private fun AddTargetChip(
    item: Item,
    onClear: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_folder),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.primary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (item is Item.Task) {
                    stringResource(R.string.making_group, item.title)
                } else {
                    stringResource(R.string.adding_to, item.title)
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(
                onClick = onClear,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.clear_selection),
                    modifier = Modifier.size(16.dp),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RenameChip(
    title: String,
    onCancel: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.primary,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.renaming, title),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(
                onClick = onCancel,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cancel),
                    modifier = Modifier.size(16.dp),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AddTaskBar(
    value: String,
    editing: Boolean,
    focusRequester: FocusRequester,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val enabled = value.isNotBlank()
    val placeholder = stringResource(if (editing) R.string.rename else R.string.add_task)
    val actionIcon = if (editing) Icons.Default.Check else Icons.Default.Add
    val actionDescription = stringResource(
        if (editing) R.string.rename else R.string.add_task_action,
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 10.dp)
                    .focusRequester(focusRequester),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (enabled) onSubmit() }),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                        innerTextField()
                    }
                },
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (enabled) colors.primary else colors.surfaceContainerHighest)
                    .clickable(
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onSubmit,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = actionIcon,
                    contentDescription = actionDescription,
                    modifier = Modifier.size(20.dp),
                    tint = if (enabled) colors.onPrimary else colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(colors.primary.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                tint = colors.primary,
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.empty_message),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun DeleteDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = stringResource(R.string.delete_selection_title),
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Text(
                text = pluralStringResource(
                    R.plurals.delete_selection_message,
                    count,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun TodoScreenPreview() {
    val state = remember {
        TodoState(
            initialItems = listOf(
                Item.Group(
                    id = "1",
                    title = "Plan the week",
                    children = listOf(
                        Item.Task(id = "1.1", title = "Pick the Everforest palette", done = true),
                        Item.Group(
                            id = "1.2",
                            title = "Build the app",
                            children = listOf(
                                Item.Task(id = "1.2.1", title = "Groups and tasks"),
                                Item.Task(id = "1.2.2", title = "Swipe actions"),
                            ),
                        ),
                    ),
                ),
                Item.Task(id = "2", title = "Take a walk outside"),
            ),
        )
    }

    TovaTheme {
        TodoScreen(state)
    }
}

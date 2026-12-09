package team.bjtuss.bjtuselfservice.screen

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import team.bjtuss.bjtuselfservice.RouteManager
import team.bjtuss.bjtuselfservice.repository.SpaceLayoutRepository
import kotlin.math.abs
import kotlin.math.hypot

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SpaceScreen(
    navController: NavController,
    onEditModeChanged: (Boolean) -> Unit = {},
) {
    val stored by SpaceLayoutRepository.getLayout()
        .collectAsState(initial = SpaceLayoutRepository.cachedLayout())
    val exitCancelExecutes by SpaceLayoutRepository.getExitCancelExecutes()
        .collectAsState(initial = true)
    var slots by remember { mutableStateOf(stored.slots) }
    val entries = slots.filterNotNull()
    var editing by remember { mutableStateOf(false) }
    var showActionBar by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val columns = maxOf(1, (LocalConfiguration.current.screenWidthDp - 20) / 164)

    LaunchedEffect(stored, editing) {
        if (!editing) slots = stored.slots
    }
    LaunchedEffect(editing) {
        onEditModeChanged(editing)
        if (editing) {
            // Let the bottom navigation finish leaving before the replacement bar appears.
            delay(240)
            showActionBar = true
        } else {
            showActionBar = false
        }
    }
    DisposableEffect(Unit) {
        onDispose { onEditModeChanged(false) }
    }

    var showCreateFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renamingFolderId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingFolderId by remember { mutableStateOf<String?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    var draggedRootId by remember { mutableStateOf<String?>(null) }
    var pendingFolderId by remember { mutableStateOf<String?>(null) }
    var lastPointer by remember { mutableStateOf(Offset.Zero) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var dragGrabOffset by remember { mutableStateOf(Offset.Zero) }
    var dragCardWidthPx by remember { mutableStateOf(0f) }
    val folderBounds = remember { mutableStateMapOf<String, Rect>() }
    val itemBounds = remember { mutableStateMapOf<String, Rect>() }

    var exitArmed by remember { mutableStateOf(false) }
    var exitTimer by remember { mutableStateOf<Job?>(null) }
    val exitColor by animateColorAsState(
        targetValue = if (exitArmed) Color(0xFFD32F2F) else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(350),
        label = "exit-color",
    )

    fun persist(layoutSlots: List<SpaceEntry?>) {
        scope.launch { SpaceLayoutRepository.saveLayout(SpaceLayout(layoutSlots)) }
    }

    fun finishEdit() {
        exitTimer?.cancel()
        exitArmed = false
        editing = false
        persist(slots)
    }

    fun cancelExitIntent(): Boolean {
        val wasArmed = exitArmed
        if (wasArmed) {
            exitTimer?.cancel()
            exitArmed = false
        }
        return wasArmed
    }

    fun runAfterExitIntent(action: () -> Unit) {
        val wasArmed = cancelExitIntent()
        if (!wasArmed || exitCancelExecutes) action()
    }

    fun moveAppToFolder(appId: String, folderId: String) {
        slots = slots.map { entry ->
            when (entry) {
                is SpaceEntry.App -> if (entry.id == appId) null else entry
                is SpaceEntry.Folder -> entry.copy(appIds = entry.appIds.filterNot { it == appId })
                null -> null
            }
        }.map { entry ->
            if (entry is SpaceEntry.Folder && entry.id == folderId) {
                entry.copy(appIds = entry.appIds + appId)
            } else entry
        }
        persist(slots)
    }

    fun finishRootDrag() {
        val sourceId = draggedRootId
        val folderId = sourceId?.let { id ->
            folderBounds.entries.firstOrNull { (folderId, rect) ->
                folderId != id && rect.contains(lastPointer)
            }?.key
        }
        if (sourceId != null && folderId != null) {
            moveAppToFolder(sourceId, folderId)
        } else {
            persist(slots)
        }
        draggedRootId = null
        pendingFolderId = null
        dragGrabOffset = Offset.Zero
        dragCardWidthPx = 0f
    }

    val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->
        val working = slots.toMutableList()
        while (working.size <= maxOf(from.index, to.index)) working += null
        val source = working.getOrNull(from.index) ?: return@rememberReorderableLazyGridState
        val target = working.getOrNull(to.index)
        if (source is SpaceEntry.App && target is SpaceEntry.Folder) {
            pendingFolderId = target.id
            // Folders are drop targets, not slots: never move the folder itself.
            return@rememberReorderableLazyGridState
        }
        pendingFolderId = null
        if (from.index == to.index) return@rememberReorderableLazyGridState
        if (target == null) {
            working[to.index] = source
            working[from.index] = null
        } else {
            val horizontalNeighbor = from.offset.y == to.offset.y &&
                abs(from.index - to.index) == 1
            val verticalNeighbor = from.offset.x == to.offset.x &&
                abs(from.index - to.index) == columns
            if (horizontalNeighbor || verticalNeighbor) {
                val moved = working[from.index]
                working[from.index] = working[to.index]
                working[to.index] = moved
            } else {
                working.add(to.index, working.removeAt(from.index))
            }
        }
        slots = working.dropLastWhile { it == null }
    }

    fun createFolder() {
        val name = newFolderName.trim()
        if (name.isEmpty()) return
        val folder = SpaceEntry.Folder(
            id = "folder_" + System.currentTimeMillis(),
            name = name,
            appIds = emptyList(),
        )
        val empty = slots.indexOfFirst { it == null }
        slots = if (empty >= 0) {
            slots.toMutableList().apply { this[empty] = folder }
        } else {
            slots + folder
        }
        persist(slots)
        newFolderName = ""
        showCreateFolder = false
    }

    fun deleteFolder(folderId: String) {
        val index = slots.indexOfFirst { it?.id == folderId }
        val folder = slots.getOrNull(index) as? SpaceEntry.Folder ?: return
        val working = slots.toMutableList()
        working[index] = null
        folder.appIds.filterNotNull().forEach { appId ->
            val empty = working.indexOfFirst { it == null }
            if (empty >= 0) working[empty] = SpaceEntry.App(appId)
            else working += SpaceEntry.App(appId)
        }
        slots = working.dropLastWhile { it == null }
        persist(slots)
        deletingFolderId = null
    }

    val displaySlots = remember(slots, editing, columns) {
        if (editing) slots + List(columns) { null } else slots.dropLastWhile { it == null }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.boundsInRoot().topLeft }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.firstOrNull()?.let { change ->
                            lastPointer = rootOrigin + change.position
                        }
                    }
                }
            },
    ) {
        LazyVerticalGrid(
            modifier = Modifier.fillMaxSize(),
            state = gridState,
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = if (editing) 126.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(displaySlots, key = { index, entry -> entry?.id ?: "empty-$index" }) { index, entry ->
                if (entry == null) {
                    ReorderableItem(reorderState, key = "empty-$index") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(118.dp)
                            .then(
                                if (editing) {
                                    Modifier.border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(24.dp),
                                    )
                                } else Modifier
                            ),
                    )
                    }
                } else {
                ReorderableItem(
                    reorderState,
                    key = entry.id,
                    enabled = entry !is SpaceEntry.Folder,
                ) { isDragging ->
                    val jiggleTransition = rememberInfiniteTransition(label = "jiggle-" + entry.id)
                    val jiggle by jiggleTransition.animateFloat(
                        initialValue = -1.1f,
                        targetValue = 1.1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(180, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse,
                            initialStartOffset = StartOffset((entry.id.hashCode() % 180).let { if (it < 0) -it else it }),
                        ),
                        label = "jiggle-angle-" + entry.id,
                    )
                    val itemScale by animateFloatAsState(
                        targetValue = when {
                            isDragging -> 1f
                            editing -> 0.92f
                            else -> 1f
                        },
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "space-card-scale",
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { itemBounds[entry.id] = it.boundsInRoot() }
                            .graphicsLayer {
                                scaleX = itemScale
                                scaleY = itemScale
                                rotationZ = if (editing && !isDragging) jiggle else 0f
                                alpha = if (isDragging) 0f else 1f
                            }
                            .longPressDraggableHandle(
                                onDragStarted = {
                                    exitArmed = false
                                    editing = true
                                    draggedRootId = entry.id
                                    pendingFolderId = null
                                    val rect = itemBounds[entry.id]
                                    dragCardWidthPx = rect?.width ?: 0f
                                    dragGrabOffset = rect?.let { lastPointer - it.topLeft }
                                        ?: Offset(80.dp.value, 60.dp.value)
                                },
                                onDragStopped = { finishRootDrag() },
                            )
                            .then(
                                if (!editing) {
                                    Modifier.clickable {
                                        when (entry) {
                                            is SpaceEntry.App -> SpaceCatalog.app(entry.id)?.let {
                                                navController.navigate(it.route)
                                            }
                                            is SpaceEntry.Folder -> navController.navigate(
                                                "SpaceFolder/" + Uri.encode(entry.id)
                                            )
                                        }
                                    }
                                } else Modifier
                            ),
                    ) {
                        when (entry) {
                            is SpaceEntry.App -> SpaceCatalog.app(entry.id)?.let { SpaceCard(it) }
                            is SpaceEntry.Folder -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { folderBounds[entry.id] = it.boundsInRoot() },
                                ) {
                                    val isHovered = pendingFolderId == entry.id ||
                                        folderBounds[entry.id]?.contains(lastPointer) == true
                                    FolderCard(entry, isHovered)
                                    if (editing) {
                                        FolderEditorMenu(
                                            onRename = {
                                                renamingFolderId = entry.id
                                                renameText = entry.name
                                            },
                                            onDelete = { deletingFolderId = entry.id },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }
        }

        val draggedEntry = draggedRootId?.let { id -> slots.filterNotNull().firstOrNull { it.id == id } }
        if (editing && draggedEntry != null && lastPointer != Offset.Zero) {
            val pointer = lastPointer - rootOrigin
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            (pointer.x - dragGrabOffset.x).roundToInt(),
                            (pointer.y - dragGrabOffset.y).roundToInt(),
                        )
                    }
                    .width(
                        if (dragCardWidthPx > 0) {
                            with(LocalDensity.current) { dragCardWidthPx.toDp() }
                        } else 174.dp
                    )
                    .zIndex(20f),
            ) {
                when (draggedEntry) {
                    is SpaceEntry.App -> SpaceCatalog.app(draggedEntry.id)?.let { SpaceCard(it) }
                    is SpaceEntry.Folder -> FolderCard(draggedEntry, false)
                }
            }
        }

        AnimatedVisibility(
            visible = showActionBar,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp),
            enter = fadeIn(animationSpec = tween(180)) +
                scaleIn(
                    initialScale = 0.92f,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                ),
            exit = fadeOut(animationSpec = tween(140)) +
                scaleOut(
                    targetScale = 0.92f,
                    animationSpec = tween(160, easing = FastOutSlowInEasing),
                ),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                SquareAction("新建", Icons.Default.CreateNewFolder) {
                    runAfterExitIntent {
                        newFolderName = ""
                        showCreateFolder = true
                    }
                }
                SquareAction("重置", Icons.Default.RestartAlt) {
                    runAfterExitIntent { showResetConfirm = true }
                }
                SquareAction(
                    label = if (exitArmed) "确认退出" else "退出",
                    icon = Icons.Default.Close,
                    containerColor = exitColor,
                ) {
                    if (exitArmed) {
                        finishEdit()
                    } else {
                        cancelExitIntent()
                        exitArmed = true
                        exitTimer = scope.launch {
                            delay(3000)
                            exitArmed = false
                        }
                    }
                }
            }
        }
    }

    if (showCreateFolder) {
        AlertDialog(
            onDismissRequest = { showCreateFolder = false },
            title = { Text("新建文件夹") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("文件夹名称") },
                    singleLine = true,
                )
            },
            confirmButton = { TextButton(onClick = { createFolder() }) { Text("创建") } },
            dismissButton = { TextButton(onClick = { showCreateFolder = false }) { Text("取消") } },
        )
    }

    if (renamingFolderId != null) {
        AlertDialog(
            onDismissRequest = { renamingFolderId = null },
            title = { Text("重命名文件夹") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("文件夹名称") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = renamingFolderId ?: return@TextButton
                    val name = renameText.trim()
                    if (name.isNotEmpty()) {
                        slots = slots.map {
                            if (it is SpaceEntry.Folder && it.id == id) it.copy(name = name) else it
                        }
                        persist(slots)
                    }
                    renamingFolderId = null
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renamingFolderId = null }) { Text("取消") } },
        )
    }

    if (deletingFolderId != null) {
        AlertDialog(
            onDismissRequest = { deletingFolderId = null },
            title = { Text("删除文件夹") },
            text = { Text("文件夹内的应用会回到应用列表，不会删除应用。") },
            confirmButton = {
                TextButton(onClick = { deletingFolderId?.let { deleteFolder(it) } }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { deletingFolderId = null }) { Text("取消") } },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("重置布局") },
            text = { Text("恢复默认应用顺序，并清空所有自定义文件夹。") },
            confirmButton = {
                TextButton(onClick = {
                    slots = SpaceLayoutRepository.defaultLayout().slots
                    persist(slots)
                    showResetConfirm = false
                }) { Text("重置") }
            },
            dismissButton = { TextButton(onClick = { showResetConfirm = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun SquareAction(
    label: String,
    icon: ImageVector,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(containerColor)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun FolderEditorMenu(onRename: () -> Unit, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "文件夹更多操作")
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = {
                expanded = false
                confirmDelete = false
            },
        ) {
            DropdownMenuItem(
                text = { Text("重命名") },
                onClick = {
                    expanded = false
                    onRename()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        if (confirmDelete) "确认删除?" else "删除",
                        color = Color(0xFFD32F2F),
                    )
                },
                onClick = {
                    if (confirmDelete) {
                        expanded = false
                        onDelete()
                    } else {
                        confirmDelete = true
                    }
                },
            )
        }
    }
}

@Composable
internal fun SpaceCard(app: SpaceApp, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Card(
        modifier = modifier.fillMaxWidth().then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(app.icon, app.title)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    app.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    app.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FolderCard(folder: SpaceEntry.Folder, highlighted: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (highlighted) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(Icons.Default.Folder, folder.name)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    folder.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val names = folder.appIds.mapNotNull { appId -> appId?.let { SpaceCatalog.app(it)?.shortName } }
                val intro = names.take(4).joinToString("·") + if (names.size > 4) "…" else ""
                Text(
                    intro.ifBlank { "空文件夹" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AppIcon(icon: ImageVector, contentDescription: String) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(26.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SpaceFolderScreen(folderId: String, navController: NavController) {
    val layout by SpaceLayoutRepository.getLayout()
        .collectAsState(initial = SpaceLayoutRepository.cachedLayout())
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    val folder = layout.entries.filterIsInstance<SpaceEntry.Folder>()
        .firstOrNull { it.id == folderId }

    var folderApps by remember(folderId) { mutableStateOf(folder?.appIds.orEmpty()) }
    LaunchedEffect(folder?.appIds) {
        folderApps = folder?.appIds.orEmpty()
    }

    val folderColumns = maxOf(1, (LocalConfiguration.current.screenWidthDp - 20) / 164)
    val displayApps = remember(folderApps, editing, folderColumns) {
        if (editing) folderApps + List(folderColumns) { null } else folderApps
    }
    val gridState = rememberLazyGridState()
    val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->
        val working = folderApps.toMutableList()
        while (working.size <= maxOf(from.index, to.index)) working += null
        val source = working.getOrNull(from.index) ?: return@rememberReorderableLazyGridState
        val target = working.getOrNull(to.index)
        if (from.index == to.index) return@rememberReorderableLazyGridState
        if (target == null) {
            working[to.index] = source
            working[from.index] = null
        } else {
            val horizontalNeighbor = from.offset.y == to.offset.y &&
                abs(from.index - to.index) == 1
            val verticalNeighbor = from.offset.x == to.offset.x &&
                abs(from.index - to.index) == folderColumns
            if (horizontalNeighbor || verticalNeighbor) {
                val moved = working[from.index]
                working[from.index] = working[to.index]
                working[to.index] = moved
            } else {
                working.add(to.index, working.removeAt(from.index))
            }
        }
        folderApps = working.dropLastWhile { it == null }
    }

    fun saveOrder(extraRootAppId: String? = null) {
        var newSlots = layout.slots.map { entry ->
            if (entry is SpaceEntry.Folder && entry.id == folderId) {
                entry.copy(appIds = folderApps.dropLastWhile { it == null })
            } else entry
        }
        if (extraRootAppId != null) {
            val empty = newSlots.indexOfFirst { it == null }
            newSlots = if (empty >= 0) {
                newSlots.toMutableList().apply { this[empty] = SpaceEntry.App(extraRootAppId) }
            } else {
                newSlots + SpaceEntry.App(extraRootAppId)
            }
        }
        val savedSlots = newSlots
        scope.launch { SpaceLayoutRepository.saveLayout(SpaceLayout(savedSlots)) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(folder?.name ?: "文件夹", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (folder != null) {
                        TextButton(onClick = { editing = !editing }) {
                            Text(if (editing) "完成" else "管理")
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (folder == null) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("文件夹不存在，可能已被删除")
            }
        } else {
            LazyVerticalGrid(
                modifier = Modifier.fillMaxSize().padding(padding),
                state = gridState,
                columns = GridCells.Fixed(folderColumns),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(displayApps, key = { index, appId -> appId ?: "empty-$index" }) { index, appId ->
                    if (appId == null) {
                        ReorderableItem(reorderState, key = "empty-$index") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(118.dp)
                                .then(
                                    if (editing) {
                                        Modifier.border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(24.dp),
                                        )
                                    } else Modifier
                                ),
                        )
                        }
                    } else {
                    SpaceCatalog.app(appId)?.let { app ->
                        ReorderableItem(reorderState, key = appId) { isDragging ->
                            val scale by animateFloatAsState(
                                targetValue = if (isDragging) 1f else 1f,
                                animationSpec = tween(180, easing = FastOutSlowInEasing),
                                label = "folder-reorder-scale",
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = if (isDragging) 0.9f else 1f
                                    }
                                    .longPressDraggableHandle(
                                        onDragStarted = {},
                                        onDragStopped = { saveOrder() },
                                    ),
                            ) {
                                SpaceCard(app) { navController.navigate(app.route) }
                                if (editing) {
                                    TextButton(
                                        onClick = {
                                            folderApps = folderApps.filterNot { it == appId }
                                            saveOrder(extraRootAppId = appId)
                                        },
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                                    ) { Text("移出") }
                                }
                            }
                        }
                    }
                }
                }
                if (folderApps.filterNotNull().isEmpty()) {
                    item {
                        Text(
                            "这个文件夹还是空的，回应用页长按卡片拖进来。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}

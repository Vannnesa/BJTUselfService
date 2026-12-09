package team.bjtuss.bjtuselfservice.screen

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import team.bjtuss.bjtuselfservice.RouteManager
import team.bjtuss.bjtuselfservice.repository.SpaceLayoutRepository
import kotlin.math.hypot

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SpaceScreen(
    navController: NavController,
    onEditModeChanged: (Boolean) -> Unit = {},
) {
    val stored by SpaceLayoutRepository.getLayout()
        .collectAsState(initial = SpaceLayoutRepository.defaultLayout())
    val exitCancelExecutes by SpaceLayoutRepository.getExitCancelExecutes()
        .collectAsState(initial = true)
    var entries by remember { mutableStateOf(stored.entries) }
    var editing by remember { mutableStateOf(false) }
    var showActionBar by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(stored, editing) {
        if (!editing) entries = stored.entries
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

    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragPosition by remember { mutableStateOf(Offset.Zero) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var hoveredId by remember { mutableStateOf<String?>(null) }
    val itemBounds = remember { mutableStateMapOf<String, Rect>() }

    var exitArmed by remember { mutableStateOf(false) }
    var exitTimer by remember { mutableStateOf<Job?>(null) }
    val exitColor by animateColorAsState(
        targetValue = if (exitArmed) Color(0xFFD32F2F) else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(350),
        label = "exit-color",
    )

    fun persist(layoutEntries: List<SpaceEntry>) {
        scope.launch { SpaceLayoutRepository.saveLayout(SpaceLayout(layoutEntries)) }
    }

    fun finishEdit() {
        exitTimer?.cancel()
        exitArmed = false
        editing = false
        persist(entries)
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

    fun findTarget(position: Offset, excluding: String): String? {
        itemBounds.entries.firstOrNull { (id, rect) -> id != excluding && rect.contains(position) }?.key?.let { return it }
        return itemBounds.entries
            .filter { it.key != excluding }
            .minByOrNull { (_, rect) -> hypot(rect.center.x - position.x, rect.center.y - position.y) }
            ?.takeIf { (_, rect) -> hypot(rect.center.x - position.x, rect.center.y - position.y) < 150f }
            ?.key
    }

    fun moveAppToFolder(appId: String, folderId: String) {
        entries = entries.mapNotNull { entry ->
            when (entry) {
                is SpaceEntry.App -> if (entry.id == appId) null else entry
                is SpaceEntry.Folder -> entry.copy(appIds = entry.appIds.filterNot { it == appId })
            }
        }.map { entry ->
            if (entry is SpaceEntry.Folder && entry.id == folderId) {
                entry.copy(appIds = entry.appIds + appId)
            } else entry
        }
        persist(entries)
    }

    fun drop() {
        val sourceId = draggedId ?: return
        val targetId = hoveredId
        if (targetId == null || targetId == sourceId) return
        val source = entries.firstOrNull { it.id == sourceId } ?: return
        val target = entries.firstOrNull { it.id == targetId } ?: return
        if (source is SpaceEntry.App && target is SpaceEntry.Folder) {
            moveAppToFolder(source.id, target.id)
            return
        }
        val from = entries.indexOfFirst { it.id == sourceId }
        val to = entries.indexOfFirst { it.id == targetId }
        if (from < 0 || to < 0) return
        val mutable = entries.toMutableList()
        mutable.removeAt(from)
        mutable.add(to, source)
        entries = mutable
        persist(entries)
    }

    fun createFolder() {
        val name = newFolderName.trim()
        if (name.isEmpty()) return
        entries = entries + SpaceEntry.Folder(
            id = "folder_" + System.currentTimeMillis(),
            name = name,
            appIds = emptyList(),
        )
        persist(entries)
        newFolderName = ""
        showCreateFolder = false
    }

    fun deleteFolder(folderId: String) {
        val index = entries.indexOfFirst { it.id == folderId }
        val folder = entries.getOrNull(index) as? SpaceEntry.Folder ?: return
        entries = buildList {
            addAll(entries.take(index))
            folder.appIds.forEach { add(SpaceEntry.App(it)) }
            addAll(entries.drop(index + 1))
        }
        persist(entries)
        deletingFolderId = null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            modifier = Modifier.fillMaxSize(),
            columns = GridCells.Adaptive(152.dp),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = if (editing) 126.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(entries, key = { it.id }) { entry ->
                val bounds = itemBounds[entry.id]
                val isDragging = draggedId == entry.id
                val isHovered = hoveredId == entry.id
                val itemScale by animateFloatAsState(
                    targetValue = when {
                        isDragging -> 1.06f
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
                            if (isDragging) {
                                translationX = dragOffset.x
                                translationY = dragOffset.y
                                alpha = 0.9f
                            }
                        }
                        .pointerInput(editing, entry.id) {
                            if (!editing) return@pointerInput
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    draggedId = entry.id
                                    dragOffset = Offset.Zero
                                    val rect = itemBounds[entry.id]
                                    dragPosition = rect?.let { Offset(it.left + offset.x, it.top + offset.y) }
                                        ?: Offset.Zero
                                    hoveredId = findTarget(dragPosition, entry.id)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount
                                    dragPosition += amount
                                    hoveredId = findTarget(dragPosition, entry.id)
                                },
                                onDragEnd = {
                                    drop()
                                    draggedId = null
                                    dragOffset = Offset.Zero
                                    hoveredId = null
                                },
                                onDragCancel = {
                                    draggedId = null
                                    dragOffset = Offset.Zero
                                    hoveredId = null
                                },
                            )
                        }
                        .then(
                            if (!editing) {
                                Modifier.combinedClickable(
                                    onClick = {
                                        when (entry) {
                                            is SpaceEntry.App -> SpaceCatalog.app(entry.id)?.let {
                                                navController.navigate(it.route)
                                            }
                                            is SpaceEntry.Folder -> navController.navigate(
                                                "SpaceFolder/" + Uri.encode(entry.id)
                                            )
                                        }
                                    },
                                    onLongClick = {
                                        exitArmed = false
                                        editing = true
                                    },
                                )
                            } else Modifier
                        )
                ) {
                    when (entry) {
                        is SpaceEntry.App -> SpaceCatalog.app(entry.id)?.let { SpaceCard(it) }
                        is SpaceEntry.Folder -> {
                            Box(modifier = Modifier.fillMaxWidth()) {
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
                        entries = entries.map {
                            if (it is SpaceEntry.Folder && it.id == id) it.copy(name = name) else it
                        }
                        persist(entries)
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
                    entries = SpaceLayoutRepository.defaultLayout().entries
                    persist(entries)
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
                val names = folder.appIds.mapNotNull { SpaceCatalog.app(it)?.shortName }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpaceFolderScreen(folderId: String, navController: NavController) {
    val layout by SpaceLayoutRepository.getLayout()
        .collectAsState(initial = SpaceLayoutRepository.defaultLayout())
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var dragPosition by remember { mutableStateOf(Offset.Zero) }
    var hoveredId by remember { mutableStateOf<String?>(null) }
    val itemBounds = remember { mutableStateMapOf<String, Rect>() }
    val folder = layout.entries.filterIsInstance<SpaceEntry.Folder>()
        .firstOrNull { it.id == folderId }

    fun findTarget(position: Offset, excluding: String): String? {
        itemBounds.entries.firstOrNull { (id, rect) -> id != excluding && rect.contains(position) }?.key?.let { return it }
        return itemBounds.entries
            .filter { it.key != excluding }
            .minByOrNull { (_, rect) -> hypot(rect.center.x - position.x, rect.center.y - position.y) }
            ?.takeIf { (_, rect) -> hypot(rect.center.x - position.x, rect.center.y - position.y) < 150f }
            ?.key
    }

    fun reorderFolder(sourceId: String, targetId: String) {
        val currentFolder = folder ?: return
        val from = currentFolder.appIds.indexOf(sourceId)
        val to = currentFolder.appIds.indexOf(targetId)
        if (from < 0 || to < 0) return
        val newOrder = currentFolder.appIds.toMutableList()
        val item = newOrder.removeAt(from)
        newOrder.add(to.coerceIn(0, newOrder.size), item)
        val newEntries = layout.entries.map { entry ->
            if (entry is SpaceEntry.Folder && entry.id == folderId) {
                entry.copy(appIds = newOrder)
            } else entry
        }
        scope.launch { SpaceLayoutRepository.saveLayout(SpaceLayout(newEntries)) }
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
                columns = GridCells.Adaptive(152.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(folder.appIds, key = { it }) { appId ->
                    SpaceCatalog.app(appId)?.let { app ->
                        val isDragging = draggedId == appId
                        val isHovered = hoveredId == appId
                        val cardScale by animateFloatAsState(
                            targetValue = when {
                                isDragging -> 1.06f
                                isHovered -> 1.03f
                                else -> 1f
                            },
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                            label = "folder-card-scale",
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { itemBounds[appId] = it.boundsInRoot() }
                                .graphicsLayer {
                                    scaleX = cardScale
                                    scaleY = cardScale
                                    if (isDragging) {
                                        translationX = dragOffset.x
                                        translationY = dragOffset.y
                                        alpha = 0.9f
                                    }
                                }
                                .pointerInput(appId) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { offset ->
                                            draggedId = appId
                                            dragOffset = Offset.Zero
                                            val rect = itemBounds[appId]
                                            dragPosition = rect?.let { Offset(it.left + offset.x, it.top + offset.y) }
                                                ?: Offset.Zero
                                            hoveredId = findTarget(dragPosition, appId)
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount
                                            dragPosition += amount
                                            hoveredId = findTarget(dragPosition, appId)
                                        },
                                        onDragEnd = {
                                            hoveredId?.let { targetId -> reorderFolder(appId, targetId) }
                                            draggedId = null
                                            dragOffset = Offset.Zero
                                            hoveredId = null
                                        },
                                        onDragCancel = {
                                            draggedId = null
                                            dragOffset = Offset.Zero
                                            hoveredId = null
                                        },
                                    )
                                },
                        ) {
                            SpaceCard(app) { navController.navigate(app.route) }
                            if (editing) {
                                TextButton(
                                    onClick = {
                                        val newEntries = layout.entries.map { entry ->
                                            if (entry is SpaceEntry.Folder && entry.id == folderId) {
                                                entry.copy(appIds = entry.appIds.filterNot { it == appId })
                                            } else entry
                                        } + SpaceEntry.App(appId)
                                        scope.launch {
                                            SpaceLayoutRepository.saveLayout(SpaceLayout(newEntries))
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                                ) { Text("移出") }
                            }
                        }
                    }
                }
                if (folder.appIds.isEmpty()) {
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

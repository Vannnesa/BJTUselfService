package team.bjtuss.bjtuselfservice.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import team.bjtuss.bjtuselfservice.repository.SpaceLayoutRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpaceLayoutEditorScreen(navController: NavController) {
    val stored by SpaceLayoutRepository.getLayout()
        .collectAsState(initial = SpaceLayoutRepository.defaultLayout())
    var entries by remember { mutableStateOf(stored.entries) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(stored) { entries = stored.entries }

    var showCreateFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renamingFolderId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingFolderId by remember { mutableStateOf<String?>(null) }
    var movingAppId by remember { mutableStateOf<String?>(null) }
    var managingFolderId by remember { mutableStateOf<String?>(null) }

    val draggingId = remember { mutableStateOf<String?>(null) }
    val dragPosition = remember { mutableStateOf(Offset.Zero) }
    val hoveredFolderId = remember { mutableStateOf<String?>(null) }
    val folderBounds = remember { mutableMapOf<String, Rect>() }
    val dragOrigins = remember { mutableMapOf<String, LayoutCoordinates>() }

    fun appName(id: String): String = SpaceCatalog.app(id)?.title ?: id

    fun moveAppToFolder(appId: String, folderId: String?) {
        entries = entries.mapNotNull { entry ->
            when (entry) {
                is SpaceEntry.App -> if (entry.id == appId) null else entry
                is SpaceEntry.Folder -> entry.copy(appIds = entry.appIds.filterNot { it == appId })
            }
        }.let { cleaned ->
            if (folderId == null) {
                cleaned + SpaceEntry.App(appId)
            } else {
                cleaned.map { entry ->
                    if (entry is SpaceEntry.Folder && entry.id == folderId) {
                        entry.copy(appIds = entry.appIds + appId)
                    } else entry
                }
            }
        }
    }

    fun removeFromFolder(folderId: String, appId: String) {
        entries = entries.map { entry ->
            if (entry is SpaceEntry.Folder && entry.id == folderId) {
                entry.copy(appIds = entry.appIds.filterNot { it == appId })
            } else entry
        } + SpaceEntry.App(appId)
    }

    fun moveEntry(index: Int, delta: Int) {
        val target = index + delta
        if (target !in entries.indices) return
        val mutable = entries.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        entries = mutable
    }

    fun createFolder() {
        val name = newFolderName.trim()
        if (name.isEmpty()) return
        entries = entries + SpaceEntry.Folder(
            id = "folder_" + System.currentTimeMillis(),
            name = name,
            appIds = emptyList(),
        )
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
        deletingFolderId = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("编辑应用布局", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            scope.launch {
                                SpaceLayoutRepository.saveLayout(SpaceLayout(entries))
                                navController.popBackStack()
                            }
                        }
                    ) { Text("保存") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("长按应用左侧的手柄，拖到文件夹卡片上即可移入。", style = MaterialTheme.typography.bodySmall)
                        Text("也可以用箭头调整应用和文件夹的顺序。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(
                            onClick = {
                                newFolderName = ""
                                showCreateFolder = true
                            },
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("新建文件夹")
                        }
                    }
                }
            }

            itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                when (entry) {
                    is SpaceEntry.App -> {
                        val app = SpaceCatalog.app(entry.id) ?: return@itemsIndexed
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    alpha = if (draggingId.value == entry.id) 0.6f else 1f
                                },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .onGloballyPositioned { dragOrigins[entry.id] = it }
                                        .pointerInput(entry.id) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { offset ->
                                                    draggingId.value = entry.id
                                                    dragPosition.value =
                                                        dragOrigins[entry.id]?.localToRoot(offset) ?: Offset.Zero
                                                    hoveredFolderId.value = folderBounds.entries
                                                        .firstOrNull { it.value.contains(dragPosition.value) }?.key
                                                },
                                                onDrag = { change, amount ->
                                                    change.consume()
                                                    dragPosition.value += amount
                                                    hoveredFolderId.value = folderBounds.entries
                                                        .firstOrNull { it.value.contains(dragPosition.value) }?.key
                                                },
                                                onDragEnd = {
                                                    hoveredFolderId.value?.let { folderId ->
                                                        moveAppToFolder(entry.id, folderId)
                                                    }
                                                    draggingId.value = null
                                                    hoveredFolderId.value = null
                                                },
                                                onDragCancel = {
                                                    draggingId.value = null
                                                    hoveredFolderId.value = null
                                                },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.DragHandle, contentDescription = "拖动")
                                }
                                Icon(app.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.title, fontWeight = FontWeight.SemiBold)
                                    Text(app.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Column {
                                    IconButton(onClick = { moveEntry(index, -1) }, enabled = index > 0) {
                                        Icon(Icons.Default.ArrowUpward, contentDescription = "上移")
                                    }
                                    IconButton(onClick = { moveEntry(index, 1) }, enabled = index < entries.lastIndex) {
                                        Icon(Icons.Default.ArrowDownward, contentDescription = "下移")
                                    }
                                }
                                TextButton(onClick = { movingAppId = entry.id }) { Text("移动") }
                            }
                        }
                    }

                    is SpaceEntry.Folder -> {
                        val highlighted = hoveredFolderId.value == entry.id
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { folderBounds[entry.id] = it.boundsInRoot() },
                            colors = CardDefaults.cardColors(
                                containerColor = if (highlighted) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                            ),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.name, fontWeight = FontWeight.SemiBold)
                                        Text(entry.appIds.size.toString() + " 个应用", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column {
                                        IconButton(onClick = { moveEntry(index, -1) }, enabled = index > 0) {
                                            Icon(Icons.Default.ArrowUpward, contentDescription = "上移")
                                        }
                                        IconButton(onClick = { moveEntry(index, 1) }, enabled = index < entries.lastIndex) {
                                            Icon(Icons.Default.ArrowDownward, contentDescription = "下移")
                                        }
                                    }
                                    IconButton(onClick = {
                                        renamingFolderId = entry.id
                                        renameText = entry.name
                                    }) { Icon(Icons.Default.Edit, contentDescription = "重命名") }
                                    IconButton(onClick = { deletingFolderId = entry.id }) {
                                        Icon(Icons.Default.Delete, contentDescription = "删除文件夹")
                                    }
                                }
                                if (entry.appIds.isNotEmpty()) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                                    entry.appIds.forEach { appId ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(start = 34.dp, top = 2.dp, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(appName(appId), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                            TextButton(onClick = { removeFromFolder(entry.id, appId) }) {
                                                Text("移出", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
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
            text = { Text("文件夹里的应用会回到应用列表，不会删除应用。") },
            confirmButton = {
                TextButton(onClick = { deletingFolderId?.let { deleteFolder(it) } }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { deletingFolderId = null }) { Text("取消") } },
        )
    }

    if (movingAppId != null) {
        val folders = entries.filterIsInstance<SpaceEntry.Folder>()
        AlertDialog(
            onDismissRequest = { movingAppId = null },
            title = { Text("移动到文件夹") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (folders.isEmpty()) {
                        Text("还没有文件夹，请先新建一个文件夹。")
                    } else {
                        folders.forEach { folder ->
                            TextButton(onClick = {
                                moveAppToFolder(movingAppId!!, folder.id)
                                movingAppId = null
                            }) { Text(folder.name) }
                        }
                    }
                    HorizontalDivider()
                    TextButton(onClick = {
                        moveAppToFolder(movingAppId!!, null)
                        movingAppId = null
                    }) { Text("移到根目录") }
                }
            },
            confirmButton = { TextButton(onClick = { movingAppId = null }) { Text("取消") } },
        )
    }
}

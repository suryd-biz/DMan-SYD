package id.biz.suryadi.dmansyd.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.biz.suryadi.dmansyd.BuildConfig
import id.biz.suryadi.dmansyd.data.AppSettings
import id.biz.suryadi.dmansyd.engine.DownloadEngine
import id.biz.suryadi.dmansyd.model.DownloadStatus
import id.biz.suryadi.dmansyd.model.DownloadTask

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    engine: DownloadEngine,
    sharedUrl: String?,
    onSharedUrlConsumed: () -> Unit
) {
    val context = LocalContext.current
    val tasks by engine.tasks.collectAsState()
    val settings by engine.preferences.settings.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var prefillUrl by remember { mutableStateOf("") }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }

    var refreshTarget by remember { mutableStateOf<DownloadTask?>(null) }
    var deleteTarget by remember { mutableStateOf<DownloadTask?>(null) }

    LaunchedEffect(sharedUrl) {
        if (!sharedUrl.isNullOrBlank()) {
            prefillUrl = sharedUrl
            showAddDialog = true
            onSharedUrlConsumed()
        }
    }

    val allCount = tasks.size
    val activeCount = tasks.count {
        it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.PROBING ||
            it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.PAUSED
    }
    val finishedCount = tasks.count { it.status == DownloadStatus.COMPLETED }
    val errorCount = tasks.count { it.status == DownloadStatus.ERROR }

    val filteredTasks = remember(tasks, selectedTab) {
        when (selectedTab) {
            1 -> tasks.filter {
                it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.PROBING ||
                    it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.PAUSED
            }
            2 -> tasks.filter { it.status == DownloadStatus.COMPLETED }
            3 -> tasks.filter { it.status == DownloadStatus.ERROR }
            else -> tasks
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "DMan SYD",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Download/${settings.subFolder}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    actions = {
                        IconButton(onClick = {
                            engine.preferences.update { it.copy(isDarkMode = !it.isDarkMode) }
                        }) {
                            Icon(
                                imageVector = if (settings.isDarkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = "Ganti Tema"
                            )
                        }
                        IconButton(onClick = { showSettingsSheet = true }) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Pengaturan")
                        }
                        Box {
                            IconButton(onClick = { showTopMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Aksi Lain")
                            }
                            DropdownMenu(
                                expanded = showTopMenu,
                                onDismissRequest = { showTopMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Lanjutkan Semua") },
                                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                                    onClick = {
                                        showTopMenu = false
                                        engine.resumeAll()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Jeda Semua") },
                                    leadingIcon = { Icon(Icons.Rounded.Pause, null) },
                                    onClick = {
                                        showTopMenu = false
                                        engine.pauseAll()
                                    }
                                )
                            }
                        }
                    }
                )
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Semua ($allCount)", maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Aktif ($activeCount)", maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Selesai ($finishedCount)", maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = { Text("Gagal ($errorCount)", maxLines = 1) }
                    )
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    prefillUrl = readClipboardUrl(context)
                    showAddDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Tambah Link") }
            )
        }
    ) { innerPadding ->
        if (filteredTasks.isEmpty()) {
            EmptyStateView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                tabIndex = selectedTab
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredTasks, key = { it.id }) { task ->
                    DownloadItemCard(
                        task = task,
                        onTogglePauseResume = {
                            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PROBING) {
                                engine.pauseDownload(task.id)
                            } else if (task.status != DownloadStatus.COMPLETED) {
                                engine.startOrQueue(task.id)
                            }
                        },
                        onOpenFile = { openDownloadedFile(context, task) },
                        onRefreshLink = { refreshTarget = task },
                        onCopyUrl = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Download URL", task.url))
                            Toast.makeText(context, "URL disalin", Toast.LENGTH_SHORT).show()
                        },
                        onDelete = { deleteTarget = task }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddDownloadDialog(
            initialUrl = prefillUrl,
            defaultParts = settings.defaultParts,
            onDismiss = { showAddDialog = false },
            onConfirm = { url, fileName, parts ->
                engine.addDownload(url, fileName, parts)
                showAddDialog = false
            }
        )
    }

    refreshTarget?.let { target ->
        RefreshLinkDialog(
            task = target,
            onDismiss = { refreshTarget = null },
            onConfirm = { newUrl ->
                engine.refreshLink(target.id, newUrl)
                refreshTarget = null
            }
        )
    }

    deleteTarget?.let { target ->
        DeleteDownloadDialog(
            task = target,
            onDismiss = { deleteTarget = null },
            onConfirm = { deleteFromDisk ->
                engine.deleteDownload(target.id, deleteFromDisk)
                deleteTarget = null
            }
        )
    }

    if (showSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            SettingsSheetContent(
                settings = settings,
                onUpdate = { transform -> engine.preferences.update(transform) }
            )
        }
    }
}

@Composable
private fun EmptyStateView(modifier: Modifier, tabIndex: Int) {
    val message = when (tabIndex) {
        1 -> "Tidak ada unduhan yang sedang berjalan."
        2 -> "Belum ada file yang selesai diunduh."
        3 -> "Tidak ada unduhan yang gagal."
        else -> "Belum ada unduhan. Tekan tombol Tambah Link atau bagikan tautan dari browser."
    }
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.SwapVert,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Daftar Kosong",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DownloadItemCard(
    task: DownloadTask,
    onTogglePauseResume: () -> Unit,
    onOpenFile: () -> Unit,
    onRefreshLink: () -> Unit,
    onCopyUrl: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusChip(task = task)
                        Text(
                            text = if (task.isResumable) "Resume: Yes" else "Resume: No",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = if (task.isResumable) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        if (task.isResumable && task.partCount > 1) {
                            Text(
                                text = "${task.partCount} parts",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (task.status == DownloadStatus.COMPLETED) {
                    IconButton(onClick = onOpenFile) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = "Buka File",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    IconButton(onClick = onTogglePauseResume) {
                        val isRunning = task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PROBING
                        Icon(
                            imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isRunning) "Jeda" else "Lanjutkan",
                            tint = if (isRunning) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Menu")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        if (task.status == DownloadStatus.COMPLETED) {
                            DropdownMenuItem(
                                text = { Text("Buka File") },
                                leadingIcon = { Icon(Icons.Rounded.FolderOpen, null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenFile()
                                }
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("Perbarui Link (Refresh)") },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, null) },
                                onClick = {
                                    menuExpanded = false
                                    onRefreshLink()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Salin URL") },
                            leadingIcon = { Icon(Icons.Rounded.Link, null) },
                            onClick = {
                                menuExpanded = false
                                onCopyUrl()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Hapus", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error)
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (task.status == DownloadStatus.PROBING || (task.status == DownloadStatus.DOWNLOADING && task.totalBytes <= 0L)) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                LinearProgressIndicator(
                    progress = { if (task.status == DownloadStatus.COMPLETED) 1f else task.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = when (task.status) {
                        DownloadStatus.ERROR -> MaterialTheme.colorScheme.error
                        DownloadStatus.PAUSED -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.primary
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val sizeText = if (task.totalBytes > 0L) {
                    val pct = (task.progress * 100).toInt()
                    "$pct% (${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)})"
                } else {
                    formatBytes(task.downloadedBytes)
                }
                Text(
                    text = sizeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val rightText = when (task.status) {
                    DownloadStatus.DOWNLOADING -> {
                        val eta = calculateEta(task.totalBytes - task.downloadedBytes, task.speedBytesPerSec)
                        if (eta.isNotBlank()) "${formatSpeed(task.speedBytesPerSec)} - $eta"
                        else formatSpeed(task.speedBytesPerSec)
                    }
                    DownloadStatus.PROBING -> "Memeriksa server..."
                    DownloadStatus.QUEUED -> "Antre"
                    DownloadStatus.PAUSED -> "Dijeda"
                    DownloadStatus.COMPLETED -> "Selesai"
                    DownloadStatus.ERROR -> "Gagal"
                }
                Text(
                    text = rightText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (task.status == DownloadStatus.ERROR) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            if (task.errorMessage.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = task.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (task.status == DownloadStatus.ERROR) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.secondary
                    }
                )
            }
        }
    }
}

@Composable
private fun StatusChip(task: DownloadTask) {
    val (label, bgColor, textColor) = when (task.status) {
        DownloadStatus.DOWNLOADING -> Triple(
            "Mengunduh",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        DownloadStatus.PROBING -> Triple(
            "Cek Link",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        DownloadStatus.QUEUED -> Triple(
            "Antre",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        DownloadStatus.PAUSED -> Triple(
            "Dijeda",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        DownloadStatus.COMPLETED -> Triple(
            "Selesai",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        DownloadStatus.ERROR -> Triple(
            "Error",
            MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
            MaterialTheme.colorScheme.error
        )
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = textColor
        )
    }
}

@Composable
private fun AddDownloadDialog(
    initialUrl: String,
    defaultParts: Int,
    onDismiss: () -> Unit,
    onConfirm: (url: String, fileName: String?, parts: Int) -> Unit
) {
    val context = LocalContext.current
    var url by remember { mutableStateOf(initialUrl) }
    var fileName by remember { mutableStateOf("") }
    var parts by remember { mutableFloatStateOf(defaultParts.toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Unduhan Baru", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL Unduhan (https://...)") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = {
                            val clip = readClipboardUrl(context)
                            if (clip.isNotBlank()) url = clip
                        }) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Tempel")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Nama File (opsional, otomatis dari server)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Column {
                    Text(
                        text = "Jumlah Koneksi (Parts): ${parts.toInt()}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = parts,
                        onValueChange = { parts = it },
                        valueRange = 1f..8f,
                        steps = 6
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = url.trim().startsWith("http://") || url.trim().startsWith("https://"),
                onClick = { onConfirm(url.trim(), fileName.trim().ifBlank { null }, parts.toInt()) }
            ) {
                Text("Mulai Unduh")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun RefreshLinkDialog(
    task: DownloadTask,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val context = LocalContext.current
    var newUrl by remember { mutableStateOf(readClipboardUrl(context).ifBlank { task.url }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Perbarui Link Unduhan", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tempel tautan baru untuk melanjutkan ${task.fileName} dari byte terakhir tanpa mengulang.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = newUrl,
                    onValueChange = { newUrl = it },
                    label = { Text("URL Baru") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = newUrl.trim().startsWith("http"),
                onClick = { onConfirm(newUrl.trim()) }
            ) {
                Text("Simpan & Lanjutkan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun DeleteDownloadDialog(
    task: DownloadTask,
    onDismiss: () -> Unit,
    onConfirm: (deleteFromDisk: Boolean) -> Unit
) {
    var deleteFile by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hapus Unduhan?") },
        text = {
            Column {
                Text("Hapus ${task.fileName} dari daftar?")
                if (task.status == DownloadStatus.COMPLETED) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = deleteFile, onCheckedChange = { deleteFile = it })
                        Text("Hapus juga file dari penyimpanan")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(deleteFile) }) {
                Text("Hapus")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun SettingsSheetContent(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit
) {
    var folderInput by remember(settings.subFolder) { mutableStateOf(settings.subFolder) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Pengaturan DMan SYD",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Column {
            Text("Default Parts per File: ${settings.defaultParts}", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = settings.defaultParts.toFloat(),
                onValueChange = { v -> onUpdate { it.copy(defaultParts = v.toInt()) } },
                valueRange = 1f..8f,
                steps = 6
            )
        }

        Column {
            Text("Maksimal Unduhan Bersamaan: ${settings.maxConcurrent}", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = settings.maxConcurrent.toFloat(),
                onValueChange = { v -> onUpdate { it.copy(maxConcurrent = v.toInt()) } },
                valueRange = 1f..3f,
                steps = 1
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto-Retry saat Koneksi Putus", fontWeight = FontWeight.Medium)
                Text(
                    "Otomatis menyambung ulang hingga 5 kali",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.autoRetry,
                onCheckedChange = { checked -> onUpdate { it.copy(autoRetry = checked) } }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("WakeLock & Wi-Fi Lock", fontWeight = FontWeight.Medium)
                Text(
                    "Menjaga unduhan tetap berjalan saat layar mati",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = settings.keepWakeLock,
                onCheckedChange = { checked -> onUpdate { it.copy(keepWakeLock = checked) } }
            )
        }

        OutlinedTextField(
            value = folderInput,
            onValueChange = {
                folderInput = it
                onUpdate { s -> s.copy(subFolder = it.ifBlank { "DMan SYD" }) }
            },
            label = { Text("Nama Subfolder di dalam Download/") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        HorizontalDivider()
        Text(
            text = "DMan SYD v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

private fun readClipboardUrl(context: Context): String {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
    return if (text.startsWith("http://") || text.startsWith("https://")) text else ""
}

private fun openDownloadedFile(context: Context, task: DownloadTask) {
    if (task.finalUri.isBlank()) {
        Toast.makeText(context, "Lokasi file tidak ditemukan", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = Uri.parse(task.finalUri)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, context.contentResolver.getType(uri) ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Buka dengan"))
    }.onFailure {
        Toast.makeText(context, "Tidak ada aplikasi untuk membuka file ini", Toast.LENGTH_SHORT).show()
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 0L) return "0 B"
    return when {
        bytes >= 1_073_741_824L -> String.format("%.2f GB", bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> String.format("%.2f MB", bytes / 1_048_576.0)
        bytes >= 1024L -> String.format("%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}

private fun formatSpeed(bytesPerSec: Long): String {
    return when {
        bytesPerSec >= 1_048_576L -> String.format("%.2f MB/s", bytesPerSec / 1_048_576.0)
        bytesPerSec >= 1024L -> String.format("%.1f KB/s", bytesPerSec / 1024.0)
        else -> "$bytesPerSec B/s"
    }
}

private fun calculateEta(remainingBytes: Long, speedBytesPerSec: Long): String {
    if (remainingBytes <= 0L || speedBytesPerSec <= 0L) return ""
    val sec = remainingBytes / speedBytesPerSec
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return when {
        h > 0 -> "${h}j ${m}m"
        m > 0 -> "${m}m ${s}d"
        else -> "${s}d"
    }
}

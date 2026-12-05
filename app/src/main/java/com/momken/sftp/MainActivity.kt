package com.momken.sftp

import android.app.Activity
import android.os.Bundle
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.momken.sftp.data.RemoteEntry
import com.momken.sftp.data.SftpConfig
import com.momken.sftp.data.SftpRepository
import com.momken.sftp.data.HostKeyChallenge
import com.momken.sftp.data.HostKeyConfirmationRequired
import com.momken.sftp.data.ConnectionVault
import com.momken.sftp.data.SavedSftpConnection
import com.momken.sftp.data.BrowserListing
import com.momken.sftp.data.BrowserSort
import com.momken.sftp.data.RemotePath
import com.momken.sftp.data.TransferControl
import com.momken.sftp.navigation.AppScreen
import com.momken.sftp.navigation.BackStack
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MomkenSftpApp() } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun MomkenSftpApp() {
    val context = LocalContext.current
    val repository = remember(context) { SftpRepository(context.filesDir) }
    val vault = remember(context) { ConnectionVault(context.filesDir) }
    val scope = rememberCoroutineScope()
    var stack by remember { mutableStateOf(listOf<AppScreen>(AppScreen.Home)) }
    var showExitConfirmation by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(false) }
    var activeConfig by remember { mutableStateOf<SftpConfig?>(null) }
    var entries by remember { mutableStateOf<List<RemoteEntry>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingHostTrust by remember { mutableStateOf<Pair<SftpConfig, HostKeyChallenge>?>(null) }
    var pendingSaveName by remember { mutableStateOf<String?>(null) }
    var savedConnections by remember { mutableStateOf<List<SavedSftpConnection>>(emptyList()) }
    LaunchedEffect(Unit) { savedConnections = withContext(Dispatchers.IO) { vault.list() } }
    val current = stack.lastOrNull() ?: AppScreen.Home
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestStack by rememberUpdatedState(stack)
    val latestConfig by rememberUpdatedState(activeConfig)
    LaunchedEffect(current, connected) {
        if (current is AppScreen.Browser && connected) {
            busy = true
            try { activeConfig?.let { repository.reconnectIfNeeded(it) }; entries = repository.list(current.path); error = null }
            catch (e: Exception) { error = e.message ?: "Unable to load remote folder" }
            finally { busy = false }
        }
    }
    DisposableEffect(lifecycleOwner, connected) {
        var returnedFromBackground = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) returnedFromBackground = true
            if (event == Lifecycle.Event.ON_RESUME && returnedFromBackground && connected) {
                returnedFromBackground = false
                val config = latestConfig
                val screen = latestStack.lastOrNull()
                if (config != null && screen is AppScreen.Browser) scope.launch {
                    busy = true
                    try {
                        // Re-open the SSH session after backgrounding; a stale TCP socket may still report connected.
                        repository.connect(config)
                        entries = repository.list(screen.path)
                        error = null
                    } catch (e: Exception) { error = e.message ?: "SFTP reconnect failed" }
                    finally { busy = false }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    fun goBack() { if (stack.size > 1) stack = BackStack.pop(stack) else showExitConfirmation = true }
    fun connectTo(config: SftpConfig, saveName: String? = null) {
        busy = true; error = null
        scope.launch {
            try {
                repository.connect(config)
                activeConfig = config
                if (saveName != null) {
                    withContext(Dispatchers.IO) { vault.save(config, saveName) }
                    savedConnections = withContext(Dispatchers.IO) { vault.list() }
                }
                connected = true; entries = repository.list("/"); stack = stack + AppScreen.Browser("/")
            } catch (e: HostKeyConfirmationRequired) {
                pendingHostTrust = config to e.challenge; pendingSaveName = saveName
            } catch (e: Exception) { error = e.message ?: "Connection failed" }
            finally { busy = false }
        }
    }
    BackHandler(enabled = true) { goBack() }
    MaterialTheme(colorScheme = lightColorScheme()) {
        Scaffold(topBar = {
            TopAppBar(title = { Text(when (current) {
                AppScreen.Home -> "Momken SFTP"
                AppScreen.Connections -> "SFTP connection"
                is AppScreen.Browser -> current.path.substringAfterLast('/').ifBlank { "Server files" }
                is AppScreen.ImagePreview -> current.path.substringAfterLast('/')
            }) }, navigationIcon = { if (stack.size > 1) IconButton(onClick = { goBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
        }) { padding ->
            when (current) {
                AppScreen.Home -> HomeScreen(savedConnections, Modifier.padding(padding), onOpen = { stack = stack + AppScreen.Connections }, onSelect = { connectTo(it.toConfig()) })
                AppScreen.Connections -> ConnectionScreen(Modifier.padding(padding), busy, error, onConnect = { cfg, save, name -> connectTo(cfg, if (save) name else null) })
                is AppScreen.Browser -> BrowserScreen(current.path, entries, busy, error, repository, Modifier.padding(padding), onFolder = { path -> stack = stack + AppScreen.Browser(path) }, onImage = { path -> stack = stack + AppScreen.ImagePreview(path) }, onRefresh = {
                    busy = true
                    scope.launch { try { activeConfig?.let { repository.reconnectIfNeeded(it) }; entries = repository.list(current.path); error = null } catch (e: Exception) { error = e.message } finally { busy = false } }
                })
                is AppScreen.ImagePreview -> ImagePreviewScreen(current.path, repository, Modifier.padding(padding))
            }
        }
        if (pendingHostTrust != null) {
            val (config, challenge) = pendingHostTrust!!
            AlertDialog(
                onDismissRequest = { pendingHostTrust = null },
                title = { Text("Verify SSH server identity") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("First connection to ${config.host}:${config.port}. Verify this fingerprint with your server administrator using a trusted channel before accepting it.")
                        Text("${challenge.keyType} · SHA-256", style = MaterialTheme.typography.labelMedium)
                        SelectionContainer { Text(challenge.fingerprint, style = MaterialTheme.typography.bodyMedium) }
                        Text("Only accept if this fingerprint matches the server. A different key later will be blocked.", style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = { TextButton(onClick = {
                    pendingHostTrust = null; busy = true; error = null
                    scope.launch {
                        try {
                            repository.trustHost(config, challenge)
                            repository.connect(config)
                            activeConfig = config
                            pendingSaveName?.let { name ->
                                withContext(Dispatchers.IO) { vault.save(config, name) }
                                savedConnections = withContext(Dispatchers.IO) { vault.list() }
                            }
                            pendingSaveName = null
                            connected = true; entries = repository.list("/"); stack = stack + AppScreen.Browser("/")
                        } catch (e: Exception) { error = e.message ?: "Connection failed" }
                        finally { busy = false }
                    }
                }) { Text("Trust fingerprint and connect") } },
                dismissButton = { TextButton(onClick = { pendingHostTrust = null; pendingSaveName = null }) { Text("Cancel") } }
            )
        }
        if (showExitConfirmation) AlertDialog(onDismissRequest = { showExitConfirmation = false }, title = { Text("Exit Momken SFTP?") }, text = { Text("Close the app?") }, confirmButton = { TextButton(onClick = { showExitConfirmation = false; scope.launch { repository.disconnect() }; (context as? Activity)?.finish() }) { Text("Exit") } }, dismissButton = { TextButton(onClick = { showExitConfirmation = false }) { Text("Stay") } })
    }
}

@Composable private fun HomeScreen(saved: List<SavedSftpConnection>, modifier: Modifier = Modifier, onOpen: () -> Unit, onSelect: (SavedSftpConnection) -> Unit) {
    Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Your remote files, one place", style = MaterialTheme.typography.headlineSmall)
        ElevatedCard(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Storage, null, Modifier.size(36.dp)); Spacer(Modifier.width(16.dp))
                Column { Text("New SFTP connection", style = MaterialTheme.typography.titleMedium); Text("Connect and browse remote files") }
            }
        }
        if (saved.isNotEmpty()) {
            Text("Saved connections", style = MaterialTheme.typography.titleMedium)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(saved, key = { it.id }) { item ->
                    ElevatedCard(Modifier.fillMaxWidth().clickable { onSelect(item) }) {
                        ListItem(headlineContent = { Text(item.name) }, supportingContent = { Text("${item.username}@${item.host}:${item.port}") }, leadingContent = { Icon(Icons.Default.Storage, null) })
                    }
                }
            }
        }
    }
}

@Composable private fun ConnectionScreen(modifier: Modifier, busy: Boolean, error: String?, onConnect: (SftpConfig, Boolean, String) -> Unit) {
    val context = LocalContext.current
    var host by remember { mutableStateOf("") }; var port by remember { mutableStateOf("22") }; var username by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
    var privateKey by remember { mutableStateOf<ByteArray?>(null) }
    var privateKeyName by remember { mutableStateOf<String?>(null) }
    var keyPassphrase by remember { mutableStateOf("") }
    var keyReadError by remember { mutableStateOf<String?>(null) }
    var saveConnection by remember { mutableStateOf(false) }
    var connectionName by remember { mutableStateOf("") }
    val keyPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("Cannot read private key")
                require(bytes.isNotEmpty() && bytes.size <= 1024 * 1024) { "Private key file must be between 1 byte and 1 MB" }
                privateKey = bytes
                privateKeyName = uri.lastPathSegment?.substringAfterLast(':') ?: "Selected private key"
                keyReadError = null
            } catch (e: Exception) { privateKey = null; privateKeyName = null; keyReadError = e.message ?: "Unable to read private key" }
        }
    }
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Connect to SFTP", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(host, { host = it }, label = { Text("Host or IP") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5) }, label = { Text("Port") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(username, { username = it }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(password, { password = it }, label = { Text("Password (optional with SSH key)") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedButton(onClick = { keyPicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) { Text(if (privateKeyName == null) "Choose SSH private key (optional)" else "SSH key: $privateKeyName") }
        if (privateKey != null) {
            OutlinedTextField(keyPassphrase, { keyPassphrase = it }, label = { Text("Private key passphrase (if required)") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
            TextButton(onClick = { privateKey = null; privateKeyName = null; keyPassphrase = "" }) { Text("Remove SSH key") }
        }
        if (keyReadError != null) Text(keyReadError!!, color = MaterialTheme.colorScheme.error)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = saveConnection, onCheckedChange = { saveConnection = it })
            Text("Save this connection encrypted on this device")
        }
        if (saveConnection) OutlinedTextField(connectionName, { connectionName = it }, label = { Text("Connection name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
        Button(onClick = { onConnect(SftpConfig(host.trim(), port.toIntOrNull() ?: 22, username.trim(), password, privateKey, keyPassphrase.takeIf { it.isNotEmpty() }), saveConnection, connectionName.ifBlank { host.trim() }) }, enabled = !busy && host.isNotBlank() && username.isNotBlank() && (password.isNotEmpty() || privateKey != null) && (!saveConnection || connectionName.isNotBlank()), modifier = Modifier.fillMaxWidth()) { if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Connect") }
        Text("SSH host-key verification is enforced. Private keys are used in memory for this session only.", style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun BrowserScreen(path: String, entries: List<RemoteEntry>, busy: Boolean, error: String?, repository: SftpRepository, modifier: Modifier = Modifier, onFolder: (String) -> Unit, onImage: (String) -> Unit, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingDownload by remember { mutableStateOf<String?>(null) }
    var transferMessage by remember { mutableStateOf<String?>(null) }
    var transferBusy by remember { mutableStateOf(false) }
    var transferProgress by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var activeTransferControl by remember { mutableStateOf<TransferControl?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var showHidden by remember { mutableStateOf(false) }
    var gridMode by remember { mutableStateOf(false) }
    var sort by remember { mutableStateOf(BrowserSort.NAME_ASC) }
    var menuOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var operation by remember { mutableStateOf<String?>(null) }
    var operationValue by remember { mutableStateOf("") }
    var operationBusy by remember { mutableStateOf(false) }
    val visibleEntries = remember(entries, showHidden, query, sort) { BrowserListing.visible(entries, showHidden, query, sort) }
    LaunchedEffect(path) { selected = emptySet(); query = ""; searchOpen = false; operation = null }
    val downloadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val remote = pendingDownload
        if (uri != null && remote != null) scope.launch {
            transferBusy = true
            val control = TransferControl()
            activeTransferControl = control
            try {
                val out = context.contentResolver.openOutputStream(uri) ?: throw IllegalStateException("Cannot open destination")
                out.use { repository.download(remote, it, { transferred, total -> transferProgress = transferred to total }, control) }
                transferMessage = "Downloaded ${remote.substringAfterLast('/')}"
            } catch (e: Exception) { transferMessage = e.message ?: "Download failed" }
            finally { transferBusy = false; transferProgress = null; activeTransferControl = null; pendingDownload = null }
        } else pendingDownload = null
    }
    val uploadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            transferBusy = true
            val control = TransferControl()
            activeTransferControl = control
            try {
                val raw = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "upload.bin"
                val name = safeRemoteFileName(raw)
                val input = context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Cannot open selected file")
                input.use { repository.upload(it, remoteChild(path, name), { transferred, total -> transferProgress = transferred to total }, control) }
                transferMessage = "Uploaded $name"; onRefresh()
            } catch (e: Exception) { transferMessage = e.message ?: "Upload failed" }
            finally { transferBusy = false; transferProgress = null; activeTransferControl = null }
        }
    }
    fun perform(kind: String, value: String) {
        scope.launch {
            operationBusy = true
            try {
                when (kind) {
                    "rename" -> repository.rename(selected.single(), remoteChild(path, safeRemoteFileName(value)))
                    "new-folder" -> repository.createDirectory(remoteChild(path, safeRemoteFileName(value)))
                    "delete" -> selected.forEach { item -> repository.delete(item, entries.firstOrNull { it.path == item }?.directory == true) }
                    "copy", "move" -> selected.forEach { item ->
                        val target = "${value.trimEnd('/')}/${item.substringAfterLast('/')}"
                        if (kind == "copy") repository.copy(item, target) else repository.rename(item, target)
                    }
                }
                transferMessage = "Operation completed"; selected = emptySet(); operation = null; operationValue = ""; onRefresh()
            } catch (e: Exception) { transferMessage = e.message ?: "Operation failed" }
            finally { operationBusy = false }
        }
    }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected.isNotEmpty()) {
                Text("${selected.size} selected", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = { operation = "rename"; operationValue = selected.first().substringAfterLast('/') }, enabled = selected.size == 1) { Icon(Icons.Default.Edit, "Rename") }
                IconButton(onClick = { operation = "copy"; operationValue = path }) { Icon(Icons.Default.ContentCopy, "Copy") }
                IconButton(onClick = { operation = "move"; operationValue = path }) { Icon(Icons.Default.DriveFileMove, "Move") }
                IconButton(onClick = { operation = "delete" }) { Icon(Icons.Default.Delete, "Delete") }
                TextButton(onClick = { selected = if (selected.size == visibleEntries.size) emptySet() else visibleEntries.map { it.path }.toSet() }, enabled = visibleEntries.isNotEmpty()) { Text(if (selected.size == visibleEntries.size) "Deselect all" else "Select all") }
                IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Default.Close, "Clear selection") }
            } else {
                Text(path, Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.bodySmall)
                IconButton(onClick = { gridMode = !gridMode }) { Icon(if (gridMode) Icons.Default.ViewList else Icons.Default.GridView, if (gridMode) "List view" else "Grid view") }
                IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) query = "" }) { Icon(Icons.Default.Search, "Search") }
                IconButton(onClick = { operation = "new-folder"; operationValue = "" }) { Icon(Icons.Default.CreateNewFolder, "New folder") }
                Box {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "More options") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text(if (showHidden) "Hide hidden files" else "Show hidden files") }, onClick = { showHidden = !showHidden; menuOpen = false })
                        DropdownMenuItem(text = { Text("Name A–Z") }, onClick = { sort = BrowserSort.NAME_ASC; menuOpen = false })
                        DropdownMenuItem(text = { Text("Name Z–A") }, onClick = { sort = BrowserSort.NAME_DESC; menuOpen = false })
                        DropdownMenuItem(text = { Text("Largest first") }, onClick = { sort = BrowserSort.SIZE_DESC; menuOpen = false })
                        DropdownMenuItem(text = { Text("Newest first") }, onClick = { sort = BrowserSort.MODIFIED_DESC; menuOpen = false })
                        DropdownMenuItem(text = { Text("Refresh") }, onClick = { menuOpen = false; onRefresh() })
                    }
                }
                TextButton(onClick = { uploadLauncher.launch(arrayOf("*/*")) }, enabled = !transferBusy) { Icon(Icons.Default.UploadFile, null); Text("Upload") }
            }
        }
        val crumbs = RemotePath.segments(path)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onFolder("/") }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text("Server") }
            crumbs.forEachIndexed { index, segment ->
                Text("/", color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { onFolder(RemotePath.pathAt(crumbs, index)) }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) { Text(segment, maxLines = 1) }
            }
        }
        if (searchOpen) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp), singleLine = true, placeholder = { Text("Search this folder") })
        if (transferBusy) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Transferring…", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                TextButton(onClick = { activeTransferControl?.cancel() }) { Text("Cancel transfer") }
            }
            val progress = transferProgress
            if (progress != null && progress.second > 0L) {
                val fraction = (progress.first.toFloat() / progress.second.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                Text("${(fraction * 100).toInt()}% · ${formatSize(progress.first)} / ${formatSize(progress.second)}", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelSmall)
            } else LinearProgressIndicator(Modifier.fillMaxWidth())
        } else if (operationBusy || busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        transferMessage?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall) }
        if (error != null) Text(error, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
        if (visibleEntries.isEmpty() && !busy) Text(if (query.isNotBlank()) "No matching files" else "This folder is empty", Modifier.padding(24.dp))
        val openEntry: (RemoteEntry) -> Unit = { entry ->
            if (selected.isNotEmpty()) selected = if (entry.path in selected) selected - entry.path else selected + entry.path
            else if (entry.directory) onFolder(entry.path)
            else if (com.momken.sftp.data.ImageTypes.supportsEmbeddedPreview(entry.name)) onImage(entry.path)
            else { pendingDownload = entry.path; downloadLauncher.launch(entry.name) }
        }
        if (gridMode) {
            LazyVerticalGrid(columns = GridCells.Adaptive(minSize = 116.dp), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                gridItems(visibleEntries, key = { it.path }) { entry ->
                    val marked = entry.path in selected
                    ElevatedCard(modifier = Modifier.fillMaxWidth().combinedClickable(onClick = { openEntry(entry) }, onLongClick = { selected = selected + entry.path }), colors = CardDefaults.elevatedCardColors(containerColor = if (marked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(if (entry.directory) Icons.Default.Folder else if (com.momken.sftp.data.ImageTypes.isImage(entry.name)) Icons.Default.Image else Icons.Default.Storage, null, Modifier.size(42.dp), tint = if (marked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(entry.name, style = MaterialTheme.typography.labelLarge, maxLines = 2, minLines = 2)
                            Text(if (entry.directory) "Folder" else formatSize(entry.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(visibleEntries, key = { it.path }) { entry ->
                    val marked = entry.path in selected
                    ListItem(
                        headlineContent = { Text(entry.name, maxLines = 1) },
                        supportingContent = { Text(if (entry.directory) "Folder · ${formatModified(entry.modifiedSeconds)}" else "${formatSize(entry.size)} · ${formatModified(entry.modifiedSeconds)}") },
                        leadingContent = { Icon(if (entry.directory) Icons.Default.Folder else if (com.momken.sftp.data.ImageTypes.isImage(entry.name)) Icons.Default.Image else Icons.Default.Storage, null, tint = if (marked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
                        trailingContent = { if (!entry.directory && selected.isEmpty()) IconButton(onClick = { pendingDownload = entry.path; downloadLauncher.launch(entry.name) }, enabled = !transferBusy) { Icon(Icons.Default.Download, "Download ${entry.name}") } },
                        colors = ListItemDefaults.colors(containerColor = if (marked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface),
                        modifier = Modifier.combinedClickable(onClick = { openEntry(entry) }, onLongClick = { selected = selected + entry.path })
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
            }
        }
    }
    operation?.let { kind ->
        AlertDialog(
            onDismissRequest = { if (!operationBusy) operation = null },
            title = { Text(when(kind) { "rename" -> "Rename"; "new-folder" -> "Create folder"; "delete" -> "Delete selected items?"; "copy" -> "Copy to folder"; else -> "Move to folder" }) },
            text = { if (kind == "delete") Text("Permanently delete ${selected.size} selected item(s), including all files and subfolders inside selected folders? This cannot be undone.") else OutlinedTextField(operationValue, { operationValue = it }, label = { Text(if (kind == "rename" || kind == "new-folder") "Name" else "Destination path") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { perform(kind, operationValue) }, enabled = !operationBusy && (kind == "delete" || operationValue.isNotBlank())) { Text(if (operationBusy) "Working…" else "Confirm") } },
            dismissButton = { TextButton(onClick = { operation = null }) { Text("Cancel") } }
        )
    }
}

private fun remoteChild(parent: String, name: String): String = if (parent == "/") "/$name" else "${parent.trimEnd('/')}/$name"
private fun formatModified(seconds: Long): String = try { java.time.format.DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(java.time.ZoneId.systemDefault()).format(java.time.Instant.ofEpochSecond(seconds)) } catch (_: Exception) { "Date unavailable" }

private fun formatSize(size: Long): String = when { size < 1024 -> "$size B"; size < 1024*1024 -> "%.1f KB".format(size / 1024.0); else -> "%.1f MB".format(size / (1024.0*1024.0)) }

@Composable private fun ImagePreviewScreen(path: String, repository: SftpRepository, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var downloadMessage by remember { mutableStateOf<String?>(null) }
    val saveOriginalLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) scope.launch {
            downloading = true; downloadMessage = null
            try {
                val output = context.contentResolver.openOutputStream(uri) ?: throw IllegalStateException("Cannot open destination")
                output.use { repository.download(path, it) }
                downloadMessage = "Original image saved"
            } catch (e: Exception) { downloadMessage = e.message ?: "Download failed" }
            finally { downloading = false }
        }
    }
    var preview by remember(path) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var loading by remember(path) { mutableStateOf(true) }
    var error by remember(path) { mutableStateOf<String?>(null) }

    LaunchedEffect(path) {
        loading = true
        error = null
        preview = null
        try {
            val bytes = repository.readPreviewBytes(path)
            preview = withContext(Dispatchers.Default) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                val sample = com.momken.sftp.data.PreviewPolicy.sampleSize(bounds.outWidth, bounds.outHeight, 1200, 1600)
                val options = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            }
            if (preview == null) error = "This format could not be decoded from the lightweight preview. Download the original to view it."
        } catch (e: Exception) {
            error = e.message ?: "Unable to load image preview"
        } finally {
            loading = false
        }
    }

    Column(modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(path.substringAfterLast('/'), style = MaterialTheme.typography.titleMedium)
        Text("Low-data preview · up to 4 MB read from the remote file", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            when {
                loading -> CircularProgressIndicator()
                preview != null -> Image(bitmap = preview!!.asImageBitmap(), contentDescription = path.substringAfterLast('/'), modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Image, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Button(onClick = { saveOriginalLauncher.launch(path.substringAfterLast('/')) }, enabled = !downloading, modifier = Modifier.fillMaxWidth()) {
            if (downloading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Download, null)
            Spacer(Modifier.width(8.dp)); Text("Download original")
        }
        if (downloadMessage != null) Text(downloadMessage!!, style = MaterialTheme.typography.bodySmall)
    }
}

private fun safeRemoteFileName(name: String): String = name.substringAfterLast('/').substringAfterLast('\\')
    .filter { it.code >= 32 && it != '\u007f' }
    .takeIf { it.isNotBlank() && it != "." && it != ".." } ?: "upload.bin"

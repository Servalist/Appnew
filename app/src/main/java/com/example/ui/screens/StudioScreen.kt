package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AssetKind
import com.example.data.model.StudioDestination
import com.example.ui.components.AssetsDrawerPane
import com.example.ui.components.CodeEditorPane
import com.example.ui.components.ExportShareSheet
import com.example.ui.components.ProjectsPane
import com.example.ui.components.WebViewPreviewPane
import com.example.ui.viewmodel.DropTarget
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@Composable
fun StudioScreen(
    viewModel: StudioViewModel,
    userEmail: String?,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val workspace by viewModel.workspace.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val dragState by viewModel.dragState.collectAsStateWithLifecycle()

    var showExportSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Zero-permission Pickers & Export Launchers
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.importAssetFromUri(it, AssetKind.IMAGE) }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importAssetFromUri(it, AssetKind.AUDIO) }
    }

    val codeImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importCodeFromUri(it) }
    }

    val saveHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(workspace.compiledExportHtml.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                scope.launch { snackbarHostState.showSnackbar("Saved single-file HTML!") }
            }.onFailure { err ->
                scope.launch { snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to save HTML") }
            }
        }
    }

    if (workspace.isFullscreenPlay) {
        FullscreenPlayScreen(
            title = workspace.title,
            compiledHtml = workspace.compiledPreviewHtml,
            previewVersion = workspace.previewVersion,
            onConsoleLog = viewModel::appendConsoleLog,
            onReload = viewModel::runPreviewNow,
            onExitFullscreen = { viewModel.setFullscreenPlay(false) }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                StudioTopBar(
                    title = workspace.title,
                    isDirty = workspace.isDirty,
                    isSaving = workspace.isSaving,
                    onEditTitle = { showRenameDialog = true },
                    onSaveCloud = viewModel::saveCurrentProjectToCloud,
                    onOpenExport = { showExportSheet = true },
                    onSignOutClick = { showSignOutDialog = true }
                )
            }
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val isWide = maxWidth >= 720.dp

                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            listOf(
                                StudioDestination.EDITOR,
                                StudioDestination.ASSETS,
                                StudioDestination.PROJECTS
                            ).forEach { dest ->
                                NavigationRailItem(
                                    selected = workspace.activeDestination == dest,
                                    onClick = { viewModel.selectDestination(dest) },
                                    icon = { Icon(destinationIcon(dest), contentDescription = dest.label) },
                                    label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            when (workspace.activeDestination) {
                                StudioDestination.ASSETS -> {
                                    AssetsDrawerPane(
                                        assets = workspace.assets,
                                        onAddImageClick = {
                                            imagePickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onAddAudioClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                        onInsertAsset = { viewModel.insertAssetIntoEditor(it) },
                                        onDeleteAsset = viewModel::removeAsset,
                                        onDragStart = viewModel::startAssetDrag,
                                        onDragMove = viewModel::updateAssetDrag,
                                        onDragEnd = viewModel::endAssetDrag,
                                        onDragCancel = viewModel::cancelAssetDrag
                                    )
                                }

                                StudioDestination.PROJECTS -> {
                                    ProjectsPane(
                                        projectsState = projectsState,
                                        activeProjectId = workspace.activeProjectId,
                                        onSelectTemplate = viewModel::loadTemplate,
                                        onOpenProject = viewModel::openProject,
                                        onDeleteProject = viewModel::deleteCloudProject
                                    )
                                }

                                else -> {
                                    CodeEditorPane(
                                        activeTab = workspace.activeTab,
                                        htmlCode = workspace.htmlCode,
                                        cssCode = workspace.cssCode,
                                        jsCode = workspace.jsCode,
                                        compiledHtml = workspace.compiledExportHtml,
                                        isAutoCompileEnabled = workspace.isAutoCompileEnabled,
                                        isDropHovered = dragState.hoveredTarget == DropTarget.CODE_EDITOR,
                                        onSelectTab = viewModel::selectEditorTab,
                                        onHtmlChange = viewModel::updateHtmlCode,
                                        onCssChange = viewModel::updateCssCode,
                                        onJsChange = viewModel::updateJsCode,
                                        onInsertSnippet = { viewModel.insertSnippet(it) },
                                        onImportFileClick = {
                                            codeImportLauncher.launch(
                                                arrayOf("text/html", "text/css", "text/javascript", "application/javascript", "text/plain", "*/*")
                                            )
                                        },
                                        onToggleAutoCompile = viewModel::toggleAutoCompile,
                                        onRunNow = viewModel::runPreviewNow,
                                        onBoundsChanged = viewModel::updateEditorBounds
                                    )
                                }
                            }
                        }

                        // Persistent Right-Hand Live 3D WebView Preview on Wide Screens
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            WebViewPreviewPane(
                                compiledHtml = workspace.compiledPreviewHtml,
                                previewVersion = workspace.previewVersion,
                                viewportPreset = workspace.viewportPreset,
                                consoleLogs = workspace.consoleLogs,
                                isConsoleVisible = workspace.isConsoleVisible,
                                isDropHovered = dragState.hoveredTarget == DropTarget.WEBVIEW_PREVIEW,
                                onSelectViewportPreset = viewModel::selectViewportPreset,
                                onRefresh = viewModel::runPreviewNow,
                                onToggleConsole = viewModel::toggleConsole,
                                onClearConsole = viewModel::clearConsole,
                                onEnterFullscreen = { viewModel.setFullscreenPlay(true) },
                                onConsoleLog = viewModel::appendConsoleLog,
                                onBoundsChanged = viewModel::updatePreviewBounds
                            )
                        }
                    }
                } else {
                    // Compact Phone Layout with M3 NavigationBar + Floating Drop Targets during Drag
                    Column(modifier = Modifier.fillMaxSize()) {
                        AnimatedVisibility(visible = dragState.draggingAsset != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CompactDropTargetPill(
                                    label = "Drop into Code",
                                    isHovered = dragState.hoveredTarget == DropTarget.CODE_EDITOR,
                                    onBounds = viewModel::updateEditorBounds,
                                    modifier = Modifier.weight(1f)
                                )
                                CompactDropTargetPill(
                                    label = "Drop into 3D Scene",
                                    isHovered = dragState.hoveredTarget == DropTarget.WEBVIEW_PREVIEW,
                                    onBounds = viewModel::updatePreviewBounds,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            when (workspace.activeDestination) {
                                StudioDestination.EDITOR -> {
                                    CodeEditorPane(
                                        activeTab = workspace.activeTab,
                                        htmlCode = workspace.htmlCode,
                                        cssCode = workspace.cssCode,
                                        jsCode = workspace.jsCode,
                                        compiledHtml = workspace.compiledExportHtml,
                                        isAutoCompileEnabled = workspace.isAutoCompileEnabled,
                                        isDropHovered = dragState.hoveredTarget == DropTarget.CODE_EDITOR,
                                        onSelectTab = viewModel::selectEditorTab,
                                        onHtmlChange = viewModel::updateHtmlCode,
                                        onCssChange = viewModel::updateCssCode,
                                        onJsChange = viewModel::updateJsCode,
                                        onInsertSnippet = { viewModel.insertSnippet(it) },
                                        onImportFileClick = {
                                            codeImportLauncher.launch(
                                                arrayOf("text/html", "text/css", "text/javascript", "application/javascript", "text/plain", "*/*")
                                            )
                                        },
                                        onToggleAutoCompile = viewModel::toggleAutoCompile,
                                        onRunNow = viewModel::runPreviewNow,
                                        onBoundsChanged = {
                                            if (dragState.draggingAsset == null) viewModel.updateEditorBounds(it)
                                        }
                                    )
                                }

                                StudioDestination.PREVIEW -> {
                                    WebViewPreviewPane(
                                        compiledHtml = workspace.compiledPreviewHtml,
                                        previewVersion = workspace.previewVersion,
                                        viewportPreset = workspace.viewportPreset,
                                        consoleLogs = workspace.consoleLogs,
                                        isConsoleVisible = workspace.isConsoleVisible,
                                        isDropHovered = dragState.hoveredTarget == DropTarget.WEBVIEW_PREVIEW,
                                        onSelectViewportPreset = viewModel::selectViewportPreset,
                                        onRefresh = viewModel::runPreviewNow,
                                        onToggleConsole = viewModel::toggleConsole,
                                        onClearConsole = viewModel::clearConsole,
                                        onEnterFullscreen = { viewModel.setFullscreenPlay(true) },
                                        onConsoleLog = viewModel::appendConsoleLog,
                                        onBoundsChanged = {
                                            if (dragState.draggingAsset == null) viewModel.updatePreviewBounds(it)
                                        }
                                    )
                                }

                                StudioDestination.ASSETS -> {
                                    AssetsDrawerPane(
                                        assets = workspace.assets,
                                        onAddImageClick = {
                                            imagePickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onAddAudioClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                        onInsertAsset = { viewModel.insertAssetIntoEditor(it) },
                                        onDeleteAsset = viewModel::removeAsset,
                                        onDragStart = viewModel::startAssetDrag,
                                        onDragMove = viewModel::updateAssetDrag,
                                        onDragEnd = viewModel::endAssetDrag,
                                        onDragCancel = viewModel::cancelAssetDrag
                                    )
                                }

                                StudioDestination.PROJECTS -> {
                                    ProjectsPane(
                                        projectsState = projectsState,
                                        activeProjectId = workspace.activeProjectId,
                                        onSelectTemplate = viewModel::loadTemplate,
                                        onOpenProject = viewModel::openProject,
                                        onDeleteProject = viewModel::deleteCloudProject
                                    )
                                }
                            }
                        }

                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            StudioDestination.entries.forEach { dest ->
                                NavigationBarItem(
                                    selected = workspace.activeDestination == dest,
                                    onClick = { viewModel.selectDestination(dest) },
                                    icon = { Icon(destinationIcon(dest), contentDescription = dest.label) },
                                    label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating Drag Ghost Pill
        val activeDragAsset = dragState.draggingAsset
        if (activeDragAsset != null) {
            val density = LocalDensity.current
            Surface(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (dragState.pointerPosition.x - with(density) { 64.dp.toPx() }).roundToInt(),
                            (dragState.pointerPosition.y - with(density) { 28.dp.toPx() }).roundToInt()
                        )
                    },
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(999.dp),
                shadowElevation = 10.dp
            ) {
                Text(
                    text = activeDragAsset.name,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }

    if (showExportSheet) {
        ExportShareSheet(
            title = workspace.title,
            compiledHtml = workspace.compiledExportHtml,
            assetCount = workspace.assets.size,
            isLiveServerRunning = workspace.isLiveServerRunning,
            liveLanUrl = workspace.liveLanUrl,
            liveLocalUrl = workspace.liveLocalUrl,
            onDismiss = { showExportSheet = false },
            onToggleLiveServer = viewModel::toggleLiveWebServer,
            onCopyUrl = { url ->
                copyToClipboard(context, "ThreeForge Web Link", url)
                scope.launch { snackbarHostState.showSnackbar("Copied web link to clipboard") }
            },
            onOpenInBrowser = { url ->
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }.onFailure {
                    scope.launch { snackbarHostState.showSnackbar("No browser app found to open URL") }
                }
            },
            onShareWebLink = { url ->
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "${workspace.title} — Playable Three.js Web Link")
                    putExtra(Intent.EXTRA_TEXT, "Play \"${workspace.title}\" built with ThreeForge:\n$url")
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share Web Link"))
            },
            onCopyDataUrl = {
                val dataUrl = viewModel.buildOfflineDataUrl()
                copyToClipboard(context, "ThreeForge Data URL", dataUrl)
                scope.launch { snackbarHostState.showSnackbar("Copied offline Browser Data URL (${StudioViewModel.formatBytes(dataUrl.length.toLong())})") }
            },
            onSaveHtmlFile = {
                val slug = workspace.title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "threeforge-game" }
                saveHtmlLauncher.launch("$slug.html")
            },
            onShareHtmlFile = {
                shareCompiledHtmlFile(context, workspace.title, workspace.compiledExportHtml) { err ->
                    scope.launch { snackbarHostState.showSnackbar(err) }
                }
            }
        )
    }

    if (showRenameDialog) {
        var draftTitle by remember(workspace.title) { mutableStateOf(workspace.title) }
        var draftDesc by remember(workspace.description) { mutableStateOf(workspace.description) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Project Details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it.take(80) },
                        label = { Text("Game Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftDesc,
                        onValueChange = { draftDesc = it.take(300) },
                        label = { Text("Description") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateTitle(draftTitle)
                        viewModel.updateDescription(draftDesc)
                        showRenameDialog = false
                    }
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Account") },
            text = {
                Text("Signed in as ${userEmail ?: "Google User"}. Sign out of ThreeForge?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    }
                ) {
                    Text("Sign Out", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Stay")
                }
            }
        )
    }
}

@Composable
private fun StudioTopBar(
    title: String,
    isDirty: Boolean,
    isSaving: Boolean,
    onEditTitle: () -> Unit,
    onSaveCloud: () -> Unit,
    onOpenExport: () -> Unit,
    onSignOutClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ViewInAr,
                    contentDescription = "ThreeForge",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(8.dp).size(20.dp)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onEditTitle)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isDirty) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(MaterialTheme.colorScheme.secondary, CircleShape)
                    )
                }
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Rename project",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
            }

            FilledTonalIconButton(
                onClick = onSaveCloud,
                enabled = !isSaving,
                modifier = Modifier.testTag("save_cloud_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.CloudUpload,
                        contentDescription = "Save to Cloud Firestore"
                    )
                }
            }

            FilledTonalIconButton(
                onClick = onOpenExport,
                modifier = Modifier.testTag("open_export_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = "Export Single-File HTML & Web Link"
                )
            }

            IconButton(
                onClick = onSignOutClick,
                modifier = Modifier.testTag("account_menu_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = "Account and Sign Out"
                )
            }
        }
    }
}

@Composable
private fun CompactDropTargetPill(
    label: String,
    isHovered: Boolean,
    onBounds: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .onGloballyPositioned { coords -> onBounds(coords.boundsInWindow()) },
        color = if (isHovered) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (isHovered) 2.dp else 1.dp,
            color = if (isHovered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (isHovered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun destinationIcon(dest: StudioDestination) = when (dest) {
    StudioDestination.EDITOR -> Icons.Filled.Code
    StudioDestination.PREVIEW -> Icons.Filled.PlayCircle
    StudioDestination.ASSETS -> Icons.Filled.PermMedia
    StudioDestination.PROJECTS -> Icons.Filled.Folder
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareCompiledHtmlFile(
    context: Context,
    title: String,
    html: String,
    onError: (String) -> Unit
) {
    runCatching {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "threeforge-game" }
        val outFile = File(exportDir, "$slug.html")
        outFile.writeText(html, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "$title (Three.js Single-File HTML)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Single-File HTML"))
    }.onFailure { err ->
        onError(err.localizedMessage ?: "Failed to share HTML file")
    }
}

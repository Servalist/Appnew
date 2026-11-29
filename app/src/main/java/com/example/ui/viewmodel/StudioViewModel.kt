package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.assets.LocalAssetStore
import com.example.data.compiler.SingleFileHtmlCompiler
import com.example.data.firebase.ProjectRepository
import com.example.data.model.AssetKind
import com.example.data.model.ConsoleEntry
import com.example.data.model.EditorTab
import com.example.data.model.GameProject
import com.example.data.model.LocalAsset
import com.example.data.model.StudioDestination
import com.example.data.model.UiState
import com.example.data.model.ViewportPreset
import com.example.data.server.InstantWebShareServer
import com.example.data.templates.ThreeJsTemplate
import com.example.data.templates.ThreeJsTemplates
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class DropTarget {
    NONE,
    CODE_EDITOR,
    WEBVIEW_PREVIEW
}

data class DragState(
    val draggingAsset: LocalAsset? = null,
    val pointerPosition: Offset = Offset.Zero,
    val editorBounds: Rect = Rect.Zero,
    val previewBounds: Rect = Rect.Zero,
    val hoveredTarget: DropTarget = DropTarget.NONE
)

data class WorkspaceUiState(
    val activeProjectId: String? = null,
    val localWorkspaceKey: String = "draft_${System.currentTimeMillis()}",
    val title: String = ThreeJsTemplates.all.first().name,
    val description: String = ThreeJsTemplates.all.first().description,
    val templateId: String = ThreeJsTemplates.all.first().id,
    val htmlCode: String = ThreeJsTemplates.all.first().htmlCode,
    val cssCode: String = ThreeJsTemplates.all.first().cssCode,
    val jsCode: String = ThreeJsTemplates.all.first().jsCode,
    val assets: List<LocalAsset> = emptyList(),
    val compiledPreviewHtml: String = "",
    val compiledExportHtml: String = "",
    val previewVersion: Int = 1,
    val activeTab: EditorTab = EditorTab.JS,
    val activeDestination: StudioDestination = StudioDestination.EDITOR,
    val viewportPreset: ViewportPreset = ViewportPreset.RESPONSIVE,
    val isFullscreenPlay: Boolean = false,
    val isConsoleVisible: Boolean = false,
    val consoleLogs: List<ConsoleEntry> = emptyList(),
    val isDirty: Boolean = false,
    val isSaving: Boolean = false,
    val isAutoCompileEnabled: Boolean = true,
    val isLiveServerRunning: Boolean = false,
    val liveLanUrl: String = "",
    val liveLocalUrl: String = ""
)

@OptIn(FlowPreview::class)
class StudioViewModel(
    private val repository: ProjectRepository,
    private val assetStore: LocalAssetStore,
    private val webServer: InstantWebShareServer,
    private val currentUserId: String
) : ViewModel() {

    val projectsState: StateFlow<UiState<List<GameProject>>> = repository.observeProjects(currentUserId)
        .map<List<GameProject>, UiState<List<GameProject>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing projects", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load projects"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _workspace = MutableStateFlow(WorkspaceUiState())
    val workspace: StateFlow<WorkspaceUiState> = _workspace.asStateFlow()

    private val _dragState = MutableStateFlow(DragState())
    val dragState: StateFlow<DragState> = _dragState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private val compileTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    private val logCounter = AtomicLong(1L)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    init {
        compileImmediate(incrementPreview = true)
        viewModelScope.launch {
            compileTrigger
                .debounce(450L)
                .collect {
                    if (_workspace.value.isAutoCompileEnabled) {
                        compileImmediate(incrementPreview = true)
                    }
                }
        }
    }

    fun selectDestination(destination: StudioDestination) {
        _workspace.update { it.copy(activeDestination = destination) }
    }

    fun selectEditorTab(tab: EditorTab) {
        _workspace.update { it.copy(activeTab = tab) }
    }

    fun selectViewportPreset(preset: ViewportPreset) {
        _workspace.update { it.copy(viewportPreset = preset) }
    }

    fun toggleConsole() {
        _workspace.update { it.copy(isConsoleVisible = !it.isConsoleVisible) }
    }

    fun clearConsole() {
        _workspace.update { it.copy(consoleLogs = emptyList()) }
    }

    fun setFullscreenPlay(enabled: Boolean) {
        if (enabled) compileImmediate(incrementPreview = true)
        _workspace.update { it.copy(isFullscreenPlay = enabled) }
    }

    fun toggleAutoCompile() {
        val next = !_workspace.value.isAutoCompileEnabled
        _workspace.update { it.copy(isAutoCompileEnabled = next) }
        if (next) compileImmediate(incrementPreview = true)
    }

    fun updateTitle(newTitle: String) {
        _workspace.update { it.copy(title = newTitle.take(80), isDirty = true) }
    }

    fun updateDescription(newDescription: String) {
        _workspace.update { it.copy(description = newDescription.take(300), isDirty = true) }
    }

    fun updateHtmlCode(code: String) {
        _workspace.update { it.copy(htmlCode = code, isDirty = true) }
        compileTrigger.tryEmit(Unit)
    }

    fun updateCssCode(code: String) {
        _workspace.update { it.copy(cssCode = code, isDirty = true) }
        compileTrigger.tryEmit(Unit)
    }

    fun updateJsCode(code: String) {
        _workspace.update { it.copy(jsCode = code, isDirty = true) }
        compileTrigger.tryEmit(Unit)
    }

    fun insertSnippet(snippet: String, tab: EditorTab = _workspace.value.activeTab) {
        when (tab) {
            EditorTab.HTML -> updateHtmlCode(_workspace.value.htmlCode + "\n" + snippet)
            EditorTab.CSS -> updateCssCode(_workspace.value.cssCode + "\n" + snippet)
            EditorTab.JS, EditorTab.OUTPUT -> {
                _workspace.update {
                    it.copy(
                        activeTab = EditorTab.JS,
                        jsCode = it.jsCode + "\n" + snippet,
                        isDirty = true
                    )
                }
                compileTrigger.tryEmit(Unit)
            }
        }
    }

    fun runPreviewNow() {
        compileImmediate(incrementPreview = true)
    }

    fun appendConsoleLog(level: String, message: String) {
        val entry = ConsoleEntry(
            id = logCounter.getAndIncrement(),
            level = level,
            message = message,
            timestamp = timeFormat.format(Date())
        )
        _workspace.update { state ->
            val updated = (state.consoleLogs + entry).takeLast(80)
            state.copy(consoleLogs = updated)
        }
    }

    fun loadTemplate(template: ThreeJsTemplate) {
        val newKey = "draft_${System.currentTimeMillis()}"
        _workspace.update {
            it.copy(
                activeProjectId = null,
                localWorkspaceKey = newKey,
                title = template.name,
                description = template.description,
                templateId = template.id,
                htmlCode = template.htmlCode,
                cssCode = template.cssCode,
                jsCode = template.jsCode,
                assets = emptyList(),
                consoleLogs = emptyList(),
                isDirty = true,
                activeDestination = StudioDestination.EDITOR
            )
        }
        compileImmediate(incrementPreview = true)
        _snackbarEvents.tryEmit("Loaded template: ${template.name}")
    }

    fun openProject(project: GameProject) {
        viewModelScope.launch {
            val loadedAssets = assetStore.loadAssets(project.id)
            _workspace.update {
                it.copy(
                    activeProjectId = project.id,
                    localWorkspaceKey = project.id,
                    title = project.title,
                    description = project.description ?: "",
                    templateId = project.templateId,
                    htmlCode = project.htmlCode,
                    cssCode = project.cssCode,
                    jsCode = project.jsCode,
                    assets = loadedAssets,
                    consoleLogs = emptyList(),
                    isDirty = false,
                    activeDestination = StudioDestination.EDITOR
                )
            }
            compileImmediate(incrementPreview = true)
            _snackbarEvents.tryEmit("Opened \"${project.title}\"")
        }
    }

    fun saveCurrentProjectToCloud() {
        val current = _workspace.value
        if (current.isSaving) return

        viewModelScope.launch {
            _workspace.update { it.copy(isSaving = true) }
            val assetNames = current.assets.map { it.name }.take(30)
            val existingId = current.activeProjectId

            if (existingId == null) {
                val result = repository.createProject(
                    title = current.title,
                    description = current.description,
                    templateId = current.templateId,
                    htmlCode = current.htmlCode,
                    cssCode = current.cssCode,
                    jsCode = current.jsCode,
                    assetNames = assetNames
                )
                result.fold(
                    onSuccess = { newId ->
                        _workspace.update {
                            it.copy(
                                activeProjectId = newId,
                                isDirty = false,
                                isSaving = false
                            )
                        }
                        _snackbarEvents.tryEmit("Saved to Cloud: ${current.title}")
                    },
                    onFailure = { err ->
                        _workspace.update { it.copy(isSaving = false) }
                        _snackbarEvents.tryEmit(err.localizedMessage ?: "Cloud save failed")
                    }
                )
            } else {
                val result = repository.updateProject(
                    projectId = existingId,
                    title = current.title,
                    description = current.description,
                    templateId = current.templateId,
                    htmlCode = current.htmlCode,
                    cssCode = current.cssCode,
                    jsCode = current.jsCode,
                    assetNames = assetNames
                )
                result.fold(
                    onSuccess = {
                        _workspace.update { it.copy(isDirty = false, isSaving = false) }
                        _snackbarEvents.tryEmit("Cloud project updated")
                    },
                    onFailure = { err ->
                        _workspace.update { it.copy(isSaving = false) }
                        _snackbarEvents.tryEmit(err.localizedMessage ?: "Cloud update failed")
                    }
                )
            }
        }
    }

    fun deleteCloudProject(project: GameProject) {
        viewModelScope.launch {
            val result = repository.deleteProject(project.id)
            result.fold(
                onSuccess = {
                    if (_workspace.value.activeProjectId == project.id) {
                        _workspace.update { it.copy(activeProjectId = null, isDirty = true) }
                    }
                    _snackbarEvents.tryEmit("Deleted \"${project.title}\"")
                },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to delete project")
                }
            )
        }
    }

    fun importCodeFromUri(uri: Uri) {
        viewModelScope.launch {
            val result = assetStore.importCodeFile(uri)
            result.fold(
                onSuccess = { bundle ->
                    _workspace.update { state ->
                        val nextTab = when {
                            bundle.jsCode != null && bundle.htmlCode == null -> EditorTab.JS
                            bundle.cssCode != null && bundle.htmlCode == null -> EditorTab.CSS
                            else -> EditorTab.HTML
                        }
                        state.copy(
                            htmlCode = bundle.htmlCode ?: state.htmlCode,
                            cssCode = bundle.cssCode ?: state.cssCode,
                            jsCode = bundle.jsCode ?: state.jsCode,
                            activeTab = nextTab,
                            isDirty = true
                        )
                    }
                    compileImmediate(incrementPreview = true)
                    _snackbarEvents.tryEmit("Imported ${bundle.detectedType} file into studio")
                },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to import file")
                }
            )
        }
    }

    fun importAssetFromUri(uri: Uri, kind: AssetKind) {
        viewModelScope.launch {
            val key = _workspace.value.activeProjectId ?: _workspace.value.localWorkspaceKey
            val result = assetStore.importAsset(key, uri, kind)
            result.fold(
                onSuccess = { asset ->
                    _workspace.update { state ->
                        val updated = (state.assets.filterNot { it.name == asset.name } + asset)
                        state.copy(assets = updated, isDirty = true)
                    }
                    compileImmediate(incrementPreview = true)
                    _snackbarEvents.tryEmit("Added ${asset.name} (${formatBytes(asset.sizeBytes)})")
                },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Asset import failed")
                }
            )
        }
    }

    fun removeAsset(asset: LocalAsset) {
        viewModelScope.launch {
            val key = _workspace.value.activeProjectId ?: _workspace.value.localWorkspaceKey
            val remaining = assetStore.deleteAsset(key, asset.id)
            _workspace.update { it.copy(assets = remaining, isDirty = true) }
            compileImmediate(incrementPreview = true)
            _snackbarEvents.tryEmit("Removed ${asset.name}")
        }
    }

    fun insertAssetIntoEditor(asset: LocalAsset, targetTab: EditorTab = _workspace.value.activeTab) {
        val snippet = buildAssetSnippet(asset, targetTab)
        if (targetTab == EditorTab.HTML) {
            updateHtmlCode(_workspace.value.htmlCode + "\n" + snippet)
        } else {
            _workspace.update {
                it.copy(
                    activeTab = EditorTab.JS,
                    jsCode = it.jsCode + "\n" + snippet,
                    isDirty = true
                )
            }
            compileImmediate(incrementPreview = true)
        }
        _snackbarEvents.tryEmit("Inserted ${asset.name} into ${if (targetTab == EditorTab.HTML) "HTML" else "JS"}")
    }

    // --- Drag and Drop orchestration ---
    fun updateEditorBounds(rect: Rect) {
        _dragState.update { it.copy(editorBounds = rect) }
    }

    fun updatePreviewBounds(rect: Rect) {
        _dragState.update { it.copy(previewBounds = rect) }
    }

    fun startAssetDrag(asset: LocalAsset, initialPosition: Offset) {
        _dragState.update {
            it.copy(
                draggingAsset = asset,
                pointerPosition = initialPosition,
                hoveredTarget = resolveTarget(initialPosition, it.editorBounds, it.previewBounds)
            )
        }
    }

    fun updateAssetDrag(delta: Offset) {
        _dragState.update { state ->
            val nextPos = state.pointerPosition + delta
            state.copy(
                pointerPosition = nextPos,
                hoveredTarget = resolveTarget(nextPos, state.editorBounds, state.previewBounds)
            )
        }
    }

    fun endAssetDrag() {
        val state = _dragState.value
        val asset = state.draggingAsset
        val target = state.hoveredTarget
        _dragState.value = DragState(
            editorBounds = state.editorBounds,
            previewBounds = state.previewBounds
        )

        if (asset != null) {
            when (target) {
                DropTarget.CODE_EDITOR -> insertAssetIntoEditor(asset, _workspace.value.activeTab)
                DropTarget.WEBVIEW_PREVIEW -> {
                    // Inject into JS scene immediately if not already referenced & refresh preview
                    insertAssetIntoEditor(asset, EditorTab.JS)
                    _snackbarEvents.tryEmit("Dropped ${asset.name} into 3D Preview & bound to THREEFORGE_ASSETS")
                }
                DropTarget.NONE -> Unit
            }
        }
    }

    fun cancelAssetDrag() {
        val state = _dragState.value
        _dragState.value = DragState(
            editorBounds = state.editorBounds,
            previewBounds = state.previewBounds
        )
    }

    private fun resolveTarget(pos: Offset, editorRect: Rect, previewRect: Rect): DropTarget {
        return when {
            editorRect != Rect.Zero && editorRect.contains(pos) -> DropTarget.CODE_EDITOR
            previewRect != Rect.Zero && previewRect.contains(pos) -> DropTarget.WEBVIEW_PREVIEW
            else -> DropTarget.NONE
        }
    }

    // --- Instant Web Share Server ---
    fun toggleLiveWebServer() {
        val current = _workspace.value
        if (current.isLiveServerRunning) {
            webServer.stop()
            _workspace.update {
                it.copy(isLiveServerRunning = false, liveLanUrl = "", liveLocalUrl = "")
            }
            _snackbarEvents.tryEmit("Live Web Link stopped")
        } else {
            compileImmediate(incrementPreview = false)
            val exportHtml = _workspace.value.compiledExportHtml
            val lanUrl = webServer.start(exportHtml)
            val localUrl = webServer.currentLocalhostUrl()
            _workspace.update {
                it.copy(
                    isLiveServerRunning = true,
                    liveLanUrl = lanUrl,
                    liveLocalUrl = localUrl
                )
            }
            _snackbarEvents.tryEmit("Live Web Link active at $lanUrl")
        }
    }

    fun buildOfflineDataUrl(): String {
        compileImmediate(incrementPreview = false)
        return SingleFileHtmlCompiler.toDataUrl(_workspace.value.compiledExportHtml)
    }

    private fun compileImmediate(incrementPreview: Boolean) {
        val s = _workspace.value
        val previewHtml = SingleFileHtmlCompiler.compile(
            title = s.title,
            htmlCode = s.htmlCode,
            cssCode = s.cssCode,
            jsCode = s.jsCode,
            assets = s.assets,
            includeAndroidBridge = true
        )
        val exportHtml = SingleFileHtmlCompiler.compile(
            title = s.title,
            htmlCode = s.htmlCode,
            cssCode = s.cssCode,
            jsCode = s.jsCode,
            assets = s.assets,
            includeAndroidBridge = false
        )
        if (webServer.isRunning) {
            webServer.updateHtml(exportHtml)
        }
        _workspace.update {
            it.copy(
                compiledPreviewHtml = previewHtml,
                compiledExportHtml = exportHtml,
                previewVersion = if (incrementPreview) it.previewVersion + 1 else it.previewVersion
            )
        }
    }

    private fun buildAssetSnippet(asset: LocalAsset, tab: EditorTab): String {
        val safeVar = asset.name.substringBeforeLast(".")
            .replace(Regex("[^a-zA-Z0-9_]"), "_")
            .let { if (it.firstOrNull()?.isDigit() == true) "asset_$it" else it }
            .ifBlank { "asset" }
        return if (tab == EditorTab.HTML) {
            when (asset.kind) {
                AssetKind.IMAGE -> "<img src=\"asset:${asset.name}\" alt=\"${asset.name}\" style=\"max-width:96px;border-radius:8px;\" />"
                AssetKind.AUDIO -> "<audio controls src=\"asset:${asset.name}\"></audio>"
            }
        } else {
            when (asset.kind) {
                AssetKind.IMAGE -> """
// Embedded texture asset: ${asset.name}
const tex_$safeVar = new THREE.TextureLoader().load(THREEFORGE_ASSETS['${asset.name}']);
                """.trimIndent()
                AssetKind.AUDIO -> """
// Embedded audio asset: ${asset.name}
const sfx_$safeVar = new Audio(THREEFORGE_ASSETS['${asset.name}']);
// Call sfx_$safeVar.play() on user gesture or game event
                """.trimIndent()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        webServer.stop()
    }

    companion object {
        private const val TAG = "StudioVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun formatBytes(bytes: Long): String {
            return when {
                bytes < 1024 -> "$bytes B"
                bytes < 1024 * 1024 -> "${bytes / 1024} KB"
                else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            }
        }
    }
}

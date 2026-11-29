package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class GameProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Untitled 3D Game",
    val description: String? = null,
    val templateId: String = "neon_cube",
    val htmlCode: String = "",
    val cssCode: String = "",
    val jsCode: String = "",
    val assetNames: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

enum class AssetKind {
    IMAGE,
    AUDIO
}

data class LocalAsset(
    val id: String,
    val name: String,
    val mimeType: String,
    val kind: AssetKind,
    val sizeBytes: Long,
    val dataUri: String,
    val filePath: String
)

enum class EditorTab(val label: String, val extension: String) {
    HTML("HTML", "html"),
    CSS("CSS", "css"),
    JS("JS", "js"),
    OUTPUT("Single HTML", "html")
}

enum class ViewportPreset(val label: String, val aspectRatio: Float?) {
    RESPONSIVE("Full", null),
    MOBILE("9:16", 9f / 16f),
    TABLET("4:3", 4f / 3f),
    WIDESCREEN("16:9", 16f / 9f)
}

enum class StudioDestination(val label: String) {
    EDITOR("Editor"),
    PREVIEW("Preview"),
    ASSETS("Assets"),
    PROJECTS("Projects")
}

data class ConsoleEntry(
    val id: Long,
    val level: String,
    val message: String,
    val timestamp: String
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

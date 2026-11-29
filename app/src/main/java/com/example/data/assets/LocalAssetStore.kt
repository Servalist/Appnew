package com.example.data.assets

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.data.model.AssetKind
import com.example.data.model.LocalAsset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class ImportedCodeBundle(
    val detectedType: String,
    val htmlCode: String? = null,
    val cssCode: String? = null,
    val jsCode: String? = null
)

class LocalAssetStore(private val context: Context) {

    private val maxAssetBytes = 4 * 1024 * 1024L // 4 MB limit for safe Base64 WebView embedding

    private fun projectDir(projectId: String): File {
        val safeKey = projectId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "default" }
        return File(context.filesDir, "threeforge_assets/$safeKey").apply { mkdirs() }
    }

    private fun manifestFile(projectId: String): File = File(projectDir(projectId), "manifest.json")

    suspend fun loadAssets(projectId: String): List<LocalAsset> = withContext(Dispatchers.IO) {
        val manifest = manifestFile(projectId)
        if (!manifest.exists()) return@withContext emptyList()
        try {
            val array = JSONArray(manifest.readText())
            val list = mutableListOf<LocalAsset>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val path = obj.optString("filePath")
                val file = File(path)
                if (!file.exists()) continue
                val mime = obj.optString("mimeType", "application/octet-stream")
                val base64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                val dataUri = "data:$mime;base64,$base64"
                list.add(
                    LocalAsset(
                        id = obj.optString("id"),
                        name = obj.optString("name"),
                        mimeType = mime,
                        kind = if (obj.optString("kind") == AssetKind.AUDIO.name) AssetKind.AUDIO else AssetKind.IMAGE,
                        sizeBytes = file.length(),
                        dataUri = dataUri,
                        filePath = path
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun importAsset(
        projectId: String,
        uri: Uri,
        forcedKind: AssetKind
    ): Result<LocalAsset> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val rawName = queryDisplayName(uri) ?: if (forcedKind == AssetKind.IMAGE) {
                "texture_${System.currentTimeMillis()}.png"
            } else {
                "audio_${System.currentTimeMillis()}.mp3"
            }
            val cleanName = rawName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
            val mime = resolver.getType(uri) ?: when (forcedKind) {
                AssetKind.IMAGE -> "image/png"
                AssetKind.AUDIO -> "audio/mpeg"
            }

            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("Unable to read selected file"))

            if (bytes.size > maxAssetBytes) {
                return@withContext Result.failure(
                    IllegalArgumentException("Asset exceeds 4 MB limit for single-file HTML embedding.")
                )
            }

            val dir = projectDir(projectId)
            val id = UUID.randomUUID().toString().take(8)
            val targetFile = File(dir, "${id}_$cleanName")
            targetFile.writeBytes(bytes)

            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val asset = LocalAsset(
                id = id,
                name = cleanName,
                mimeType = mime,
                kind = forcedKind,
                sizeBytes = bytes.size.toLong(),
                dataUri = "data:$mime;base64,$base64",
                filePath = targetFile.absolutePath
            )

            val current = loadAssets(projectId).filterNot { it.name == cleanName }.toMutableList()
            current.add(asset)
            saveManifest(projectId, current)
            Result.success(asset)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteAsset(projectId: String, assetId: String): List<LocalAsset> = withContext(Dispatchers.IO) {
        val current = loadAssets(projectId)
        val target = current.firstOrNull { it.id == assetId }
        if (target != null) {
            runCatching { File(target.filePath).delete() }
        }
        val remaining = current.filterNot { it.id == assetId }
        saveManifest(projectId, remaining)
        remaining
    }

    suspend fun importCodeFile(uri: Uri): Result<ImportedCodeBundle> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val name = (queryDisplayName(uri) ?: "imported.txt").lowercase()
            val text = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: return@withContext Result.failure(IllegalStateException("Cannot read selected file"))

            val bundle = when {
                name.endsWith(".css") -> ImportedCodeBundle(detectedType = "CSS", cssCode = text)
                name.endsWith(".js") || name.endsWith(".mjs") -> ImportedCodeBundle(detectedType = "JS", jsCode = text)
                name.endsWith(".html") || name.endsWith(".htm") || text.contains("<html", ignoreCase = true) -> {
                    parseHtmlDocument(text)
                }
                else -> ImportedCodeBundle(detectedType = "HTML", htmlCode = text)
            }
            Result.success(bundle)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseHtmlDocument(raw: String): ImportedCodeBundle {
        val styleRegex = Regex("<style[^>]*>([\\s\\S]*?)</style>", RegexOption.IGNORE_CASE)
        val scriptRegex = Regex("<script(?![^>]*\\bsrc=)[^>]*>([\\s\\S]*?)</script>", RegexOption.IGNORE_CASE)
        val bodyRegex = Regex("<body[^>]*>([\\s\\S]*?)</body>", RegexOption.IGNORE_CASE)

        val cssBlocks = styleRegex.findAll(raw).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")
        val jsBlocks = scriptRegex.findAll(raw).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")

        val bodyRaw = bodyRegex.find(raw)?.groupValues?.get(1) ?: raw
        val cleanHtml = bodyRaw
            .replace(styleRegex, "")
            .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
            .trim()

        return ImportedCodeBundle(
            detectedType = "HTML",
            htmlCode = cleanHtml,
            cssCode = cssBlocks.ifEmpty { null },
            jsCode = jsBlocks.ifEmpty { null }
        )
    }

    private fun saveManifest(projectId: String, assets: List<LocalAsset>) {
        val arr = JSONArray()
        assets.forEach { asset ->
            arr.put(
                JSONObject().apply {
                    put("id", asset.id)
                    put("name", asset.name)
                    put("mimeType", asset.mimeType)
                    put("kind", asset.kind.name)
                    put("filePath", asset.filePath)
                }
            )
        }
        manifestFile(projectId).writeText(arr.toString())
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    }
}

package com.example.data.firebase

import com.example.data.model.GameProject
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ProjectRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeProjects(userId: String): Flow<List<GameProject>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/projects"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GameProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProject(
        title: String,
        description: String?,
        templateId: String,
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        assetNames: List<String>
    ): Result<String> {
        val uidPreview = auth.currentUser?.uid ?: "unauthenticated"
        var docPath = "users/$uidPreview/projects"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().ifBlank { "Untitled 3D Game" }.take(80)
            val cleanDesc = description?.trim()?.take(300)?.ifBlank { null }
            val cleanTemplate = templateId.trim().ifBlank { "blank" }.take(64)
            val boundedAssets = assetNames.take(30)

            require(htmlCode.length <= 100_000) { "HTML code exceeds 100 KB limit." }
            require(cssCode.length <= 100_000) { "CSS code exceeds 100 KB limit." }
            require(jsCode.length <= 200_000) { "JavaScript code exceeds 200 KB limit." }

            val docRef = db.collection("users").document(uid).collection("projects").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "description" to cleanDesc,
                "templateId" to cleanTemplate,
                "htmlCode" to htmlCode,
                "cssCode" to cssCode,
                "jsCode" to jsCode,
                "assetNames" to boundedAssets,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProject(
        projectId: String,
        title: String,
        description: String?,
        templateId: String,
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        assetNames: List<String>
    ): Result<Unit> {
        val uidPreview = auth.currentUser?.uid ?: "unauthenticated"
        var docPath = "users/$uidPreview/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank for update" }
            val cleanTitle = title.trim().ifBlank { "Untitled 3D Game" }.take(80)
            val cleanDesc = (description?.trim() ?: "").take(300)
            val cleanTemplate = templateId.trim().ifBlank { "blank" }.take(64)
            val boundedAssets = assetNames.take(30)

            require(htmlCode.length <= 100_000) { "HTML code exceeds 100 KB limit." }
            require(cssCode.length <= 100_000) { "CSS code exceeds 100 KB limit." }
            require(jsCode.length <= 200_000) { "JavaScript code exceeds 200 KB limit." }

            val docRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
            docPath = docRef.path

            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "description" to cleanDesc,
                    "templateId" to cleanTemplate,
                    "htmlCode" to htmlCode,
                    "cssCode" to cssCode,
                    "jsCode" to jsCode,
                    "assetNames" to boundedAssets,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        val uidPreview = auth.currentUser?.uid ?: "unauthenticated"
        var docPath = "users/$uidPreview/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val docRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}

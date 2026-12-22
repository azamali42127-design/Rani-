package com.example.data

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

private const val TASKS_COLLECTION = "rani_tasks"
private const val ERROR_TAG = "FirestoreError"

enum class RaniTaskStatus(val wireValue: String) {
    PENDING("pending"),
    RUNNING("running"),
    DONE("done"),
    FAILED("failed");

    companion object {
        fun fromWire(raw: String?): RaniTaskStatus =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class RaniTaskResultType(val wireValue: String) {
    TEXT("text"),
    IMAGE("image"),
    VIDEO("video"),
    FILE("file"),
    LINK("link");

    companion object {
        fun fromWire(raw: String?): RaniTaskResultType? =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) }
    }
}

enum class FirestoreOperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

@Keep
@IgnoreExtraProperties
data class RaniTaskRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val prompt: String = "",
    val selectedEngine: String = "general_worker",
    val status: String = RaniTaskStatus.PENDING.wireValue,
    val resultType: String? = null,
    val resultSummary: String? = null,
    val resultUrl: String? = null,
    val errorMessage: String? = null,
    val requiresApproval: Boolean = false,
    val seenByUser: Boolean = false,
    val serverUsed: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
    val completedAt: Timestamp? = null
) {
    val statusEnum: RaniTaskStatus get() = RaniTaskStatus.fromWire(status)
    val resultTypeEnum: RaniTaskResultType? get() = RaniTaskResultType.fromWire(resultType)
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: FirestoreOperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = try {
        FirebaseAuth.getInstance().currentUser
    } catch (_: Exception) {
        null
    }

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e(ERROR_TAG, "Firestore Error: $jsonString")
    return jsonString
}

/**
 * Firestore repository backed strictly by the named provisioned database ID.
 * Never uses parameterless Firebase.firestore / FirebaseFirestore.getInstance().
 */
class RaniTaskRepository(context: Context) {

    private val databaseId: String = context.applicationContext.getString(R.string.firestore_database_id)
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(databaseId)

    private fun requireUserId(): String {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Google Sign-In required to save tasks in Firestore rani_tasks.")
        }
        return uid
    }

    fun currentUserIdOrNull(): String? = try {
        FirebaseAuth.getInstance().currentUser?.uid?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }

    /**
     * Real-time observer strictly scoped to the signed-in owner UID.
     */
    fun observeTasksForCurrentUser(
        onError: (String) -> Unit = {}
    ): Flow<List<RaniTaskRecord>> {
        val uid = currentUserIdOrNull() ?: return emptyFlow()
        val path = TASKS_COLLECTION
        return firestore.collection(path)
            .whereEqualTo("userId", uid)
            .limit(50)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toRaniTaskRecordSafely()
                }.sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
            }
            .catch { error ->
                val firestoreErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (error is CancellationException && firestoreErr == null) {
                    throw error
                }
                handleFirestoreError(error, FirestoreOperationType.LIST, path)
                onError(firestoreErr?.message ?: error.message ?: "Failed to load rani_tasks.")
                emit(emptyList())
            }
    }

    /**
     * Creates a new task document strictly in 'pending' status using server timestamps.
     * Never writes @DocumentId 'id' or explicit null optional values.
     */
    suspend fun createPendingTask(
        prompt: String,
        selectedEngine: String,
        requiresApproval: Boolean
    ): Result<String> {
        val cleanPrompt = prompt.trim().take(2000)
        val cleanEngine = selectedEngine.trim().ifBlank { "general_worker" }.take(64)
        if (cleanPrompt.isEmpty()) {
            return Result.failure(IllegalArgumentException("Task prompt cannot be empty."))
        }
        val docRef = firestore.collection(TASKS_COLLECTION).document()
        val path = "$TASKS_COLLECTION/${docRef.id}"
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "userId" to uid,
                "prompt" to cleanPrompt,
                "selectedEngine" to cleanEngine,
                "status" to RaniTaskStatus.PENDING.wireValue,
                "requiresApproval" to requiresApproval,
                "seenByUser" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markTaskRunning(
        taskId: String,
        serverUsed: String? = null
    ): Result<Unit> {
        val path = "$TASKS_COLLECTION/$taskId"
        return try {
            requireUserId()
            val updateMap = mutableMapOf<String, Any>(
                "status" to RaniTaskStatus.RUNNING.wireValue,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!serverUsed.isNullOrBlank()) {
                updateMap["serverUsed"] = serverUsed.take(120)
            }
            firestore.document(path).update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markTaskDone(
        taskId: String,
        resultType: RaniTaskResultType,
        resultSummary: String,
        resultUrl: String? = null,
        serverUsed: String? = null
    ): Result<Unit> {
        val path = "$TASKS_COLLECTION/$taskId"
        return try {
            requireUserId()
            val updateMap = mutableMapOf<String, Any>(
                "status" to RaniTaskStatus.DONE.wireValue,
                "resultType" to resultType.wireValue,
                "resultSummary" to resultSummary.trim().take(4000),
                "seenByUser" to false,
                "updatedAt" to FieldValue.serverTimestamp(),
                "completedAt" to FieldValue.serverTimestamp()
            )
            if (!resultUrl.isNullOrBlank() && resultUrl.startsWith("https://")) {
                updateMap["resultUrl"] = resultUrl.trim().take(2000)
            }
            if (!serverUsed.isNullOrBlank()) {
                updateMap["serverUsed"] = serverUsed.trim().take(120)
            }
            firestore.document(path).update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markTaskFailed(
        taskId: String,
        errorMessage: String,
        serverUsed: String? = null
    ): Result<Unit> {
        val path = "$TASKS_COLLECTION/$taskId"
        return try {
            requireUserId()
            val updateMap = mutableMapOf<String, Any>(
                "status" to RaniTaskStatus.FAILED.wireValue,
                "errorMessage" to errorMessage.trim().ifBlank { "Unknown execution error." }.take(1500),
                "seenByUser" to false,
                "updatedAt" to FieldValue.serverTimestamp(),
                "completedAt" to FieldValue.serverTimestamp()
            )
            if (!serverUsed.isNullOrBlank()) {
                updateMap["serverUsed"] = serverUsed.trim().take(120)
            }
            firestore.document(path).update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markTaskSeen(taskId: String): Result<Unit> {
        val path = "$TASKS_COLLECTION/$taskId"
        return try {
            requireUserId()
            firestore.document(path).update(
                mapOf(
                    "seenByUser" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> {
        val path = "$TASKS_COLLECTION/$taskId"
        return try {
            requireUserId()
            firestore.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun DocumentSnapshot.toRaniTaskRecordSafely(): RaniTaskRecord? {
        return try {
            toObject(RaniTaskRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: Exception) {
            Log.w(ERROR_TAG, "Skipping malformed rani_tasks doc $id", e)
            null
        }
    }
}

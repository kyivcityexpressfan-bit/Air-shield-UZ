package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MonitoringRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Потрібна авторизація через Google перед доступом до Firestore.")
    }

    fun observeLeaderboard(): Flow<List<LeaderboardEntry>> = flow {
        val uid = requireUserId()
        val path = "leaderboard"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LeaderboardEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedWith(
                        compareByDescending<LeaderboardEntry> { it.bestScore }
                            .thenByDescending { it.highestLevel }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyLeaderboardEntry(userId: String): Flow<LeaderboardEntry?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "leaderboard/$userId"
        emitAll(
            db.collection("leaderboard")
                .document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            LeaderboardEntry::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyShiftRuns(userId: String): Flow<List<ShiftRunRecord>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/runs"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("runs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ShiftRunRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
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

    suspend fun submitShiftResult(
        callsign: String,
        score: Int,
        levelReached: Int,
        trainsSaved: Int,
        threatsNeutralized: Int,
        hitsTaken: Int,
        durationSeconds: Int,
    ): Result<Unit> {
        val safeUid = auth.currentUser?.uid ?: "unauthenticated"
        var currentPath = "users/$safeUid/runs"
        return try {
            val uid = requireUserId()
            val sanitizedCallsign = sanitizeCallsign(callsign)
            val safeScore = score.coerceIn(0, 10_000_000)
            val safeLevel = levelReached.coerceIn(1, 999)
            val safeSaved = trainsSaved.coerceIn(0, 100_000)
            val safeNeutralized = threatsNeutralized.coerceIn(0, 100_000)
            val safeHits = hitsTaken.coerceIn(0, 1000)
            val safeDuration = durationSeconds.coerceIn(0, 86_400)

            // 1. Save personal shift run record
            val runRef = db.collection("users").document(uid).collection("runs").document()
            currentPath = runRef.path
            runRef.set(
                mapOf(
                    "userId" to uid,
                    "score" to safeScore,
                    "levelReached" to safeLevel,
                    "trainsSaved" to safeSaved,
                    "threatsNeutralized" to safeNeutralized,
                    "hitsTaken" to safeHits,
                    "durationSeconds" to safeDuration,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            // 2. Create or update personal best on global leaderboard
            val lbRef = db.collection("leaderboard").document(uid)
            currentPath = lbRef.path
            val existingSnapshot = lbRef.get().await()
            if (!existingSnapshot.exists()) {
                lbRef.set(
                    mapOf(
                        "userId" to uid,
                        "callsign" to sanitizedCallsign,
                        "bestScore" to safeScore,
                        "highestLevel" to safeLevel,
                        "trainsSaved" to safeSaved,
                        "threatsNeutralized" to safeNeutralized,
                        "visibility" to "PUBLIC",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val prevScore = (existingSnapshot.getLong("bestScore") ?: 0L).toInt()
                val prevLevel = (existingSnapshot.getLong("highestLevel") ?: 1L).toInt()
                val prevSaved = (existingSnapshot.getLong("trainsSaved") ?: 0L).toInt()
                val prevNeutralized = (existingSnapshot.getLong("threatsNeutralized") ?: 0L).toInt()

                val updates = mutableMapOf<String, Any>(
                    "callsign" to sanitizedCallsign,
                    "bestScore" to maxOf(prevScore, safeScore),
                    "highestLevel" to maxOf(prevLevel, safeLevel),
                    "trainsSaved" to (prevSaved + safeSaved).coerceAtMost(100_000),
                    "threatsNeutralized" to (prevNeutralized + safeNeutralized).coerceAtMost(100_000),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                lbRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun updateCallsign(newCallsign: String): Result<Unit> {
        val safeUid = auth.currentUser?.uid ?: "unauthenticated"
        val docPath = "leaderboard/$safeUid"
        return try {
            val uid = requireUserId()
            val sanitized = sanitizeCallsign(newCallsign)
            val docRef = db.collection("leaderboard").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "callsign" to sanitized,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "callsign" to sanitized,
                        "bestScore" to 0,
                        "highestLevel" to 1,
                        "trainsSaved" to 0,
                        "threatsNeutralized" to 0,
                        "visibility" to "PUBLIC",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        fun sanitizeCallsign(raw: String): String {
            val trimmed = raw.trim().replace(Regex("\\s+"), " ")
            return when {
                trimmed.length < 2 -> "Диспетчер-УЗ"
                trimmed.length > 30 -> trimmed.take(30)
                else -> trimmed
            }
        }
    }
}

package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.model.GameDossier
import com.example.model.GameSummary
import com.example.model.normalizeGameId
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.ThemeMode
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreGameRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun sanitizeId(raw: String): String =
        raw.trim()
            .lowercase()
            .replace(Regex("[^a-zA-Z0-9_\\-]+"), "-")
            .trim('-')
            .take(120)
            .ifBlank { "item" }

    fun observeProfile(): Flow<FirestoreUserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    val parsed = snapshot.toObject(
                        FirestoreUserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    parsed?.copy(
                        isPro = snapshot.getBoolean("isPro") ?: parsed.isPro,
                        accentTheme = snapshot.getString("accentTheme") ?: parsed.accentTheme
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeSavedGames(): Flow<List<GameSummary>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/savedGames"
        emitAll(
            db.collection("users").document(uid).collection("savedGames")
                .orderBy("lastViewedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreSavedGame::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toSummary() }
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

    fun observeSearchHistory(): Flow<List<String>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/searchHistory"
        emitAll(
            db.collection("users").document(uid).collection("searchHistory")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(12)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreSearchHistory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.query }.filter { it.isNotBlank() }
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

    suspend fun ensureUserProfile(
        defaultTheme: ThemeMode,
        defaultAccent: AccentTheme = AccentTheme.LIME
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val displayName = (auth.currentUser?.displayName?.trim().takeUnless { it.isNullOrEmpty() } ?: "Player")
                .take(100)
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "themeMode" to defaultTheme.name,
                    "isPro" to false,
                    "accentTheme" to defaultAccent.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateThemeMode(mode: ThemeMode): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "themeMode" to mode.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val displayName = (auth.currentUser?.displayName?.trim().takeUnless { it.isNullOrEmpty() } ?: "Player")
                    .take(100)
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName,
                        "themeMode" to mode.name,
                        "isPro" to false,
                        "accentTheme" to AccentTheme.LIME.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun updateIsPro(isPro: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "isPro" to isPro,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val displayName = (auth.currentUser?.displayName?.trim().takeUnless { it.isNullOrEmpty() } ?: "Player")
                    .take(100)
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName,
                        "themeMode" to ThemeMode.DARK.name,
                        "isPro" to isPro,
                        "accentTheme" to AccentTheme.LIME.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun updateAccentTheme(accent: AccentTheme): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "accentTheme" to accent.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val displayName = (auth.currentUser?.displayName?.trim().takeUnless { it.isNullOrEmpty() } ?: "Player")
                    .take(100)
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName,
                        "themeMode" to ThemeMode.DARK.name,
                        "isPro" to false,
                        "accentTheme" to accent.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun upsertSavedGame(
        dossier: GameDossier,
        bookmarkedOverride: Boolean? = null
    ): Result<Boolean> {
        val gameId = sanitizeId(dossier.id)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/savedGames/$gameId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("savedGames").document(gameId)
            docPath = docRef.path
            val existing = docRef.get().await()
            val currentBookmarked = existing.getBoolean("bookmarked") ?: false
            val targetBookmarked = bookmarkedOverride ?: currentBookmarked

            val boundedGenres = dossier.genres.map { it.take(40) }.filter { it.isNotBlank() }.take(8)
            val boundedPlatforms = dossier.platforms.map { it.take(40) }.filter { it.isNotBlank() }.take(12)
            val safeCriticScore = dossier.criticScore?.takeIf { it in 1..100 }
            val safeUserScore = dossier.userScore?.takeIf { it in 0.0..10.0 }

            if (existing.exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "title" to dossier.title.trim().take(160).ifBlank { "Game" },
                    "releaseDate" to dossier.releaseDate.take(60),
                    "releaseYear" to dossier.releaseYear.take(12),
                    "developer" to dossier.developer.take(120),
                    "primaryGenre" to (dossier.genres.firstOrNull() ?: "Game").take(60),
                    "genres" to boundedGenres,
                    "platforms" to boundedPlatforms,
                    "shortSummary" to dossier.tagline.ifBlank { dossier.overview }.take(500),
                    "bookmarked" to targetBookmarked,
                    "customList" to (existing.getString("customList") ?: "").take(40),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastViewedAt" to FieldValue.serverTimestamp()
                )
                if (safeCriticScore != null) updates["criticScore"] = safeCriticScore
                if (safeUserScore != null) updates["userScore"] = safeUserScore
                docRef.update(updates.filterValues { it != null }).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "title" to dossier.title.trim().take(160).ifBlank { "Game" },
                    "releaseDate" to dossier.releaseDate.take(60),
                    "releaseYear" to dossier.releaseYear.take(12),
                    "developer" to dossier.developer.take(120),
                    "primaryGenre" to (dossier.genres.firstOrNull() ?: "Game").take(60),
                    "genres" to boundedGenres,
                    "platforms" to boundedPlatforms,
                    "shortSummary" to dossier.tagline.ifBlank { dossier.overview }.take(500),
                    "bookmarked" to targetBookmarked,
                    "customList" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastViewedAt" to FieldValue.serverTimestamp()
                )
                if (safeCriticScore != null) payload["criticScore"] = safeCriticScore
                if (safeUserScore != null) payload["userScore"] = safeUserScore
                docRef.set(payload.filterValues { it != null }).await()
            }
            Result.success(targetBookmarked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setCustomList(gameId: String, listName: String): Result<Unit> {
        val safeId = sanitizeId(gameId)
        val cleanList = listName.trim().take(40)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/savedGames/$safeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("savedGames").document(safeId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "customList" to cleanList,
                    "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun setBookmarked(gameId: String, bookmarked: Boolean): Result<Unit> {
        val safeId = sanitizeId(gameId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/savedGames/$safeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("savedGames").document(safeId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "bookmarked" to bookmarked,
                    "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun recordSearchQuery(rawQuery: String): Result<Unit> {
        val trimmed = rawQuery.trim().take(160)
        if (trimmed.isEmpty()) return Result.success(Unit)
        val searchId = sanitizeId(normalizeGameId(trimmed))
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/searchHistory/$searchId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("searchHistory").document(searchId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "query" to trimmed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "query" to trimmed,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSearchQuery(rawQuery: String): Result<Unit> {
        val searchId = sanitizeId(normalizeGameId(rawQuery))
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/searchHistory/$searchId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("searchHistory").document(searchId)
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

    suspend fun clearSearchHistory(): Result<Unit> {
        var colPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/searchHistory"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid).collection("searchHistory")
            colPath = colRef.path
            val snap = colRef.get().await()
            if (!snap.isEmpty) {
                val batch = db.batch()
                snap.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, colPath)
            Result.failure(e)
        }
    }

    suspend fun fetchAppVersionConfig(preferServer: Boolean = false): Result<AppUpdateInfo?> {
        val docPath = "app_config/version"
        val dbId = db.app.name + "/" + db.firestoreSettings.host
        return try {
            requireUserId()
            val docRef = db.collection("app_config").document("version")
            val snapshot = if (preferServer) {
                try {
                    docRef.get(Source.SERVER).await()
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                        docRef.get(Source.DEFAULT).await()
                    } else {
                        throw e
                    }
                }
            } else {
                docRef.get(Source.DEFAULT).await()
            }
            if (!snapshot.exists()) {
                return Result.success(null)
            }
            val versionCode = parseVersionCode(snapshot.get("latestVersionCode"))
            val versionName = snapshot.readSafeString("latestVersionName")
            val whatsNew = snapshot.readSafeString("whatsNew")
            val directApkUrl = snapshot.readSafeString("directApkUrl")
            val forceUpdate = snapshot.readSafeBoolean("forceUpdate")
            Result.success(
                AppUpdateInfo(
                    latestVersionCode = versionCode,
                    latestVersionName = versionName,
                    whatsNew = whatsNew,
                    directApkUrl = directApkUrl,
                    forceUpdate = forceUpdate
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e(
                "AppUpdate",
                "Failed reading $docPath on db=$dbId: ${e::class.java.simpleName}: ${e.message}",
                e
            )
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    private fun parseVersionCode(raw: Any?): Int = when (raw) {
        is Long -> raw.toInt()
        is Int -> raw
        is Double -> raw.toInt()
        is Float -> raw.toInt()
        is Number -> raw.toInt()
        is String -> {
            val trimmed = raw.trim()
            trimmed.toLongOrNull()?.toInt() ?: trimmed.toDoubleOrNull()?.toInt() ?: 0
        }
        else -> 0
    }

    private fun DocumentSnapshot.readSafeString(field: String): String = when (val raw = get(field)) {
        is String -> raw.trim()
        is Long -> raw.toString()
        is Int -> raw.toString()
        is Double -> if (raw % 1.0 == 0.0) raw.toLong().toString() else raw.toString()
        is Number -> raw.toString()
        is Boolean -> raw.toString()
        else -> ""
    }

    private fun DocumentSnapshot.readSafeBoolean(field: String): Boolean = when (val raw = get(field)) {
        is Boolean -> raw
        is String -> raw.trim().equals("true", ignoreCase = true)
        is Number -> raw.toInt() != 0
        else -> false
    }

    private fun FirestoreSavedGame.toSummary(): GameSummary = GameSummary(
        id = id.ifBlank { normalizeGameId(title) },
        title = title,
        releaseDate = releaseDate,
        releaseYear = releaseYear,
        developer = developer,
        primaryGenre = primaryGenre,
        genres = genres,
        platforms = platforms,
        criticScore = criticScore?.toInt()?.takeIf { it in 1..100 },
        userScore = userScore?.takeIf { it in 0.0..10.0 },
        shortSummary = shortSummary,
        isBookmarked = bookmarked,
        isCached = true,
        customList = customList.trim()
    )
}

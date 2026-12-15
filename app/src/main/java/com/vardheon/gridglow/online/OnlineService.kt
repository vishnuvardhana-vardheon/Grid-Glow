package com.vardheon.gridglow.online

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.vardheon.gridglow.data.Prefs
import com.vardheon.gridglow.game.GameMode
import kotlinx.coroutines.tasks.await

data class LeaderEntry(val uid: String, val name: String, val score: Int, val isMe: Boolean)
data class Profile(val uid: String, val name: String, val photo: String?)

/**
 * Google sign-in (Credential Manager -> Firebase Auth), Firestore leaderboards
 * and cloud save. Every call is a safe no-op when Firebase isn't configured.
 */
class OnlineService(private val appContext: Context, private val prefs: Prefs) {

    val enabled get() = FirebaseState.available
    private val auth get() = if (enabled) FirebaseAuth.getInstance() else null
    private val db get() = if (enabled) FirebaseFirestore.getInstance() else null

    fun profile(): Profile? = auth?.currentUser?.takeIf { !it.isAnonymous }?.let {
        Profile(it.uid, it.displayName ?: prefs.playerName.ifBlank { "Player" }, it.photoUrl?.toString())
    }

    private fun webClientId(): String? {
        val id = appContext.resources.getIdentifier("default_web_client_id", "string", appContext.packageName)
        return if (id != 0) appContext.getString(id) else null
    }

    val signInAvailable get() = enabled && webClientId() != null

    /** Shows the Google account picker and signs into Firebase. */
    suspend fun signInWithGoogle(activity: Activity): Result<Profile> = runCatching {
        val clientId = webClientId() ?: error("Sign-in is not configured")
        val cm = CredentialManager.create(activity)
        val response = try {
            // Fast path: previously authorised accounts / one-tap.
            cm.getCredential(activity, GetCredentialRequest.Builder()
                .addCredentialOption(GetGoogleIdOption.Builder()
                    .setServerClientId(clientId)
                    .setFilterByAuthorizedAccounts(false)
                    .setAutoSelectEnabled(true)
                    .build())
                .build())
        } catch (e: Exception) {
            // Fallback: full "Sign in with Google" button flow.
            cm.getCredential(activity, GetCredentialRequest.Builder()
                .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
                .build())
        }
        val cred = response.credential
        require(cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "Unexpected credential" }
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        val result = auth!!.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        val u = result.user!!
        prefs.playerName = u.displayName ?: "Player"
        Analytics.log("login", "method" to "google")
        syncCloud()
        Profile(u.uid, prefs.playerName, u.photoUrl?.toString())
    }

    suspend fun signOut() {
        runCatching { auth?.signOut() }
        runCatching { CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest()) }
    }

    /** Play policy: users who can create an account must be able to delete it in-app. */
    suspend fun deleteAccount(): Result<Unit> = runCatching {
        val u = auth?.currentUser ?: return@runCatching
        val d = db!!
        val boards = listOf(GameMode.CLASSIC.id, GameMode.BLITZ.id, dailyBoard(), weeklyBoard(), "stars")
        for (b in boards) runCatching { d.collection("leaderboards").document(b).collection("scores").document(u.uid).delete().await() }
        runCatching { d.collection("users").document(u.uid).delete().await() }
        u.delete().await()
        signOut()
    }

    fun dailyBoard() = "daily_${GameMode.todayKey()}"
    fun weeklyBoard() = "weekly_${GameMode.weekKey()}"

    /** Writes the score only if it beats the stored one (rules enforce the same). */
    suspend fun submitScore(board: String, score: Int) {
        val u = auth?.currentUser ?: return
        if (u.isAnonymous || score <= 0) return
        runCatching {
            val ref = db!!.collection("leaderboards").document(board).collection("scores").document(u.uid)
            db!!.runTransaction { tx ->
                val cur = tx.get(ref).getLong("score") ?: 0L
                if (score > cur) tx.set(ref, mapOf(
                    "name" to (u.displayName ?: prefs.playerName.ifBlank { "Player" }).take(24),
                    "score" to score.toLong(),
                    "photo" to (u.photoUrl?.toString() ?: ""),
                    "ts" to FieldValue.serverTimestamp(),
                ))
            }.await()
        }.onFailure { Log.w("GridGlow", "submitScore failed", it) }
    }

    suspend fun topScores(board: String, limit: Long = 50): List<LeaderEntry> {
        val d = db ?: return emptyList()
        val me = auth?.currentUser?.uid
        return runCatching {
            d.collection("leaderboards").document(board).collection("scores")
                .orderBy("score", Query.Direction.DESCENDING).limit(limit).get().await()
                .documents.map { LeaderEntry(it.id, it.getString("name") ?: "Player", (it.getLong("score") ?: 0L).toInt(), it.id == me) }
        }.getOrDefault(emptyList())
    }

    /** Merges local and cloud progress (max of each value) both ways. */
    suspend fun syncCloud() {
        val u = auth?.currentUser ?: return
        if (u.isAnonymous) return
        runCatching {
            val ref = db!!.collection("users").document(u.uid)
            val snap = ref.get().await()
            if (snap.exists()) {
                GameMode.entries.forEach { m ->
                    val cloud = (snap.getLong("best_${m.id}") ?: 0L).toInt()
                    if (cloud > prefs.best(m)) prefs.setBest(m, cloud)
                }
                val cloudCoins = (snap.getLong("coins") ?: 0L).toInt()
                if (cloudCoins > prefs.coins) prefs.coins = cloudCoins
                @Suppress("UNCHECKED_CAST")
                (snap.get("themes") as? List<String>)?.forEach { prefs.grantTheme(it) }
                if (snap.getBoolean("adsRemoved") == true) prefs.adsRemoved = true
                @Suppress("UNCHECKED_CAST")
                (snap.get("levels") as? Map<String, Long>)?.forEach { (k, v) -> k.toIntOrNull()?.let { prefs.setLevelStars(it, v.toInt()) } }
            }
            val levels = (1 until prefs.unlockedLevel()).associate { it.toString() to prefs.levelStars(it) }
            ref.set(mapOf(
                "name" to (u.displayName ?: "Player"),
                "coins" to prefs.coins,
                "themes" to prefs.ownedThemes().toList(),
                "adsRemoved" to prefs.adsRemoved,
                "levels" to levels,
                "updated" to FieldValue.serverTimestamp(),
            ) + GameMode.entries.associate { "best_${it.id}" to prefs.best(it) }, SetOptions.merge()).await()
        }.onFailure { Log.w("GridGlow", "syncCloud failed", it) }
    }
}

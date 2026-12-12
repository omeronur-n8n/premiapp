package com.omer.premiapp

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.tasks.await

data class Profile(
    val name: String,
    val email: String?,
    val photoUrl: String?,
    val isGuest: Boolean,
)

object Auth {

    /** google-services.json ile derlendiyse Firebase hazırdır. */
    fun available(ctx: Context) = FirebaseApp.getApps(ctx).isNotEmpty() && webClientId(ctx) != null

    fun user(ctx: Context): FirebaseUser? =
        if (FirebaseApp.getApps(ctx).isNotEmpty()) FirebaseAuth.getInstance().currentUser else null

    fun uid(ctx: Context): String? = user(ctx)?.uid

    private fun webClientId(ctx: Context): String? {
        val id = ctx.resources.getIdentifier("default_web_client_id", "string", ctx.packageName)
        return if (id != 0) ctx.getString(id) else null
    }

    suspend fun signInWithGoogle(activity: Activity): FirebaseUser {
        val clientId = webClientId(activity)
            ?: throw IllegalStateException("Firebase henüz bağlanmadı")
        val option = GetSignInWithGoogleOption.Builder(clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = CredentialManager.create(activity).getCredential(activity, request)
        val cred = result.credential
        if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw IllegalStateException("Google hesabı alınamadı")
        }
        val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
        val auth = FirebaseAuth.getInstance()
            .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
            .await()
        return auth.user ?: throw IllegalStateException("Giriş tamamlanamadı")
    }

    suspend fun signOut(ctx: Context) {
        if (FirebaseApp.getApps(ctx).isNotEmpty()) FirebaseAuth.getInstance().signOut()
        runCatching { CredentialManager.create(ctx).clearCredentialState(ClearCredentialStateRequest()) }
        Session.setGuest(ctx, false)
    }

    fun profile(ctx: Context): Profile? {
        val u = user(ctx)
        if (u != null) {
            return Profile(
                name = u.displayName ?: u.email?.substringBefore('@') ?: "Kullanıcı",
                email = u.email,
                photoUrl = u.photoUrl?.toString()?.replace("s96-c", "s256-c"),
                isGuest = false,
            )
        }
        if (Session.isGuest(ctx)) {
            return Profile(Session.guestName(ctx), null, null, true)
        }
        return null
    }
}

/** Uygulama ayarları ve misafir oturumu. */
object Session {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("premi_session", Context.MODE_PRIVATE)

    fun isGuest(ctx: Context) = sp(ctx).getBoolean("guest", false)
    fun setGuest(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("guest", v).apply()

    fun guestName(ctx: Context): String = sp(ctx).getString("guest_name", null) ?: "Misafir"
    fun setGuestName(ctx: Context, v: String) = sp(ctx).edit().putString("guest_name", v).apply()

    fun remindersOn(ctx: Context) = sp(ctx).getBoolean("reminders", true)
    fun setRemindersOn(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("reminders", v).apply()

    /** Aylık bütçe (TL); 0 = kapalı. */
    fun budget(ctx: Context): Double = sp(ctx).getFloat("budget", 0f).toDouble()
    fun setBudget(ctx: Context, v: Double) = sp(ctx).edit().putFloat("budget", v.toFloat()).apply()

    /** Bütçe aşımı bildirimi gönderildi mi (tekrar etmesin diye). */
    fun overBudgetNotified(ctx: Context) = sp(ctx).getBoolean("over_budget", false)
    fun setOverBudgetNotified(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("over_budget", v).apply()

    /** Kullanılmayan uygulama uyarısı eşiği (gün). */
    const val UNUSED_DAYS = 30

    fun lastReminderDay(ctx: Context) = sp(ctx).getLong("last_reminder_day", -1)
    fun setLastReminderDay(ctx: Context, v: Long) = sp(ctx).edit().putLong("last_reminder_day", v).apply()
}

package com.omer.premiapp

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.fragment.app.FragmentActivity
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omer.premiapp.ui.EditScreen
import com.omer.premiapp.ui.HomeScreen
import com.omer.premiapp.ui.LoginScreen
import com.omer.premiapp.ui.PremiTheme
import com.omer.premiapp.ui.ProfileScreen
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen
    data object Profile : Screen
    data class Edit(val sub: Sub?) : Screen
    data class Insights(val tab: com.omer.premiapp.ui.InsightTab) : Screen
}

class MainActivity : FragmentActivity() {
    /** Kilit ekranı gösteriliyor mu. */
    private val locked = mutableStateOf(false)
    private var stoppedAt = 0L
    private var authenticating = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        locked.value = AppLock.enabled(this)
        setContent {
            PremiTheme {
                if (locked.value) LockScreen(onUnlock = ::unlock) else App(this)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (AppLock.enabled(this) && !authenticating && stoppedAt > 0 &&
            System.currentTimeMillis() - stoppedAt > AppLock.RELOCK_AFTER_MS
        ) locked.value = true
    }

    override fun onStop() {
        super.onStop()
        if (!authenticating) stoppedAt = System.currentTimeMillis()
    }

    fun unlock() {
        if (authenticating) return
        authenticating = true
        AppLock.prompt(
            this,
            onSuccess = { authenticating = false; stoppedAt = 0; locked.value = false },
            onFail = { authenticating = false }
        )
    }
}

@Composable
private fun App(activity: ComponentActivity) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val firebaseReady = remember { Auth.available(ctx) }

    var profile by remember { mutableStateOf(Auth.profile(ctx)) }
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var remindersOn by remember { mutableStateOf(Session.remindersOn(ctx)) }
    val subs by Repo.subs.collectAsStateWithLifecycle()

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        Reminders.rescheduleAll(ctx)
    }

    // Döviz kurlarını uygulama açılışında tazele (6 saatten eskiyse).
    LaunchedEffect(Unit) { Fx.refresh(ctx) }

    fun googleSignIn() {
        if (!firebaseReady) {
            error = "Google girişi bu sürümde henüz bağlı değil."
            return
        }
        busy = true; error = null
        scope.launch {
            try {
                val user = Auth.signInWithGoogle(activity)
                Repo.onSignedIn(user.uid)
                Session.setGuest(ctx, false)
                profile = Auth.profile(ctx)
                screen = Screen.Home
            } catch (e: GetCredentialCancellationException) {
                error = null
            } catch (e: NoCredentialException) {
                error = "Telefonda Google hesabı bulunamadı."
            } catch (e: Exception) {
                error = "Giriş başarısız: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                busy = false
            }
        }
    }

    val p = profile
    if (p == null) {
        LoginScreen(
            firebaseReady = firebaseReady,
            busy = busy,
            error = error,
            onGoogle = ::googleSignIn,
            onGuest = {
                Session.setGuest(ctx, true)
                profile = Auth.profile(ctx)
            }
        )
        return
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }

    when (val s = screen) {
        Screen.Home -> HomeScreen(
            profile = p,
            subs = subs,
            onAdd = { screen = Screen.Edit(null) },
            onEdit = { screen = Screen.Edit(it) },
            onProfile = { error = null; screen = Screen.Profile },
            onInsights = { screen = Screen.Insights(it) }
        )
        is Screen.Insights -> com.omer.premiapp.ui.InsightsScreen(
            subs = subs,
            initial = s.tab,
            onEdit = { screen = Screen.Edit(it) },
            onBack = { screen = Screen.Home }
        )
        is Screen.Edit -> EditScreen(
            existing = s.sub,
            onSave = { Repo.upsert(it); screen = Screen.Home },
            onDelete = { Repo.delete(it.id); screen = Screen.Home },
            onBack = { screen = Screen.Home }
        )
        Screen.Profile -> ProfileScreen(
            profile = p,
            subs = subs,
            firebaseReady = firebaseReady,
            remindersOn = remindersOn,
            busy = busy,
            error = error,
            onToggleReminders = {
                remindersOn = it
                Session.setRemindersOn(ctx, it)
                Reminders.rescheduleAll(ctx)
            },
            onGoogle = ::googleSignIn,
            onSignOut = {
                scope.launch {
                    if (!p.isGuest) {
                        Auth.signOut(ctx)
                        Repo.onSignedOut()
                    } else {
                        Session.setGuest(ctx, false)
                    }
                    profile = null
                    screen = Screen.Home
                }
            },
            onBack = { screen = Screen.Home }
        )
    }
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    com.omer.premiapp.ui.GradientBackground(com.omer.premiapp.ui.Accent1, com.omer.premiapp.ui.Accent2) {
        androidx.compose.foundation.layout.Column(
            androidx.compose.ui.Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
        ) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(R.drawable.ic_logo), null,
                modifier = androidx.compose.ui.Modifier.size(84.dp)
            )
            androidx.compose.material3.Text(
                "PremiApp kilitli", color = com.omer.premiapp.ui.Ink, fontSize = 22.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = androidx.compose.ui.Modifier.padding(top = 18.dp, bottom = 24.dp)
            )
            com.omer.premiapp.ui.GradientButton("Kilidi aç", androidx.compose.ui.Modifier.fillMaxWidth(), onClick = onUnlock)
        }
    }
}

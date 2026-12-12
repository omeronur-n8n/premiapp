package com.omer.premiapp.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omer.premiapp.Fx
import com.omer.premiapp.RemindKind
import com.omer.premiapp.Reminders
import com.omer.premiapp.Session
import com.omer.premiapp.Usage
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omer.premiapp.Money
import com.omer.premiapp.Profile
import com.omer.premiapp.Sub

@Composable
fun ProfileScreen(
    profile: Profile,
    subs: List<Sub>,
    firebaseReady: Boolean,
    remindersOn: Boolean,
    busy: Boolean,
    error: String?,
    onToggleReminders: (Boolean) -> Unit,
    onGoogle: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
) {
    val rates by Fx.rates.collectAsStateWithLifecycle()
    val total = Money.monthlyTotalTry(subs, rates)
    val missing = Money.monthlyTotals(subs.filter { it.currency in total.missing })
    fun withMissing(mult: Double) = (listOf(Money.format(total.monthly * mult, "TRY")) +
        missing.map { (c, v) -> Money.format(v * mult, c) }).joinToString("  +  ")
    GradientBackground(Accent1, Accent2) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "←", color = Ink, fontSize = 26.sp,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onBack).padding(8.dp)
            )

            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(profile, 104.dp)
                Spacer(Modifier.height(12.dp))
                Text(profile.name, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    profile.email ?: "Misafir hesap · veriler yalnızca bu telefonda",
                    color = InkSoft, fontSize = 13.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Abonelik", "${subs.size}", Modifier.weight(1f))
                StatCard("Aylık", if (subs.isEmpty()) "—" else withMissing(1.0), Modifier.weight(1.4f))
            }
            StatCard(
                "Yıllık tahmini",
                if (subs.isEmpty()) "—" else withMissing(12.0),
                Modifier.fillMaxWidth()
            )

            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Ödeme hatırlatması", color = Ink, fontWeight = FontWeight.SemiBold)
                        Text("Deneme bitişinden 2 gün, ödemeden 1 gün önce ve ödeme günü · 10:00", color = InkSoft, fontSize = 12.sp)
                    }
                    Switch(
                        checked = remindersOn,
                        onCheckedChange = onToggleReminders,
                        colors = SwitchDefaults.colors(checkedTrackColor = Accent1, checkedThumbColor = Ink)
                    )
                }
            }

            BudgetCard(total.monthly)

            LockCard()

            if (remindersOn) NotificationHealthCard(subs)

            if (profile.isGuest) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text("Verilerini yedekle", color = Ink, fontWeight = FontWeight.Bold)
                    Text(
                        if (firebaseReady) "Google ile giriş yap; mevcut abonelikler hesabına taşınır ve tüm cihazlarında görünür."
                        else "Google girişi bu sürümde henüz bağlı değil.",
                        color = InkSoft, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                    )
                    GradientButton(
                        if (busy) "Bağlanıyor…" else "Google ile giriş yap",
                        Modifier.fillMaxWidth(),
                        enabled = firebaseReady && !busy,
                        onClick = onGoogle
                    )
                    if (error != null) Text(error, color = Danger, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }

            Text(
                if (profile.isGuest) "Misafir oturumunu kapat" else "Çıkış yap",
                color = Danger,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onSignOut)
                    .padding(14.dp)
            )
        }
    }
}

/**
 * Bildirim gelmemesinin telefon tarafındaki sebeplerini gösterir ve tek dokunuşla ilgili ayara götürür.
 * Uygulamaya her dönüldüğünde yeniden kontrol edilir.
 */
@Composable
private fun NotificationHealthCard(subs: List<Sub>) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        tick++
        Reminders.rescheduleAll(ctx)
    }
    val notifOk = remember(tick) { Reminders.notificationsAllowed(ctx) }
    val exactOk = remember(tick) { Reminders.canExact(ctx) }
    val batteryOk = remember(tick) { Reminders.batteryUnrestricted(ctx) }

    fun open(intent: Intent) {
        runCatching { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
    }

    GlassCard(Modifier.fillMaxWidth()) {
        Text("Bildirim durumu", color = Ink, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        HealthRow("Bildirim izni", notifOk, "Aç") {
            open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
        }
        if (Build.VERSION.SDK_INT >= 31) {
            HealthRow("Tam saatinde hatırlatma", exactOk, "İzin ver") {
                open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
            }
        }
        val usageOk = remember(tick) { Usage.granted(ctx) }
        HealthRow("Kullanım erişimi (kullanılmayanları bul)", usageOk, "İzin ver") {
            open(Usage.settingsIntent())
        }
        HealthRow("Pil kısıtlaması yok", batteryOk, "Kaldır") {
            open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        if (!batteryOk) {
            Text(
                "Xiaomi, Huawei, Oppo gibi telefonlarda pil tasarrufu bildirimleri engelleyebilir. Listede PremiApp'i bulup \"Kısıtlama yok\" seç.",
                color = InkSoft, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        GradientButton(
            "Test bildirimi gönder",
            Modifier.fillMaxWidth(),
            enabled = notifOk,
        ) {
            val sample = subs.firstOrNull() ?: Sub(name = "Örnek abonelik", amount = 99.99)
            Reminders.show(ctx, sample, RemindKind.BEFORE)
        }
    }
}

@Composable
private fun HealthRow(label: String, ok: Boolean, action: String, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✓" else "!", color = if (ok) Color(0xFF6EE7B7) else Color(0xFFFFD166), fontWeight = FontWeight.Black, fontSize = 16.sp)
        Text(label, color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 10.dp))
        if (!ok) {
            Text(
                action, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.16f))
                    .clickable(onClick = onFix)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

/** Aylık abonelik bütçesi: aşılınca bildirim gelir, ana ekranda ilerleme çubuğu görünür. */
@Composable
private fun BudgetCard(currentMonthly: Double) {
    val ctx = LocalContext.current
    var text by remember {
        mutableStateOf(Session.budget(ctx).takeIf { it > 0 }?.let { String.format(com.omer.premiapp.TR, "%.0f", it) } ?: "")
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Aylık bütçe", color = Ink, fontWeight = FontWeight.SemiBold)
        Text(
            "Abonelik toplamı bu tutarı aşınca bildirim gelir. Boş bırakırsan kapalı. Şu an: ${Money.format(currentMonthly, "TRY")}",
            color = InkSoft, fontSize = 12.sp
        )
        androidx.compose.material3.OutlinedTextField(
            value = text,
            onValueChange = { t ->
                text = t.filter { it.isDigit() }
                val v = text.toDoubleOrNull() ?: 0.0
                Session.setBudget(ctx, v)
                Session.setOverBudgetNotified(ctx, false)
                Reminders.checkBudget(ctx, com.omer.premiapp.Repo.subs.value)
                com.omer.premiapp.SubsWidget.updateAll(ctx)
            },
            placeholder = { Text("ör. 1500") },
            suffix = { Text("₺") },
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            shape = RoundedCornerShape(16.dp),
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Accent2, unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                focusedTextColor = Ink, unfocusedTextColor = Ink, cursorColor = Accent2
            ),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
    }
}

@Composable
private fun LockCard() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(com.omer.premiapp.AppLock.enabled(ctx)) }
    var msg by remember { mutableStateOf<String?>(null) }
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Uygulama kilidi", color = Ink, fontWeight = FontWeight.SemiBold)
                Text("Açarken parmak izi, yüz ya da ekran kilidi ister. 30 sn arka planda kalınca yeniden kilitlenir.", color = InkSoft, fontSize = 12.sp)
            }
            Switch(
                checked = on,
                onCheckedChange = { v ->
                    val act = ctx as? androidx.fragment.app.FragmentActivity ?: return@Switch
                    if (v && !com.omer.premiapp.AppLock.available(ctx)) {
                        msg = "Telefonda parmak izi ya da ekran kilidi tanımlı değil."
                        return@Switch
                    }
                    // Açarken ve kapatırken kimlik doğrulansın
                    com.omer.premiapp.AppLock.prompt(act, onSuccess = {
                        com.omer.premiapp.AppLock.setEnabled(ctx, v); on = v; msg = null
                    }, onFail = { msg = it })
                },
                colors = SwitchDefaults.colors(checkedTrackColor = Accent1, checkedThumbColor = Ink)
            )
        }
        msg?.let { Text(it, color = Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
    }
}

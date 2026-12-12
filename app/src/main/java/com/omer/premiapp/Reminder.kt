package com.omer.premiapp

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Hatırlatma türü: deneme bitmeden 2 gün önce, ödemeden 1 gün önce ve ödeme günü. */
enum class RemindKind(val daysBefore: Long) { TRIAL(2), BEFORE(1), DUE(0) }

/**
 * Bildirimler iki katmanlı çalışır:
 * 1) AlarmManager: her abonelik için "1 gün önce 10:00" ve "ödeme günü 10:00" alarmları.
 *    Doze modunda da çalışır (setExactAndAllowWhileIdle / setAndAllowWhileIdle).
 * 2) WorkManager: günde bir yedek kontrol. Üretici pil yönetimi alarmı yutarsa
 *    kaçırılan bildirimi gönderir ve alarmları yeniden kurar.
 * Aynı bildirim iki kez gitmesin diye gönderilenler (abonelik|ödeme günü|tür) olarak kaydedilir.
 */
object Reminders {
    private const val CHANNEL = "payments_v2"
    private const val OLD_CHANNEL = "payments"
    const val ACTION_FIRE = "com.omer.premiapp.REMINDER_FIRE"
    const val EXTRA_SUB = "sub"
    const val EXTRA_KIND = "kind"
    const val EXTRA_DUE = "due"
    val REMIND_AT: LocalTime = LocalTime.of(10, 0)

    private fun sp(ctx: Context) = ctx.getSharedPreferences("premi_reminders", Context.MODE_PRIVATE)

    // --- Kanal -----------------------------------------------------------------------------

    fun createChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        // Eski kanal "varsayılan" önemdeydi; kanal önemi sonradan değiştirilemediği için yenisi açıldı.
        if (nm.getNotificationChannel(OLD_CHANNEL) != null) nm.deleteNotificationChannel(OLD_CHANNEL)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Ödeme hatırlatmaları", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Abonelik ödemesinden 1 gün önce ve ödeme günü hatırlatır"
                }
            )
        }
    }

    // --- Planlama --------------------------------------------------------------------------

    /** Yedek günlük kontrol. UPDATE: eski sürümden kalan iş tanımı da yenilenir. */
    fun scheduleDailyCheck(ctx: Context) {
        val now = LocalDateTime.now()
        var next = now.with(REMIND_AT)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next).toMinutes()
        val req = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(ctx)
            .enqueueUniquePeriodicWork("payment_reminder", ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    /** Tüm alarmları silip abonelik listesine göre yeniden kurar. Liste her değiştiğinde çağrılır. */
    @Synchronized
    fun rescheduleAll(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val prefs = sp(ctx)
        prefs.getStringSet("codes", emptySet())!!.forEach { code ->
            code.toIntOrNull()?.let { am.cancel(pending(ctx, it, null)) }
        }
        val codes = mutableSetOf<String>()
        if (Session.remindersOn(ctx)) {
            val now = LocalDateTime.now()
            val today = now.toLocalDate()
            val canShow = notificationsAllowed(ctx)
            LocalStore.load(ctx).forEach { sub ->
                val due1 = sub.nextPayment(today)
                val due2 = sub.nextPayment(due1.plusDays(1))
                for (due in listOf(due1, due2)) {
                    for (kind in RemindKind.values()) {
                        if (kind == RemindKind.TRIAL && !(sub.trial && due == sub.startDate)) continue
                        val day = due.minusDays(kind.daysBefore)
                        var at = day.atTime(REMIND_AT)
                        if (!at.isAfter(now)) {
                            // Saati bugün geçmiş ama henüz gönderilmemiş bildirim: hemen gönder.
                            if (canShow && day == today && !wasSent(ctx, sub.id, due, kind)) at = now.plusSeconds(5) else continue
                        }
                        val code = "${sub.id}|${due.toEpochDay()}|$kind".hashCode()
                        val intent = Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_FIRE)
                            .putExtra(EXTRA_SUB, sub.id)
                            .putExtra(EXTRA_KIND, kind.name)
                            .putExtra(EXTRA_DUE, due.toEpochDay())
                        setAlarm(ctx, am, at, pending(ctx, code, intent))
                        codes += code.toString()
                    }
                }
            }
        }
        prefs.edit().putStringSet("codes", codes).apply()
    }

    private fun pending(ctx: Context, code: Int, intent: Intent?): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, code,
            intent ?: Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_FIRE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun setAlarm(ctx: Context, am: AlarmManager, at: LocalDateTime, pi: PendingIntent) {
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        try {
            if (canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
    }

    // --- Teşhis (profil ekranındaki "Bildirim durumu" kartı) -----------------------------

    fun canExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun notificationsAllowed(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val nmc = NotificationManagerCompat.from(ctx)
        if (!nmc.areNotificationsEnabled()) return false
        val ch = ctx.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)
        return ch == null || ch.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun batteryUnrestricted(ctx: Context): Boolean =
        ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    // --- Gönderim --------------------------------------------------------------------------

    private fun key(subId: String, due: LocalDate, kind: RemindKind) = "$subId|${due.toEpochDay()}|$kind"

    private fun wasSent(ctx: Context, subId: String, due: LocalDate, kind: RemindKind) =
        sp(ctx).getStringSet("sent", emptySet())!!.contains(key(subId, due, kind))

    @Synchronized
    private fun markSent(ctx: Context, subId: String, due: LocalDate, kind: RemindKind) {
        val minDay = LocalDate.now().minusDays(10).toEpochDay()
        val kept = sp(ctx).getStringSet("sent", emptySet())!!
            .filter { it.split('|').getOrNull(1)?.toLongOrNull()?.let { d -> d >= minDay } == true }
            .toMutableSet()
        kept += key(subId, due, kind)
        sp(ctx).edit().putStringSet("sent", kept).apply()
    }

    /** Daha önce gönderilmediyse bildirimi gönderir. */
    fun notifyOnce(ctx: Context, sub: Sub, due: LocalDate, kind: RemindKind) {
        if (!Session.remindersOn(ctx) || wasSent(ctx, sub.id, due, kind)) return
        if (show(ctx, sub, kind)) markSent(ctx, sub.id, due, kind)
    }

    /** Bildirimi gösterir; izin yoksa false döner. */
    fun show(ctx: Context, sub: Sub, kind: RemindKind): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        createChannel(ctx)
        Fx.init(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val amount = Money.format(sub.amount, sub.currency)
        val inTry = if (sub.currency != "TRY") Fx.toTry(sub.amount, sub.currency)?.let { " (≈ ${Money.format(it, "TRY")})" } ?: "" else ""
        val firstCharge = sub.trial && !LocalDate.now().isAfter(sub.startDate)
        val title = when (kind) {
            RemindKind.TRIAL -> "${sub.name} denemesi 2 gün sonra bitiyor"
            RemindKind.BEFORE -> if (firstCharge) "Yarın ${sub.name} denemesi bitiyor" else "Yarın ${sub.name} ödemesi"
            RemindKind.DUE -> if (firstCharge) "Bugün ${sub.name} denemesi bitiyor" else "Bugün ${sub.name} ödeme günü"
        }
        val text = if (firstCharge) "İptal etmezsen $amount$inTry çekilecek" else "$amount$inTry · ${sub.scheduleText()}"
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setColor(sub.color1)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
        // Deneme bitiyorsa bildirimden doğrudan iptal sayfasına git.
        if (firstCharge) {
            sub.effectiveCancelUrl?.let { url ->
                val view = PendingIntent.getActivity(
                    ctx, "${sub.id}|cancel".hashCode(),
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                b.addAction(0, "İptal sayfasını aç", view)
            }
        }
        val n = b.build()
        return try {
            NotificationManagerCompat.from(ctx).notify("${sub.id}|$kind".hashCode(), n)
            true
        } catch (e: SecurityException) {
            false
        }
    }

    /** Hem alarmın hem yedek kontrolün kullandığı ortak mantık: bugün gönderilmesi gerekenleri gönder. */
    fun catchUp(ctx: Context) {
        if (!Session.remindersOn(ctx)) return
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        if (now.toLocalTime().isBefore(REMIND_AT)) return
        LocalStore.load(ctx).forEach { sub ->
            val due = sub.nextPayment(today)
            when (due) {
                today -> notifyOnce(ctx, sub, due, RemindKind.DUE)
                today.plusDays(1) -> notifyOnce(ctx, sub, due, RemindKind.BEFORE)
                today.plusDays(2) -> if (sub.trial && due == sub.startDate) notifyOnce(ctx, sub, due, RemindKind.TRIAL)
            }
        }
    }
}

/** Alarm tetiklenince ve telefon açılınca / saat değişince / uygulama güncellenince çalışır. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Reminders.ACTION_FIRE) {
            val subId = intent.getStringExtra(Reminders.EXTRA_SUB)
            val kind = runCatching { RemindKind.valueOf(intent.getStringExtra(Reminders.EXTRA_KIND)!!) }.getOrNull()
            val dueDay = intent.getLongExtra(Reminders.EXTRA_DUE, Long.MIN_VALUE)
            val sub = LocalStore.load(ctx).firstOrNull { it.id == subId }
            if (sub != null && kind != null && dueDay != Long.MIN_VALUE) {
                val due = LocalDate.ofEpochDay(dueDay)
                val today = LocalDate.now()
                // Abonelik düzenlendiyse eski alarm yanlış gün çalabilir: tarih hâlâ tutuyor mu kontrol et.
                val expectedDay = due.minusDays(kind.daysBefore)
                if (expectedDay == today && sub.nextPayment(today) == due) {
                    Reminders.notifyOnce(ctx, sub, due, kind)
                }
            }
        }
        Reminders.rescheduleAll(ctx)
    }
}

/** Günlük yedek kontrol. */
class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        runCatching { Fx.refresh(ctx) }
        Reminders.catchUp(ctx)
        Reminders.rescheduleAll(ctx)
        return Result.success()
    }
}

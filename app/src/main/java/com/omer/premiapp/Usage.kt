package com.omer.premiapp

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Abonelik uygulamalarının en son ne zaman açıldığı (Android kullanım istatistikleri).
 * "Kullanım erişimi" izni ayarlardan bir kez verilir; izin yoksa her şey null döner.
 */
object Usage {
    /** Android uzun dönem için aylık özet tutar; 6 aya kadar geriye bakılır. */
    private const val LOOKBACK_DAYS = 180L

    @Volatile private var cache: Pair<Long, Map<String, Long>>? = null

    fun granted(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun settingsIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

    /** paket → son kullanım zamanı (ms). 10 dakika önbelleklenir. */
    fun lastUsed(ctx: Context): Map<String, Long> {
        if (!granted(ctx)) return emptyMap()
        cache?.let { (at, m) -> if (System.currentTimeMillis() - at < 10 * 60_000) return m }
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        val end = System.currentTimeMillis()
        val begin = end - LOOKBACK_DAYS * 86_400_000L
        val map = mutableMapOf<String, Long>()
        runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, begin, end).forEach { st ->
                // Uygulama gerçekten ön planda kullanıldıysa say
                if (st.totalTimeInForeground > 0 && st.lastTimeUsed > (map[st.packageName] ?: 0L)) {
                    map[st.packageName] = st.lastTimeUsed
                }
            }
        }
        cache = System.currentTimeMillis() to map
        return map
    }

    fun invalidate() { cache = null }

    /**
     * Uygulamanın kaç gündür açılmadığı. Bağlı uygulama yoksa ya da izin yoksa null;
     * 6 ay içinde hiç açılmadıysa [LOOKBACK_DAYS].
     */
    fun idleDays(ctx: Context, sub: Sub): Long? {
        val pkg = sub.pkg ?: return null
        if (!granted(ctx)) return null
        // Telefonda yüklü değilse (ör. web aboneliği) ölçülemez
        runCatching { ctx.packageManager.getPackageInfo(pkg, 0) }.getOrNull() ?: return null
        val last = lastUsed(ctx)[pkg] ?: return LOOKBACK_DAYS
        val d = Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDate()
        return ChronoUnit.DAYS.between(d, LocalDate.now())
    }

    fun idleText(days: Long): String = when {
        days >= LOOKBACK_DAYS -> "6 aydır açılmadı"
        days <= 0 -> "Bugün kullanıldı"
        days == 1L -> "Dün kullanıldı"
        else -> "$days gündür açılmadı"
    }
}

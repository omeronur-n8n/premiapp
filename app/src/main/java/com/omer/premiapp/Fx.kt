package com.omer.premiapp

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Güncel döviz kurları: 1 birim yabancı para = kaç TL.
 * Birincil kaynak TCMB (efektif değil, döviz satış kuru); ulaşılamazsa Frankfurter (ECB verisi).
 * Son başarılı kur telefonda saklanır; internet yokken o kullanılır.
 */
data class Rates(
    val toTry: Map<String, Double>,
    /** Kaynağın bildirdiği kur tarihi (ör. "12.12.2026"). */
    val date: String,
    val source: String,
    val fetchedAt: Long,
) {
    fun rate(currency: String): Double? = if (currency == "TRY") 1.0 else toTry[currency]
}

object Fx {
    private const val MAX_AGE_MS = 6 * 60 * 60 * 1000L // 6 saat
    private const val PREFS = "premi_fx"

    private val _rates = MutableStateFlow<Rates?>(null)
    val rates: StateFlow<Rates?> = _rates
    private val lock = Mutex()

    fun init(ctx: Context) {
        if (_rates.value == null) _rates.value = loadCached(ctx)
    }

    /** Kur eskiyse (veya [force]) yeniden çeker. Hata olursa eldeki kur korunur. */
    suspend fun refresh(ctx: Context, force: Boolean = false): Rates? = lock.withLock {
        val cur = _rates.value ?: loadCached(ctx)?.also { _rates.value = it }
        if (!force && cur != null && System.currentTimeMillis() - cur.fetchedAt < MAX_AGE_MS) return cur
        val fresh = withContext(Dispatchers.IO) {
            runCatching { fromTcmb() }.getOrNull() ?: runCatching { fromFrankfurter() }.getOrNull()
        }
        if (fresh != null) {
            _rates.value = fresh
            save(ctx, fresh)
        }
        _rates.value
    }

    /** Tutarı TL'ye çevirir; kur bilinmiyorsa null. */
    fun toTry(amount: Double, currency: String, rates: Rates? = _rates.value): Double? =
        if (currency == "TRY") amount else rates?.rate(currency)?.let { amount * it }

    // --- Kaynaklar -------------------------------------------------------------------------

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "PremiApp/1.0 (Android)")
        return try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** https://www.tcmb.gov.tr/kurlar/today.xml — hafta sonu/tatilde son iş gününün kurunu verir. */
    private fun fromTcmb(): Rates {
        val xml = get("https://www.tcmb.gov.tr/kurlar/today.xml")
        val date = Regex("""Tarih="([^"]+)"""").find(xml)?.groupValues?.get(1) ?: ""
        val map = mutableMapOf<String, Double>()
        Regex("""<Currency[^>]*CurrencyCode="([A-Z]{3})"[^>]*>(.*?)</Currency>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml)
            .forEach { m ->
                val code = m.groupValues[1]
                val body = m.groupValues[2]
                val unit = Regex("""<Unit>\s*([\d.]+)\s*</Unit>""").find(body)?.groupValues?.get(1)?.toDoubleOrNull() ?: 1.0
                val selling = Regex("""<ForexSelling>\s*([\d.]+)\s*</ForexSelling>""").find(body)?.groupValues?.get(1)?.toDoubleOrNull()
                if (selling != null && selling > 0 && unit > 0) map[code] = selling / unit
            }
        require(map.containsKey("USD") && map.containsKey("EUR")) { "TCMB yanıtı okunamadı" }
        return Rates(map, date, "TCMB", System.currentTimeMillis())
    }

    /** ECB referans kurları (Frankfurter). Çıktı TL bazlı gelir, tersine çevrilir. */
    private fun fromFrankfurter(): Rates {
        val o = JSONObject(get("https://api.frankfurter.dev/v1/latest?base=TRY"))
        val r = o.getJSONObject("rates")
        val map = mutableMapOf<String, Double>()
        r.keys().forEach { k -> r.optDouble(k).takeIf { it > 0 }?.let { map[k] = 1.0 / it } }
        require(map.containsKey("USD") && map.containsKey("EUR")) { "Kur yanıtı okunamadı" }
        val d = o.optString("date") // yyyy-MM-dd
        val date = if (d.length == 10) "${d.substring(8, 10)}.${d.substring(5, 7)}.${d.substring(0, 4)}" else d
        return Rates(map, date, "ECB", System.currentTimeMillis())
    }

    // --- Önbellek --------------------------------------------------------------------------

    private fun save(ctx: Context, r: Rates) {
        val o = JSONObject()
        o.put("date", r.date); o.put("source", r.source); o.put("fetchedAt", r.fetchedAt)
        o.put("rates", JSONObject(r.toTry as Map<*, *>))
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("rates", o.toString()).apply()
    }

    private fun loadCached(ctx: Context): Rates? = runCatching {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("rates", null) ?: return null
        val o = JSONObject(raw)
        val r = o.getJSONObject("rates")
        val map = r.keys().asSequence().associateWith { r.getDouble(it) }
        Rates(map, o.optString("date"), o.optString("source"), o.optLong("fetchedAt"))
    }.getOrNull()
}

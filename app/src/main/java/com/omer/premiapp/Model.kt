package com.omer.premiapp

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Currency
import java.util.Locale
import java.util.UUID

val TR: Locale = Locale("tr", "TR")

enum class Cycle(val label: String) {
    MONTHLY("Aylık"), YEARLY("Yıllık"), WEEKLY("Haftalık")
}

data class Sub(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val pkg: String? = null,
    val iconUrl: String? = null,
    val amount: Double,
    val currency: String = "TRY",
    val cycle: Cycle = Cycle.MONTHLY,
    /** İlk (veya bilinen herhangi bir) ödeme tarihi; sonraki ödemeler buradan hesaplanır. */
    val startEpochDay: Long = LocalDate.now().toEpochDay(),
    val color1: Int = DEFAULT_C1,
    val color2: Int = DEFAULT_C2,
    /** Ücretsiz deneme: deneme [startDate] günü biter, ilk ücret o gün çekilir. */
    val trial: Boolean = false,
    /** Kullanıcının girdiği iptal/yönetim sayfası. Boşsa [CancelLinks.suggest] kullanılır. */
    val cancelUrl: String? = null,
    /** Tutar değişiklikleri (zam/indirim), eskiden yeniye. */
    val priceHistory: List<PriceChange> = emptyList(),
    /** Kategori (Eğlence, Müzik, Yazılım…); boşsa "Diğer". */
    val category: String? = null,
    /** Hangi karttan/hesaptan çekildiği, yalnızca etiket (ör. "Bonus ...1234"). */
    val paymentMethod: String? = null,
    /** Aboneliği paylaşan kişi sayısı (sen dahil). Toplamlara yalnızca senin payın girer. */
    val shareCount: Int = 1,
) {
    /** Senin payın (paylaşılıyorsa bölünmüş tutar). */
    val myAmount: Double get() = amount / shareCount.coerceAtLeast(1)

    /** Başkalarından alınacak tutar. */
    val othersOwe: Double get() = amount - myAmount

    val categoryOrOther: String get() = category?.takeIf { it.isNotBlank() } ?: "Diğer"

    /** [d] tarihinde geçerli tutar (fiyat geçmişine göre). */
    fun amountAt(d: LocalDate): Double {
        if (priceHistory.isEmpty()) return amount
        val day = d.toEpochDay()
        val before = priceHistory.lastOrNull { it.epochDay <= day }
        return before?.to ?: priceHistory.first().from
    }

    /** [from]–[to] (dahil) arasındaki ödeme günleri. */
    fun occurrences(from: LocalDate, to: LocalDate): List<LocalDate> {
        val out = mutableListOf<LocalDate>()
        var d = nextPayment(from)
        var guard = 0
        while (!d.isAfter(to) && guard++ < 400) {
            out += d
            d = nextPayment(d.plusDays(1))
        }
        return out
    }

    /** Kaydedilen başlangıçtan [until]'e kadar ödenen (senin payın, kendi para biriminde) ve ödeme sayısı. */
    fun paidBetween(from: LocalDate, until: LocalDate = LocalDate.now()): Pair<Double, Int> {
        val start = maxOf(from, startDate)
        if (start.isAfter(until)) return 0.0 to 0
        val days = occurrences(start, until)
        return days.sumOf { amountAt(it) / shareCount.coerceAtLeast(1) } to days.size
    }

    val startDate: LocalDate get() = LocalDate.ofEpochDay(startEpochDay)

    fun nextPayment(today: LocalDate = LocalDate.now()): LocalDate {
        val start = startDate
        if (!start.isBefore(today)) return start
        return when (cycle) {
            Cycle.WEEKLY -> {
                val n = ChronoUnit.WEEKS.between(start, today)
                val d = start.plusWeeks(n)
                if (d.isBefore(today)) start.plusWeeks(n + 1) else d
            }
            Cycle.MONTHLY -> {
                val n = ChronoUnit.MONTHS.between(start, today)
                val d = start.plusMonths(n)
                if (d.isBefore(today)) start.plusMonths(n + 1) else d
            }
            Cycle.YEARLY -> {
                val n = ChronoUnit.YEARS.between(start, today)
                val d = start.plusYears(n)
                if (d.isBefore(today)) start.plusYears(n + 1) else d
            }
        }
    }

    /** Deneme hâlâ sürüyor mu (ilk ödeme günü dahil). */
    fun inTrial(today: LocalDate = LocalDate.now()): Boolean = trial && !today.isAfter(startDate)

    /** Kullanılacak iptal linki: kullanıcınınki, yoksa bilinen hizmetin sayfası. */
    val effectiveCancelUrl: String? get() = cancelUrl?.takeIf { it.isNotBlank() } ?: CancelLinks.suggest(name, pkg)

    /** Son tutar değişikliği. */
    val lastChange: PriceChange? get() = priceHistory.lastOrNull()

    fun daysLeft(today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, nextPayment(today))

    /** Senin payının aylık karşılığı (haftalık ×52/12, yıllık /12). */
    val monthlyAmount: Double
        get() = when (cycle) {
            Cycle.MONTHLY -> myAmount
            Cycle.YEARLY -> myAmount / 12.0
            Cycle.WEEKLY -> myAmount * 52.0 / 12.0
        }

    fun scheduleText(): String {
        val d = startDate
        return when (cycle) {
            Cycle.MONTHLY -> "Her ayın ${d.dayOfMonth}'${suffix(d.dayOfMonth)}"
            Cycle.YEARLY -> "Her yıl ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.FULL, TR)}"
            Cycle.WEEKLY -> "Her ${d.dayOfWeek.getDisplayName(TextStyle.FULL, TR)}"
        }
    }

    fun toMap(): Map<String, Any?> = mapOf(
        "name" to name,
        "pkg" to pkg,
        "iconUrl" to iconUrl,
        "amount" to amount,
        "currency" to currency,
        "cycle" to cycle.name,
        "startEpochDay" to startEpochDay,
        "color1" to color1.toLong(),
        "color2" to color2.toLong(),
        "trial" to trial,
        "cancelUrl" to cancelUrl,
        "priceHistory" to priceHistory.map { it.toMap() },
        "category" to category,
        "paymentMethod" to paymentMethod,
        "shareCount" to shareCount,
        "updatedAt" to System.currentTimeMillis(),
    )

    companion object {
        const val DEFAULT_C1 = 0xFF7A5CFF.toInt()
        const val DEFAULT_C2 = 0xFF4FD1FF.toInt()

        fun fromMap(id: String, m: Map<String, Any?>): Sub? = try {
            Sub(
                id = id,
                name = m["name"] as String,
                pkg = m["pkg"] as String?,
                iconUrl = m["iconUrl"] as String?,
                amount = (m["amount"] as Number).toDouble(),
                currency = (m["currency"] as String?) ?: "TRY",
                cycle = runCatching { Cycle.valueOf(m["cycle"] as String) }.getOrDefault(Cycle.MONTHLY),
                startEpochDay = (m["startEpochDay"] as Number).toLong(),
                color1 = (m["color1"] as Number?)?.toInt() ?: DEFAULT_C1,
                color2 = (m["color2"] as Number?)?.toInt() ?: DEFAULT_C2,
                trial = (m["trial"] as Boolean?) ?: false,
                cancelUrl = m["cancelUrl"] as String?,
                priceHistory = PriceChange.listFrom(m["priceHistory"]),
                category = m["category"] as String?,
                paymentMethod = m["paymentMethod"] as String?,
                shareCount = (m["shareCount"] as Number?)?.toInt()?.coerceAtLeast(1) ?: 1,
            )
        } catch (e: Exception) {
            null
        }

        /** Türkçe sıra eki: 1'i, 2'si, 3'ü, 4'ü, 5'i, 6'sı, 9'u, 10'u ... */
        private fun suffix(day: Int): String {
            val last = when {
                day % 10 != 0 -> day % 10
                day % 100 == 0 -> 100
                else -> day % 100
            }
            return when (last) {
                1, 5, 8 -> "i"
                2, 7, 20, 50 -> "si"
                3, 4, 100 -> "ü"
                6 -> "sı"
                9, 10, 30 -> "u"
                else -> "i"
            }
        }
    }
}

/** Bir tutar değişikliği: [from] → [to], [epochDay] gününde kaydedildi. */
data class PriceChange(val epochDay: Long, val from: Double, val to: Double, val currency: String) {
    val date: LocalDate get() = LocalDate.ofEpochDay(epochDay)
    val percent: Double get() = if (from > 0) (to - from) / from * 100.0 else 0.0

    fun toMap(): Map<String, Any?> = mapOf("day" to epochDay, "from" to from, "to" to to, "currency" to currency)

    companion object {
        private fun one(m: Map<*, *>): PriceChange? = runCatching {
            PriceChange(
                (m["day"] as Number).toLong(),
                (m["from"] as Number).toDouble(),
                (m["to"] as Number).toDouble(),
                (m["currency"] as String?) ?: "TRY",
            )
        }.getOrNull()

        /** Firestore'dan List<Map>, telefondaki kopyadan JSONArray gelir. */
        fun listFrom(v: Any?): List<PriceChange> = when (v) {
            is List<*> -> v.mapNotNull { (it as? Map<*, *>)?.let(::one) }
            is org.json.JSONArray -> (0 until v.length()).mapNotNull { i ->
                v.optJSONObject(i)?.let { o -> one(o.keys().asSequence().associateWith { k -> o.get(k) }) }
            }
            else -> emptyList()
        }
    }
}

/** Bilinen hizmetlerin iptal/yönetim sayfaları. */
object CancelLinks {
    private val known = listOf(
        "netflix" to "https://www.netflix.com/cancelplan",
        "spotify" to "https://www.spotify.com/account/subscription/",
        "youtube" to "https://www.youtube.com/paid_memberships",
        "disney" to "https://www.disneyplus.com/account",
        "prime" to "https://www.amazon.com.tr/gp/primecentral",
        "amazon" to "https://www.amazon.com.tr/gp/primecentral",
        "apple" to "https://apps.apple.com/account/subscriptions",
        "icloud" to "https://apps.apple.com/account/subscriptions",
        "microsoft" to "https://account.microsoft.com/services",
        "xbox" to "https://account.microsoft.com/services",
        "office" to "https://account.microsoft.com/services",
        "adobe" to "https://account.adobe.com/plans",
    )

    fun suggest(name: String, pkg: String?): String? {
        val n = name.lowercase(TR)
        known.firstOrNull { (k, _) -> n.contains(k) || pkg?.contains(k) == true }?.let { return it.second }
        // Play üzerinden faturalanan uygulamalar: Play'in abonelik yönetim sayfası.
        return pkg?.let { "https://play.google.com/store/account/subscriptions?package=$it" }
    }
}

object Money {
    val symbols = linkedMapOf("TRY" to "₺", "USD" to "$", "EUR" to "€", "GBP" to "£")

    fun format(amount: Double, currency: String): String {
        val f = NumberFormat.getCurrencyInstance(TR)
        runCatching { f.currency = Currency.getInstance(currency) }
        return f.format(amount)
    }

    fun parse(text: String): Double? =
        text.trim().replace(" ", "").replace(".", "").replace(',', '.').toDoubleOrNull()
            ?: text.trim().toDoubleOrNull()

    /** Para birimine göre aylık toplamlar, büyükten küçüğe. */
    fun monthlyTotals(subs: List<Sub>): List<Pair<String, Double>> =
        subs.groupBy { it.currency }
            .map { (c, l) -> c to l.sumOf { it.monthlyAmount } }
            .sortedByDescending { it.second }

    /**
     * Tüm abonelikler güncel kurla TL'ye çevrilmiş aylık toplam.
     * Kuru bilinmeyen para birimleri [TryTotal.missing] içinde döner ve toplama eklenmez.
     */
    fun monthlyTotalTry(subs: List<Sub>, rates: Rates?): TryTotal {
        var sum = 0.0
        val missing = linkedSetOf<String>()
        subs.forEach { s ->
            val v = Fx.toTry(s.monthlyAmount, s.currency, rates)
            if (v == null) missing += s.currency else sum += v
        }
        return TryTotal(sum, missing.toList(), subs.any { it.currency != "TRY" })
    }

    /**
     * Son [days] gündeki zamların aylık bütçeye TL olarak etkisi (indirimler düşülür).
     * Kuru bilinmeyen para birimleri atlanır.
     */
    fun monthlyIncreaseTry(subs: List<Sub>, rates: Rates?, days: Long = 365): Double {
        val since = LocalDate.now().minusDays(days).toEpochDay()
        return subs.sumOf { s ->
            s.priceHistory.filter { it.epochDay >= since && it.currency == s.currency }.sumOf { c ->
                val perCycle = (c.to - c.from) / s.shareCount.coerceAtLeast(1)
                val monthly = when (s.cycle) {
                    Cycle.MONTHLY -> perCycle
                    Cycle.YEARLY -> perCycle / 12.0
                    Cycle.WEEKLY -> perCycle * 52.0 / 12.0
                }
                Fx.toTry(monthly, s.currency, rates) ?: 0.0
            }
        }
    }

    /** "1 $ = 42,15 ₺" biçiminde kısa kur satırı. */
    fun rateLine(currency: String, rates: Rates): String? {
        val r = rates.rate(currency) ?: return null
        return "1 ${symbols[currency] ?: currency} = ${format(r, "TRY")}"
    }
}

data class TryTotal(
    val monthly: Double,
    /** Kuru alınamadığı için toplama girmeyen para birimleri. */
    val missing: List<String>,
    /** Listede TL dışı abonelik var mı (kur bilgisini göstermek için). */
    val hasForeign: Boolean,
)

fun daysLeftText(days: Long): String = when {
    days <= 0L -> "Bugün"
    days == 1L -> "Yarın"
    else -> "$days gün"
}

val CATEGORIES = listOf("Eğlence", "Müzik", "Yazılım", "Bulut", "İş", "Eğitim", "Oyun", "Spor", "Haber", "Diğer")

/** Kategori bazında aylık TL toplamları (büyükten küçüğe). */
fun byCategoryTry(subs: List<Sub>, rates: Rates?): List<Pair<String, Double>> =
    subs.groupBy { it.categoryOrOther }
        .map { (c, l) -> c to l.sumOf { Fx.toTry(it.monthlyAmount, it.currency, rates) ?: 0.0 } }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }

/** Son 12 ayın her biri için o ay ödenen toplam (TL, senin payın, fiyat geçmişine göre). */
fun last12MonthsTry(subs: List<Sub>, rates: Rates?): List<Pair<java.time.YearMonth, Double>> {
    val now = java.time.YearMonth.now()
    return (11 downTo 0).map { back ->
        val ym = now.minusMonths(back.toLong())
        val from = ym.atDay(1)
        val to = ym.atEndOfMonth()
        val total = subs.sumOf { s ->
            if (s.startDate.isAfter(to)) 0.0
            else s.occurrences(maxOf(from, s.startDate), to)
                .sumOf { d -> Fx.toTry(s.amountAt(d) / s.shareCount.coerceAtLeast(1), s.currency, rates) ?: 0.0 }
        }
        ym to total
    }
}

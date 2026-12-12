package com.omer.premiapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omer.premiapp.Fx
import com.omer.premiapp.Money
import com.omer.premiapp.Sub
import com.omer.premiapp.TR
import com.omer.premiapp.byCategoryTry
import com.omer.premiapp.last12MonthsTry
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

enum class InsightTab(val label: String) { CALENDAR("Takvim"), SPENDING("Harcama"), CARDS("Kartlar") }

private val palette = listOf(
    Color(0xFF7A5CFF), Color(0xFF4FD1FF), Color(0xFFFF5CA8), Color(0xFF5CFFB8), Color(0xFFFFD166),
    Color(0xFFFF8A65), Color(0xFFB388FF), Color(0xFF80DEEA), Color(0xFFF48FB1), Color(0xFFA5D6A7),
)

@Composable
fun InsightsScreen(subs: List<Sub>, initial: InsightTab, onEdit: (Sub) -> Unit, onBack: () -> Unit) {
    var tab by remember { mutableStateOf(initial) }
    GradientBackground(Accent1, Accent2) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "←", color = Ink, fontSize = 26.sp,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onBack).padding(8.dp)
                )
                Spacer(Modifier.width(6.dp))
                InsightTab.entries.forEach { t ->
                    val sel = t == tab
                    Text(
                        t.label, color = if (sel) Bg else Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                        modifier = Modifier.padding(end = 8.dp).clip(RoundedCornerShape(50))
                            .background(if (sel) Accent2 else Color.White.copy(alpha = 0.10f))
                            .clickable { tab = t }.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
            when (tab) {
                InsightTab.CALENDAR -> CalendarTab(subs, onEdit)
                InsightTab.SPENDING -> SpendingTab(subs)
                InsightTab.CARDS -> CardsTab(subs, onEdit)
            }
        }
    }
}

// --- Takvim ---------------------------------------------------------------------------------

@Composable
private fun CalendarTab(subs: List<Sub>, onEdit: (Sub) -> Unit) {
    val rates by Fx.rates.collectAsStateWithLifecycle()
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf<LocalDate?>(null) }
    val first = month.atDay(1)
    val last = month.atEndOfMonth()
    val byDay: Map<LocalDate, List<Sub>> = remember(subs, month) {
        val m = mutableMapOf<LocalDate, MutableList<Sub>>()
        subs.forEach { s -> s.occurrences(maxOf(first, s.startDate), last).forEach { d -> m.getOrPut(d) { mutableListOf() } += s } }
        m
    }
    val monthTotal = byDay.entries.sumOf { (d, l) ->
        l.sumOf { s -> Fx.toTry(s.amountAt(d) / s.shareCount.coerceAtLeast(1), s.currency, rates) ?: 0.0 }
    }
    // En yoğun hafta (Pzt–Paz)
    val busiest = byDay.entries.groupBy { it.key.with(DayOfWeek.MONDAY) }
        .mapValues { (_, es) -> es.sumOf { (d, l) -> l.sumOf { s -> Fx.toTry(s.amountAt(d) / s.shareCount.coerceAtLeast(1), s.currency, rates) ?: 0.0 } } }
        .maxByOrNull { it.value }

    GlassCard(Modifier.fillMaxWidth(), corner = 24.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = Ink, fontSize = 28.sp, modifier = Modifier.clip(CircleShape).clickable { month = month.minusMonths(1); selected = null }.padding(horizontal = 12.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(month.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy", TR)), color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("Bu ay ${Money.format(monthTotal, "TRY")}", color = InkSoft, fontSize = 12.sp)
            }
            Text("›", color = Ink, fontSize = 28.sp, modifier = Modifier.clip(CircleShape).clickable { month = month.plusMonths(1); selected = null }.padding(horizontal = 12.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            DayOfWeek.entries.forEach { d ->
                Text(
                    d.getDisplayName(TextStyle.SHORT, TR).take(2), color = InkSoft, fontSize = 11.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
            }
        }
        val offset = first.dayOfWeek.value - 1
        val cells = offset + month.lengthOfMonth()
        val rows = (cells + 6) / 7
        val today = LocalDate.now()
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val dayNum = r * 7 + c - offset + 1
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                        if (dayNum in 1..month.lengthOfMonth()) {
                            val date = month.atDay(dayNum)
                            val items = byDay[date].orEmpty()
                            val sel = date == selected
                            Column(
                                Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                                    .background(
                                        when {
                                            sel -> Accent2.copy(alpha = 0.35f)
                                            items.isNotEmpty() -> Color.White.copy(alpha = 0.10f)
                                            else -> Color.Transparent
                                        }
                                    )
                                    .clickable(enabled = items.isNotEmpty()) { selected = if (sel) null else date },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    "$dayNum",
                                    color = if (date == today) Accent2 else Ink,
                                    fontWeight = if (date == today || items.isNotEmpty()) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 13.sp
                                )
                                if (items.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        items.take(3).forEach { s ->
                                            Box(Modifier.size(5.dp).clip(CircleShape).background(Color(s.color1)))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (busiest != null && byDay.size > 1) {
            val start = busiest.key
            Text(
                "En yoğun hafta: ${start.format(DateTimeFormatter.ofPattern("d MMM", TR))}–${start.plusDays(6).format(DateTimeFormatter.ofPattern("d MMM", TR))} · ${Money.format(busiest.value, "TRY")}",
                color = Color(0xFFFFD166), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp)
            )
        }
    }

    val list = selected?.let { d -> byDay[d].orEmpty().map { d to it } }
        ?: byDay.entries.sortedBy { it.key }.flatMap { (d, l) -> l.map { d to it } }
    if (list.isNotEmpty()) SectionTitle(if (selected != null) selected!!.format(DateTimeFormatter.ofPattern("d MMMM EEEE", TR)).uppercase(TR) else "BU AYIN ÖDEMELERİ")
    list.forEach { (d, s) ->
        GlassCard(Modifier.fillMaxWidth(), tint = Color(s.color1) to Color(s.color2), onClick = { onEdit(s) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppLogo(s.name, s.pkg, s.iconUrl, 38.dp, tint = Color(s.color1))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(s.name, color = Ink, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(d.format(DateTimeFormatter.ofPattern("d MMMM, EEEE", TR)), color = InkSoft, fontSize = 12.sp)
                }
                Text(Money.format(s.amountAt(d), s.currency), color = Ink, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// --- Harcama -------------------------------------------------------------------------------

@Composable
private fun SpendingTab(subs: List<Sub>) {
    val rates by Fx.rates.collectAsStateWithLifecycle()
    val cats = remember(subs, rates) { byCategoryTry(subs, rates) }
    val months = remember(subs, rates) { last12MonthsTry(subs, rates) }
    val total = cats.sumOf { it.second }
    val yearPaid = remember(subs, rates) {
        val jan1 = LocalDate.now().withDayOfYear(1)
        subs.sumOf { s ->
            s.occurrences(maxOf(jan1, s.startDate), LocalDate.now())
                .sumOf { d -> Fx.toTry(s.amountAt(d) / s.shareCount.coerceAtLeast(1), s.currency, rates) ?: 0.0 }
        }
    }

    GlassCard(Modifier.fillMaxWidth(), corner = 24.dp) {
        Text("Kategoriye göre aylık", color = InkSoft, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        if (cats.isEmpty()) {
            Text("Henüz veri yok", color = InkSoft)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(140.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = size.minDimension * 0.16f
                        var start = -90f
                        cats.forEachIndexed { i, (_, v) ->
                            val sweep = (v / total * 360f).toFloat()
                            drawArc(
                                palette[i % palette.size], start, (sweep - 1.5f).coerceAtLeast(0.5f), false,
                                topLeft = Offset(stroke / 2, stroke / 2),
                                size = Size(size.width - stroke, size.height - stroke),
                                style = Stroke(stroke)
                            )
                            start += sweep
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Money.format(total, "TRY"), color = Ink, fontWeight = FontWeight.Black, fontSize = 14.sp)
                        Text("/ ay", color = InkSoft, fontSize = 11.sp)
                    }
                }
                Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    cats.forEachIndexed { i, (c, v) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(palette[i % palette.size]))
                            Text(" $c", color = Ink, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
                            Text("%${(v / total * 100).toInt()}", color = InkSoft, fontSize = 12.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            cats.forEach { (c, v) ->
                Row(Modifier.padding(vertical = 2.dp)) {
                    Text(c, color = InkSoft, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text("${Money.format(v, "TRY")} / ay · ${Money.format(v * 12, "TRY")} / yıl", color = Ink, fontSize = 13.sp)
                }
            }
        }
    }

    GlassCard(Modifier.fillMaxWidth(), corner = 24.dp) {
        Text("Son 12 ay ödenen", color = InkSoft, fontSize = 13.sp)
        Text(
            "${LocalDate.now().year} toplamı: ${Money.format(yearPaid, "TRY")}",
            color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 2.dp)
        )
        Spacer(Modifier.height(12.dp))
        val max = months.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
        Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            months.forEachIndexed { i, (_, v) ->
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight((v / max).toFloat().coerceIn(0.02f, 1f))
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(if (i == months.lastIndex) Accent2 else Accent1.copy(alpha = 0.7f))
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            months.forEach { (ym, _) ->
                Text(
                    ym.month.getDisplayName(TextStyle.SHORT, TR).take(3), color = InkSoft, fontSize = 9.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f), maxLines = 1
                )
            }
        }
        Text(
            "Aylık tutarlar fiyat geçmişine göre; abonelikler kayıttaki ilk ödeme tarihinden itibaren sayılır.",
            color = InkSoft, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
        )
    }
}

// --- Kartlar --------------------------------------------------------------------------------

@Composable
private fun CardsTab(subs: List<Sub>, onEdit: (Sub) -> Unit) {
    val rates by Fx.rates.collectAsStateWithLifecycle()
    val groups = subs.groupBy { it.paymentMethod?.takeIf { p -> p.isNotBlank() } ?: "Kart belirtilmemiş" }
        .toList().sortedByDescending { (_, l) -> l.sumOf { Fx.toTry(it.monthlyAmount, it.currency, rates) ?: 0.0 } }
    if (subs.none { !it.paymentMethod.isNullOrBlank() }) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Kart etiketi yok", color = Ink, fontWeight = FontWeight.Bold)
            Text(
                "Aboneliği düzenleyip \"Ödeme kartı / hesap\" alanına kartın adını yaz (ör. Bonus ...1234). Kart değişince hangi aboneliklerin etkileneceğini burada görürsün.",
                color = InkSoft, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
    groups.forEach { (card, list) ->
        GlassCard(Modifier.fillMaxWidth(), corner = 22.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("💳  $card", color = Ink, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${Money.format(list.sumOf { Fx.toTry(it.monthlyAmount, it.currency, rates) ?: 0.0 }, "TRY")} / ay",
                    color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp
                )
            }
            Spacer(Modifier.height(6.dp))
            list.sortedBy { it.nextPayment() }.forEach { s ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onEdit(s) }.padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(s.color1)))
                    Text("  ${s.name}", color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(Money.format(s.amount, s.currency), color = InkSoft, fontSize = 13.sp)
                }
            }
        }
    }
}

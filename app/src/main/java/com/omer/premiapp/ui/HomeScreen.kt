package com.omer.premiapp.ui

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.omer.premiapp.Session
import com.omer.premiapp.Usage
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omer.premiapp.Fx
import com.omer.premiapp.Money
import com.omer.premiapp.Profile
import com.omer.premiapp.Sub
import com.omer.premiapp.TR
import java.time.LocalDate
import com.omer.premiapp.daysLeftText
import java.time.LocalTime

@Composable
fun HomeScreen(
    profile: Profile,
    subs: List<Sub>,
    onAdd: () -> Unit,
    onEdit: (Sub) -> Unit,
    onProfile: () -> Unit,
    onInsights: (InsightTab) -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val next = subs.firstOrNull()
    // Kullanılmayan abonelikler (izin varsa). Ekrana her dönüşte yeniden ölçülür.
    var tick by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { Usage.invalidate(); tick++ }
    val idle = remember(subs, tick) {
        subs.mapNotNull { s -> Usage.idleDays(ctx, s)?.let { s to it } }.toMap()
    }
    val unused = idle.filter { (s, d) -> d >= Session.UNUSED_DAYS && !s.inTrial() }.keys.sortedBy { it.nextPayment() }
    val c1 = next?.let { Color(it.color1) } ?: Accent1
    val c2 = next?.let { Color(it.color2) } ?: Accent2

    GradientBackground(c1, c2) {
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { Header(profile, onProfile) }
                item { SummaryCard(subs, next) }
                if (subs.isNotEmpty()) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InsightTab.entries.forEach { t ->
                                Text(
                                    when (t) {
                                        InsightTab.CALENDAR -> "📅 Takvim"
                                        InsightTab.SPENDING -> "📊 Harcama"
                                        InsightTab.CARDS -> "💳 Kartlar"
                                    },
                                    color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .clickable { onInsights(t) }.padding(vertical = 11.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }
                if (unused.isNotEmpty()) {
                    item {
                        val rates = Fx.rates.value
                        val waste = unused.sumOf { Fx.toTry(it.monthlyAmount, it.currency, rates) ?: 0.0 }
                        GlassCard(Modifier.fillMaxWidth(), tint = Color(0xFFFFD166) to Color(0xFFFF8A65)) {
                            Text("Kullanmadığın abonelikler", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(
                                "${Session.UNUSED_DAYS}+ gündür açmadığın ${unused.size} uygulamaya ayda ${Money.format(waste, "TRY")}, yılda ${Money.format(waste * 12, "TRY")} ödüyorsun.",
                                color = InkSoft, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                            )
                            unused.forEach { s ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onEdit(s) }.padding(vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppLogo(s.name, s.pkg, s.iconUrl, 30.dp, tint = Color(s.color1))
                                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                        Text(s.name, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                        Text(Usage.idleText(idle[s] ?: 0), color = Color(0xFFFFD166), fontSize = 12.sp)
                                    }
                                    s.effectiveCancelUrl?.let { url ->
                                        Text(
                                            "İptal ↗", color = Bg, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFFD166))
                                                .clickable {
                                                    runCatching {
                                                        ctx.startActivity(
                                                            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        )
                                                    }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (subs.isEmpty()) {
                    item {
                        GlassCard(Modifier.fillMaxWidth(), onClick = onAdd) {
                            Text("Henüz abonelik yok", color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text(
                                "Netflix, Spotify, YouTube Premium… Eklemek için dokun; logosu Play Store'dan otomatik gelir.",
                                color = InkSoft, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                } else {
                    item { SectionTitle("YAKLAŞAN ÖDEMELER") }
                    items(subs, key = { it.id }) { s -> SubCard(s, idle[s]) { onEdit(s) } }
                }
            }

            // Ekle butonu
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(22.dp)
                    .size(64.dp)
                    .shadow(18.dp, CircleShape, ambientColor = c1, spotColor = c1)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Accent2, Accent1)))
                    .clickable(onClick = onAdd),
                contentAlignment = Alignment.Center
            ) {
                Text("+", color = Bg, fontSize = 34.sp, fontWeight = FontWeight.Light)
            }
        }
    }
}

@Composable
private fun Header(profile: Profile, onProfile: () -> Unit) {
    val hour = LocalTime.now().hour
    val greet = when (hour) {
        in 5..11 -> "Günaydın"
        in 12..17 -> "İyi günler"
        else -> "İyi akşamlar"
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(greet, color = InkSoft, fontSize = 14.sp)
            Text(
                profile.name.substringBefore(' '),
                color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Avatar(profile, 46.dp, onClick = onProfile)
    }
}

@Composable
private fun SummaryCard(subs: List<Sub>, next: Sub?) {
    val rates by Fx.rates.collectAsStateWithLifecycle()
    val total = Money.monthlyTotalTry(subs, rates)
    GlassCard(
        Modifier.fillMaxWidth(),
        tint = next?.let { Color(it.color1) to Color(it.color2) },
        corner = 28.dp
    ) {
        Text(if (total.hasForeign) "Aylık toplam · TL karşılığı" else "Aylık toplam", color = InkSoft, fontSize = 13.sp)
        Text(
            Money.format(total.monthly, "TRY"),
            color = Ink, fontSize = 36.sp, fontWeight = FontWeight.Black
        )
        // Kuru alınamayan para birimleri ayrıca gösterilir; toplama karıştırılmaz.
        Money.monthlyTotals(subs.filter { it.currency in total.missing }).forEach { (c, v) ->
            Text("+ ${Money.format(v, c)} (kur alınamadı)", color = Ink.copy(alpha = 0.85f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        val r = rates
        if (total.hasForeign && r != null) {
            val used = subs.map { it.currency }.filter { it != "TRY" }.distinct()
            val line = used.mapNotNull { Money.rateLine(it, r) }.joinToString(" · ")
            if (line.isNotEmpty()) {
                Text(
                    "$line  ·  ${r.source} ${r.date}",
                    color = InkSoft, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val budget = Session.budget(ctx)
        if (budget > 0) {
            val ratio = (total.monthly / budget).toFloat()
            val over = ratio > 1f
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f))) {
                Box(
                    Modifier.fillMaxWidth(ratio.coerceIn(0.02f, 1f)).height(8.dp).clip(RoundedCornerShape(50))
                        .background(if (over) Color(0xFFFF8A80) else if (ratio > 0.85f) Color(0xFFFFD166) else Color(0xFF6EE7B7))
                )
            }
            Text(
                if (over) "Bütçe ${Money.format(budget, "TRY")} · ${Money.format(total.monthly - budget, "TRY")} aşıldı"
                else "Bütçe ${Money.format(budget, "TRY")} · ${Money.format(budget - total.monthly, "TRY")} kaldı",
                color = if (over) Color(0xFFFF8A80) else InkSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        val increase = Money.monthlyIncreaseTry(subs, rates)
        if (increase > 0.5) {
            Text(
                "Son 12 ayın zamları: aylık +${Money.format(increase, "TRY")} · yıllık +${Money.format(increase * 12, "TRY")}",
                color = Color(0xFFFFD166), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill("${subs.size} abonelik")
            if (next != null) {
                Spacer(Modifier.width(8.dp))
                Pill("Sıradaki: ${next.name} · ${daysLeftText(next.daysLeft())}")
            }
        }
    }
}

@Composable
private fun Pill(text: String) {
    Text(
        text,
        color = Ink,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
fun SubCard(s: Sub, idleDays: Long? = null, onClick: (() -> Unit)? = null) {
    val c1 = Color(s.color1)
    val c2 = Color(s.color2)
    val days = s.daysLeft()
    GlassCard(Modifier.fillMaxWidth(), tint = c1 to c2, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppLogo(s.name, s.pkg, s.iconUrl, 50.dp, tint = c1)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(
                    s.name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    s.scheduleText() + (if (s.shareCount > 1) " · ${s.shareCount} kişi" else ""),
                    color = InkSoft, fontSize = 13.sp, maxLines = 1
                )
                if (idleDays != null && idleDays >= Session.UNUSED_DAYS && !s.inTrial()) {
                    Text(Usage.idleText(idleDays), color = Color(0xFFFFD166), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                val change = s.lastChange
                if (change != null && change.epochDay >= LocalDate.now().minusDays(180).toEpochDay() && change.percent != 0.0) {
                    val up = change.percent > 0
                    Text(
                        "${if (up) "▲ Zam" else "▼ İndirim"} %${String.format(TR, "%.0f", kotlin.math.abs(change.percent))} · " +
                            "${Money.format(change.from, change.currency)} → ${Money.format(change.to, change.currency)}",
                        color = if (up) Color(0xFFFF8A80) else Color(0xFF6EE7B7),
                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Money.format(s.amount, s.currency), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                if (s.currency != "TRY") {
                    val rates by Fx.rates.collectAsStateWithLifecycle()
                    Fx.toTry(s.amount, s.currency, rates)?.let {
                        Text("≈ ${Money.format(it, "TRY")}", color = InkSoft, fontSize = 11.sp)
                    }
                }
                val trialNow = s.inTrial()
                val urgent = days <= if (trialNow) 2 else 1
                Text(
                    if (trialNow) "Deneme · ${daysLeftText(days).lowercase(TR)}" else daysLeftText(days),
                    color = if (urgent) Bg else Ink,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (urgent) Color(0xFFFFD166) else Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

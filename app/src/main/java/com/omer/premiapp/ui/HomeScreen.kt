package com.omer.premiapp.ui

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
) {
    val next = subs.firstOrNull()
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
                    items(subs, key = { it.id }) { s -> SubCard(s) { onEdit(s) } }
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
fun SubCard(s: Sub, onClick: (() -> Unit)? = null) {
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
                Text(s.scheduleText(), color = InkSoft, fontSize = 13.sp, maxLines = 1)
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

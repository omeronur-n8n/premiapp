package com.omer.premiapp.ui

import androidx.compose.foundation.horizontalScroll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omer.premiapp.CATEGORIES
import com.omer.premiapp.Repo
import com.omer.premiapp.Session
import com.omer.premiapp.Usage
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.omer.premiapp.CancelLinks
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omer.premiapp.AppHit
import com.omer.premiapp.Cycle
import com.omer.premiapp.Installed
import com.omer.premiapp.LogoColors
import com.omer.premiapp.Money
import com.omer.premiapp.PlayStore
import com.omer.premiapp.Sub
import com.omer.premiapp.TR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(
    existing: Sub?,
    onSave: (Sub) -> Unit,
    onDelete: (Sub) -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var pkg by remember { mutableStateOf(existing?.pkg) }
    var iconUrl by remember { mutableStateOf(existing?.iconUrl) }
    var c1 by remember { mutableStateOf(existing?.color1 ?: Sub.DEFAULT_C1) }
    var c2 by remember { mutableStateOf(existing?.color2 ?: Sub.DEFAULT_C2) }
    var amountText by remember {
        mutableStateOf(existing?.amount?.let { String.format(TR, "%.2f", it) } ?: "")
    }
    var currency by remember { mutableStateOf(existing?.currency ?: "TRY") }
    var cycle by remember { mutableStateOf(existing?.cycle ?: Cycle.MONTHLY) }
    var day by remember { mutableStateOf(existing?.startEpochDay ?: LocalDate.now().toEpochDay()) }
    var trial by remember { mutableStateOf(existing?.trial ?: false) }
    var cancelUrl by remember { mutableStateOf(existing?.cancelUrl ?: "") }
    var category by remember { mutableStateOf(existing?.category) }
    var payment by remember { mutableStateOf(existing?.paymentMethod ?: "") }
    var shareCount by remember { mutableStateOf(existing?.shareCount ?: 1) }
    val allSubs by Repo.subs.collectAsStateWithLifecycle()
    val knownPayments = remember(allSubs) { allSubs.mapNotNull { it.paymentMethod?.takeIf { p -> p.isNotBlank() } }.distinct() }

    var picked by remember { mutableStateOf(existing != null) }
    var results by remember { mutableStateOf<List<AppHit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var resolving by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // Yazarken ara: önce telefondaki uygulamalar, sonra Play Store
    LaunchedEffect(name, picked) {
        if (picked || name.trim().length < 2) {
            results = emptyList(); searching = false; return@LaunchedEffect
        }
        delay(450)
        searching = true
        val local = withContext(Dispatchers.IO) { Installed.search(ctx, name) }
        results = local
        val play = PlayStore.search(name)
        val localPkgs = local.map { it.pkg }.toSet()
        results = local + play.filter { it.pkg !in localPkgs }
        searching = false
    }

    fun choose(hit: AppHit) {
        picked = true
        name = hit.name
        pkg = hit.pkg
        iconUrl = hit.iconUrl
        results = emptyList()
        resolving = true
        scope.launch {
            if (iconUrl == null) iconUrl = PlayStore.details(hit.pkg)?.iconUrl
            val (a, b) = LogoColors.extract(ctx, iconUrl, pkg)
            c1 = a; c2 = b
            resolving = false
        }
    }

    val preview = Sub(
        id = existing?.id ?: "preview",
        name = name.ifBlank { "Abonelik" },
        pkg = pkg, iconUrl = iconUrl,
        amount = Money.parse(amountText) ?: 0.0,
        currency = currency, cycle = cycle, startEpochDay = day,
        color1 = c1, color2 = c2,
        trial = trial,
        cancelUrl = cancelUrl.trim().ifBlank { null },
        priceHistory = existing?.priceHistory ?: emptyList(),
        category = category,
        paymentMethod = payment.trim().ifBlank { null },
        shareCount = shareCount,
    )

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Accent2,
        unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
        focusedTextColor = Ink,
        unfocusedTextColor = Ink,
        cursorColor = Accent2,
        focusedLabelColor = Accent2,
        unfocusedLabelColor = InkSoft,
        focusedContainerColor = Color.White.copy(alpha = 0.06f),
        unfocusedContainerColor = Color.White.copy(alpha = 0.04f),
    )

    GradientBackground(Color(c1), Color(c2)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "←", color = Ink, fontSize = 26.sp,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onBack).padding(8.dp)
                )
                Text(
                    if (existing == null) "Abonelik ekle" else "Aboneliği düzenle",
                    color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            // Önizleme: kart nasıl görünecek
            Box {
                SubCard(preview)
                if (resolving) {
                    CircularProgressIndicator(
                        Modifier.align(Alignment.TopEnd).padding(10.dp).size(18.dp),
                        color = Ink, strokeWidth = 2.dp
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; picked = false },
                label = { Text("Uygulama veya hizmet adı") },
                placeholder = { Text("Netflix, Spotify, YouTube…") },
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (searching || results.isNotEmpty()) {
                GlassCard(Modifier.fillMaxWidth(), corner = 20.dp) {
                    if (searching && results.isEmpty()) {
                        Text("Play Store'da aranıyor…", color = InkSoft, fontSize = 13.sp)
                    }
                    results.forEach { hit ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { choose(hit) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppLogo(hit.name, hit.pkg, hit.iconUrl, 40.dp)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(hit.name, color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (hit.installed) "Telefonunda yüklü" else "Google Play",
                                    color = InkSoft, fontSize = 12.sp
                                )
                            }
                        }
                    }
                    if (searching && results.isNotEmpty()) {
                        Text("Play Store sonuçları yükleniyor…", color = InkSoft, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { t -> amountText = t.filter { it.isDigit() || it == ',' || it == '.' } },
                label = { Text("Tutar") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = fieldColors,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )

            SectionTitle("PARA BİRİMİ")
            ChipRow(Money.symbols.map { (k, v) -> k to "$v $k" }, currency) { currency = it }

            SectionTitle("ÖDEME DÖNEMİ")
            ChipRow(Cycle.entries.map { it to it.label }, cycle) { cycle = it }

            GlassCard(Modifier.fillMaxWidth(), corner = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Ücretsiz deneme", color = Ink, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Bitişten 2 gün önce uyarır; aşağıdaki tarih ilk ödeme günü olur.",
                            color = InkSoft, fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = trial,
                        onCheckedChange = { trial = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Accent1, checkedThumbColor = Ink)
                    )
                }
            }

            SectionTitle(if (trial) "DENEME BİTİŞİ / İLK ÖDEME" else "ÖDEME TARİHİ")
            GlassCard(Modifier.fillMaxWidth(), corner = 18.dp, onClick = { showDate = true }) {
                Text(
                    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", TR)),
                    color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Bir sonraki ödeme: ${preview.nextPayment().format(DateTimeFormatter.ofPattern("d MMMM", TR))} · ${preview.scheduleText()}",
                    color = InkSoft, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp)
                )
            }

            SectionTitle("KATEGORİ")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CATEGORIES.forEach { c ->
                    val sel = (category ?: "Diğer") == c
                    Text(
                        c, color = if (sel) Bg else Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(if (sel) Accent2 else Color.White.copy(alpha = 0.10f))
                            .clickable { category = if (c == "Diğer") null else c }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            SectionTitle("ÖDEME KARTI / HESAP")
            OutlinedTextField(
                value = payment,
                onValueChange = { payment = it },
                label = { Text("Etiket (ör. Bonus ...1234)") },
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (knownPayments.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    knownPayments.forEach { k ->
                        Text(
                            k, color = Ink, fontSize = 12.sp,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.10f))
                                .clickable { payment = k }.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            SectionTitle("PAYLAŞIM")
            GlassCard(Modifier.fillMaxWidth(), corner = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (shareCount == 1) "Sadece sen" else "$shareCount kişi paylaşıyor", color = Ink, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (shareCount == 1) "Aile/arkadaşlarla bölüşüyorsan kişi sayısını artır."
                            else "Senin payın ${Money.format(preview.myAmount, currency)} · ödeme günü diğerlerinden ${Money.format(preview.othersOwe, currency)} alırsın",
                            color = InkSoft, fontSize = 12.sp
                        )
                    }
                    Text(
                        "−", color = Ink, fontSize = 22.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { if (shareCount > 1) shareCount-- }.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                    Text("$shareCount", color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        "+", color = Ink, fontSize = 22.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { if (shareCount < 20) shareCount++ }.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }
            }

            if (existing != null) {
                val year = LocalDate.now().withDayOfYear(1)
                val (thisYear, nYear) = existing.paidBetween(year)
                val (allTime, nAll) = existing.paidBetween(existing.startDate)
                SectionTitle("ÖDEME GEÇMİŞİ")
                GlassCard(Modifier.fillMaxWidth(), corner = 18.dp) {
                    Text("${LocalDate.now().year}: ${Money.format(thisYear, existing.currency)} · $nYear ödeme", color = Ink, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Kayıttaki ilk ödemeden beri: ${Money.format(allTime, existing.currency)} · $nAll ödeme",
                        color = InkSoft, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp)
                    )
                    val idle = Usage.idleDays(ctx, existing)
                    if (idle != null) {
                        Text(
                            "Uygulama: ${Usage.idleText(idle)}",
                            color = if (idle >= Session.UNUSED_DAYS) Color(0xFFFFD166) else InkSoft,
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            SectionTitle("İPTAL / YÖNETİM SAYFASI")
            val suggested = CancelLinks.suggest(name, pkg)
            OutlinedTextField(
                value = cancelUrl,
                onValueChange = { cancelUrl = it.trim() },
                label = { Text("Link (boş bırakılabilir)") },
                placeholder = { Text(suggested ?: "https://…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                colors = fieldColors,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )
            preview.effectiveCancelUrl?.let { url ->
                Text(
                    "İptal sayfasını aç ↗",
                    color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable {
                            runCatching {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }.onFailure { error = "Link açılamadı." }
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }

            if (existing != null && existing.priceHistory.isNotEmpty()) {
                SectionTitle("FİYAT GEÇMİŞİ")
                GlassCard(Modifier.fillMaxWidth(), corner = 18.dp) {
                    existing.priceHistory.asReversed().forEach { c ->
                        val up = c.to > c.from
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                c.date.format(DateTimeFormatter.ofPattern("d MMM yyyy", TR)),
                                color = InkSoft, fontSize = 13.sp, modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${Money.format(c.from, c.currency)} → ${Money.format(c.to, c.currency)}",
                                color = Ink, fontSize = 13.sp
                            )
                            Text(
                                " ${if (up) "+" else "−"}%${String.format(TR, "%.0f", kotlin.math.abs(c.percent))}",
                                color = if (up) Color(0xFFFF8A80) else Color(0xFF6EE7B7),
                                fontSize = 13.sp, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else if (existing != null) {
                Text(
                    "Zam gelince tutarı güncelle; eski fiyat ve artış oranı burada saklanır.",
                    color = InkSoft, fontSize = 12.sp
                )
            }

            if (error != null) Text(error!!, color = Danger, fontSize = 13.sp)

            Spacer(Modifier.height(4.dp))
            GradientButton(if (existing == null) "Kaydet" else "Güncelle", Modifier.fillMaxWidth()) {
                val amount = Money.parse(amountText)
                when {
                    name.isBlank() -> error = "Bir ad gir veya listeden seç."
                    amount == null || amount <= 0.0 -> error = "Geçerli bir tutar gir."
                    else -> onSave(preview.copy(id = existing?.id ?: java.util.UUID.randomUUID().toString(), name = name.trim(), amount = amount))
                }
            }
            if (existing != null) {
                Text(
                    "Aboneliği sil",
                    color = Danger,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onDelete(existing) }
                        .padding(12.dp)
                )
            }
        }
    }

    if (showDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = day * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                    }
                    showDate = false
                }) { Text("Tamam") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Vazgeç") } }
        ) {
            DatePicker(state = state)
        }
    }
}

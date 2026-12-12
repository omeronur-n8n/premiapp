package com.omer.premiapp.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.omer.premiapp.Installed
import com.omer.premiapp.Profile
import com.omer.premiapp.Sub

val Bg = Color(0xFF07080D)
val Ink = Color(0xFFF4F5FA)
val InkSoft = Color(0xFFA7ADBE)
val Accent1 = Color(Sub.DEFAULT_C1)
val Accent2 = Color(Sub.DEFAULT_C2)
val Danger = Color(0xFFFF6B7A)

@Composable
fun PremiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent2,
            secondary = Accent1,
            background = Bg,
            surface = Color(0xFF14161F),
            onPrimary = Bg,
            onBackground = Ink,
            onSurface = Ink,
        ),
        content = content
    )
}

/** Logonun renklerinden yumuşak, yavaşça renk değiştiren arka plan. */
@Composable
fun GradientBackground(c1: Color, c2: Color, content: @Composable () -> Unit) {
    val a by animateColorAsState(c1, tween(900), label = "bg1")
    val b by animateColorAsState(c2, tween(900), label = "bg2")
    Box(Modifier.fillMaxSize().background(Bg)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                Brush.radialGradient(
                    listOf(a.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(size.width * 0.1f, size.height * 0.08f),
                    radius = size.width * 0.95f
                ),
                radius = size.width * 0.95f,
                center = Offset(size.width * 0.1f, size.height * 0.08f)
            )
            drawCircle(
                Brush.radialGradient(
                    listOf(b.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(size.width * 1.0f, size.height * 0.55f),
                    radius = size.width * 0.9f
                ),
                radius = size.width * 0.9f,
                center = Offset(size.width * 1.0f, size.height * 0.55f)
            )
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Bg.copy(alpha = 0.75f)),
                    startY = size.height * 0.45f
                )
            )
        }
        content()
    }
}

/** Cam kart: yarı saydam dolgu + parlak ince kenar; istenirse logo renkleriyle tonlanır. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    tint: Pair<Color, Color>? = null,
    corner: Dp = 24.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    var m = modifier
        .clip(shape)
        .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.035f))))
    if (tint != null) {
        m = m.background(
            Brush.linearGradient(
                listOf(tint.first.copy(alpha = 0.42f), tint.second.copy(alpha = 0.10f)),
                start = Offset.Zero,
                end = Offset(900f, 600f)
            )
        )
    }
    m = m.border(
        1.dp,
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.05f))),
        shape
    )
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(16.dp), content = content)
}

@Composable
fun AppLogo(name: String, pkg: String?, iconUrl: String?, size: Dp, tint: Color = Accent1) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(size * 0.28f)
    val mod = Modifier.size(size).clip(shape)
    when {
        iconUrl != null -> AsyncImage(
            model = iconUrl,
            contentDescription = name,
            modifier = mod.background(Color.White.copy(alpha = 0.08f)),
            contentScale = ContentScale.Crop
        )
        else -> {
            val bmp = remember(pkg) { Installed.icon(ctx, pkg) }
            if (bmp != null) {
                Image(bmp.asImageBitmap(), name, mod)
            } else {
                Box(
                    mod.background(Brush.linearGradient(listOf(tint, tint.copy(alpha = 0.5f)))),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        name.trim().take(1).uppercase().ifEmpty { "?" },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = (size.value * 0.42f).sp
                    )
                }
            }
        }
    }
}

@Composable
fun Avatar(profile: Profile, size: Dp, onClick: (() -> Unit)? = null) {
    var m = Modifier.size(size).clip(CircleShape)
        .border(1.5.dp, Brush.linearGradient(listOf(Accent2, Accent1)), CircleShape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    if (profile.photoUrl != null) {
        AsyncImage(profile.photoUrl, profile.name, m, contentScale = ContentScale.Crop)
    } else {
        Box(m.background(Brush.linearGradient(listOf(Accent1, Accent2))), contentAlignment = Alignment.Center) {
            Text(
                profile.name.take(1).uppercase(),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp
            )
        }
    }
}

@Composable
fun GradientButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .height(54.dp)
            .clip(shape)
            .background(
                if (enabled) Brush.linearGradient(listOf(Accent2, Accent1))
                else Brush.linearGradient(listOf(Color.White.copy(0.15f), Color.White.copy(0.08f)))
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) Bg else InkSoft, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

/** Seçilebilir küçük cam hap (para birimi, dönem vb.). */
@Composable
fun <T> ChipRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            val shape = RoundedCornerShape(14.dp)
            Box(
                Modifier
                    .clip(shape)
                    .background(
                        if (on) Brush.linearGradient(listOf(Accent2, Accent1))
                        else Brush.linearGradient(listOf(Color.White.copy(0.10f), Color.White.copy(0.04f)))
                    )
                    .border(1.dp, Color.White.copy(alpha = if (on) 0f else 0.15f), shape)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(label, color = if (on) Bg else Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        color = InkSoft,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)
    )
}

@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    GlassCard(modifier, corner = 20.dp) {
        Text(label, color = InkSoft, fontSize = 12.sp)
        Text(
            value,
            color = Ink,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Start,
            maxLines = 1
        )
    }
}

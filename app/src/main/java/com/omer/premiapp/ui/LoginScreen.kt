package com.omer.premiapp.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omer.premiapp.R

@Composable
fun LoginScreen(
    firebaseReady: Boolean,
    busy: Boolean,
    error: String?,
    onGoogle: () -> Unit,
    onGuest: () -> Unit,
) {
    GradientBackground(Accent1, Accent2) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painterResource(R.drawable.ic_logo),
                contentDescription = "PremiApp",
                modifier = Modifier.size(width = 96.dp, height = 120.dp)
            )
            Spacer(Modifier.height(18.dp))
            Text("PremiApp", color = Ink, fontSize = 40.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp)
            Text(
                "Tüm aboneliklerin tek yerde.\nNe zaman, ne kadar — hiç kaçırma.",
                color = InkSoft,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
            Spacer(Modifier.height(40.dp))

            GlassCard(Modifier.fillMaxWidth()) {
                GoogleButton(busy = busy, onClick = onGoogle)
                if (!firebaseReady) {
                    Text(
                        "Google girişi henüz bağlanmadı. Şimdilik misafir olarak devam edebilirsin; verilerin giriş yaptığında hesabına taşınır.",
                        color = InkSoft, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
                    )
                }
                if (error != null) {
                    Text(error, color = Danger, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                }
                Text(
                    "Misafir olarak devam et",
                    color = Ink,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !busy, onClick = onGuest)
                        .padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun GoogleButton(busy: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .clickable(enabled = !busy, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(22.dp), color = Accent1, strokeWidth = 2.5.dp)
        } else {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Color(0xFF4285F4))) { append("G") }
                },
                fontSize = 22.sp,
                fontWeight = FontWeight.Black
            )
            Spacer(Modifier.width(12.dp))
            Text("Google ile devam et", color = Color(0xFF1F1F1F), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
    }
    Box(Modifier.height(0.dp))
}

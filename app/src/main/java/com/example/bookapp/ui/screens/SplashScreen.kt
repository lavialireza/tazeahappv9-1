package com.example.bookapp.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bookapp.R
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    // انیمیشن نرم ورود: نوشته‌ها کمی کم‌رنگ شروع می‌شوند و به حالت کامل می‌رسند.
    var animate by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(
        targetValue = if (animate) 1f else 0f,
        animationSpec = tween(durationMillis = 600),
        label = "splashAlpha"
    )
    val scaleValue by animateFloatAsState(
        targetValue = if (animate) 1f else 0.97f,
        animationSpec = tween(durationMillis = 600),
        label = "splashScale"
    )

    LaunchedEffect(Unit) {
        animate = true
        delay(1800)
        onFinished()
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // تصویر فعلی Splash به‌صورت پس‌زمینه، تمام سطح صفحه را می‌پوشاند.
        Image(
            painter = painterResource(id = R.drawable.logo),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        // لایهٔ نیمه‌شفاف برای خوانایی نوشته‌ها روی تصویر.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.32f))
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .graphicsLayer { this.alpha = alpha }
                .scale(scaleValue)
        ) {
            Text(
                "تعزیه",
                fontSize = 32.sp,
                color = Color.White
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "کتابخانه دیجیتال نسخه‌های تعزیه",
                fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.92f)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "خوش آمدید",
                fontSize = 18.sp,
                color = Color.White
            )
            Spacer(Modifier.height(24.dp))
            Text(
                "طراحی و گردآوری: مهندس علیرضا لاوی",
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.92f)
            )
        }
    }
}

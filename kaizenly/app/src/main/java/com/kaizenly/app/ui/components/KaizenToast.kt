package com.kaizenly.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaizenly.app.core.ToastManager
import com.kaizenly.app.ui.theme.EaseA
import com.kaizenly.app.ui.theme.LocalKaizenColors
import kotlinx.coroutines.delay

/**
 * Custom MaterialCardView toast matching Blockit's HomeActivity.i2.
 *
 * - Card: radius 19dp, elevation 6dp, bg surfaceBright, text cream, 13sp
 * - Position: bottom center, 24dp toast margin, lifted above the bottom navigation
 * - Enter: alpha 0→1, scale 0.9→1, translationY 12dp→0, 240ms (EaseA)
 * - Exit: alpha→0, scale 1→0.9, translationY 10dp, 220ms (EaseA)
 * - Auto-dismiss: 2600ms after show
 * - Duplicate message: resets the auto-dismiss timer (counter increments on every show)
 */
@Composable
private fun KaizenToast() {
    val c = LocalKaizenColors.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val message by ToastManager.message.collectAsState()
    val counter by ToastManager.counter.collectAsState()
    var displayedMessage by remember { mutableStateOf("") }

    LaunchedEffect(message, counter) {
        if (message.isNotEmpty()) {
            displayedMessage = message
            delay(2600)
            ToastManager.dismiss()
        }
    }

    AnimatedVisibility(
        visible = message.isNotEmpty(),
        modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 24.dp),
        enter = fadeIn(tween(240, easing = EaseA)) +
            scaleIn(
                initialScale = 0.9f,
                transformOrigin = TransformOrigin(0.5f, 1f),
                animationSpec = tween(240, easing = EaseA)
            ) +
            slideInVertically(tween(240, easing = EaseA)) {
                with(density) { 12.dp.roundToPx() }
            },
        exit = fadeOut(tween(220, easing = EaseA)) +
            scaleOut(
                targetScale = 0.9f,
                transformOrigin = TransformOrigin(0.5f, 1f),
                animationSpec = tween(220, easing = EaseA)
            ) +
            slideOutVertically(tween(220, easing = EaseA)) {
                with(density) { 10.dp.roundToPx() }
            }
    ) {
        Card(
            modifier = Modifier.widthIn(max = (configuration.screenWidthDp - 24).dp),
            shape = RoundedCornerShape(19.dp),
            colors = CardDefaults.cardColors(containerColor = c.surfaceBright),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Text(
                text = displayedMessage,
                color = c.cream,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
fun ToastOverlay() {
    Box(
        Modifier
            .fillMaxSize()
            .padding(bottom = 96.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        KaizenToast()
    }
}

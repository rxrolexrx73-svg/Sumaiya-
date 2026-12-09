package com.byarthokobi.dsboly.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin

@Composable
fun AnimatedBolyAvatar(
    isListening: Boolean,
    isSpeaking: Boolean,
    activePersona: String
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = if (isListening || isSpeaking) 1.15f else 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(150.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2, size.height / 2)
                val baseRadius = (size.minDimension / 2.6f) * pulseScale
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryColor.copy(alpha = 0.45f), secondaryColor.copy(alpha = 0.15f), Color.Transparent)
                    ),
                    radius = baseRadius * 1.3f,
                    center = center
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(primaryColor, secondaryColor))
                    )
            ) {
                Text(
                    text = if (activePersona == "সুমাইয়া") "সু" else "আ",
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = when {
                isListening -> "শুনছি..."
                isSpeaking -> "$activePersona কথা বলছে..."
                else -> "কণ্ঠ: $activePersona"
            },
            style = MaterialTheme.typography.labelLarge,
            color = primaryColor
        )

        // অ্যানিমেটেড সাউন্ড ওয়েভ বার
        Canvas(
            modifier = Modifier
                .fillMaxWidth(0.6f)
                .height(28.dp)
                .padding(top = 6.dp)
        ) {
            val barCount = 24
            val barWidth = size.width / (barCount * 2)
            for (i in 0 until barCount) {
                val multiplier = if (isListening || isSpeaking) {
                    (sin(phase + i * 0.5f) + 1.2f) / 2.2f
                } else {
                    0.15f
                }
                val barHeight = size.height * multiplier
                val x = i * barWidth * 2 + barWidth / 2
                drawLine(
                    color = primaryColor,
                    start = Offset(x, (size.height - barHeight) / 2),
                    end = Offset(x, (size.height + barHeight) / 2),
                    strokeWidth = barWidth
                )
            }
        }
    }
}

package com.cybermate.app.ui.components

import android.net.Uri
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cybermate.app.model.PersonaPreset
import com.cybermate.app.model.PetMood
import com.cybermate.app.ui.theme.CyberCyan
import com.cybermate.app.ui.theme.CyberPurple

@Composable
fun CyberPetAvatar(
    mood: PetMood,
    preset: PersonaPreset,
    customAvatarUri: String?,
    size: Dp = 76.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "pet_float")
    val floatY by transition.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "floatY"
    )
    val glowAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Reverse),
        label = "glow"
    )

    val ringColor = when (mood) {
        PetMood.WORKING -> CyberCyan
        PetMood.EXCITED -> Color(0xFF34D399)
        PetMood.HUNGRY -> Color(0xFFFBBF24)
        PetMood.SLEEPY -> CyberPurple
        else -> CyberCyan
    }

    Box(
        modifier = modifier
            .size(size)
            .offset(y = floatY.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    listOf(ringColor.copy(alpha = 0.25f), Color(0xFF0F172A))
                )
            )
            .border(2.dp, ringColor.copy(alpha = glowAlpha), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!customAvatarUri.isNullOrBlank()) {
            AsyncImage(
                model = Uri.parse(customAvatarUri),
                contentDescription = "自定义搭子头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = this.size.width
                val h = this.size.height
                val cx = w / 2f
                val cy = h * 0.56f
                val headR = w * 0.27f

                val hairColor = when (preset) {
                    PersonaPreset.TACTICAL_BUNNY -> Color(0xFF5C4B51) // 棕灰战术兔耳
                    PersonaPreset.CYBER_BLUE -> Color(0xFF38BDF8)     // 赛博蓝发
                    PersonaPreset.GEEK_SHARP -> Color(0xFFA78BFA)     // 极客紫
                }

                // 兔耳 / 赛博天线装饰
                if (preset == PersonaPreset.TACTICAL_BUNNY) {
                    val leftEar = Path().apply {
                        moveTo(cx - headR * 0.55f, cy - headR * 0.65f)
                        lineTo(cx - headR * 0.85f, cy - headR * 1.55f)
                        lineTo(cx - headR * 0.20f, cy - headR * 0.85f)
                        close()
                    }
                    val rightEar = Path().apply {
                        moveTo(cx + headR * 0.55f, cy - headR * 0.65f)
                        lineTo(cx + headR * 0.85f, cy - headR * 1.55f)
                        lineTo(cx + headR * 0.20f, cy - headR * 0.85f)
                        close()
                    }
                    drawPath(leftEar, hairColor)
                    drawPath(rightEar, hairColor)
                } else {
                    // 蓝发/极客发饰光环
                    drawRoundRect(
                        color = ringColor.copy(alpha = 0.8f),
                        topLeft = Offset(cx - headR * 0.7f, cy - headR * 1.15f),
                        size = Size(headR * 1.4f, headR * 0.22f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                }

                // 头部轮廓
                drawCircle(color = hairColor, radius = headR * 1.08f, center = Offset(cx, cy))
                drawCircle(color = Color(0xFFFFE4D6), radius = headR * 0.86f, center = Offset(cx, cy + headR * 0.08f))

                // 眼睛随心情变化
                val eyeColor = if (preset == PersonaPreset.TACTICAL_BUNNY) Color(0xFF38BDF8) else Color(0xFF1E293B)
                val eyeY = cy + headR * 0.08f
                when (mood) {
                    PetMood.SLEEPY -> {
                        drawLine(eyeColor, Offset(cx - headR * 0.45f, eyeY), Offset(cx - headR * 0.18f, eyeY), strokeWidth = 4f)
                        drawLine(eyeColor, Offset(cx + headR * 0.18f, eyeY), Offset(cx + headR * 0.45f, eyeY), strokeWidth = 4f)
                    }
                    PetMood.WORKING -> {
                        drawRoundRect(
                            color = CyberCyan,
                            topLeft = Offset(cx - headR * 0.52f, eyeY - 5f),
                            size = Size(headR * 0.32f, 10f),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                        drawRoundRect(
                            color = CyberCyan,
                            topLeft = Offset(cx + headR * 0.20f, eyeY - 5f),
                            size = Size(headR * 0.32f, 10f),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                    }
                    else -> {
                        drawCircle(eyeColor, radius = headR * 0.13f, center = Offset(cx - headR * 0.32f, eyeY))
                        drawCircle(eyeColor, radius = headR * 0.13f, center = Offset(cx + headR * 0.32f, eyeY))
                        drawCircle(Color.White, radius = headR * 0.045f, center = Offset(cx - headR * 0.35f, eyeY - 2f))
                        drawCircle(Color.White, radius = headR * 0.045f, center = Offset(cx + headR * 0.29f, eyeY - 2f))
                    }
                }

                // 腮红与微笑
                drawCircle(Color(0x66FB7185), radius = headR * 0.12f, center = Offset(cx - headR * 0.48f, eyeY + headR * 0.24f))
                drawCircle(Color(0x66FB7185), radius = headR * 0.12f, center = Offset(cx + headR * 0.48f, eyeY + headR * 0.24f))
            }
        }
    }
}

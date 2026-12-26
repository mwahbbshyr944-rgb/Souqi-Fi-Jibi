package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.NubianGoldLight
import kotlinx.coroutines.delay

@Composable
fun SouqiBrandEmblem(
    size: Dp = 40.dp,
    cornerRadius: Dp = 11.dp,
    contentDescription: String = "شعار سوقي في جيبي",
    modifier: Modifier = Modifier,
) {
    val preview = if (LocalInspectionMode.current) painterResource(R.drawable.ic_souqi_emblem) else null
    Surface(
        shape = RoundedCornerShape(cornerRadius),
        border = BorderStroke(1.dp, NubianGoldLight.copy(alpha = 0.45f)),
        shadowElevation = 2.dp,
        modifier = modifier.size(size),
    ) {
        AsyncImage(
            model = R.drawable.ic_souqi_emblem,
            contentDescription = contentDescription,
            placeholder = preview,
            error = preview,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun SouqiBrandFullLogo(
    size: Dp = 180.dp,
    cornerRadius: Dp = 28.dp,
    contentDescription: String = "سوقي في جيبي — SOUQI FI JEEBI",
    modifier: Modifier = Modifier,
) {
    val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_souqi_logo_full) else null
    AsyncImage(
        model = R.drawable.img_souqi_logo_full,
        contentDescription = contentDescription,
        placeholder = preview,
        error = preview,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius)),
    )
}

@Composable
fun SouqiBrandFooter(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SouqiBrandEmblem(size = 32.dp, cornerRadius = 9.dp)
            Column {
                Text(
                    text = "سوقي في جيبي • سوقي",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "SOUQI FI JEEBI — السوق السوداني الموثوق (SDG)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun SouqiSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
) {
    val scale = remember { Animatable(0.84f) }
    LaunchedEffect(Unit) {
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow,
            ),
        )
        delay(950)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF1D6442),
                            Color(0xFF145236),
                            Color(0xFF0A3A25),
                        ),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.scale(scale.value),
            ) {
                SouqiBrandFullLogo(size = 216.dp, cornerRadius = 32.dp)
                Text(
                    text = "بيع وشراء موثوق في كل ولايات السودان",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                )
                Surface(
                    color = Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = "محفظة إلكترونية • SDG • RTL",
                        style = MaterialTheme.typography.labelSmall,
                        color = NubianGoldLight,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

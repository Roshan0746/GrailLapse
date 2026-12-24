package com.roshan.graillapse.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.SessionSummary
import com.roshan.graillapse.ui.components.bouncyClick
import java.util.Locale

/**
 * Clean 2-Option Launch Hub shown immediately after the 900ms splash:
 * - Capture: Opens Live AE camera with a fresh isolated session folder
 * - Projects & Export: Opens separate per-session library & 60fps Export Studio
 * - Recent Session pill at bottom for 1-tap export resume
 */
@Composable
fun LaunchHubScreen(
    sessions: List<SessionSummary>,
    freeStorageMb: Long,
    onOpenCapture: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenRemote: () -> Unit = {},
    remoteActive: Boolean = false,
    onQuickExportRecent: (SessionSummary) -> Unit
) {
    var entered by remember { mutableStateOf(false) }
    val easeOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    val card1Alpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(360, easing = easeOut),
        label = "c1a"
    )
    val card1Y by animateFloatAsState(
        targetValue = if (entered) 0f else 28f,
        animationSpec = tween(420, easing = easeOut),
        label = "c1y"
    )
    val card2Alpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(360, delayMillis = 70, easing = easeOut),
        label = "c2a"
    )
    val card2Y by animateFloatAsState(
        targetValue = if (entered) 0f else 32f,
        animationSpec = tween(440, delayMillis = 70, easing = easeOut),
        label = "c2y"
    )

    LaunchedEffect(Unit) { entered = true }

    val freeGbText = String.format(Locale.US, "%.1f GB free", freeStorageMb / 1024f)
    val latest = sessions.firstOrNull()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF1E120E), Color(0xFF070709), Color(0xFF040405)),
                    radius = 1100f
                )
            )
            .padding(horizontal = 20.dp, vertical = 20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "GrailLapse",
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${sessions.size} projects • $freeGbText",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFF9CA3AF)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.07f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "v4.4.1",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFF4D1A)
                        )
                    }
                }

                // Option 1: CAPTURE
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = card1Alpha
                            translationY = card1Y
                        }
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0x47FF4D1A), Color(0xF2141012))
                            )
                        )
                        .border(1.dp, Color(0x66FF4D1A), RoundedCornerShape(28.dp))
                        .bouncyClick(onClick = onOpenCapture)
                        .padding(22.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFFFF4D1A)),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .border(2.5.dp, Color.White, CircleShape)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.50f))
                                    .border(1.dp, Color(0x4D22C55E), CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF22C55E))
                                )
                                Text(
                                    text = "LIVE AE",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF22C55E)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(26.dp))
                        Text(
                            text = "Capture",
                            color = Color.White,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "New isolated session folder • Dual EV ramp • Zero clutter",
                            color = Color(0xFFD4D4D8),
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "OPEN CAMERA →",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFF4D1A)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Option 2: PROJECTS & EXPORT
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = card2Alpha
                            translationY = card2Y
                        }
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0x3338BDF8), Color(0xF50E1118))
                            )
                        )
                        .border(1.dp, Color(0x5538BDF8), RoundedCornerShape(28.dp))
                        .bouncyClick(onClick = onOpenProjects)
                        .padding(22.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0x3338BDF8))
                                    .border(1.dp, Color(0x6638BDF8), RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "◫",
                                    color = Color(0xFF7DD3FC),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.50f))
                                    .border(1.dp, Color(0x4D38BDF8), CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "${sessions.size} PROJECTS",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF7DD3FC)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(26.dp))
                        Text(
                            text = "Projects & Export",
                            color = Color.White,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Separate shoot folders, 6-digit logs & 60fps video merge",
                            color = Color(0xFFD4D4D8),
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "BROWSE & EXPORT →",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF7DD3FC)
                        )
                    }
                }
            }

            // Recent Session Quick Resume

                Spacer(modifier = Modifier.height(14.dp))

                // Option 3: REMOTE CONNECT (Offline QR + 2-Way Tent Control)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (remoteActive) Color(0x2422C55E) else Color.White.copy(alpha = 0.05f))
                        .border(
                            1.dp,
                            if (remoteActive) Color(0x6622C55E) else Color.White.copy(alpha = 0.14f),
                            RoundedCornerShape(22.dp)
                        )
                        .bouncyClick(onClick = onOpenRemote)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (remoteActive) "Remote Connect • ON" else "Remote Connect",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Offline QR • Control Start/Stop & Settings",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = if (remoteActive) Color(0xFF4ADE80) else Color(0xFF9CA3AF)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (remoteActive) Color(0x3322C55E) else Color(0x3338BDF8))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (remoteActive) "QR READY" else "QR PAIR",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (remoteActive) Color(0xFF4ADE80) else Color(0xFF38BDF8)
                        )
                    }
                }

            if (latest != null) {
                Column(modifier = Modifier.padding(bottom = 8.dp)) {
                    Text(
                        text = "RECENT SESSION",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF71717A),
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                            .bouncyClick { onQuickExportRecent(latest) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = latest.name,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${latest.frameCount} frames • ${String.format(Locale.US, "%.1fs", latest.frameCount / 60f)} @ 60fps",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = Color(0xFFA1A1AA)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x33FF4D1A))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Export",
                                color = Color(0xFFFF4D1A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "Tip: Every capture creates its own clean folder with IMG_000001.jpg sequence.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = Color(0xFF71717A),
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }
        }
    }
}

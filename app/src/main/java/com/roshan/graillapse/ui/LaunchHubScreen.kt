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
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.SessionSummary
import com.roshan.graillapse.ui.components.bouncyClick
import java.util.Locale

private val HubChassis = Color(0xFF0E0F11)
private val HubWell = Color(0xFF17181B)
private val HubActivePill = Color(0xFF2B2D32)
private val HubBorder = Color.White.copy(alpha = 0.09f)
private val HubBorderActive = Color.White.copy(alpha = 0.22f)
private val HubTextPrimary = Color(0xFFF5F5F7)
private val HubTextMuted = Color(0xFF838892)
private val HubVermilion = Color(0xFFD62218)
private val HubEmerald = Color(0xFF22C55E)

/**
 * Matte Hardware Camera Edition Launch Hub:
 * - Capture: Opens Live AE Matte Hardware camera with a fresh isolated session folder
 * - Projects & Export: Opens per-session library & 60fps Export Studio
 * - Remote Connect: Offline QR + 2-Way Tent Control
 * - Recent Session dock for 1-tap export resume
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
        animationSpec = tween(320, easing = easeOut),
        label = "c1a"
    )
    val card1Y by animateFloatAsState(
        targetValue = if (entered) 0f else 22f,
        animationSpec = tween(380, easing = easeOut),
        label = "c1y"
    )
    val card2Alpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(320, delayMillis = 60, easing = easeOut),
        label = "c2a"
    )
    val card2Y by animateFloatAsState(
        targetValue = if (entered) 0f else 26f,
        animationSpec = tween(400, delayMillis = 60, easing = easeOut),
        label = "c2y"
    )

    LaunchedEffect(Unit) { entered = true }

    val freeGbText = String.format(Locale.US, "%.1f GB FREE", freeStorageMb / 1024f)
    val latest = sessions.firstOrNull()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HubChassis)
            .displayCutoutPadding()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Matte Hardware Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(HubVermilion)
                            )
                            Text(
                                text = "GrailLapse",
                                color = HubTextPrimary,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.4).sp
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${sessions.size} PROJECTS  •  $freeGbText",
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.6.sp,
                                color = HubTextMuted,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(HubWell)
                            .border(1.dp, HubBorder, CircleShape)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "v5.1.1",
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = HubTextPrimary,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }

                // Option 1: CAPTURE — Matte Hardware Camera Deck
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = card1Alpha
                            translationY = card1Y
                        }
                        .clip(RoundedCornerShape(26.dp))
                        .background(HubWell)
                        .border(1.dp, HubBorder, RoundedCornerShape(26.dp))
                        .bouncyClick(onClick = onOpenCapture)
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Signature flat matte vermilion stadium shutter icon
                            Box(
                                modifier = Modifier
                                    .width(66.dp)
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(HubVermilion),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(HubChassis)
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(HubChassis)
                                    .border(1.dp, HubBorder, CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(HubEmerald)
                                )
                                Text(
                                    text = "LIVE AE",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                    color = HubTextPrimary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(22.dp))

                        Text(
                            text = "Capture",
                            color = HubTextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Isolated session folder • Dual EV Holy Grail ramp • Matte hardware viewfinder",
                            color = HubTextMuted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(HubActivePill)
                                .border(1.dp, HubBorderActive, RoundedCornerShape(999.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "OPEN CAMERA",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = HubTextPrimary
                            )
                            Text(
                                text = "→",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = HubVermilion
                            )
                        }
                    }
                }

                // Option 2: PROJECTS & EXPORT — Matte Hardware Studio Deck
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = card2Alpha
                            translationY = card2Y
                        }
                        .clip(RoundedCornerShape(26.dp))
                        .background(HubWell)
                        .border(1.dp, HubBorder, RoundedCornerShape(26.dp))
                        .bouncyClick(onClick = onOpenProjects)
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(HubChassis)
                                    .border(1.dp, HubBorder, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "◫",
                                    color = HubTextPrimary,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(HubChassis)
                                    .border(1.dp, HubBorder, CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "${sessions.size} PROJECTS",
                                    style = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                        color = HubTextMuted,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        Text(
                            text = "Projects & Export",
                            color = HubTextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Per-shoot folders, 6-digit logs, deflicker, star trails & 60fps render",
                            color = HubTextMuted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(HubChassis)
                                .border(1.dp, HubBorder, RoundedCornerShape(999.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "BROWSE & EXPORT",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = HubTextPrimary
                            )
                            Text(
                                text = "→",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = HubTextMuted
                            )
                        }
                    }
                }

                // Option 3: REMOTE CONNECT — Recessed Hardware Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(HubWell)
                        .border(
                            1.dp,
                            if (remoteActive) HubEmerald.copy(alpha = 0.45f) else HubBorder,
                            RoundedCornerShape(22.dp)
                        )
                        .bouncyClick(onClick = onOpenRemote)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (remoteActive) HubEmerald else HubTextMuted.copy(alpha = 0.5f))
                            )
                            Text(
                                text = if (remoteActive) "Remote Connect • LIVE" else "Remote Connect",
                                color = HubTextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Offline QR • Control Start/Stop & Exposure from Tent",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = HubTextMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (remoteActive) HubEmerald.copy(alpha = 0.16f) else HubActivePill)
                            .border(
                                1.dp,
                                if (remoteActive) HubEmerald.copy(alpha = 0.5f) else HubBorderActive,
                                CircleShape
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (remoteActive) "QR READY" else "QR PAIR",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (remoteActive) HubEmerald else HubTextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Recent Session Quick Resume Dock
            if (latest != null) {
                Column(modifier = Modifier.padding(bottom = 6.dp)) {
                    Text(
                        text = "RECENT SESSION",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp,
                        color = HubTextMuted,
                        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(HubWell)
                            .border(1.dp, HubBorder, RoundedCornerShape(22.dp))
                            .bouncyClick { onQuickExportRecent(latest) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = latest.name,
                                color = HubTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${latest.frameCount} FRAMES  •  ${String.format(Locale.US, "%.1fs", latest.frameCount / 60f)} @ 60FPS",
                                style = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = HubTextMuted,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(HubVermilion)
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "EXPORT",
                                fontFamily = FontFamily.Monospace,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(HubWell)
                        .border(1.dp, HubBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    Text(
                        text = "Every capture creates an isolated folder with sequential IMG_000001.jpg frames.",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = HubTextMuted
                    )
                }
            }
        }
    }
}

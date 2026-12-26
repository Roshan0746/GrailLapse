package com.roshan.graillapse.ui

import com.roshan.graillapse.ui.theme.GeistMono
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.SessionSummary
import com.roshan.graillapse.engine.SkySnapshot
import com.roshan.graillapse.ui.components.SkyBrainHubCard
import com.roshan.graillapse.ui.components.GrailPhysics
import com.roshan.graillapse.ui.components.PulseDot
import com.roshan.graillapse.ui.components.bouncyClick
import com.roshan.graillapse.ui.components.grailAmbientShimmer
import com.roshan.graillapse.ui.components.grailSpecularCard
import com.roshan.graillapse.ui.components.weightedCardClick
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
 * Matte Hardware Camera Edition Launch Hub.
 * Split into small sub-composables to keep ART bytecode register pressure low on Android 16 (SDK 36).
 */
@Composable
fun LaunchHubScreen(
    sessions: List<SessionSummary>,
    freeStorageMb: Long,
    onOpenCapture: () -> Unit,
    onOpenProCam: () -> Unit = {},
    onOpenProjects: () -> Unit,
    onOpenRemote: () -> Unit = {},
    remoteActive: Boolean = false,
    skySnapshot: SkySnapshot? = null,
    isRefreshingLoc: Boolean = false,
    onRefreshLocation: (() -> Unit)? = null,
    onOpenSkyTimeline: () -> Unit = {},
    onOpenSkyAr: () -> Unit = {},
    astroRedMode: Boolean = false,
    onToggleAstroRedMode: () -> Unit = {},
    incompleteSession: SessionSummary? = null,
    onResumeIncomplete: (SessionSummary) -> Unit = {},
    onExportIncomplete: (SessionSummary) -> Unit = {},
    onDismissIncomplete: (SessionSummary) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onQuickExportRecent: (SessionSummary) -> Unit
) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

    val card1Alpha by animateFloatAsState(if (entered) 1f else 0f, GrailPhysics.weightedSpring(), label = "c1a")
    val card1Y by animateFloatAsState(if (entered) 0f else 28f, GrailPhysics.weightedSpring(), label = "c1y")
    val card2Alpha by animateFloatAsState(if (entered) 1f else 0f, tween(280, 60), label = "c2a")
    val card2Y by animateFloatAsState(if (entered) 0f else 34f, GrailPhysics.weightedSpring(), label = "c2y")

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
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                HubHeader(
                    projectCount = sessions.size,
                    freeGbText = freeGbText,
                    astroRedMode = astroRedMode,
                    onToggleAstroRedMode = onToggleAstroRedMode,
                    onOpenSettings = onOpenSettings
                )

                if (incompleteSession != null) {
                    IncompleteSessionBanner(
                        session = incompleteSession,
                        onResume = { onResumeIncomplete(incompleteSession) },
                        onExport = { onExportIncomplete(incompleteSession) },
                        onDismiss = { onDismissIncomplete(incompleteSession) }
                    )
                }

                if (skySnapshot != null) {
                    SkyBrainHubCard(
                        snapshot = skySnapshot,
                        isRefreshingLoc = isRefreshingLoc,
                        onRefreshLocation = onRefreshLocation,
                        onClick = onOpenSkyTimeline
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(HubWell)
                        .border(1.dp, Color(0x55FF9F0A), RoundedCornerShape(18.dp))
                        .bouncyClick(onClick = onOpenSkyAr)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Offline Sky AR", color = HubTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("Sun • Moon • Milky Way Core + Gyro Hold", fontFamily = GeistMono, fontSize = 9.5.sp, color = HubTextMuted)
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x28FF9F0A))
                            .border(1.dp, Color(0xFFFF9F0A), CircleShape)
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text("SKY AR →", fontFamily = GeistMono, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF9F0A))
                    }
                }

                CaptureDeckCard(
                    alpha = card1Alpha,
                    translationY = card1Y,
                    onClick = onOpenCapture
                )

                ProCamDeckCard(
                    alpha = card2Alpha,
                    translationY = card2Y,
                    onClick = onOpenProCam
                )

                ProjectsDeckCard(
                    projectCount = sessions.size,
                    alpha = card2Alpha,
                    translationY = card2Y,
                    onClick = onOpenProjects
                )

                RemoteDeckRow(remoteActive = remoteActive, onClick = onOpenRemote)

                Spacer(modifier = Modifier.height(4.dp))

                if (latest != null) {
                    RecentSessionDock(
                        sessionName = latest.name,
                        frameCount = latest.frameCount,
                        onExport = { onQuickExportRecent(latest) }
                    )
                } else {
                    EmptySessionTip()
                }
            }

            HubThreeTabBar(
                onCapture = onOpenCapture,
                onProCam = onOpenProCam,
                onExport = onOpenProjects
            )
        }
    }
}

@Composable
private fun HubHeader(
    projectCount: Int,
    freeGbText: String,
    astroRedMode: Boolean,
    onToggleAstroRedMode: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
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
                text = "$projectCount PROJECTS  •  $freeGbText",
                style = TextStyle(
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.6.sp,
                    color = HubTextMuted,
                    fontFeatureSettings = "tnum"
                )
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (astroRedMode) HubVermilion.copy(alpha = 0.24f) else HubWell)
                    .border(
                        1.dp,
                        if (astroRedMode) HubVermilion else HubBorder,
                        CircleShape
                    )
                    .bouncyClick(onClick = onToggleAstroRedMode)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (astroRedMode) HubVermilion else HubTextMuted)
                )
                Text(
                    text = "RED",
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (astroRedMode) Color.White else HubTextMuted
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(HubWell)
                    .border(1.dp, HubBorderActive, CircleShape)
                    .bouncyClick(onClick = onOpenSettings),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = HubTextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CaptureDeckCard(
    alpha: Float,
    translationY: Float,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.alpha = alpha
                this.translationY = translationY
            }
            .clip(RoundedCornerShape(26.dp))
            .background(HubWell)
            .border(1.dp, HubBorder, RoundedCornerShape(26.dp))
            .weightedCardClick(onClick = onClick)
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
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
                PulseDot(color = HubEmerald, active = true, size = 6.dp)
                Text(
                    text = "LIVE AE",
                    fontFamily = GeistMono,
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
        DeckActionPill(label = "OPEN CAMERA", arrowColor = HubVermilion, elevated = true)
    }
}

@Composable
private fun ProCamDeckCard(
    alpha: Float,
    translationY: Float,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.alpha = alpha
                this.translationY = translationY
            }
            .clip(RoundedCornerShape(26.dp))
            .background(HubWell)
            .border(1.dp, HubBorder, RoundedCornerShape(26.dp))
            .weightedCardClick(onClick = onClick)
            .padding(20.dp)
    ) {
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
                    text = "✦",
                    color = Color(0xFF38BDF8),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(HubChassis)
                    .border(1.dp, Color(0x5538BDF8), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                PulseDot(color = Color(0xFF38BDF8), active = true, size = 6.dp)
                Text(
                    text = "6 ENGINES",
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = Color(0xFF38BDF8)
                )
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "Pro Cam Studio",
            color = HubTextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "AEB HDR • Live ND64 • Light Composite • Astro 15s • Crowd Eraser • Focus Stack",
            color = HubTextMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
        Spacer(modifier = Modifier.height(16.dp))
        DeckActionPill(label = "OPEN PRO CAM", arrowColor = Color(0xFF38BDF8), elevated = true)
    }
}

@Composable
private fun HubThreeTabBar(
    onCapture: () -> Unit,
    onProCam: () -> Unit,
    onExport: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(HubChassis)
            .border(1.dp, HubBorder)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HubTabPill("CAPTURE", active = true, tint = HubVermilion, modifier = Modifier.weight(1f), onClick = onCapture)
        HubTabPill("PRO CAM", active = false, tint = Color(0xFF38BDF8), modifier = Modifier.weight(1f), onClick = onProCam)
        HubTabPill("EXPORT", active = false, tint = HubEmerald, modifier = Modifier.weight(1f), onClick = onExport)
    }
}

@Composable
private fun HubTabPill(
    label: String,
    active: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) HubActivePill else HubWell)
            .border(1.dp, if (active) tint.copy(alpha = 0.65f) else HubBorder, RoundedCornerShape(12.dp))
            .bouncyClick(pressedScale = 0.94f, onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = GeistMono,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.7.sp,
            color = if (active) tint else HubTextPrimary
        )
    }
}

@Composable
private fun ProjectsDeckCard(
    projectCount: Int,
    alpha: Float,
    translationY: Float,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.alpha = alpha
                this.translationY = translationY
            }
            .clip(RoundedCornerShape(26.dp))
            .background(HubWell)
            .border(1.dp, HubBorder, RoundedCornerShape(26.dp))
            .weightedCardClick(onClick = onClick)
            .padding(20.dp)
    ) {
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
                    text = "$projectCount PROJECTS",
                    style = TextStyle(
                        fontFamily = GeistMono,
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
        DeckActionPill(label = "BROWSE & EXPORT", arrowColor = HubTextMuted, elevated = false)
    }
}

@Composable
private fun DeckActionPill(label: String, arrowColor: Color, elevated: Boolean) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (elevated) HubActivePill else HubChassis)
            .border(1.dp, if (elevated) HubBorderActive else HubBorder, RoundedCornerShape(999.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            fontFamily = GeistMono,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            color = HubTextPrimary
        )
        Text(
            text = "→",
            fontFamily = GeistMono,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = arrowColor
        )
    }
}

@Composable
private fun RemoteDeckRow(remoteActive: Boolean, onClick: () -> Unit) {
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
            .bouncyClick(onClick = onClick)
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
                fontFamily = GeistMono,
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
                fontFamily = GeistMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (remoteActive) HubEmerald else HubTextPrimary
            )
        }
    }
}

@Composable
private fun RecentSessionDock(
    sessionName: String,
    frameCount: Int,
    onExport: () -> Unit
) {
    Column(modifier = Modifier.padding(bottom = 6.dp)) {
        Text(
            text = "RECENT SESSION",
            fontFamily = GeistMono,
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
                .bouncyClick(onClick = onExport)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sessionName,
                    color = HubTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$frameCount FRAMES  •  ${String.format(Locale.US, "%.1fs", frameCount / 60f)} @ 60FPS",
                    style = TextStyle(
                        fontFamily = GeistMono,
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
                    fontFamily = GeistMono,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
        }
    }
}

@Composable
private fun IncompleteSessionBanner(
    session: SessionSummary,
    onResume: () -> Unit,
    onExport: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(HubWell)
            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF59E0B))
                )
                Text(
                    text = "RECOVERABLE SESSION",
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    color = Color(0xFFF59E0B)
                )
            }
            Text(
                text = "DISMISS ✕",
                fontFamily = GeistMono,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = HubTextMuted,
                modifier = Modifier.bouncyClick(onClick = onDismiss)
            )
        }
        Text(
            text = "${session.name}  •  ${session.frameCount} frames saved",
            color = HubTextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(HubVermilion)
                    .bouncyClick(onClick = onResume)
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "RESUME SHOOT",
                    fontFamily = GeistMono,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(HubChassis)
                    .border(1.dp, HubBorderActive, RoundedCornerShape(999.dp))
                    .bouncyClick(onClick = onExport)
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "EXPORT NOW",
                    fontFamily = GeistMono,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = HubTextPrimary
                )
            }
        }
    }
}

@Composable
private fun EmptySessionTip() {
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
            fontFamily = GeistMono,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            color = HubTextMuted
        )
    }
}

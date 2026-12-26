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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.graphics.Brush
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
import com.roshan.graillapse.ui.components.grailGlassChrome
import com.roshan.graillapse.ui.components.weightedCardClick
import java.util.Locale

private val HubChassis = Color(0xFF08080A)
private val HubWell = Color(0xFF121218)
private val HubActivePill = Color(0xFF23252C)
private val HubBorder = Color.White.copy(alpha = 0.09f)
private val HubBorderActive = Color.White.copy(alpha = 0.22f)
private val HubTextPrimary = Color(0xFFF5F5F7)
private val HubTextMuted = Color(0xFF838892)
private val HubVermilion = Color(0xFFD62218)
private val HubEmerald = Color(0xFF22C55E)
private val HubSky = Color(0xFF38BDF8)
private val HubAmber = Color(0xFFFF9F0A)

/**
 * Matte Hardware Camera Edition Launch Hub — Option A Bento 2-Col Split.
 * Strict 4dp/8dp grid: 16dp horizontal edge rails, 10dp vertical gap, 20dp outer / 12dp inner / CircleShape pills.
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
    val card1Y by animateFloatAsState(if (entered) 0f else 22f, GrailPhysics.weightedSpring(), label = "c1y")
    val card2Alpha by animateFloatAsState(if (entered) 1f else 0f, tween(240, 40), label = "c2a")
    val card2Y by animateFloatAsState(if (entered) 0f else 26f, GrailPhysics.weightedSpring(), label = "c2y")

    val freeGbText = String.format(Locale.US, "%.1f GB FREE", freeStorageMb / 1024f)
    val latest = sessions.firstOrNull()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HubChassis)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    compact = true,
                    onClick = onOpenSkyTimeline
                )
            }

            CaptureDeckCard(
                alpha = card1Alpha,
                translationY = card1Y,
                onClick = onOpenCapture
            )

            // Option A: Symmetric 2-Column Bento Row (equal height via IntrinsicSize.Min)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .graphicsLayer {
                        alpha = card2Alpha
                        translationY = card2Y
                    },
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BentoProCamTile(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = onOpenProCam
                )
                BentoSkyArTile(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = onOpenSkyAr
                )
            }

            RemoteDeckRow(remoteActive = remoteActive, onClick = onOpenRemote)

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

        // Floating Frosted Glass Capsule Bottom Nav Bar (aligned to exact 16dp edge rails)
        HubFloatingTabBar(
            onCapture = onOpenCapture,
            onProCam = onOpenProCam,
            onExport = onOpenProjects,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .displayCutoutPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )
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
            .padding(top = 4.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(HubVermilion)
                )
                Text(
                    text = "GrailLapse",
                    color = HubTextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$projectCount PROJECTS  •  $freeGbText",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = GeistMono,
                    fontSize = 9.5.sp,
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
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(if (astroRedMode) HubVermilion.copy(alpha = 0.24f) else HubWell)
                    .border(
                        1.dp,
                        if (astroRedMode) HubVermilion else HubBorder,
                        CircleShape
                    )
                    .bouncyClick(onClick = onToggleAstroRedMode)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (astroRedMode) HubVermilion else HubTextMuted)
                )
                Text(
                    text = "RED",
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (astroRedMode) Color.White else HubTextMuted,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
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
            .clip(RoundedCornerShape(20.dp))
            .background(HubWell)
            .border(1.dp, HubBorder, RoundedCornerShape(20.dp))
            .weightedCardClick(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(26.dp)
                    .clip(CircleShape)
                    .background(HubVermilion),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(HubChassis)
                )
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(HubChassis)
                    .border(1.dp, HubBorder, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PulseDot(color = HubEmerald, active = true, size = 6.dp)
                Text(
                    text = "LIVE AE",
                    fontFamily = GeistMono,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = HubTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Capture",
                color = HubTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Dual EV Holy Grail ramp • Matte hardware viewfinder",
                color = HubTextMuted,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        DeckActionPill(label = "OPEN CAMERA", arrowColor = HubVermilion, elevated = true)
    }
}

@Composable
private fun BentoProCamTile(
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(HubWell)
            .border(1.dp, HubBorder, RoundedCornerShape(20.dp))
            .weightedCardClick(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(HubChassis)
                    .border(1.dp, HubSky.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "✦",
                    color = HubSky,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(HubSky.copy(alpha = 0.14f))
                    .border(1.dp, HubSky.copy(alpha = 0.50f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "6",
                    maxLines = 1,
                    style = TextStyle(
                        fontFamily = GeistMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = HubSky,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "Pro Cam",
                color = HubTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "HDR · ND · Astro · Eraser",
                fontFamily = GeistMono,
                fontSize = 9.5.sp,
                color = HubTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BentoSkyArTile(
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(HubAmber.copy(alpha = 0.14f), HubWell)
                )
            )
            .border(1.dp, HubAmber.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
            .weightedCardClick(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(HubChassis)
                    .border(1.dp, HubAmber.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "◎",
                    color = HubAmber,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(HubAmber.copy(alpha = 0.18f))
                    .border(1.dp, HubAmber.copy(alpha = 0.72f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "AR",
                    fontFamily = GeistMono,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = HubAmber,
                    maxLines = 1
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "Sky AR",
                color = HubTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Sun · Moon · MW + Gyro",
                fontFamily = GeistMono,
                fontSize = 9.5.sp,
                color = HubAmber.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HubFloatingTabBar(
    onCapture: () -> Unit,
    onProCam: () -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .grailGlassChrome(
                cornerRadius = 999.dp,
                tintColor = Color(0xD214161D),
                borderAccent = Color.White,
                borderTopAlpha = 0.24f,
                borderBottomAlpha = 0.08f
            )
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HubTabPill("CAPTURE", active = true, tint = HubVermilion, modifier = Modifier.weight(1f), onClick = onCapture)
        HubTabPill("PRO CAM", active = false, tint = HubSky, modifier = Modifier.weight(1f), onClick = onProCam)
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
            .height(40.dp)
            .clip(CircleShape)
            .background(if (active) HubActivePill else Color.Transparent)
            .border(1.dp, if (active) tint.copy(alpha = 0.65f) else Color.Transparent, CircleShape)
            .bouncyClick(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = GeistMono,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            color = if (active) tint else HubTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DeckActionPill(label: String, arrowColor: Color, elevated: Boolean) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (elevated) HubActivePill else HubChassis)
            .border(1.dp, if (elevated) HubBorderActive else HubBorder, CircleShape)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            fontFamily = GeistMono,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            color = HubTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "→",
            fontFamily = GeistMono,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = arrowColor,
            maxLines = 1
        )
    }
}

@Composable
private fun RemoteDeckRow(remoteActive: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(HubWell)
            .border(
                1.dp,
                if (remoteActive) HubEmerald.copy(alpha = 0.45f) else HubBorder,
                RoundedCornerShape(20.dp)
            )
            .bouncyClick(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Offline QR • Control Start/Stop from Tent",
                fontFamily = GeistMono,
                fontSize = 9.5.sp,
                color = HubTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
                .padding(horizontal = 11.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (remoteActive) "QR READY" else "QR PAIR",
                fontFamily = GeistMono,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (remoteActive) HubEmerald else HubTextPrimary,
                maxLines = 1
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(HubWell)
            .border(1.dp, HubBorder, RoundedCornerShape(20.dp))
            .bouncyClick(onClick = onExport)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = sessionName,
                color = HubTextPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "RECENT  •  $frameCount F  •  ${String.format(Locale.US, "%.1fs", frameCount / 60f)} @ 60FPS",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = GeistMono,
                    fontSize = 9.5.sp,
                    color = HubTextMuted,
                    fontFeatureSettings = "tnum"
                )
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(HubVermilion)
                .padding(horizontal = 14.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "EXPORT",
                fontFamily = GeistMono,
                color = Color.White,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                maxLines = 1
            )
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

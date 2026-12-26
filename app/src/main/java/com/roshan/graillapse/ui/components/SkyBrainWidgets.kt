package com.roshan.graillapse.ui.components

import com.roshan.graillapse.ui.theme.GeistMono
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.SkySnapshot
import com.roshan.graillapse.engine.SolarEphemeris
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private val SbChassis = Color(0xFF0E0F11)
private val SbWell = Color(0xFF17181B)
private val SbPill = Color(0xFF2B2D32)
private val SbBorder = Color.White.copy(alpha = 0.09f)
private val SbBorderActive = Color.White.copy(alpha = 0.24f)
private val SbText = Color(0xFFF5F5F7)
private val SbMuted = Color(0xFF838892)
private val SbSky = Color(0xFF38BDF8)
private val SbAmber = Color(0xFFF59E0B)
private val SbEmerald = Color(0xFF22C55E)
private val SbVermilion = Color(0xFFD62218)

/**
 * Upgraded informational Sky Brain card for LaunchHubScreen.
 */
@Composable
fun SkyBrainHubCard(
    snapshot: SkySnapshot,
    onClick: () -> Unit,
    isRefreshingLoc: Boolean = false,
    onRefreshLocation: (() -> Unit)? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val pulseInf = rememberInfiniteTransition(label = "hubNowPulse")
    val pulseAlpha by pulseInf.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1150), RepeatMode.Reverse),
        label = "hubPulseAlpha"
    )
    val dayFrac = (snapshot.nowMinutes / 1440f).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .grailGlassChrome(
                cornerRadius = 20.dp,
                tintColor = Color(0xCC121B28),
                borderAccent = SbSky,
                borderTopAlpha = 0.36f,
                borderBottomAlpha = 0.10f
            )
            .bouncyClick(pressedScale = 0.97f, onClick = onClick)
            .padding(if (compact) 12.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
    ) {
        // Header row: Location + Elevation + EV/min + Phase pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column {
                Text(
                    text = "SKY BRAIN  •  ${snapshot.locationLabel}",
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    letterSpacing = 0.8.sp,
                    color = SbSky,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = snapshot.sunElevText,
                        style = TextStyle(
                            fontFamily = GeistMono,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = SbText,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    Text(
                        text = String.format(Locale.US, "%.2f EV/min", snapshot.phase.evRatePerMin),
                        style = TextStyle(
                            fontFamily = GeistMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = SbSky,
                            fontFeatureSettings = "tnum"
                        ),
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onRefreshLocation != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xB80E0F11))
                            .border(
                                1.dp,
                                if (isRefreshingLoc) SbAmber.copy(alpha = 0.65f) else SbSky.copy(alpha = 0.45f),
                                RoundedCornerShape(999.dp)
                            )
                            .bouncyClick(pressedScale = 0.92f, onClick = onRefreshLocation)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (isRefreshingLoc) "LOC…" else "↻ LOC",
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = if (isRefreshingLoc) SbAmber else SbSky
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xB80E0F11))
                        .border(1.dp, SbBorderActive, RoundedCornerShape(999.dp))
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = snapshot.phase.label,
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        color = SbText
                    )
                }
            }
        }

        // Full-day color spectrum bar with pulsing NOW marker
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xFF090D1A),
                                Color(0xFF1E3A8A),
                                Color(0xFF0284C7),
                                Color(0xFFEA580C),
                                Color(0xFFEAB308),
                                Color(0xFFEAB308),
                                Color(0xFFEA580C),
                                Color(0xFF0284C7),
                                Color(0xFF1E3A8A),
                                Color(0xFF090D1A)
                            )
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
            )
            val markerX = (maxWidth - 4.dp) * dayFrac
            Box(
                modifier = Modifier
                    .offset(x = markerX)
                    .width(4.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = pulseAlpha))
                    .border(1.dp, SbVermilion, RoundedCornerShape(999.dp))
            )
        }

        if (compact) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SbInfoTile(
                    k = "NEXT EVENT",
                    v = "${snapshot.nextEvent.name} ${SolarEphemeris.format12Short(snapshot.nextEvent.minuteOfDay)}",
                    s = "in ${snapshot.countdownShort}",
                    modifier = Modifier.weight(1f)
                )
                SbInfoTile(
                    k = "MOON STATUS",
                    v = "${snapshot.moonIllumPct.roundToInt()}% • ${snapshot.moonPhaseName}",
                    s = "↑${SolarEphemeris.format12Short(snapshot.moonRiseMin)}  ↓${SolarEphemeris.format12Short(snapshot.moonSetMin)}",
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            // 2x2 Info grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SbInfoTile(
                    k = "NEXT EVENT",
                    v = "${snapshot.nextEvent.name} ${SolarEphemeris.format12Short(snapshot.nextEvent.minuteOfDay)}",
                    s = "in ${snapshot.countdownShort}",
                    modifier = Modifier.weight(1f)
                )
                SbInfoTile(
                    k = "AFTER THAT",
                    v = "${snapshot.afterNextEvent.name} ${SolarEphemeris.format12Short(snapshot.afterNextEvent.minuteOfDay)}",
                    s = snapshot.afterNextEvent.subtitle,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SbInfoTile(
                    k = "MOON STATUS",
                    v = "${snapshot.moonIllumPct.roundToInt()}% • ${snapshot.moonPhaseName}",
                    s = "↑${SolarEphemeris.format12Short(snapshot.moonRiseMin)}  ↓${SolarEphemeris.format12Short(snapshot.moonSetMin)}",
                    modifier = Modifier.weight(1f)
                )
                SbInfoTile(
                    k = "SHOOT WINDOW",
                    v = snapshot.shootScoreLabel,
                    s = snapshot.shootScoreSub,
                    vColor = if (snapshot.darkSkyIdeal) SbEmerald else SbAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Footer row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = snapshot.darkSummary,
                fontFamily = GeistMono,
                fontSize = 9.5.sp,
                color = SbMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "TIMELINE ›",
                fontFamily = GeistMono,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                color = SbSky
            )
        }
    }
}

@Composable
private fun SbInfoTile(
    k: String,
    v: String,
    s: String,
    vColor: Color = SbText,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(Color(0xB80E0F11))
            .border(1.dp, SbBorder, RoundedCornerShape(13.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = k,
            fontFamily = GeistMono,
            fontSize = 8.5.sp,
            letterSpacing = 0.5.sp,
            color = SbMuted
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = v,
            style = TextStyle(
                fontFamily = GeistMono,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = vColor,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = s,
            fontSize = 9.sp,
            color = SbMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Compact live Camera HUD phase pill.
 * Tapping pops a small in-place Next-Event Mini-Log right beneath it that auto-minimizes after 10 seconds.
 */
@Composable
fun CameraSkyPhasePill(
    snapshot: SkySnapshot,
    onOpenTimeline: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var remainingMs by remember { mutableIntStateOf(0) }

    LaunchedEffect(expanded) {
        if (!expanded) return@LaunchedEffect
        remainingMs = 10_000
        while (remainingMs > 0 && expanded) {
            delay(200L)
            remainingMs = (remainingMs - 200).coerceAtLeast(0)
        }
        expanded = false
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xC80E0F11))
                .border(
                    1.dp,
                    if (expanded) SbSky.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.22f),
                    RoundedCornerShape(999.dp)
                )
                .bouncyClick(pressedScale = 0.94f) {
                    expanded = !expanded
                }
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color(snapshot.phase.colorHex))
            )
            Text(
                text = "${snapshot.nextEvent.name.uppercase()} IN ${snapshot.countdownShort}",
                style = TextStyle(
                    fontFamily = GeistMono,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SbText,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(150)) + expandVertically(tween(180)),
            exit = fadeOut(tween(130)) + shrinkVertically(tween(150))
        ) {
            val secLeft = ((remainingMs + 999) / 1000).coerceIn(0, 10)
            val progressFrac = (remainingMs / 10_000f).coerceIn(0f, 1f)
            val inBlueWindow = snapshot.sunElevationDeg <= -2.0 && snapshot.sunElevationDeg >= -6.0

            Column(
                modifier = Modifier
                    .widthIn(max = 236.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xDE0E0F11))
                    .border(1.dp, SbSky.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "NEXT SKY EVENT",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        letterSpacing = 0.6.sp,
                        color = SbSky
                    )
                    Text(
                        text = "auto-hide ${secLeft}s",
                        style = TextStyle(
                            fontFamily = GeistMono,
                            fontSize = 9.sp,
                            color = SbMuted,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }

                Text(
                    text = "${snapshot.nextEvent.name} — ${SolarEphemeris.format12(snapshot.nextEvent.minuteOfDay)}",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SbText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "In ${snapshot.countdownShort} • Sun ${snapshot.sunElevText} • ☾ ${snapshot.moonIllumPct.roundToInt()}%",
                    style = TextStyle(
                        fontFamily = GeistMono,
                        fontSize = 9.sp,
                        color = SbMuted,
                        fontFeatureSettings = "tnum"
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (inBlueWindow) "FG: AUTO NOW" else "FG: ARMED (-2°..-6°)",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.5.sp,
                        color = if (inBlueWindow) SbSky else SbEmerald
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(SbPill)
                            .border(1.dp, SbBorderActive, RoundedCornerShape(999.dp))
                            .bouncyClick {
                                expanded = false
                                onOpenTimeline()
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "FULL ›",
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.5.sp,
                            color = SbText
                        )
                    }
                }

                // 10s auto-minimize progress bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFrac)
                            .height(3.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(SbSky)
                    )
                }
            }
        }
    }
}

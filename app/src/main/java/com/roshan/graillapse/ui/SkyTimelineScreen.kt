package com.roshan.graillapse.ui

import com.roshan.graillapse.ui.theme.GeistMono
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.SkyEvent
import com.roshan.graillapse.engine.SkySnapshot
import com.roshan.graillapse.engine.SolarEphemeris
import com.roshan.graillapse.ui.components.bouncyClick
import kotlin.math.roundToInt

private val TlChassis = Color(0xFF0E0F11)
private val TlWell = Color(0xFF17181B)
private val TlTrack = Color(0xFF121316)
private val TlBorder = Color.White.copy(alpha = 0.09f)
private val TlBorderActive = Color.White.copy(alpha = 0.24f)
private val TlTextPrimary = Color(0xFFF5F5F7)
private val TlTextMuted = Color(0xFF838892)
private val TlVermilion = Color(0xFFD62218)
private val TlSky = Color(0xFF38BDF8)
private val TlAmber = Color(0xFFF59E0B)
private val TlEmerald = Color(0xFF22C55E)

/**
 * Upgraded Matte Hardware Vertical Sky Timeline.
 * Decomposed into small sub-composables for Android 16 (SDK 36) ART verifier safety.
 */
@Composable
fun SkyTimelineScreen(
    snapshot: SkySnapshot,
    isRefreshingLoc: Boolean = false,
    onRefreshLocation: (() -> Unit)? = null,
    onOpenSkyAr: () -> Unit = {},
    onBack: () -> Unit
) {
    val pulseInf = rememberInfiniteTransition(label = "nowPulse")
    val pulseAlpha by pulseInf.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TlChassis)
            .displayCutoutPadding()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TimelineHeader(
            locationLabel = snapshot.locationLabel,
            phaseLabel = snapshot.phase.label,
            isRefreshingLoc = isRefreshingLoc,
            onRefreshLocation = onRefreshLocation,
            onOpenSkyAr = onOpenSkyAr,
            onBack = onBack
        )

        TimelineHeroCard(
            snapshot = snapshot,
            pulseAlpha = pulseAlpha
        )

        TimelineSpineCard(
            snapshot = snapshot,
            pulseAlpha = pulseAlpha
        )

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun TimelineHeader(
    locationLabel: String,
    phaseLabel: String,
    isRefreshingLoc: Boolean,
    onRefreshLocation: (() -> Unit)?,
    onOpenSkyAr: () -> Unit,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(TlWell)
                    .border(1.dp, TlBorder, CircleShape)
                    .bouncyClick(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TlTextPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column {
                Text(
                    text = "SKY TIMELINE",
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 0.8.sp,
                    color = TlTextPrimary
                )
                Text(
                    text = "$locationLabel  •  OFFLINE EPHEMERIS",
                    fontFamily = GeistMono,
                    fontSize = 9.5.sp,
                    color = TlTextMuted
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(TlAmber.copy(alpha = 0.20f))
                    .border(1.dp, TlAmber.copy(alpha = 0.70f), CircleShape)
                    .bouncyClick(pressedScale = 0.92f, onClick = onOpenSkyAr)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "SKY AR",
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = TlAmber
                )
            }
            if (onRefreshLocation != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(TlWell)
                        .border(1.dp, if (isRefreshingLoc) TlAmber else TlSky.copy(alpha = 0.50f), CircleShape)
                        .bouncyClick(pressedScale = 0.92f, onClick = onRefreshLocation)
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isRefreshingLoc) "LOC…" else "↻ LOC",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (isRefreshingLoc) TlAmber else TlSky
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(TlWell)
                    .border(1.dp, TlBorderActive, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = phaseLabel,
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    color = TlTextPrimary
                )
            }
        }
    }
}

@Composable
private fun TimelineHeroCard(
    snapshot: SkySnapshot,
    pulseAlpha: Float
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0x24F59E0B), TlWell, Color(0x1E38BDF8))
                )
            )
            .border(1.dp, TlBorderActive, RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HeroStatTile(
                label = "SUN ELEV",
                value = snapshot.sunElevText,
                valueColor = TlTextPrimary,
                modifier = Modifier.weight(1f)
            )
            HeroStatTile(
                label = "MOON",
                value = "${snapshot.moonIllumPct.roundToInt()}%",
                valueColor = TlSky,
                modifier = Modifier.weight(1f)
            )
            HeroStatTile(
                label = "DARK SKY",
                value = if (snapshot.darkSkyIdeal) "IDEAL" else "SHORT",
                valueColor = if (snapshot.darkSkyIdeal) TlEmerald else TlAmber,
                modifier = Modifier.weight(1f)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xB80E0F11))
                .border(1.dp, TlBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            ElevationCurveCanvas(
                sunCurve = snapshot.sunCurveDeg,
                moonCurve = snapshot.moonCurveDeg,
                nowMinutes = snapshot.nowMinutes,
                nowElev = snapshot.sunElevationDeg.toFloat(),
                pulseAlpha = pulseAlpha
            )
        }
    }
}

@Composable
private fun HeroStatTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(Color(0xBC0E0F11))
            .border(1.dp, TlBorder, RoundedCornerShape(13.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            fontFamily = GeistMono,
            fontSize = 9.sp,
            color = TlTextMuted,
            letterSpacing = 0.6.sp
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = TextStyle(
                fontFamily = GeistMono,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                fontFeatureSettings = "tnum"
            )
        )
    }
}

@Composable
private fun ElevationCurveCanvas(
    sunCurve: List<Float>,
    moonCurve: List<Float>,
    nowMinutes: Int,
    nowElev: Float,
    pulseAlpha: Float
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val pad = 8f
        fun mapY(e: Float): Float = h - pad - ((e + 65f) / 140f) * (h - 2f * pad)
        val horizonY = mapY(0f)
        val blueY = mapY(-6f)

        // Blue hour band
        drawRect(
            color = TlSky.copy(alpha = 0.14f),
            topLeft = Offset(0f, horizonY),
            size = Size(w, (blueY - horizonY).coerceAtLeast(3f))
        )
        // Horizon dashed line
        drawLine(
            color = Color.White.copy(alpha = 0.22f),
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = 1.4f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
        )

        if (moonCurve.size > 1) {
            val mp = Path()
            moonCurve.forEachIndexed { idx, deg ->
                val x = (idx.toFloat() / (moonCurve.size - 1)) * w
                val y = mapY(deg)
                if (idx == 0) mp.moveTo(x, y) else mp.lineTo(x, y)
            }
            drawPath(mp, color = TlSky.copy(alpha = 0.85f), style = Stroke(width = 2.6f))
        }

        if (sunCurve.size > 1) {
            val sp = Path()
            sunCurve.forEachIndexed { idx, deg ->
                val x = (idx.toFloat() / (sunCurve.size - 1)) * w
                val y = mapY(deg)
                if (idx == 0) sp.moveTo(x, y) else sp.lineTo(x, y)
            }
            drawPath(sp, color = TlAmber, style = Stroke(width = 3.2f))
        }

        val nx = (nowMinutes / 1440f).coerceIn(0f, 1f) * w
        val ny = mapY(nowElev)
        drawLine(
            color = TlVermilion,
            start = Offset(nx, 0f),
            end = Offset(nx, h),
            strokeWidth = 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))
        )
        drawCircle(color = TlVermilion.copy(alpha = pulseAlpha * 0.45f), radius = 14f, center = Offset(nx, ny))
        drawCircle(color = TlVermilion, radius = 6f, center = Offset(nx, ny))
        drawCircle(color = Color.White, radius = 2.2f, center = Offset(nx, ny))
    }
}

@Composable
private fun TimelineSpineCard(
    snapshot: SkySnapshot,
    pulseAlpha: Float
) {
    val nowRow = SkyEvent(
        minuteOfDay = snapshot.nowMinutes,
        name = "NOW (Live)",
        subtitle = "Sun ${snapshot.sunElevText}  •  ${snapshot.phase.label}",
        colorHex = 0xFFD62218,
        key = "NOW"
    )
    val merged = (snapshot.events + nowRow).sortedWith(
        compareBy<SkyEvent> { it.minuteOfDay }.thenBy { if (it.key == "NOW") 0 else 1 }
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(TlWell)
            .border(1.dp, TlBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        merged.forEachIndexed { idx, ev ->
            val isNow = ev.key == "NOW"
            val isNext = ev.key == snapshot.nextEvent.key && ev.minuteOfDay == snapshot.nextEvent.minuteOfDay
            val isPast = !isNow && ev.minuteOfDay < snapshot.nowMinutes
            val tag = when {
                isNow -> "NOW"
                isNext -> "IN ${snapshot.countdownShort}"
                isPast -> "DONE"
                else -> ""
            }
            TimelineSpineRow(
                event = ev,
                isNow = isNow,
                isNext = isNext,
                isPast = isPast,
                showLineTop = idx > 0,
                showLineBottom = idx < merged.lastIndex,
                tag = tag,
                pulseAlpha = pulseAlpha
            )
        }
    }
}

@Composable
private fun TimelineSpineRow(
    event: SkyEvent,
    isNow: Boolean,
    isNext: Boolean,
    isPast: Boolean,
    showLineTop: Boolean,
    showLineBottom: Boolean,
    tag: String,
    pulseAlpha: Float
) {
    val bg = when {
        isNow -> TlVermilion.copy(alpha = 0.16f)
        isNext -> TlSky.copy(alpha = 0.11f)
        else -> Color.Transparent
    }
    val border = when {
        isNow -> TlVermilion.copy(alpha = 0.55f)
        isNext -> TlSky.copy(alpha = 0.38f)
        else -> Color.Transparent
    }
    val dotColor = Color(event.colorHex)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isPast) 0.55f else 1f)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = SolarEphemeris.format12(event.minuteOfDay),
            modifier = Modifier.width(60.dp),
            textAlign = TextAlign.End,
            style = TextStyle(
                fontFamily = GeistMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (isNow || isNext) TlTextPrimary else TlTextMuted,
                fontFeatureSettings = "tnum"
            )
        )

        Box(
            modifier = Modifier
                .width(30.dp)
                .height(34.dp),
            contentAlignment = Alignment.Center
        ) {
            if (showLineTop) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .width(2.dp)
                        .height(17.dp)
                        .background(Color.White.copy(alpha = 0.16f))
                )
            }
            if (showLineBottom) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .width(2.dp)
                        .height(17.dp)
                        .background(Color.White.copy(alpha = 0.16f))
                )
            }
            if (isNow) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(TlVermilion.copy(alpha = pulseAlpha * 0.45f))
                )
            }
            Box(
                modifier = Modifier
                    .size(if (isNow) 12.dp else 10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(1.5.dp, TlChassis, CircleShape)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.name,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = TlTextPrimary
            )
            Text(
                text = event.subtitle,
                fontSize = 9.5.sp,
                color = TlTextMuted
            )
        }

        if (tag.isNotEmpty()) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        when {
                            isNow -> TlVermilion
                            isNext -> TlSky.copy(alpha = 0.22f)
                            else -> TlTrack
                        }
                    )
                    .border(
                        1.dp,
                        when {
                            isNow -> TlVermilion
                            isNext -> TlSky.copy(alpha = 0.50f)
                            else -> TlBorder
                        },
                        RoundedCornerShape(999.dp)
                    )
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = tag,
                    style = TextStyle(
                        fontFamily = GeistMono,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isNow) Color.White else if (isNext) Color(0xFFE0F2FE) else TlTextMuted,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
    }
}

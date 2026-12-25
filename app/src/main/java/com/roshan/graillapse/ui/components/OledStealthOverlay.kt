package com.roshan.graillapse.ui.components

import android.app.Activity
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.WindowManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * OLED Burn-In Safe Colorful Stealth HUD (v6.0.0 — Pure #000000 Black + Color-Coded Readouts):
 * - Distinct high-contrast accent colors so your eye lands immediately on each metric in the dark:
 *     • Vermilion (#FF453A): Active REC dot & progress
 *     • Emerald   (#34D399): Battery & continuous charging bolt animation
 *     • Sky Blue  (#38BDF8): Shutter, Interval & Next-Shot countdown
 *     • Amber     (#FBBF24): ISO & EV Shift
 *     • Violet    (#A78BFA): Luminance (LUMA) & clock
 * - Single-tap: expands full colorful telemetry (auto-collapses in 25s).
 * - Double-tap OR Long-press anywhere: wakes full camera HUD immediately.
 */
@Composable
fun OledStealthOverlay(
    primaryText: String,
    compactShotsText: String = primaryText,
    finishClockShort: String = "",
    secondaryText: String? = null,
    elapsedText: String = "0:00:00",
    evText: String = "+0.00 EV",
    shutterText: String = "--",
    isoText: String = "--",
    lumaText: String = "--",
    intervalText: String = "--",
    nextShotText: String = "--",
    nextShotFraction: Float = 0f,
    batteryText: String = "--",
    isCharging: Boolean = false,
    storageText: String = "--",
    lateCountText: String = "0",
    progressFraction: Float? = null,
    accentColor: Color = Color(0xFFD62218),
    onWake: () -> Unit
) {
    val view = LocalView.current
    val context = LocalContext.current

    var expanded by remember { mutableStateOf(false) }
    var collapseRemainingSec by remember { mutableIntStateOf(0) }
    var expandSeq by remember { mutableIntStateOf(0) }
    var ambientLux by remember { mutableFloatStateOf(5f) }

    val isDaylight = ambientLux >= 20f
    val idleBrightness = if (isDaylight) 0.06f else 0.015f
    val expandedBrightness = if (isDaylight) 0.44f else 0.24f
    val targetBrightness = if (expanded) expandedBrightness else idleBrightness

    val chargeInf = rememberInfiniteTransition(label = "oledCharge")
    val chargeAlpha by chargeInf.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "oledChargeAlpha"
    )

    LaunchedEffect(expandSeq, expanded) {
        if (!expanded) {
            collapseRemainingSec = 0
            return@LaunchedEffect
        }
        for (sec in 25 downTo 1) {
            collapseRemainingSec = sec
            delay(1_000L)
        }
        expanded = false
        collapseRemainingSec = 0
    }

    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val lightSensor = sm.getDefaultSensor(Sensor.TYPE_LIGHT)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_LIGHT) {
                    ambientLux = event.values[0]
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (lightSensor != null) {
            sm.registerListener(listener, lightSensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
        onDispose { sm.unregisterListener(listener) }
    }

    LaunchedEffect(view, targetBrightness) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        val lp = window.attributes
        lp.screenBrightness = targetBrightness
        window.attributes = lp
    }

    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val prevBrightness = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val lp = window.attributes
            lp.screenBrightness = idleBrightness
            window.attributes = lp
        }
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            if (window != null) {
                val lp = window.attributes
                lp.screenBrightness = prevBrightness
                window.attributes = lp
            }
        }
    }

    val driftPositions = remember {
        listOf(
            IntOffset(0, -180),
            IntOffset(54, -95),
            IntOffset(-58, -10),
            IntOffset(48, 120),
            IntOffset(-42, 185),
            IntOffset(0, 60),
            IntOffset(-54, -145),
            IntOffset(60, 25),
            IntOffset(0, 0)
        )
    }
    var driftIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            driftIndex = (driftIndex + 1) % driftPositions.size
        }
    }
    val currentDrift = driftPositions[driftIndex]

    var clockShort by remember { mutableStateOf("") }
    var clockFull by remember { mutableStateOf("") }
    LaunchedEffect(expanded) {
        val shortFmt = SimpleDateFormat("hh:mm", Locale.getDefault())
        val fullFmt = SimpleDateFormat("hh:mm:ss a", Locale.getDefault())
        while (true) {
            val now = Date()
            clockShort = shortFmt.format(now)
            if (expanded) clockFull = fullFmt.format(now)
            delay(if (expanded) 1_000L else 15_000L)
        }
    }

    val aScale = if (expanded) 0.96f else 0.62f
    val cRec = accentColor.copy(alpha = aScale)
    val cBat = Color(0xFF34D399).copy(alpha = if (isCharging) chargeAlpha else aScale)
    val cSky = Color(0xFF38BDF8).copy(alpha = aScale)
    val cAmber = Color(0xFFFBBF24).copy(alpha = aScale)
    val cViolet = Color(0xFFA78BFA).copy(alpha = aScale)
    val cMuted = if (expanded) Color(0xFF9CA3AF) else Color(0xFF6B7280)
    val modeLabel = if (isDaylight) "DAY" else "NIGHT"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        if (expanded) {
                            expanded = false
                        } else {
                            expanded = true
                            expandSeq += 1
                        }
                    },
                    onDoubleTap = { onWake() },
                    onLongPress = { onWake() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        if (!expanded) {
            // STATE 1: Pure #000000 drifting color-coded strip
            Column(
                modifier = Modifier.offset { currentDrift },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(cRec)
                    )
                    Text(
                        text = compactShotsText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF5F5F7).copy(alpha = 0.72f),
                        maxLines = 1
                    )
                    Text(
                        text = "• $intervalText",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = cSky,
                        maxLines = 1
                    )
                    Text(
                        text = if (isCharging) "• ⚡$batteryText" else "• $batteryText",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = cBat,
                        modifier = Modifier.alpha(if (isCharging) chargeAlpha else 1f),
                        maxLines = 1
                    )
                }
                if (finishClockShort.isNotBlank() || clockShort.isNotBlank()) {
                    Text(
                        text = "$clockShort  $finishClockShort",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.5.sp,
                        color = cViolet,
                        maxLines = 1
                    )
                }
                if (progressFraction != null) {
                    Box(
                        modifier = Modifier
                            .width(136.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction.coerceIn(0.02f, 1f))
                                .height(2.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(cRec)
                        )
                    }
                }
            }
        } else {
            // STATE 2: FULL-SCREEN colorful telemetry HUD
            val safeLuma = if (lumaText == "0" || lumaText.isBlank()) "--" else lumaText
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 48.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(cRec)
                        )
                        Text(
                            text = "OLED SAFE • $modeLabel",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = cSky
                        )
                    }
                    Text(
                        text = "DIM IN ${collapseRemainingSec}s",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = cAmber
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Text(
                        text = clockFull,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = cViolet
                    )
                    Text(
                        text = "ELAPSED $elapsedText",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = cMuted
                    )

                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f)))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = primaryText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF5F5F7)
                        )
                        Text(
                            text = evText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = cAmber
                        )
                    }

                    if (progressFraction != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.10f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progressFraction.coerceIn(0.02f, 1f))
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(cRec)
                            )
                        }
                    }

                    if (!secondaryText.isNullOrBlank()) {
                        Text(
                            text = secondaryText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = cMuted
                        )
                    }

                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.10f)))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "S $shutterText", fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = cSky)
                        Text(text = "ISO $isoText", fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = cAmber)
                        Text(text = "LUMA $safeLuma", fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = cViolet)
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = "INT $intervalText", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = cMuted)
                            Text(text = "NEXT $nextShotText", fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = cSky)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(nextShotFraction.coerceIn(0f, 1f))
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(cSky)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isCharging) "⚡ BAT $batteryText" else "BAT $batteryText",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = cBat,
                            modifier = Modifier.alpha(if (isCharging) chargeAlpha else 1f)
                        )
                        Text(text = "FREE $storageText", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = cSky)
                        Text(
                            text = "LATE $lateCountText",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = if (lateCountText != "0") cAmber else cMuted
                        )
                    }
                }

                Text(
                    text = "Tap minimize • Double-tap or Hold to wake",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = Color(0xFF6B7280)
                )
            }
        }
    }
}

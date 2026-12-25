package com.roshan.graillapse.ui.components

import android.app.Activity
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.WindowManager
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
 * OLED Burn-In Safe Drifting Stealth Mode (v5.5.0 — True 0-nit #000000 Black):
 * - Idle state: pure #000000 OLED black with a single ultra-dim telemetry strip
 *   (`412/1500 • 4.0s • 82%`) that shifts discreetly across a 9-point safe grid
 *   every 60 seconds (zero continuous GPU animation drain, zero OLED burn-in!).
 * - Single-tap: expands full dim telemetry on pure black OLED (auto-collapses in 25s).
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
    val idleBrightness = if (isDaylight) 0.05f else 0.01f
    val expandedBrightness = if (isDaylight) 0.42f else 0.22f
    val targetBrightness = if (expanded) expandedBrightness else idleBrightness

    // Auto-collapse timer (25s) back to 0-nit drifting strip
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

    // Ambient light sensor ONLY (zero proximity sensor)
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

    // Discrete 60-second OLED burn-in safe grid shift (zero per-frame GPU wake!)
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

    // Live 1s clocks (only updates full clock when expanded to minimize idle recompositions)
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

    val dimAccent = accentColor.copy(alpha = if (expanded) 0.90f else 0.48f)
    val softAccent = accentColor.copy(alpha = if (expanded) 0.68f else 0.34f)
    val mutedText = if (expanded) Color(0xFF9A9AA0) else Color(0xFF4A4A50)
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
            // STATE 1: Pure 0-nit #000000 OLED burn-in safe drifting strip (shifts every 60s)
            Column(
                modifier = Modifier.offset { currentDrift },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(dimAccent)
                    )
                    Text(
                        text = "$compactShotsText  •  $intervalText  •  $batteryText",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.4.sp,
                        color = dimAccent,
                        maxLines = 1
                    )
                }
                if (finishClockShort.isNotBlank() || clockShort.isNotBlank()) {
                    Text(
                        text = "$clockShort  $finishClockShort",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.5.sp,
                        color = softAccent,
                        maxLines = 1
                    )
                }
                if (progressFraction != null) {
                    Box(
                        modifier = Modifier
                            .width(126.dp)
                            .height(1.5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction.coerceIn(0.02f, 1f))
                                .height(1.5.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(dimAccent)
                        )
                    }
                }
            }
        } else {
            // STATE 2: FULL-SCREEN dim telemetry HUD (25s auto-collapse to drifting strip)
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
                                .background(dimAccent)
                        )
                        Text(
                            text = "OLED SAFE • $modeLabel",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = softAccent
                        )
                    }
                    Text(
                        text = "DIM IN ${collapseRemainingSec}s",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = dimAccent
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
                        color = dimAccent
                    )
                    Text(
                        text = "ELAPSED $elapsedText",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = mutedText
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
                            color = dimAccent
                        )
                        Text(
                            text = evText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = softAccent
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
                                    .background(dimAccent)
                            )
                        }
                    }

                    if (!secondaryText.isNullOrBlank()) {
                        Text(
                            text = secondaryText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = mutedText
                        )
                    }

                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.10f)))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "S $shutterText", fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFE4E4E7))
                        Text(text = "ISO $isoText", fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFE4E4E7))
                        Text(text = "LUMA $safeLuma", fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFE4E4E7))
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = "INT $intervalText", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = mutedText)
                            Text(text = "NEXT $nextShotText", fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = softAccent)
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
                                    .background(softAccent)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "BAT $batteryText", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = mutedText)
                        Text(text = "FREE $storageText", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = mutedText)
                        Text(text = "LATE $lateCountText", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = mutedText)
                    }
                }

                Text(
                    text = "Tap minimize • Double-tap or Hold to wake",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = Color(0xFF5A5A62)
                )
            }
        }
    }
}

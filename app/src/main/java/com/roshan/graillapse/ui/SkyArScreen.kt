package com.roshan.graillapse.ui

import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.roshan.graillapse.ar.ArOrientationState
import com.roshan.graillapse.ar.ArOrientationTracker
import com.roshan.graillapse.ar.AstroEphemerisEngine
import com.roshan.graillapse.ar.MagHealth
import com.roshan.graillapse.ar.SkyArScene
import com.roshan.graillapse.camera.Camera2Controller
import com.roshan.graillapse.camera.CameraLensInfo
import com.roshan.graillapse.ui.components.CalibrationGuideSheet
import com.roshan.graillapse.ui.components.GrailCinemaSlider
import com.roshan.graillapse.ui.components.GrailHaptics
import com.roshan.graillapse.ui.components.bouncyClick
import com.roshan.graillapse.ui.components.grailGlassChrome
import com.roshan.graillapse.ui.components.grailSpecularCard
import com.roshan.graillapse.ui.skyar.MoonScaleMode
import com.roshan.graillapse.ui.theme.GeistMono
import com.roshan.graillapse.ui.theme.GeistSans
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ArWell = Color(0xCC0E0F11)
private val ArBorder = Color(0x26FFFFFF)
private val ArText = Color(0xFFF5F5F7)
private val ArMuted = Color(0xFF9AA3AF)
private val ArAmber = Color(0xFFFF9F0A)
private val ArGreen = Color(0xFF22C55E)
private val ArRed = Color(0xFFEF4444)
private val ArSky = Color(0xFF38BDF8)

private enum class ArCalTarget(val label: String) {
    SUN("SUN"),
    MOON("MOON"),
    POLARIS("POLARIS"),
    AUTO_STAR("AUTO STAR")
}

@Composable
fun SkyArScreen(
    cameraController: Camera2Controller,
    selectedLens: CameraLensInfo?,
    initialAzimuthOffsetDeg: Float,
    hasCameraPermission: Boolean,
    onRequestPermission: () -> Unit,
    onSaveAzimuthOffset: (Float) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val displayRotation = view.display?.rotation ?: android.view.Surface.ROTATION_0

    val tracker = remember {
        ArOrientationTracker(
            context = context,
            initialAzimuthOffsetDeg = initialAzimuthOffsetDeg,
            initialDisplayRotation = displayRotation
        )
    }
    LaunchedEffect(displayRotation) {
        tracker.updateDisplayRotation(displayRotation)
    }
    DisposableEffect(tracker) {
        tracker.start()
        onDispose {
            tracker.stop()
            cameraController.closeCamera()
        }
    }

    val orientation by tracker.state.collectAsState()
    val (hFovDeg, vFovDeg) = remember(selectedLens?.cameraId, displayRotation) {
        ArOrientationTracker.probeCameraFov(context, selectedLens?.cameraId, displayRotation)
    }

    var baseNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var scrubOffsetHours by remember { mutableFloatStateOf(0f) }
    val activeTimeMs = baseNowMs + (scrubOffsetHours * 3600_000f).toLong()
    val activeMinuteBucket = activeTimeMs / 60_000L
    var scene by remember {
        mutableStateOf(AstroEphemerisEngine.computeScene(context, activeTimeMs))
    }
    LaunchedEffect(activeMinuteBucket) {
        val computed = withContext(Dispatchers.Default) {
            AstroEphemerisEngine.computeScene(context, activeTimeMs)
        }
        scene = computed
    }

    var showSun by remember { mutableStateOf(true) }
    var showMoon by remember { mutableStateOf(true) }
    var showMw by remember { mutableStateOf(true) }
    var showDome by remember { mutableStateOf(true) }
    var moonScaleMode by remember { mutableStateOf(MoonScaleMode.VIEW) }
    var calibrateMode by remember { mutableStateOf(false) }
    var calTarget by remember { mutableStateOf(ArCalTarget.SUN) }
    var fineOffsetDeg by remember { mutableFloatStateOf(initialAzimuthOffsetDeg) }
    var infoOpen by remember { mutableStateOf(false) }
    var guideOpen by remember { mutableStateOf(false) }

    BackHandler {
        when {
            guideOpen -> guideOpen = false
            infoOpen -> infoOpen = false
            calibrateMode -> calibrateMode = false
            else -> onBack()
        }
    }

    val modalOpen = guideOpen || infoOpen

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Single parent wrapper applies at most ONE GPU blur pass when INFO/GUIDE opens
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (modalOpen) Modifier.blur(12.dp) else Modifier)
        ) {
            if (hasCameraPermission && selectedLens != null) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                    // Enable Auto Exposure so daytime sky never blows out and night sky stays visible
                                    cameraController.setAutoExposure(true)
                                    cameraController.openCamera(
                                        lens = selectedLens,
                                        texture = st,
                                        exposureNs = 16_000_000L,
                                        iso = 400,
                                        focusDiopters = 0f,
                                        lockAwb = false,
                                        enableRaw = false
                                    )
                                }
                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                    cameraController.closeCamera()
                                    return true
                                }
                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            SkyArCanvasOverlay(
                scene = scene,
                orientation = orientation,
                hFovDeg = hFovDeg,
                vFovDeg = vFovDeg,
                showSun = showSun,
                showMoon = showMoon,
                showMilkyWay = showMw,
                showDome = showDome,
                moonScaleMode = moonScaleMode,
                calibrateMode = calibrateMode,
                onHorizontalScrubDeltaHours = { dh ->
                    scrubOffsetHours = (scrubOffsetHours + dh).coerceIn(-24f, 48f)
                },
                modifier = Modifier.fillMaxSize()
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .displayCutoutPadding()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                SkyArTopHud(
                    activeTimeMs = activeTimeMs,
                    isNow = kotlin.math.abs(scrubOffsetHours) < 0.05f,
                    showSun = showSun,
                    showMoon = showMoon,
                    showMw = showMw,
                    showDome = showDome,
                    onResetNow = {
                        baseNowMs = System.currentTimeMillis()
                        scrubOffsetHours = 0f
                    },
                    onToggleSun = { showSun = !showSun },
                    onToggleMoon = { showMoon = !showMoon },
                    onToggleMw = { showMw = !showMw },
                    onToggleDome = { showDome = !showDome },
                    onOpenGuide = { guideOpen = true },
                    onBack = onBack
                )

                SkyArBottomDock(
                    orientation = orientation,
                    scrubOffsetHours = scrubOffsetHours,
                    moonScaleMode = moonScaleMode,
                    onSelectMoonScale = { moonScaleMode = it },
                    calibrateMode = calibrateMode,
                    calTarget = calTarget,
                    fineOffsetDeg = fineOffsetDeg,
                    hasPermission = hasCameraPermission,
                    onScrubHours = { scrubOffsetHours = it },
                    onToggleCalibrate = { calibrateMode = !calibrateMode },
                    onSelectCalTarget = { calTarget = it },
                    onFineOffsetChange = { delta ->
                        fineOffsetDeg = delta
                        tracker.azimuthOffsetDeg = delta
                    },
                    onLockCalibrated = {
                        val targetAz = when (calTarget) {
                            ArCalTarget.SUN -> scene.sunNow.azDeg
                            ArCalTarget.MOON -> scene.moonNow.azDeg
                            ArCalTarget.POLARIS -> scene.brightStars.firstOrNull { it.name == "Polaris" }?.azDeg ?: 0f
                            ArCalTarget.AUTO_STAR -> scene.brightStars
                                .filter { it.altDeg > 5f }
                                .minByOrNull {
                                    kotlin.math.abs(ArOrientationTracker.wrap180(it.azDeg - orientation.azimuthDeg))
                                }?.azDeg
                        }
                        val savedOffset = tracker.engageGyroHold(targetAz)
                        fineOffsetDeg = savedOffset
                        onSaveAzimuthOffset(savedOffset)
                        GrailHaptics.confirm(view)
                        calibrateMode = false
                    },
                    onReleaseGyroHold = {
                        tracker.releaseGyroHold()
                        GrailHaptics.tick(view)
                    },
                    onOpenInfo = { infoOpen = true },
                    onRequestPermission = onRequestPermission
                )
            }
        }

        if (infoOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .displayCutoutPadding()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                SkyArInfoModal(scene = scene, orientation = orientation, onClose = { infoOpen = false })
            }
        }

        if (guideOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .displayCutoutPadding()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                CalibrationGuideSheet(
                    onOpenSkyAr = { guideOpen = false },
                    onClose = { guideOpen = false }
                )
            }
        }
    }
}

@Composable
private fun SkyArTopHud(
    activeTimeMs: Long,
    isNow: Boolean,
    showSun: Boolean,
    showMoon: Boolean,
    showMw: Boolean,
    showDome: Boolean,
    onResetNow: () -> Unit,
    onToggleSun: () -> Unit,
    onToggleMoon: () -> Unit,
    onToggleMw: () -> Unit,
    onToggleDome: () -> Unit,
    onOpenGuide: () -> Unit,
    onBack: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd MMM • HH:mm", Locale.US) }
    val dateLabel = dateFmt.format(Date(activeTimeMs))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .grailGlassChrome(cornerRadius = 999.dp, tintColor = Color(0xCC111318))
                        .bouncyClick(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ArText, modifier = Modifier.size(18.dp))
                }
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .grailGlassChrome(cornerRadius = 999.dp, tintColor = Color(0xCC111318))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = dateLabel.uppercase(Locale.US),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = GeistMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = ArText,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
                if (!isNow) {
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .grailGlassChrome(
                                cornerRadius = 999.dp,
                                tintColor = Color(0x38FF9F0A),
                                borderAccent = ArAmber,
                                borderTopAlpha = 0.80f,
                                borderBottomAlpha = 0.45f
                            )
                            .bouncyClick(onClick = onResetNow)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "NOW", fontFamily = GeistMono, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = ArAmber, maxLines = 1)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .grailGlassChrome(cornerRadius = 999.dp, tintColor = Color(0xCC111318))
                    .bouncyClick(onClick = onOpenGuide),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.HelpOutline, contentDescription = "Calibration Guide", tint = ArSky, modifier = Modifier.size(18.dp))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ArLayerPill("SUN", showSun, ArAmber, onToggleSun)
            ArLayerPill("MOON", showMoon, Color(0xFFE5E7EB), onToggleMoon)
            ArLayerPill("MW", showMw, Color(0xFF818CF8), onToggleMw)
            ArLayerPill("DOME", showDome, ArGreen, onToggleDome)
        }
    }
}

@Composable
private fun ArLayerPill(label: String, active: Boolean, tint: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .grailGlassChrome(
                cornerRadius = 999.dp,
                tintColor = if (active) tint.copy(alpha = 0.24f) else Color(0xCC111318),
                borderAccent = if (active) tint else Color.White,
                borderTopAlpha = if (active) 0.85f else 0.18f,
                borderBottomAlpha = if (active) 0.45f else 0.06f
            )
            .bouncyClick(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = GeistMono,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) tint else ArMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun SkyArBottomDock(
    orientation: ArOrientationState,
    scrubOffsetHours: Float,
    moonScaleMode: MoonScaleMode,
    onSelectMoonScale: (MoonScaleMode) -> Unit,
    calibrateMode: Boolean,
    calTarget: ArCalTarget,
    fineOffsetDeg: Float,
    hasPermission: Boolean,
    onScrubHours: (Float) -> Unit,
    onToggleCalibrate: () -> Unit,
    onSelectCalTarget: (ArCalTarget) -> Unit,
    onFineOffsetChange: (Float) -> Unit,
    onLockCalibrated: () -> Unit,
    onReleaseGyroHold: () -> Unit,
    onOpenInfo: () -> Unit,
    onRequestPermission: () -> Unit
) {
    val magCol = when (orientation.magHealth) {
        MagHealth.NORMAL -> ArGreen
        MagHealth.ELEVATED -> ArAmber
        MagHealth.INTERFERENCE -> ArRed
    }
    val magBadgeText = if (orientation.gyroLocked) {
        "${orientation.magMicroTesla.toInt()} µT • GYRO"
    } else if (orientation.magHealth == MagHealth.INTERFERENCE) {
        "${orientation.magMicroTesla.toInt()} µT • BIAS!"
    } else {
        "${orientation.magMicroTesla.toInt()} µT • ${orientation.magHealth.label}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .grailGlassChrome(
                cornerRadius = 20.dp,
                tintColor = Color(0xCC111318),
                borderAccent = Color.White,
                borderTopAlpha = 0.24f,
                borderBottomAlpha = 0.08f
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!hasPermission) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ArAmber.copy(alpha = 0.18f))
                    .bouncyClick(onClick = onRequestPermission)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("TAP TO ENABLE CAMERA AR BACKGROUND", fontFamily = GeistMono, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ArAmber, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (calibrateMode) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ArCalTarget.entries.forEach { tgt ->
                    val sel = tgt == calTarget
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) ArAmber.copy(alpha = 0.22f) else Color(0xFF17181B))
                            .border(1.dp, if (sel) ArAmber else ArBorder, RoundedCornerShape(12.dp))
                            .bouncyClick { onSelectCalTarget(tgt) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tgt.label, fontFamily = GeistMono, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = if (sel) ArAmber else ArMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("FINE AZIMUTH OFFSET", fontFamily = GeistMono, fontSize = 9.sp, color = ArMuted)
                Text(String.format(Locale.US, "%+.1f°", fineOffsetDeg), fontFamily = GeistMono, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = ArAmber)
            }
            GrailCinemaSlider(
                value = fineOffsetDeg,
                onValueChange = onFineOffsetChange,
                valueRange = -45f..45f,
                accentColor = ArAmber,
                hapticDetents = 18
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (orientation.gyroLocked) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF17181B))
                            .border(1.dp, ArBorder, RoundedCornerShape(10.dp))
                            .bouncyClick(onClick = onReleaseGyroHold)
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text("UNLOCK", fontFamily = GeistMono, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ArMuted)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ArGreen)
                        .bouncyClick(onClick = onLockCalibrated)
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("LOCK <1° • ENGAGE GYRO HOLD", fontFamily = GeistMono, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                }
            }
        } else {
            // 3-way Moon Scale Toggle: REAL 0.52° | 2.5× VIEW | GUIDE
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("MOON", fontFamily = GeistMono, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = ArMuted, maxLines = 1)
                MoonScaleMode.entries.forEach { sm ->
                    val sel = sm == moonScaleMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (sel) Color(0x28E8EDF6) else Color(0xFF17181B))
                            .border(1.dp, if (sel) Color(0xFFE8EDF6) else ArBorder, CircleShape)
                            .bouncyClick(pressedScale = 0.94f) { onSelectMoonScale(sm) }
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = sm.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = GeistMono,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) Color(0xFFE8EDF6) else ArMuted,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = String.format(Locale.US, "TIME %+.1fh", scrubOffsetHours),
                    style = TextStyle(fontFamily = GeistMono, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = ArText, fontFeatureSettings = "tnum")
                )
                Text(
                    text = String.format(Locale.US, "AZ %03d°  •  ALT %+02d°", orientation.azimuthDeg.toInt(), orientation.pitchDeg.toInt()),
                    style = TextStyle(fontFamily = GeistMono, fontSize = 9.5.sp, color = ArMuted, fontFeatureSettings = "tnum")
                )
            }
            GrailCinemaSlider(
                value = scrubOffsetHours,
                onValueChange = onScrubHours,
                valueRange = -24f..48f,
                accentColor = ArSky,
                hapticDetents = 24
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(magCol.copy(alpha = 0.16f))
                    .border(1.dp, magCol.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 9.dp, vertical = 6.dp)
            ) {
                Text(
                    text = magBadgeText,
                    style = TextStyle(fontFamily = GeistMono, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = magCol, fontFeatureSettings = "tnum")
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (calibrateMode) ArAmber.copy(alpha = 0.24f) else Color(0xFF17181B))
                    .border(1.dp, if (calibrateMode) ArAmber else ArBorder, RoundedCornerShape(999.dp))
                    .bouncyClick(onClick = onToggleCalibrate)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (calibrateMode) "DONE" else "CALIBRATE",
                    fontFamily = GeistMono,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (calibrateMode) ArAmber else ArText
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF17181B))
                    .border(1.dp, ArBorder, RoundedCornerShape(999.dp))
                    .bouncyClick(onClick = onOpenInfo)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("INFO", fontFamily = GeistMono, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = ArSky)
            }
        }
    }
}

@Composable
private fun SkyArInfoModal(
    scene: SkyArScene,
    orientation: ArOrientationState,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .grailSpecularCard(cornerRadius = 22.dp, surfaceColor = Color(0xEE0E0F11), topBorderAlpha = 0.24f)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("EPHEMERIS TIMINGS", fontFamily = GeistSans, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ArText)
                Text("${scene.locationLabel} • OFFLINE MEEUS", fontFamily = GeistMono, fontSize = 9.5.sp, color = ArMuted)
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF17181B))
                    .border(1.dp, ArBorder, CircleShape)
                    .bouncyClick(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = ArText, modifier = Modifier.size(16.dp))
            }
        }
        InfoTimingRow("SUNSET", scene.sunsetTimeStr, ArAmber)
        InfoTimingRow("BLUE HOUR", scene.blueHourStr, ArSky)
        InfoTimingRow("MOONRISE (${(scene.moonIllum * 100).toInt()}%)", scene.moonriseStr, Color(0xFFE5E7EB))
        InfoTimingRow("MW CORE PEAK", scene.mwPeakStr, Color(0xFF818CF8))
        InfoTimingRow("GYRO HOLD", if (orientation.gyroLocked) "ENGAGED" else "MAGNETIC", if (orientation.gyroLocked) ArGreen else ArMuted)
        Spacer(modifier = Modifier.height(2.dp))
    }
}

@Composable
private fun InfoTimingRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF17181B))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontFamily = GeistMono, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = ArMuted)
        Text(value, fontFamily = GeistMono, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

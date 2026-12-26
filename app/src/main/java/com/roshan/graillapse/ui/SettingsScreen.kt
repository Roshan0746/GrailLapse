package com.roshan.graillapse.ui

import com.roshan.graillapse.ui.theme.GeistMono
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.BuildConfig
import com.roshan.graillapse.engine.AppSettings
import com.roshan.graillapse.engine.ExportCodec
import com.roshan.graillapse.engine.ExportResolution
import com.roshan.graillapse.ui.components.CalibrationGuideSheet
import com.roshan.graillapse.ui.components.GrailCinemaSlider
import com.roshan.graillapse.ui.components.GrailHairlineDivider
import com.roshan.graillapse.ui.components.GrailHaptics
import com.roshan.graillapse.ui.components.PhysicsSwitch
import com.roshan.graillapse.ui.components.bouncyClick
import com.roshan.graillapse.ui.components.grailSpecularCard
import com.roshan.graillapse.ui.components.grailStaggeredEntrance
import com.roshan.graillapse.ui.theme.CameraUiSkin
import java.util.Locale

private val SetChassis = Color(0xFF0A0B0D)
private val SetWell = Color(0xE014161A)
private val SetTrack = Color(0xFF101215)
private val SetBorder = Color.White.copy(alpha = 0.09f)
private val SetBorderActive = Color.White.copy(alpha = 0.24f)
private val SetTextPrimary = Color(0xFFF5F5F7)
private val SetTextMuted = Color(0xFF838892)
private val SetVermilion = Color(0xFFD62218)
private val SetEmerald = Color(0xFF22C55E)
private val SetAmber = Color(0xFFF59E0B)
private val SetSky = Color(0xFF38BDF8)

@Composable
fun SettingsScreen(
    settings: AppSettings,
    uiSkin: CameraUiSkin,
    astroRedMode: Boolean,
    freeStorageMb: Long,
    onUpdateSettings: (AppSettings) -> Unit,
    onSelectSkin: (CameraUiSkin) -> Unit,
    onToggleAstroRedMode: () -> Unit,
    onCalibrateHorizon: () -> Float,
    onResetHorizon: () -> Unit,
    onClearCache: () -> Unit,
    onResetAllSettings: () -> Unit,
    onOpenSkyAr: () -> Unit = {},
    onBack: () -> Unit
) {
    val view = LocalView.current
    var statusBanner by remember { mutableStateOf("") }
    var arGuideOpen by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SetChassis)
            .then(if (arGuideOpen) Modifier.blur(14.dp) else Modifier)
            .displayCutoutPadding()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Header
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
                        .background(SetWell)
                        .border(1.dp, SetBorder, CircleShape)
                        .bouncyClick {
                            if (settings.hapticFeedbackEnabled) GrailHaptics.tap(view)
                            onBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = SetTextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column {
                    Text(
                        text = "SETTINGS",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 1.0.sp,
                        color = SetTextPrimary
                    )
                    Text(
                        text = "ENGINE, DISPLAY & EXPORT DEFAULTS",
                        fontFamily = GeistMono,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.6.sp,
                        color = SetTextMuted
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(SetWell)
                    .border(1.dp, SetBorder, CircleShape)
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = SetEmerald
                )
            }
        }

        if (statusBanner.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SetEmerald.copy(alpha = 0.14f))
                    .border(1.dp, SetEmerald.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = statusBanner,
                    fontFamily = GeistMono,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SetEmerald
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Camera & Capture Defaults
            SettingsCard(index = 0, icon = Icons.Default.CameraAlt, title = "CAMERA & CAPTURE", accent = SetVermilion) {
                SettingsChipRow(
                    label = "START DELAY",
                    options = listOf(0 to "0s", 2 to "2s", 3 to "3s", 5 to "5s", 10 to "10s"),
                    selected = settings.defaultStartDelaySec,
                    accent = SetVermilion,
                    haptics = settings.hapticFeedbackEnabled
                ) { onUpdateSettings(settings.copy(defaultStartDelaySec = it)) }
                GrailHairlineDivider()
                SettingsToggleRow(
                    title = "AUTO-LOCK FOCUS ON REC",
                    subtitle = "Prevents night autofocus hunting during long shoots.",
                    checked = settings.autoLockFocusOnRec,
                    accent = SetEmerald
                ) { onUpdateSettings(settings.copy(autoLockFocusOnRec = it)) }
                GrailHairlineDivider()
                SettingsToggleRow(
                    title = "CAPTURE DNG RAW BY DEFAULT",
                    subtitle = "Saves RAW alongside JPEG when lens supports it.",
                    checked = settings.defaultCaptureRaw,
                    accent = SetAmber
                ) { onUpdateSettings(settings.copy(defaultCaptureRaw = it)) }
            }

            // 2. Holy Grail & Smart Engine
            SettingsCard(index = 1, icon = Icons.Default.Tune, title = "HOLY GRAIL ENGINE", accent = SetSky) {
                SettingsToggleRow(
                    title = "AUTO WB KELVIN RAMP",
                    subtitle = "Smooth solar-elevation driven Day↔Night white balance.",
                    checked = settings.autoWbRampDefault,
                    accent = SetSky
                ) { onUpdateSettings(settings.copy(autoWbRampDefault = it)) }
                GrailHairlineDivider()
                SettingsChipRow(
                    label = "CLOUD DAMPING",
                    options = listOf("LOW" to "LOW", "BALANCED" to "BAL", "HIGH" to "HIGH"),
                    selected = settings.cloudDampingLevel,
                    accent = SetSky,
                    haptics = settings.hapticFeedbackEnabled
                ) { onUpdateSettings(settings.copy(cloudDampingLevel = it)) }
                GrailHairlineDivider()
                SettingsChipRow(
                    label = "TRIPOD BUMP ALERT",
                    options = listOf("OFF" to "OFF", "LOW" to "LOW", "MEDIUM" to "MED", "HIGH" to "HIGH"),
                    selected = settings.tripodBumpSensitivity,
                    accent = SetAmber,
                    haptics = settings.hapticFeedbackEnabled
                ) { onUpdateSettings(settings.copy(tripodBumpSensitivity = it)) }
                GrailHairlineDivider()
                SettingsChipRow(
                    label = "BATTERY SAFE-STOP",
                    options = listOf(5 to "5%", 10 to "10%", 15 to "15%"),
                    selected = settings.lowBatteryStopPct,
                    accent = SetVermilion,
                    haptics = settings.hapticFeedbackEnabled
                ) { onUpdateSettings(settings.copy(lowBatteryStopPct = it)) }
                GrailHairlineDivider()
                SettingsChipRow(
                    label = "STORAGE SAFE-STOP",
                    options = listOf(400L to "400MB", 1024L to "1GB", 2048L to "2GB"),
                    selected = settings.lowStorageStopMb,
                    accent = SetVermilion,
                    haptics = settings.hapticFeedbackEnabled
                ) { onUpdateSettings(settings.copy(lowStorageStopMb = it)) }
            }

            // 3. Display, UI & Haptics
            SettingsCard(index = 2, icon = Icons.Default.Palette, title = "DISPLAY, UI & HAPTICS", accent = SetAmber) {
                SettingsChipRow(
                    label = "CAMERA SKIN",
                    options = CameraUiSkin.entries.map { it to it.name },
                    selected = uiSkin,
                    accent = SetAmber,
                    haptics = settings.hapticFeedbackEnabled
                ) { onSelectSkin(it) }
                GrailHairlineDivider()
                SettingsToggleRow(
                    title = "ASTRO RED NIGHT VISION",
                    subtitle = "Zero green/blue light to protect dark-adapted eyes.",
                    checked = astroRedMode,
                    accent = SetVermilion
                ) { onToggleAstroRedMode() }
                GrailHairlineDivider()
                SettingsToggleRow(
                    title = "HAPTIC FEEDBACK",
                    subtitle = "Crisp hardware ticks on dials, toggles & shutter.",
                    checked = settings.hapticFeedbackEnabled,
                    accent = SetEmerald
                ) {
                    if (it) GrailHaptics.confirm(view)
                    onUpdateSettings(settings.copy(hapticFeedbackEnabled = it))
                }
                SettingsActionButton(
                    label = "TEST HARDWARE HAPTIC",
                    color = SetAmber,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    GrailHaptics.confirm(view)
                    statusBanner = "Hardware haptic pulse triggered"
                }
                GrailHairlineDivider()
                SettingsChipRow(
                    label = "OLED STEALTH DIM",
                    options = listOf(0 to "OFF", 30 to "30s", 60 to "60s", 120 to "2m"),
                    selected = settings.oledAutoDimSec,
                    accent = SetAmber,
                    haptics = settings.hapticFeedbackEnabled
                ) { onUpdateSettings(settings.copy(oledAutoDimSec = it)) }
            }

            // 4. Horizon Gyro Calibration
            SettingsCard(index = 3, icon = Icons.Default.ScreenRotation, title = "HORIZON LEVELER CALIBRATION", accent = SetEmerald) {
                Text(
                    text = String.format(Locale.US, "Current offset: %+.2f° (Landscape & Portrait auto-remapped)", settings.horizonCalibrationDeg),
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    color = SetTextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsActionButton(
                        label = "CALIBRATE ZERO",
                        color = SetEmerald,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (settings.hapticFeedbackEnabled) GrailHaptics.confirm(view)
                        val offset = onCalibrateHorizon()
                        onUpdateSettings(settings.copy(horizonCalibrationDeg = offset))
                        statusBanner = String.format(Locale.US, "Horizon calibrated (%+.2f° offset)", offset)
                    }
                    SettingsActionButton(
                        label = "RESET",
                        color = SetTextMuted,
                        modifier = Modifier.weight(0.55f)
                    ) {
                        if (settings.hapticFeedbackEnabled) GrailHaptics.tap(view)
                        onResetHorizon()
                        onUpdateSettings(settings.copy(horizonCalibrationDeg = 0f))
                        statusBanner = "Horizon calibration reset to 0.0°"
                    }
                }
                GrailHairlineDivider()
                SettingsActionButton(
                    label = "SKY AR CALIBRATION GUIDE",
                    color = SetSky,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (settings.hapticFeedbackEnabled) GrailHaptics.tick(view)
                    arGuideOpen = true
                }
            }

            // 5. Export Studio Defaults
            SettingsCard(index = 4, icon = Icons.Default.MovieCreation, title = "EXPORT STUDIO DEFAULTS", accent = SetSky) {
                SettingsChipRow(
                    label = "FPS",
                    options = listOf(24 to "24fps", 30 to "30fps", 60 to "60fps"),
                    selected = settings.defaultExportFps,
                    accent = SetSky,
                    haptics = settings.hapticFeedbackEnabled
                ) { onUpdateSettings(settings.copy(defaultExportFps = it)) }
                GrailHairlineDivider()
                SettingsChipRow(
                    label = "RESOLUTION",
                    options = ExportResolution.entries.map { it to it.label },
                    selected = settings.defaultExportRes,
                    accent = SetSky,
                    haptics = settings.hapticFeedbackEnabled
                ) { onUpdateSettings(settings.copy(defaultExportRes = it)) }
                GrailHairlineDivider()
                SettingsChipRow(
                    label = "CODEC",
                    options = ExportCodec.entries.map { it to it.label },
                    selected = settings.defaultExportCodec,
                    accent = SetSky,
                    haptics = settings.hapticFeedbackEnabled
                ) { onUpdateSettings(settings.copy(defaultExportCodec = it)) }
                GrailHairlineDivider()
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "DEFAULT DEFLICKER",
                            fontFamily = GeistMono,
                            fontSize = 10.sp,
                            color = SetTextMuted
                        )
                        Text(
                            text = "${(settings.defaultDeflickerStrength * 100f).toInt()}%",
                            fontFamily = GeistMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = SetSky
                        )
                    }
                    GrailCinemaSlider(
                        value = settings.defaultDeflickerStrength,
                        onValueChange = { onUpdateSettings(settings.copy(defaultDeflickerStrength = it)) },
                        valueRange = 0f..1f,
                        accentColor = SetSky,
                        hapticDetents = 20
                    )
                }
                GrailHairlineDivider()
                SettingsToggleRow(
                    title = "ADAPTIVE MOTION BLUR",
                    subtitle = "Auto-scale ND blur with speed-ramp velocity.",
                    checked = settings.defaultAdaptiveBlur,
                    accent = SetSky
                ) { onUpdateSettings(settings.copy(defaultAdaptiveBlur = it)) }
            }

            // 6. Storage & About
            SettingsCard(index = 5, icon = Icons.Default.Info, title = "STORAGE & ABOUT", accent = SetTextMuted) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "FREE STORAGE",
                        fontFamily = GeistMono,
                        fontSize = 10.sp,
                        color = SetTextMuted
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f GB", freeStorageMb / 1024f),
                        fontFamily = GeistMono,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = SetTextPrimary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsActionButton(
                        label = "CLEAN CACHE",
                        color = SetAmber,
                        icon = Icons.Default.DeleteSweep,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (settings.hapticFeedbackEnabled) GrailHaptics.tap(view)
                        onClearCache()
                        statusBanner = "Temp render cache cleared"
                    }
                    SettingsActionButton(
                        label = "RESET ALL",
                        color = SetVermilion,
                        icon = Icons.Default.Restore,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (settings.hapticFeedbackEnabled) GrailHaptics.confirm(view)
                        onResetAllSettings()
                        statusBanner = "All settings reset to defaults"
                    }
                }
                GrailHairlineDivider()
                Text(
                    text = "GrailLapse v${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE}) • Native Camera2 + GLES 3.0 + MediaCodec",
                    fontFamily = GeistMono,
                    fontSize = 9.5.sp,
                    color = SetTextMuted
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
    if (arGuideOpen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            CalibrationGuideSheet(
                onOpenSkyAr = {
                    arGuideOpen = false
                    onOpenSkyAr()
                },
                onClose = { arGuideOpen = false }
            )
        }
    }
    }
}

@Composable
private fun SettingsCard(
    index: Int,
    icon: ImageVector,
    title: String,
    accent: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .grailStaggeredEntrance(index = index, delayStepMs = 35L)
            .grailSpecularCard(cornerRadius = 20.dp, surfaceColor = SetWell)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                fontFamily = GeistMono,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                color = SetTextPrimary
            )
        }
        content()
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                fontFamily = GeistMono,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = SetTextPrimary
            )
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = SetTextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        PhysicsSwitch(
            checked = checked,
            enabled = true,
            accentColor = accent,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun <T> SettingsChipRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    accent: Color,
    haptics: Boolean,
    onSelect: (T) -> Unit
) {
    val view = LocalView.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            fontFamily = GeistMono,
            fontSize = 9.5.sp,
            letterSpacing = 0.5.sp,
            color = SetTextMuted
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { (value, text) ->
                val active = value == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) accent.copy(alpha = 0.20f) else SetTrack)
                        .border(
                            1.dp,
                            if (active) accent else SetBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .bouncyClick {
                            if (haptics) GrailHaptics.tick(view)
                            onSelect(value)
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = text,
                        fontFamily = GeistMono,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (active) accent else SetTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsActionButton(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .bouncyClick(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.size(6.dp))
        }
        Text(
            text = label,
            fontFamily = GeistMono,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

package com.roshan.graillapse.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.CustomPreset
import com.roshan.graillapse.engine.CustomPresetStore
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.engine.LapsePreset
import com.roshan.graillapse.engine.PresetLibrary
import com.roshan.graillapse.engine.SessionConfig
import kotlinx.coroutines.delay
import java.util.Locale

private val PsChassis = Color(0xFF0E0F11)
private val PsWell = Color(0xFF17181B)
private val PsPill = Color(0xFF23252B)
private val PsBorder = Color(0x1CFFFFFF)
private val PsVermilion = Color(0xFFE53924)
private val PsEmerald = Color(0xFF22C55E)
private val PsAmber = Color(0xFFF59E0B)
private val PsSky = Color(0xFF38BDF8)
private val PsText = Color(0xFFF4F4F6)
private val PsMuted = Color(0xFF8B909A)

@Composable
fun PresetStudioSheet(
    selectedPreset: LapsePreset,
    currentConfig: SessionConfig,
    maxHeightDp: Int = 460,
    onApplyBuiltIn: (LapsePreset) -> Unit,
    onApplyCustom: (CustomPreset) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var customList by remember { mutableStateOf(CustomPresetStore.list(context)) }
    var newName by remember { mutableStateOf("") }
    var loadingLabel by remember { mutableStateOf<String?>(null) }
    var loadingStep by remember { mutableStateOf("") }
    var loadingProgress by remember { mutableFloatStateOf(0f) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    LaunchedEffect(loadingLabel) {
        val label = loadingLabel ?: return@LaunchedEffect
        loadingProgress = 0.20f
        loadingStep = "Locking Shutter cap & ISO range…"
        delay(130L)
        loadingProgress = 0.55f
        loadingStep = "Validating Interval traffic buffer…"
        delay(130L)
        loadingProgress = 0.90f
        loadingStep = "$label ready to shoot"
        delay(130L)
        loadingProgress = 1.0f
        pendingAction?.invoke()
        pendingAction = null
        loadingLabel = null
        onClose()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeightDp.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(PsChassis)
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(PsVermilion))
                Text(
                    text = "PRESET STUDIO",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = PsText
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(PsWell)
                    .border(1.dp, PsBorder, CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Text("✕", fontSize = 11.sp, color = PsText, fontWeight = FontWeight.Bold)
            }
        }

        if (loadingLabel != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PsWell)
                    .border(1.dp, PsVermilion.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "APPLYING ${loadingLabel?.uppercase(Locale.US)}…",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = PsText
                )
                LinearProgressIndicator(
                    progress = { loadingProgress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                    color = PsVermilion,
                    trackColor = PsPill
                )
                Text(
                    text = loadingStep,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    color = PsSky
                )
            }
        } else {
            // Save Current Settings as Custom Preset
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(PsWell)
                    .border(1.dp, PsBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PsChassis)
                        .border(1.dp, if (newName.isNotEmpty()) PsSky else PsBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (newName.isEmpty()) {
                        Text(
                            text = "Preset name (e.g. Camp Stars)",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            color = PsMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = newName,
                        onValueChange = { if (it.length <= 28) newName = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PsText
                        ),
                        cursorBrush = SolidColor(PsVermilion),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PsVermilion)
                        .bouncyClick {
                            if (newName.isNotBlank()) {
                                customList = CustomPresetStore.saveCurrent(context, newName, currentConfig)
                                newName = ""
                            }
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+ SAVE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "BUILT-IN PRESETS",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = PsMuted,
                    letterSpacing = 0.7.sp
                )
                PresetLibrary.all.forEach { preset ->
                    val isSel = preset.id == selectedPreset.id
                    val maxSsLabel = ExposureFormat.formatShutter(preset.maxExposureNs)
                    val intLabel = String.format(Locale.US, "%.1fs", preset.intervalMs / 1000f)
                    val isAstro = preset.name.equals("ASTRO", ignoreCase = true)
                    PresetCardItem(
                        title = preset.name,
                        badge = if (isAstro) "15s CAP" else "≤$maxSsLabel",
                        badgeColor = if (isAstro) PsEmerald else PsSky,
                        subtitle = preset.fieldGuide,
                        chips = listOf(
                            "SS ≤$maxSsLabel",
                            "ISO ${preset.baseIso}-${preset.maxIso}",
                            "INT $intLabel"
                        ),
                        selected = isSel,
                        onDelete = null,
                        onClick = {
                            loadingLabel = preset.name
                            pendingAction = { onApplyBuiltIn(preset) }
                        }
                    )
                }

                if (customList.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "MY SAVED PRESETS (${customList.size})",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = PsSky,
                        letterSpacing = 0.7.sp
                    )
                    customList.forEach { cp ->
                        val maxSsLabel = ExposureFormat.formatShutter(cp.maxExposureNs)
                        val startSsLabel = ExposureFormat.formatShutter(cp.startExposureNs)
                        val intLabel = String.format(Locale.US, "%.1fs", cp.intervalMs / 1000f)
                        PresetCardItem(
                            title = cp.name,
                            badge = "CUSTOM",
                            badgeColor = PsAmber,
                            subtitle = "Saved SS $startSsLabel • ${if (cp.wbKelvin in 2800..8000) "${cp.wbKelvin}K" else "AWB"}",
                            chips = listOf("SS ≤$maxSsLabel", "ISO ${cp.baseIso}-${cp.maxIso}", "INT $intLabel"),
                            selected = false,
                            onDelete = { customList = CustomPresetStore.delete(context, cp.id) },
                            onClick = {
                                loadingLabel = cp.name
                                pendingAction = { onApplyCustom(cp) }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetCardItem(
    title: String,
    badge: String,
    badgeColor: Color,
    subtitle: String,
    chips: List<String>,
    selected: Boolean,
    onDelete: (() -> Unit)?,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) PsVermilion.copy(alpha = 0.12f) else PsWell)
            .border(1.dp, if (selected) PsVermilion.copy(alpha = 0.75f) else PsBorder, RoundedCornerShape(14.dp))
            .bouncyClick(pressedScale = 0.97f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = title,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = PsText
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(badgeColor.copy(alpha = 0.18f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badge,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = badgeColor
                    )
                }
            }
            if (onDelete != null) {
                Text(
                    text = "DEL",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFEF4444),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x24EF4444))
                        .clickable(onClick = onDelete)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            text = subtitle,
            fontSize = 9.5.sp,
            color = PsMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            chips.forEach { ch ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x66000000))
                        .border(1.dp, PsBorder, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = ch,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = PsText
                    )
                }
            }
        }
    }
}

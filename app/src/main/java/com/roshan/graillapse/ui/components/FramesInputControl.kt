package com.roshan.graillapse.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.util.Locale
import kotlin.math.roundToInt

private val FChassis = Color(0xFF0E0F11)
private val FWell = Color(0xFF17181B)
private val FTrack = Color(0xFF121316)
private val FPill = Color(0xFF2B2D32)
private val FBorder = Color.White.copy(alpha = 0.10f)
private val FBorderActive = Color.White.copy(alpha = 0.24f)
private val FText = Color(0xFFF5F5F7)
private val FMuted = Color(0xFF838892)
private val FVermilion = Color(0xFFD62218)
private val FSky = Color(0xFF38BDF8)
private val FEmerald = Color(0xFF22C55E)

private val QUICK_FRAME_PRESETS = listOf(300, 600, 1000, 1500, 2400, 3600)

/**
 * Compact matte FRAMES stepper with:
 * - Tappable center value ("2280 shots ✎") to open direct numeric input dialog
 * - Dedicated one-tap "∞" infinite toggle pill (remembers last fixed count)
 * - Raised cap (up to 9999 shots) when fine-tuning via -/+
 */
@Composable
fun FramesControlRow(
    targetShots: Int,
    lastFixedShots: Int,
    onChangeShots: (Int) -> Unit,
    onOpenDirectInput: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isInfinite = targetShots <= 0
    val safeFallback = if (lastFixedShots > 0) lastFixedShots else 300

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xFF121316))
            .border(1.dp, FBorder, RoundedCornerShape(999.dp))
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Minus button
        Box(
            modifier = Modifier
                .size(36.dp)
                .alpha(if (isInfinite) 0.35f else 1f)
                .clip(CircleShape)
                .background(FPill)
                .then(
                    if (!isInfinite) {
                        Modifier.bouncyClick {
                            val next = (targetShots - 30).coerceAtLeast(30)
                            onChangeShots(next)
                        }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "−",
                color = FText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Tappable center readout (opens direct input dialog)
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(999.dp))
                .bouncyClick(pressedScale = 0.96f, onClick = onOpenDirectInput)
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isInfinite) "∞ Unlimited" else "$targetShots shots ✎",
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (isInfinite) FSky else FText,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
            Text(
                text = if (isInfinite) "TAP TO SET COUNT" else "FRAMES • TAP TO TYPE",
                fontFamily = FontFamily.Monospace,
                fontSize = 7.5.sp,
                letterSpacing = 0.6.sp,
                color = FMuted
            )
        }

        // Dedicated Infinite toggle pill
        Box(
            modifier = Modifier
                .height(32.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (isInfinite) FSky else Color(0xFF1F2126))
                .border(
                    1.dp,
                    if (isInfinite) FSky else FBorder,
                    RoundedCornerShape(999.dp)
                )
                .bouncyClick {
                    if (isInfinite) onChangeShots(safeFallback)
                    else onChangeShots(0)
                }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "∞",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                color = if (isInfinite) Color(0xFF07111A) else FText
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        // Plus button
        Box(
            modifier = Modifier
                .size(36.dp)
                .alpha(if (isInfinite) 0.35f else 1f)
                .clip(CircleShape)
                .background(FPill)
                .then(
                    if (!isInfinite) {
                        Modifier.bouncyClick {
                            val next = (targetShots + 30).coerceAtMost(9999)
                            onChangeShots(next)
                        }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "+",
                color = FText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Compact Matte Hardware Dialog for direct numeric frame entry + quick presets + Infinite option.
 */
@Composable
fun DirectFramesInputDialog(
    initialShots: Int,
    safeIntervalSec: Double,
    onDismiss: () -> Unit,
    onConfirmShots: (Int) -> Unit
) {
    var inputText by remember(initialShots) {
        mutableStateOf(if (initialShots > 0) initialShots.toString() else "")
    }
    val parsed = inputText.toIntOrNull()?.coerceIn(1, 9999)
    val estMin = if (parsed != null) ((parsed * safeIntervalSec) / 60.0).roundToInt().coerceAtLeast(1) else 0
    val clip60Sec = if (parsed != null) parsed / 60f else 0f

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(FWell)
                .border(1.dp, FBorderActive, RoundedCornerShape(24.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TARGET FRAMES",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    letterSpacing = 0.8.sp,
                    color = FText
                )
                Text(
                    text = "1–9999 OR ∞",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    color = FMuted
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(4)
                    inputText = digits
                },
                placeholder = {
                    Text(
                        text = "Enter frames (e.g. 1200)",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = FMuted
                    )
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = FText,
                    textAlign = TextAlign.Center,
                    fontFeatureSettings = "tnum"
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FSky,
                    unfocusedBorderColor = FBorder,
                    focusedContainerColor = FTrack,
                    unfocusedContainerColor = FTrack,
                    cursorColor = FSky
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Live estimate readout
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(FChassis)
                    .border(1.dp, FBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (parsed != null) {
                        String.format(Locale.US, "Shoot ~%dm  •  60fps clip %.1fs", estMin, clip60Sec)
                    } else {
                        "Tap ∞ below for continuous shooting"
                    },
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (parsed != null) FEmerald else FMuted,
                        fontFeatureSettings = "tnum"
                    )
                )
            }

            // Quick presets + Infinite chip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(FSky.copy(alpha = 0.22f))
                        .border(1.dp, FSky.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                        .bouncyClick { onConfirmShots(0) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "∞ INF",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = FSky
                    )
                }
                QUICK_FRAME_PRESETS.forEach { preset ->
                    val selected = parsed == preset
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) FPill else FTrack)
                            .border(
                                1.dp,
                                if (selected) FBorderActive else FBorder,
                                RoundedCornerShape(999.dp)
                            )
                            .bouncyClick { inputText = preset.toString() }
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = preset.toString(),
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = if (selected) FText else FMuted,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }
            }

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(FChassis)
                        .border(1.dp, FBorder, RoundedCornerShape(999.dp))
                        .bouncyClick(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "CANCEL",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        color = FMuted
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1.3f)
                        .height(44.dp)
                        .alpha(if (parsed != null) 1f else 0.4f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(FVermilion)
                        .then(
                            if (parsed != null) {
                                Modifier.bouncyClick { onConfirmShots(parsed) }
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (parsed != null) "SET $parsed F" else "SET FRAMES",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        color = Color.White
                    )
                }
            }
        }
    }
}

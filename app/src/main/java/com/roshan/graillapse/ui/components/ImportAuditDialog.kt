package com.roshan.graillapse.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.DefectFlag
import com.roshan.graillapse.engine.ExternalFrameEntry
import com.roshan.graillapse.engine.ExternalScanProgress
import com.roshan.graillapse.engine.ExternalSessionManifest
import com.roshan.graillapse.studio.FrameStreamDecoder
import com.roshan.graillapse.ui.theme.GeistMono
import com.roshan.graillapse.ui.theme.GeistSans
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val IaChassis = Color(0xEE0E0F11)
private val IaWell = Color(0xFF17181B)
private val IaBorder = Color(0x26FFFFFF)
private val IaText = Color(0xFFF5F5F7)
private val IaMuted = Color(0xFF838892)
private val IaRed = Color(0xFFEF4444)
private val IaAmber = Color(0xFFF59E0B)
private val IaGreen = Color(0xFF22C55E)
private val IaSky = Color(0xFF38BDF8)

@Composable
fun ImportAuditDialog(
    isScanning: Boolean,
    progress: ExternalScanProgress,
    manifest: ExternalSessionManifest?,
    onToggleFrameOverride: (ExternalFrameEntry) -> Unit,
    onConfirmImport: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var showReviewStrip by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .grailSpecularCard(
                cornerRadius = 24.dp,
                surfaceColor = IaChassis,
                topBorderAlpha = 0.22f
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ImportAuditHeader(
            isScanning = isScanning,
            manifest = manifest,
            onDismiss = {
                GrailHaptics.tick(view)
                onDismiss()
            }
        )

        if (isScanning) {
            ImportScanningBody(progress = progress)
        } else if (manifest != null) {
            ImportAuditSummaryChips(manifest = manifest)

            if (manifest.flaggedFrames.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(IaWell)
                        .border(1.dp, IaBorder, RoundedCornerShape(12.dp))
                        .bouncyClick {
                            GrailHaptics.tick(view)
                            showReviewStrip = !showReviewStrip
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = IaAmber,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (showReviewStrip) "HIDE FLAGGED FRAMES" else "REVIEW FLAGGED (${manifest.flaggedFrames.size})",
                            fontFamily = GeistSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = IaText
                        )
                    }
                    Text(
                        text = if (showReviewStrip) "▲" else "▼",
                        fontFamily = GeistMono,
                        fontSize = 10.sp,
                        color = IaMuted
                    )
                }

                AnimatedVisibility(
                    visible = showReviewStrip,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    FlaggedFramesStrip(
                        frames = manifest.flaggedFrames,
                        onToggle = { entry ->
                            if (!entry.isCorrupt) {
                                GrailHaptics.tick(view)
                                onToggleFrameOverride(entry)
                            }
                        }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(IaGreen)
                    .bouncyClick(pressedScale = 0.96f) {
                        GrailHaptics.confirm(view)
                        onConfirmImport()
                    }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "IMPORT & OPEN STUDIO",
                    fontFamily = GeistSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.6.sp,
                    color = Color.Black
                )
            }
        }
    }
}

@Composable
private fun ImportAuditHeader(
    isScanning: Boolean,
    manifest: ExternalSessionManifest?,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(IaWell)
                    .border(1.dp, IaBorder, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = IaSky,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column {
                Text(
                    text = if (isScanning) "SCANNING SEQUENCE" else (manifest?.detectedCameraModel ?: "IMPORT AUDIT"),
                    fontFamily = GeistSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = IaText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isScanning) {
                        "ZERO-COPY SAF AUDIT • RAW SKIPPED"
                    } else if (manifest != null) {
                        "${manifest.validCount}/${manifest.totalCount} VALID • ${manifest.aspectLabel}"
                    } else {
                        "READY"
                    },
                    style = TextStyle(
                        fontFamily = GeistMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = IaMuted,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(IaWell)
                .border(1.dp, IaBorder, CircleShape)
                .bouncyClick(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close",
                tint = IaText,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun ImportScanningBody(progress: ExternalScanProgress) {
    val fraction = if (progress.total > 0) progress.scanned.toFloat() / progress.total else 0f
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OdometerText(
                text = "${progress.scanned} / ${progress.total}",
                style = TextStyle(
                    fontFamily = GeistMono,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = IaText
                )
            )
            Text(
                text = progress.currentFileName,
                fontFamily = GeistMono,
                fontSize = 10.sp,
                color = IaMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        PhysicsProgressBar(
            fraction = fraction,
            color = IaSky,
            trackColor = Color.White.copy(alpha = 0.10f),
            height = 6.dp,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AuditStatChip("CORRUPT", progress.corruptCount, IaRed)
            AuditStatChip("BLACKOUT", progress.blackoutCount, IaAmber)
            AuditStatChip("RAW SKIP", progress.rawSkipped, IaMuted)
        }
    }
}

@Composable
private fun ImportAuditSummaryChips(manifest: ExternalSessionManifest) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AuditStatChip("CORRUPT", manifest.corruptCount, IaRed)
        AuditStatChip("SPIKE", manifest.spikeCount, IaAmber)
        AuditStatChip("BLACKOUT", manifest.blackoutCount, IaAmber)
        AuditStatChip("MISMATCH", manifest.mismatchCount, IaSky)
        AuditStatChip("RAW SKIP", manifest.skippedRawCount, IaMuted)
        AuditStatChip("GAPS", manifest.gapWarnings, IaSky)
    }
}

@Composable
private fun AuditStatChip(label: String, count: Int, color: Color) {
    val active = count > 0
    val tint = if (active) color else IaMuted.copy(alpha = 0.6f)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = if (active) 0.14f else 0.06f))
            .border(1.dp, tint.copy(alpha = if (active) 0.45f else 0.18f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = GeistSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 9.sp,
            color = tint
        )
        Text(
            text = "$count",
            style = TextStyle(
                fontFamily = GeistMono,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                color = tint,
                fontFeatureSettings = "tnum"
            )
        )
    }
}

@Composable
private fun FlaggedFramesStrip(
    frames: List<ExternalFrameEntry>,
    onToggle: (ExternalFrameEntry) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(frames, key = { it.uri }) { entry ->
            FlaggedFrameTile(entry = entry, onToggle = { onToggle(entry) })
        }
    }
}

@Composable
private fun FlaggedFrameTile(
    entry: ExternalFrameEntry,
    onToggle: () -> Unit
) {
    val context = LocalContext.current
    val thumb by produceState<ImageBitmap?>(initialValue = null, entry.uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                FrameStreamDecoder.decodeForTarget(context, Uri.parse(entry.uri), 140, 140)?.asImageBitmap()
            }.getOrNull()
        }
    }
    val skipped = entry.isSkipped
    val badgeColor = when {
        entry.isCorrupt -> IaRed
        skipped -> IaAmber
        else -> IaGreen
    }

    Column(
        modifier = Modifier
            .width(86.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(IaWell)
            .border(1.dp, badgeColor.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .bouncyClick(onClick = onToggle)
            .padding(5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumb
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = entry.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(58.dp)
                )
            } else {
                Text(
                    text = if (entry.isCorrupt) "ERR" else "…",
                    fontFamily = GeistMono,
                    fontSize = 9.sp,
                    color = IaMuted
                )
            }
        }
        Text(
            text = entry.displayName,
            fontFamily = GeistMono,
            fontSize = 8.sp,
            color = IaText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(badgeColor.copy(alpha = 0.16f))
                .padding(vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = when {
                    entry.isCorrupt -> "LOCKED SKIP"
                    skipped -> "SKIP"
                    else -> "KEEP"
                },
                fontFamily = GeistSans,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = badgeColor
            )
        }
    }
}

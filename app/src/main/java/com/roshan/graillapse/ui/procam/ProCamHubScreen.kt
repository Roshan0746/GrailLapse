package com.roshan.graillapse.ui.procam

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.procam.ProCamDrawableCache
import com.roshan.graillapse.procam.ProCamMode
import com.roshan.graillapse.ui.components.GrailHaptics
import com.roshan.graillapse.ui.components.bouncyClick
import com.roshan.graillapse.ui.theme.CameraUiSkin
import com.roshan.graillapse.ui.theme.GeistMono
import com.roshan.graillapse.ui.theme.GeistSans
import com.roshan.graillapse.ui.theme.GrailColors

private val PcChassis = Color(0xFF0E0F11)
private val PcWell = Color(0xFF17181B)
private val PcBorder = Color.White.copy(alpha = 0.09f)
private val PcText = Color(0xFFF5F5F7)
private val PcMuted = Color(0xFF838892)
private val PcEmerald = Color(0xFF22C55E)
private val PcVermilion = Color(0xFFD62218)

/**
 * Layer 1 Pro Cam Hub: 1-by-1 full-width vertical feed optimized for 120Hz scroll
 * with pre-decoded WebP cache, key + contentType, and crisp 1dp borders.
 */
@Composable
fun ProCamHubScreen(
    uiSkin: CameraUiSkin,
    astroRedMode: Boolean,
    onToggleAstroRedMode: () -> Unit,
    onOpenMode: (ProCamMode) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val palette = GrailColors.paletteFor(uiSkin)
    val accentColor = palette.accent
    var activeGuideMode by remember { mutableStateOf<ProCamMode?>(null) }

    LaunchedEffect(Unit) {
        ProCamDrawableCache.preloadAll(context)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PcChassis)
                .then(if (activeGuideMode != null) Modifier.blur(14.dp) else Modifier)
                .displayCutoutPadding()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            ProCamHubHeader(
                astroRedMode = astroRedMode,
                onToggleAstroRedMode = onToggleAstroRedMode,
                onBack = onBack
            )

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 22.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = ProCamMode.entries,
                    key = { it.id },
                    contentType = { "procam_card" }
                ) { mode ->
                    ProCamModeFeedCard(
                        mode = mode,
                        accentColor = accentColor,
                        accentTextColor = palette.accentText,
                        onOpenGuide = { activeGuideMode = mode },
                        onOpenCamera = { onOpenMode(mode) }
                    )
                }
            }
        }

        val guideMode = activeGuideMode
        if (guideMode != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                ProCamTextGuideSheet(
                    mode = guideMode,
                    accentColor = accentColor,
                    onClose = { activeGuideMode = null }
                )
            }
        }
    }
}

@Composable
private fun ProCamHubHeader(
    astroRedMode: Boolean,
    onToggleAstroRedMode: () -> Unit,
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
                    .background(PcWell)
                    .border(1.dp, PcBorder, CircleShape)
                    .bouncyClick(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = PcText,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column {
                Text(
                    text = "PRO CAM STUDIO",
                    fontFamily = GeistSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    letterSpacing = (-0.2).sp,
                    color = PcText
                )
                Text(
                    text = "6 COMPUTATIONAL ENGINES  •  JPG",
                    fontFamily = GeistMono,
                    fontSize = 9.5.sp,
                    letterSpacing = 0.6.sp,
                    color = PcMuted
                )
            }
        }

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (astroRedMode) PcVermilion.copy(alpha = 0.24f) else PcWell)
                .border(1.dp, if (astroRedMode) PcVermilion else PcBorder, CircleShape)
                .bouncyClick(onClick = onToggleAstroRedMode)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (astroRedMode) PcVermilion else PcMuted)
            )
            Text(
                text = "RED",
                fontFamily = GeistMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (astroRedMode) Color.White else PcMuted
            )
        }
    }
}

@Composable
private fun ProCamModeFeedCard(
    mode: ProCamMode,
    accentColor: Color,
    accentTextColor: Color,
    onOpenGuide: () -> Unit,
    onOpenCamera: () -> Unit
) {
    val view = LocalView.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(PcWell)
            .border(1.dp, PcBorder, RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BeforeAfterWipeCard(
            beforeDrawable = mode.beforeDrawable,
            afterDrawable = mode.afterDrawable,
            cornerBadge = mode.cornerBadge,
            accentColor = accentColor
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = mode.title,
                fontFamily = GeistSans,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = PcText,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = mode.outputSummary,
                fontFamily = GeistMono,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = PcEmerald
            )
        }

        Text(
            text = mode.shortBenefit,
            fontFamily = GeistSans,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = PcMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MetaSpecChip("FRAMES", mode.framesSpec)
            MetaSpecChip("TRIPOD", mode.tripodSpec)
            MetaSpecChip("TIME", mode.timeSpec)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(PcChassis)
                    .border(1.dp, PcBorder, RoundedCornerShape(12.dp))
                    .bouncyClick(pressedScale = 0.95f) {
                        GrailHaptics.tick(view)
                        onOpenGuide()
                    }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "TEXT GUIDE",
                    fontFamily = GeistSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = PcText
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor)
                    .bouncyClick(pressedScale = 0.96f) {
                        GrailHaptics.confirm(view)
                        onOpenCamera()
                    }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "OPEN ${mode.id} →",
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.5.sp,
                    color = accentTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MetaSpecChip(label: String, value: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(PcChassis)
            .border(1.dp, PcBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = GeistSans,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = PcMuted
        )
        Text(
            text = value,
            fontFamily = GeistMono,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = PcText
        )
    }
}

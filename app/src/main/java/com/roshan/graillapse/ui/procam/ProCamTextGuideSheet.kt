package com.roshan.graillapse.ui.procam

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.procam.ProCamMode
import com.roshan.graillapse.ui.components.GrailHaptics
import com.roshan.graillapse.ui.components.bouncyClick
import com.roshan.graillapse.ui.components.grailSpecularCard
import com.roshan.graillapse.ui.theme.GeistMono
import com.roshan.graillapse.ui.theme.GeistSans

private val GuideChassis = Color(0xEC0E0F11)
private val GuideWell = Color(0xFF17181B)
private val GuideBorder = Color(0x24FFFFFF)
private val GuideText = Color(0xFFF5F5F7)
private val GuideMuted = Color(0xFF9AA3AF)
private val GuideEmerald = Color(0xFF22C55E)
private val GuideAmber = Color(0xFFF59E0B)

@Composable
fun ProCamTextGuideSheet(
    mode: ProCamMode,
    accentColor: Color,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .grailSpecularCard(
                cornerRadius = 24.dp,
                surfaceColor = GuideChassis,
                topBorderAlpha = 0.24f
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = mode.title,
                    fontFamily = GeistSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = GuideText
                )
                Text(
                    text = "${mode.cornerBadge}  •  ${mode.outputSummary}",
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    color = accentColor
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(GuideWell)
                    .border(1.dp, GuideBorder, CircleShape)
                    .bouncyClick {
                        GrailHaptics.tick(view)
                        onClose()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close Guide",
                    tint = GuideText,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GuideSectionBlock(title = "WHAT IT DOES", body = mode.guideWhatItDoes)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(GuideWell)
                    .border(1.dp, GuideBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "STEP-BY-STEP",
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.6.sp,
                    color = accentColor
                )
                mode.guideSteps.forEachIndexed { idx, step ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "0${idx + 1}",
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = accentColor
                        )
                        Text(
                            text = step,
                            fontFamily = GeistSans,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = GuideText
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(GuideEmerald.copy(alpha = 0.10f))
                    .border(1.dp, GuideEmerald.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .padding(11.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.Lightbulb,
                    contentDescription = null,
                    tint = GuideEmerald,
                    modifier = Modifier.size(16.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "PRO TIP",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        color = GuideEmerald
                    )
                    Text(
                        text = mode.guideProTip,
                        fontFamily = GeistSans,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = GuideText
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(GuideAmber.copy(alpha = 0.10f))
                    .border(1.dp, GuideAmber.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .padding(11.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = GuideAmber,
                    modifier = Modifier.size(16.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "AVOID",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        color = GuideAmber
                    )
                    Text(
                        text = mode.guideAvoid,
                        fontFamily = GeistSans,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = GuideText
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideSectionBlock(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GuideWell)
            .border(1.dp, GuideBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            fontFamily = GeistMono,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 0.6.sp,
            color = GuideMuted
        )
        Text(
            text = body,
            fontFamily = GeistSans,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = GuideText
        )
    }
}

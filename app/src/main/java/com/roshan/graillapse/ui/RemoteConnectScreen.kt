package com.roshan.graillapse.ui

import androidx.compose.foundation.Image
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.ui.components.bouncyClick
import java.util.Locale

private val RemChassis = Color(0xFF0E0F11)
private val RemWell = Color(0xFF17181B)
private val RemActivePill = Color(0xFF2B2D32)
private val RemBorder = Color.White.copy(alpha = 0.09f)
private val RemBorderActive = Color.White.copy(alpha = 0.24f)
private val RemTextPrimary = Color(0xFFF5F5F7)
private val RemTextMuted = Color(0xFF838892)
private val RemVermilion = Color(0xFFD62218)
private val RemEmerald = Color(0xFF22C55E)
private val RemSky = Color(0xFF38BDF8)

@Composable
fun RemoteConnectScreen(
    remoteUrl: String?,
    pin: String,
    intervalMs: Long,
    targetShots: Int,
    onToggleServer: () -> Unit,
    onOpenCapture: () -> Unit,
    onBack: () -> Unit
) {
    val qrBitmap = remember(remoteUrl) {
        if (remoteUrl.isNullOrBlank()) null else QrCodeGenerator.encodeToBitmap(remoteUrl, 512)
    }
    val isLive = remoteUrl != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RemChassis)
            .displayCutoutPadding()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Matte Hardware Top Header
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
                        .background(RemWell)
                        .border(1.dp, RemBorder, CircleShape)
                        .bouncyClick(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = RemTextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column {
                    Text(
                        text = "REMOTE CONNECT",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 0.8.sp,
                        color = RemTextPrimary
                    )
                    Text(
                        text = "OFFLINE TENT CONTROLLER",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 0.6.sp,
                        color = RemTextMuted
                    )
                }
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(RemWell)
                    .border(
                        1.dp,
                        if (isLive) RemEmerald.copy(alpha = 0.5f) else RemBorder,
                        CircleShape
                    )
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isLive) RemEmerald else RemTextMuted)
                )
                Text(
                    text = if (isLive) "ONLINE" else "OFFLINE",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isLive) RemEmerald else RemTextMuted
                )
            }
        }

        // Center QR Pairing Well + Session Specs
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (qrBitmap != null && remoteUrl != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(RemWell)
                        .border(1.dp, RemBorder, RoundedCornerShape(26.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(220.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White)
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Remote QR Code",
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Text(
                        text = remoteUrl,
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = RemSky,
                            textAlign = TextAlign.Center,
                            fontFeatureSettings = "tnum"
                        )
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(RemChassis)
                            .border(1.dp, RemBorder, RoundedCornerShape(999.dp))
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "PIN: $pin  •  SCAN WITH TENT PHONE",
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = RemTextPrimary,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(RemWell)
                        .border(1.dp, RemBorder, RoundedCornerShape(26.dp))
                        .padding(horizontal = 24.dp, vertical = 34.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Turn ON your Hotspot or connect both phones to the same Wi-Fi, then start the offline Remote Server to generate your pairing QR code.",
                        color = RemTextMuted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(RemWell)
                    .border(1.dp, RemBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "INT ${String.format(Locale.US, "%.1fs", intervalMs / 1000f)}",
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = RemTextPrimary,
                        fontFeatureSettings = "tnum"
                    )
                )
                Text(
                    text = "TARGET $targetShots SHOTS",
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = RemTextMuted,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }

        // Bottom Tactile Hardware Stadium CTAs
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isLive) RemActivePill else RemVermilion)
                    .border(
                        1.dp,
                        if (isLive) RemVermilion.copy(alpha = 0.65f) else Color.Transparent,
                        RoundedCornerShape(999.dp)
                    )
                    .bouncyClick(onClick = onToggleServer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isLive) "STOP REMOTE SERVER" else "START REMOTE SERVER & QR",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.7.sp,
                    color = if (isLive) RemVermilion else Color.White
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(RemWell)
                    .border(1.dp, RemBorderActive, RoundedCornerShape(999.dp))
                    .bouncyClick(onClick = onOpenCapture),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "OPEN CAMERA SETUP",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.7.sp,
                    color = RemTextPrimary
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

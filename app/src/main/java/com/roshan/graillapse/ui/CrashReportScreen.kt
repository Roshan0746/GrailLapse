package com.roshan.graillapse.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.ui.components.bouncyClick

@Composable
fun CrashReportScreen(
    report: String,
    onContinue: () -> Unit,
    onClearAndContinue: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0F11))
            .displayCutoutPadding()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFD62218))
                )
                Text(
                    text = "CRASH LOG CAPTURED",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color(0xFFF5F5F7)
                )
            }
            Text(
                text = "v5.7.0",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = Color(0xFF838892)
            )
        }

        Text(
            text = "Copy this log and send it in chat — no Shizuku or ADB needed.",
            fontSize = 12.sp,
            color = Color(0xFF838892)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF17181B))
                .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(20.dp))
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            Text(
                text = report,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                color = Color(0xFFF5F5F7)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFFD62218))
                    .bouncyClick {
                        clipboard.setText(AnnotatedString(report))
                        copied = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (copied) "COPIED ✓" else "COPY LOG",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color.White
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF2B2D32))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(999.dp))
                    .bouncyClick(onClick = onClearAndContinue),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "CLEAR & OPEN",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color(0xFFF5F5F7)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xFF17181B))
                .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(999.dp))
                .bouncyClick(onClick = onContinue),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "KEEP LOG & OPEN APP",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = Color(0xFF838892)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}

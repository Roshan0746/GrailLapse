package com.roshan.graillapse.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import com.roshan.graillapse.engine.SessionSummary
import com.roshan.graillapse.studio.ExportQueueState
import com.roshan.graillapse.ui.components.ExportQueueBanner
import com.roshan.graillapse.ui.components.bouncyClick
import com.roshan.graillapse.ui.components.grailSpecularCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val LibChassis = Color(0xFF0E0F11)
private val LibWell = Color(0xFF17181B)
private val LibActivePill = Color(0xFF2B2D32)
private val LibBorder = Color.White.copy(alpha = 0.09f)
private val LibBorderActive = Color.White.copy(alpha = 0.22f)
private val LibTextPrimary = Color(0xFFF5F5F7)
private val LibTextMuted = Color(0xFF838892)
private val LibVermilion = Color(0xFFD62218)
private val LibEmerald = Color(0xFF22C55E)

@Composable
fun SessionsLibraryScreen(
    sessions: List<SessionSummary>,
    queueState: ExportQueueState = ExportQueueState(),
    onCancelQueue: () -> Unit = {},
    onClearQueue: () -> Unit = {},
    onBack: () -> Unit,
    onExportSession: (SessionSummary) -> Unit,
    onResumeSession: (SessionSummary) -> Unit,
    onDeleteSession: (SessionSummary) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LibChassis)
            .displayCutoutPadding()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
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
                        .background(LibWell)
                        .border(1.dp, LibBorder, CircleShape)
                        .bouncyClick(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = LibTextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column {
                    Text(
                        text = "SESSIONS LIBRARY",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 0.8.sp,
                        color = LibTextPrimary
                    )
                    Text(
                        text = "ISOLATED SHOOT ARCHIVE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 0.6.sp,
                        color = LibTextMuted
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(LibWell)
                    .border(1.dp, LibBorder, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${sessions.size} SAVED",
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        color = LibTextPrimary,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }

        AnimatedVisibility(
            visible = queueState.items.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            ExportQueueBanner(
                state = queueState,
                onCancelAll = onCancelQueue,
                onClearFinished = onClearQueue,
                modifier = Modifier.padding(top = 12.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (sessions.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(LibWell)
                        .border(1.dp, LibBorder, RoundedCornerShape(24.dp))
                        .padding(horizontal = 24.dp, vertical = 34.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(LibChassis)
                            .border(1.dp, LibBorder, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MovieCreation,
                            contentDescription = null,
                            tint = LibTextMuted,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "No timelapse sessions yet",
                        color = LibTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Capture a sunset, clouds, or astro run to see your projects here.",
                        color = LibTextMuted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(sessions, key = { it.sessionId }) { session ->
                    SessionCard(
                        session = session,
                        onExport = { onExportSession(session) },
                        onResume = { onResumeSession(session) },
                        onDelete = { onDeleteSession(session) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionCard(
    session: SessionSummary,
    onExport: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit
) {
    val thumb = produceState<ImageBitmap?>(initialValue = null, key1 = session.thumbnailPath) {
        value = withContext(Dispatchers.IO) {
            val path = session.thumbnailPath ?: return@withContext null
            val f = File(path)
            if (!f.exists()) return@withContext null
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
            }.getOrNull()
        }
    }

    val dateStr = SimpleDateFormat("dd MMM • HH:mm", Locale.US).format(Date(session.createdAtMs))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .grailSpecularCard(cornerRadius = 22.dp, surfaceColor = LibWell, topBorderAlpha = 0.16f)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(LibChassis)
                    .border(1.dp, LibBorder, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumb.value
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = session.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = session.presetId.shortTag,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = LibTextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = session.name,
                    color = LibTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(LibChassis)
                            .border(1.dp, LibBorder, RoundedCornerShape(999.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = session.presetId.name,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = LibTextPrimary
                        )
                    }
                    Text(
                        text = dateStr,
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = LibTextMuted,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }

                Text(
                    text = "${session.frameCount}F  •  ${String.format(Locale.US, "%.1fs", session.estimated60FpsDurationSec)} @60  •  ${String.format(Locale.US, "%.1fs", session.estimated30FpsDurationSec)} @30",
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = LibTextMuted,
                        fontFeatureSettings = "tnum"
                    )
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(LibChassis)
                    .border(1.dp, LibBorder, CircleShape)
                    .bouncyClick(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete",
                    tint = LibTextMuted,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        // Tactile Hardware Action Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(LibActivePill)
                    .border(1.dp, LibBorderActive, RoundedCornerShape(999.dp))
                    .bouncyClick(onClick = onResume),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = LibEmerald,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "RESUME",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.6.sp,
                    color = LibTextPrimary
                )
            }

            val canExport = session.frameCount > 0
            Row(
                modifier = Modifier
                    .weight(1.25f)
                    .height(44.dp)
                    .alpha(if (canExport) 1f else 0.4f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(LibVermilion)
                    .then(if (canExport) Modifier.bouncyClick(onClick = onExport) else Modifier),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.MovieCreation,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "EXPORT STUDIO",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.6.sp,
                    color = Color.White
                )
            }
        }
    }
}

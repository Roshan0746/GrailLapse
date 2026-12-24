package com.roshan.graillapse.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.SessionSummary
import com.roshan.graillapse.ui.theme.GrailColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SessionsLibraryScreen(
    sessions: List<SessionSummary>,
    onBack: () -> Unit,
    onExportSession: (SessionSummary) -> Unit,
    onResumeSession: (SessionSummary) -> Unit,
    onDeleteSession: (SessionSummary) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GrailColors.Black)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = GrailColors.TextPrimary)
            }
            Column {
                Text(
                    text = "SESSIONS LIBRARY",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = GrailColors.TextPrimary
                )
                Text(
                    text = "${sessions.size} saved project(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = GrailColors.TextMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (sessions.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.MovieCreation,
                        contentDescription = null,
                        tint = GrailColors.TextMuted,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("No timelapse sessions yet", style = MaterialTheme.typography.titleMedium)
                    Text("Capture a sunset, clouds, or astro run to see it here.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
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
            val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
            BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GrailColors.Surface)
            .border(1.dp, GrailColors.Border, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(GrailColors.SurfaceElevated),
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
                    Text(session.presetId.shortTag, style = MaterialTheme.typography.labelSmall, color = GrailColors.TextMuted)
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = GrailColors.TextPrimary,
                    maxLines = 1
                )
                val dateStr = SimpleDateFormat("dd MMM • HH:mm", Locale.US).format(Date(session.createdAtMs))
                Text(
                    text = "${session.presetId.name}  •  $dateStr",
                    style = MaterialTheme.typography.labelSmall,
                    color = GrailColors.Yellow
                )
                Text(
                    text = "${session.frameCount} frames  •  ${String.format("%.1fs", session.estimated60FpsDurationSec)} @60fps  •  ${String.format("%.1fs", session.estimated30FpsDurationSec)} @30fps",
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 12.sp
                )
            }

            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = GrailColors.Red.copy(alpha = 0.85f))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onResume,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = GrailColors.Green, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("RESUME", style = MaterialTheme.typography.labelSmall, color = GrailColors.Green)
            }
            Button(
                onClick = onExport,
                enabled = session.frameCount > 0,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GrailColors.Yellow)
            ) {
                Icon(Icons.Default.MovieCreation, contentDescription = null, tint = GrailColors.Black, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("EXPORT STUDIO", style = MaterialTheme.typography.labelSmall, color = GrailColors.Black)
            }
        }
    }
}

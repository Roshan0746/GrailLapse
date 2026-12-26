package com.roshan.graillapse.ui.procam

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.ui.components.GrailHaptics
import com.roshan.graillapse.ui.components.LocalHapticsEnabled
import com.roshan.graillapse.ui.theme.GeistMono
import com.roshan.graillapse.ui.theme.LocalAstroRedMode
import kotlin.math.roundToInt

/**
 * Interactive 16:9 Before/After Wipe Card driven in the draw phase at 120Hz.
 * Includes a vertical white divider, circular ↔ knob, attached BEFORE / AFTER
 * micro-pills that travel cleanly with the handle, and subtle 50% haptic detent.
 */
@Composable
fun BeforeAfterWipeCard(
    @DrawableRes beforeDrawable: Int,
    @DrawableRes afterDrawable: Int,
    cornerBadge: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val astroRed = LocalAstroRedMode.current
    var splitRatio by remember { mutableFloatStateOf(0.52f) }
    var lastHalfSide by remember { mutableFloatStateOf(0.52f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    val widthPx = size.width.coerceAtLeast(1)
                    val next = (splitRatio + dragAmount / widthPx).coerceIn(0.06f, 0.94f)
                    if (hapticsEnabled && ((lastHalfSide < 0.5f && next >= 0.5f) || (lastHalfSide > 0.5f && next <= 0.5f))) {
                        GrailHaptics.tick(view)
                    }
                    lastHalfSide = next
                    splitRatio = next
                }
            }
    ) {
        val density = LocalDensity.current
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val handleX = (splitRatio * totalWidthPx).roundToInt()

        // Left side reveals BEFORE, right side reveals AFTER cleanly in draw phase
        Image(
            painter = painterResource(id = afterDrawable),
            contentDescription = "After",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Image(
            painter = painterResource(id = beforeDrawable),
            contentDescription = "Before",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    clipRect(right = size.width * splitRatio) {
                        this@drawWithContent.drawContent()
                    }
                }
        )

        // Top-right corner mode badge
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xB80E0F11))
                .border(1.dp, accentColor.copy(alpha = if (astroRed) 0.7f else 0.45f), RoundedCornerShape(999.dp))
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = cornerBadge,
                fontFamily = GeistMono,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = if (astroRed) Color(0xFFFF8A80) else accentColor
            )
        }

        // Vertical white divider line
        Box(
            modifier = Modifier
                .offset { IntOffset(handleX - 1, 0) }
                .width(2.dp)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.92f))
        )

        // Circular ↔ handle + attached BEFORE (left) & AFTER (right) pill labels
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset(handleX, 0) }
        ) {
            // Left attached BEFORE pill
            WipeSidePill(
                label = "BEFORE",
                tint = Color(0xCC0E0F11),
                textColor = Color(0xFFE5E7EB),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (-66).dp)
            )
            // Right attached AFTER pill
            WipeSidePill(
                label = "AFTER",
                tint = accentColor.copy(alpha = 0.92f),
                textColor = Color.Black,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = 20.dp)
            )
            // Circular ↔ drag knob centered directly on divider
            Box(
                modifier = Modifier
                    .offset(x = (-14).dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xEE14161A))
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "↔",
                    fontFamily = GeistMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun WipeSidePill(
    label: String,
    tint: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(tint)
            .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(999.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = GeistMono,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            color = textColor
        )
    }
}

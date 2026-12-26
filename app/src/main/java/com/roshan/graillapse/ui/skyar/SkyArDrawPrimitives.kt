package com.roshan.graillapse.ui.skyar

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.ar.CameraBasis3D
import com.roshan.graillapse.ar.SkyArProjection
import com.roshan.graillapse.ar.SkyCoord
import com.roshan.graillapse.ui.theme.GeistMono

enum class MoonScaleMode(val label: String, val multiplier: Float) {
    REAL("REAL 0.52°", 1.0f),
    VIEW("2.5× VIEW", 2.5f),
    GUIDE("GUIDE", 4.5f)
}

// Pre-allocated native Paint objects for razor-sharp two-pass halo text at 120Hz
private val haloStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeJoin = Paint.Join.ROUND
    strokeCap = Paint.Cap.ROUND
    color = 0xCC000000.toInt()
    textAlign = Paint.Align.CENTER
    fontFeatureSettings = "tnum"
}

private val haloFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
    textAlign = Paint.Align.CENTER
    fontFeatureSettings = "tnum"
}

/**
 * Lightweight per-frame screen-space Rect occupancy tracker to nudge colliding
 * Sky AR pills and labels apart so badges never stack on top of one another.
 */
internal class LabelRectTracker {
    private val occupied = ArrayList<Rect>(64)

    fun reset() {
        occupied.clear()
    }

    fun reserve(rect: Rect) {
        occupied.add(rect)
    }

    fun place(
        desired: Rect,
        stepY: Float,
        maxTries: Int = 5,
        preferUp: Boolean = false,
        skipIfCrowded: Boolean = false,
        padPx: Float = 4f
    ): Rect? {
        val dir = if (preferUp) -1f else 1f
        for (attempt in 0..maxTries) {
            val dy = if (attempt == 0) {
                0f
            } else {
                val mag = ((attempt + 1) / 2) * stepY
                if (attempt % 2 == 1) dir * mag else -dir * mag
            }
            val candidate = desired.translate(0f, dy)
            if (!collides(candidate, padPx)) {
                occupied.add(candidate)
                return candidate
            }
        }
        return if (skipIfCrowded) null else {
            occupied.add(desired)
            desired
        }
    }

    private fun collides(target: Rect, pad: Float): Boolean {
        for (i in 0 until occupied.size) {
            val r = occupied[i]
            if (target.left - pad < r.right &&
                target.right + pad > r.left &&
                target.top - pad < r.bottom &&
                target.bottom + pad > r.top
            ) {
                return true
            }
        }
        return false
    }
}

/**
 * Draws a 3D spherical polyline with true near-plane frustum clipping (z_cam > 0.08f).
 * Optionally styles above-horizon and below-horizon segments differently.
 */
internal fun DrawScope.drawClippedSkyCurve(
    coords: List<SkyCoord>,
    basis: CameraBasis3D,
    aboveColor: Color,
    aboveStrokePx: Float,
    belowColor: Color = aboveColor.copy(alpha = aboveColor.alpha * 0.58f),
    belowStrokePx: Float = aboveStrokePx * 0.65f,
    splitByHorizon: Boolean = false,
    dashedAbove: Boolean = false,
    dashedBelow: Boolean = true
) {
    if (coords.size < 2) return
    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))
    val abovePath = Path()
    val belowPath = Path()
    var prevCam = SkyArProjection.worldToCamera(
        SkyArProjection.altAzToWorld(coords[0].azDeg, coords[0].altDeg),
        basis
    )

    for (i in 1 until coords.size) {
        val c = coords[i]
        val curCam = SkyArProjection.worldToCamera(
            SkyArProjection.altAzToWorld(c.azDeg, c.altDeg),
            basis
        )
        val seg = SkyArProjection.clipAndProjectSegment(prevCam, curCam, basis)
        if (seg != null) {
            val isAbove = !splitByHorizon || (coords[i - 1].altDeg >= 0f || c.altDeg >= 0f)
            val target = if (isAbove) abovePath else belowPath
            target.moveTo(seg.first.x, seg.first.y)
            target.lineTo(seg.second.x, seg.second.y)
        }
        prevCam = curCam
    }

    drawPath(
        path = abovePath,
        color = aboveColor,
        style = Stroke(
            width = aboveStrokePx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = if (dashedAbove) dashEffect else null
        )
    )
    if (splitByHorizon) {
        drawPath(
            path = belowPath,
            color = belowColor,
            style = Stroke(
                width = belowStrokePx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = if (dashedBelow) dashEffect else null
            )
        )
    }
}

/**
 * Crisp two-pass native Canvas halo text:
 * - Pass 1: thin dark outline (Paint.Style.STROKE, 0xCC000000, 3.5f * density, ROUND join)
 * - Pass 2: clean bright foreground fill (Paint.Style.FILL, zero thick stroke)
 */
internal fun DrawScope.drawHaloText(
    measurer: TextMeasurer,
    text: String,
    center: Offset,
    textColor: Color,
    fontSizeSp: Float = 13.5f,
    bold: Boolean = true,
    tracker: LabelRectTracker? = null,
    preferUp: Boolean = false,
    skipIfCrowded: Boolean = false
) {
    val pxSize = fontSizeSp.sp.toPx()
    val tf = if (bold) SkyArTextureCache.monoBold else SkyArTextureCache.monoMedium
    haloStrokePaint.textSize = pxSize
    haloStrokePaint.strokeWidth = 3.5f * density
    haloStrokePaint.color = 0xCC000000.toInt()
    haloStrokePaint.typeface = tf
    haloFillPaint.textSize = pxSize
    haloFillPaint.color = textColor.toArgb()
    haloFillPaint.typeface = tf

    val textW = haloFillPaint.measureText(text)
    val fm = haloFillPaint.fontMetrics
    val textH = (fm.descent - fm.ascent).coerceAtLeast(pxSize)
    val desired = Rect(
        center.x - textW * 0.5f,
        center.y - textH * 0.5f,
        center.x + textW * 0.5f,
        center.y + textH * 0.5f
    )
    val finalRect = if (tracker != null) {
        tracker.place(
            desired = desired,
            stepY = textH + 6.dp.toPx(),
            maxTries = 6,
            preferUp = preferUp,
            skipIfCrowded = skipIfCrowded,
            padPx = 4.dp.toPx()
        ) ?: return
    } else {
        desired
    }

    val drawX = finalRect.center.x
    val baselineY = finalRect.center.y - (fm.ascent + fm.descent) * 0.5f
    val nc = drawContext.canvas.nativeCanvas
    nc.drawText(text, drawX, baselineY, haloStrokePaint)
    nc.drawText(text, drawX, baselineY, haloFillPaint)
}

internal fun DrawScope.drawFrostedPillTag(
    measurer: TextMeasurer,
    text: String,
    center: Offset,
    textColor: Color,
    bgColor: Color = Color(0xCC0E1016),
    borderColor: Color = Color.White.copy(alpha = 0.28f),
    fontSizeSp: Float = 11.5f,
    tracker: LabelRectTracker? = null,
    preferUp: Boolean = false,
    skipIfCrowded: Boolean = false
) {
    val res = measurer.measure(
        text = text,
        style = TextStyle(
            fontFamily = GeistMono,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Bold,
            color = textColor,
            fontFeatureSettings = "tnum"
        )
    )
    val padX = 9.dp.toPx()
    val padY = 4.dp.toPx()
    val boxW = res.size.width + padX * 2f
    val boxH = res.size.height + padY * 2f
    val desired = Rect(
        center.x - boxW * 0.5f,
        center.y - boxH * 0.5f,
        center.x + boxW * 0.5f,
        center.y + boxH * 0.5f
    )
    val finalRect = if (tracker != null) {
        tracker.place(
            desired = desired,
            stepY = boxH + 5.dp.toPx(),
            maxTries = 6,
            preferUp = preferUp,
            skipIfCrowded = skipIfCrowded,
            padPx = 3.dp.toPx()
        ) ?: return
    } else {
        desired
    }
    val tl = Offset(finalRect.left, finalRect.top)
    val r = CornerRadius(boxH * 0.5f)
    drawRoundRect(color = bgColor, topLeft = tl, size = Size(boxW, boxH), cornerRadius = r)
    drawRoundRect(color = borderColor, topLeft = tl, size = Size(boxW, boxH), cornerRadius = r, style = Stroke(1.2.dp.toPx()))
    drawText(textLayoutResult = res, topLeft = Offset(tl.x + padX, tl.y + padY))
}

internal fun DrawScope.drawFrostedCircleBadge(
    measurer: TextMeasurer,
    primaryText: String,
    secondaryText: String?,
    center: Offset,
    radiusPx: Float,
    borderColor: Color,
    bgColor: Color = Color(0xCC0D0F14),
    textColor: Color = Color.White
) {
    drawCircle(color = bgColor, radius = radiusPx, center = center)
    drawCircle(color = borderColor, radius = radiusPx, center = center, style = Stroke(1.5.dp.toPx()))
    if (secondaryText != null) {
        val pRes = measurer.measure(
            text = primaryText,
            style = TextStyle(
                fontFamily = GeistMono,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = textColor,
                fontFeatureSettings = "tnum"
            )
        )
        val sRes = measurer.measure(
            text = secondaryText,
            style = TextStyle(
                fontFamily = GeistMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = textColor.copy(alpha = 0.80f),
                fontFeatureSettings = "tnum"
            )
        )
        drawText(pRes, topLeft = Offset(center.x - pRes.size.width * 0.5f, center.y - pRes.size.height * 0.88f))
        drawText(sRes, topLeft = Offset(center.x - sRes.size.width * 0.5f, center.y + 0.5.dp.toPx()))
    } else {
        val res = measurer.measure(
            text = primaryText,
            style = TextStyle(
                fontFamily = GeistMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = textColor.copy(alpha = 0.88f),
                fontFeatureSettings = "tnum"
            )
        )
        drawText(res, topLeft = Offset(center.x - res.size.width * 0.5f, center.y - res.size.height * 0.5f))
    }
}

internal fun DrawScope.drawDashedRing(
    center: Offset,
    radiusPx: Float,
    color: Color,
    strokePx: Float
) {
    drawCircle(
        color = color,
        radius = radiusPx,
        center = center,
        style = Stroke(
            width = strokePx,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 8f))
        )
    )
}

package com.roshan.graillapse.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val LocalAstroRedMode = compositionLocalOf { false }

enum class CameraUiSkin(val label: String, val desc: String) {
    PIXEL("Pixel Minimal", "Translucent floating pills & clean shutter ring"),
    SONY("Sony/Leica Pro", "Pitch-black technical bars & amber telemetry"),
    HALIDE("Halide Tactile", "Gold-accented dark chrome & tactile dials"),
    CINEMA("Cinema Rig", "Cyan slate header & broadcast overlays"),
    ASTRO("Astro Red-Orange", "Pure OLED black + Red-Orange (#FF4D1A) pro camera UI")
}

data class SkinPalette(
    val accent: Color,
    val accentText: Color,
    val hudBg: Color,
    val barBg: Color,
    val textPrimary: Color,
    val shutterRing: Color,
    val shutterCore: Color
)

object GrailColors {
    val Black = Color(0xFF0E0F11)
    val Surface = Color(0xFF17181B)
    val SurfaceElevated = Color(0xFF23252A)
    val Border = Color(0xFF23272F)
    val TextPrimary = Color(0xFFF4F6F8)
    val TextSecondary = Color(0xFF9AA3AF)
    val TextMuted = Color(0xFF636B78)
    val Yellow = Color(0xFFFACC15)
    val Green = Color(0xFF22C55E)
    val Red = Color(0xFFEF4444)
    val Cyan = Color(0xFF38BDF8)

    fun paletteFor(skin: CameraUiSkin): SkinPalette = when (skin) {
        CameraUiSkin.PIXEL -> SkinPalette(
            accent = Color(0xFFFACC15),
            accentText = Color.Black,
            hudBg = Color(0x8C0C0E12),
            barBg = Color(0xB8000000),
            textPrimary = Color(0xFFF8FAFC),
            shutterRing = Color.White,
            shutterCore = Color(0xFFEF4444)
        )
        CameraUiSkin.SONY -> SkinPalette(
            accent = Color(0xFFF59E0B),
            accentText = Color.Black,
            hudBg = Color(0xEB000000),
            barBg = Color.Black,
            textPrimary = Color(0xFFF3F4F6),
            shutterRing = Color(0xFFF59E0B),
            shutterCore = Color(0xFFEF4444)
        )
        CameraUiSkin.HALIDE -> SkinPalette(
            accent = Color(0xFFEAB308),
            accentText = Color.Black,
            hudBg = Color(0xAD18181B),
            barBg = Color(0xEA0E0E10),
            textPrimary = Color(0xFFFAFAF9),
            shutterRing = Color(0xFFEAB308),
            shutterCore = Color.White
        )
        CameraUiSkin.CINEMA -> SkinPalette(
            accent = Color(0xFF38BDF8),
            accentText = Color.Black,
            hudBg = Color(0xCC080C12),
            barBg = Color(0xF005080D),
            textPrimary = Color(0xFFE2E8F0),
            shutterRing = Color(0xFFEF4444),
            shutterCore = Color(0xFFEF4444)
        )
        CameraUiSkin.ASTRO -> SkinPalette(
            accent = Color(0xFFD62218),
            accentText = Color.White,
            hudBg = Color(0xFF17181B),
            barBg = Color(0xFF0E0F11),
            textPrimary = Color(0xFFF5F5F7),
            shutterRing = Color(0x26FFFFFF),
            shutterCore = Color(0xFFD62218)
        )
    }
}

private val OledColorScheme = darkColorScheme(
    primary = GrailColors.Yellow,
    onPrimary = GrailColors.Black,
    secondary = GrailColors.Green,
    onSecondary = GrailColors.Black,
    error = GrailColors.Red,
    onError = GrailColors.TextPrimary,
    background = GrailColors.Black,
    onBackground = GrailColors.TextPrimary,
    surface = GrailColors.Surface,
    onSurface = GrailColors.TextPrimary,
    surfaceVariant = GrailColors.SurfaceElevated,
    onSurfaceVariant = GrailColors.TextSecondary,
    outline = GrailColors.Border
)

private val GrailTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 52.sp,
        letterSpacing = (-1.5).sp,
        color = GrailColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        color = GrailColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        color = GrailColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        color = GrailColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.5.sp,
        color = GrailColors.TextPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.8.sp,
        color = GrailColors.TextSecondary
    )
)

/**
 * True Astro Red-Light Night Vision ColorMatrix:
 * Maps full luminance strictly into the deep red channel (0% green, 0% blue emission)
 * to preserve dark-adapted human scotopic vision during astrophotography.
 */
private val AstroRedColorFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.34f, 0.52f, 0.14f, 0f, -8f,
            0.00f, 0.00f, 0.00f, 0f, 0f,
            0.00f, 0.00f, 0.00f, 0f, 0f,
            0.00f, 0.00f, 0.00f, 1f, 0f
        )
    )
)

@Composable
fun AstroRedLightWrapper(
    enabled: Boolean,
    content: @Composable () -> Unit
) {
    if (!enabled) {
        content()
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                val paint = Paint().apply {
                    colorFilter = AstroRedColorFilter
                }
                drawIntoCanvas { canvas ->
                    canvas.saveLayer(Rect(Offset.Zero, size), paint)
                    drawContent()
                    canvas.restore()
                }
            }
    ) {
        content()
    }
}

@Composable
fun GrailLapseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OledColorScheme,
        typography = GrailTypography,
        content = content
    )
}

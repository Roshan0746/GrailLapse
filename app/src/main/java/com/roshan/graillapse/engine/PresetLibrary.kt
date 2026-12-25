package com.roshan.graillapse.engine

object PresetLibrary {
    val all: List<LapsePreset> = listOf(
        LapsePreset(
            id = LapsePresetId.SUNSET,
            name = "SUNSET",
            fieldGuide = "Holy Grail day→night: slows shutter first, then raises ISO smoothly.",
            intervalMs = 4_000L,
            targetShots = 450,
            rampDirection = RampDirection.DAY_TO_NIGHT,
            startExposureNs = 4_000_000L,      // 1/250s
            minExposureNs = 100_000L,          // 1/10000s
            maxExposureNs = 2_000_000_000L,    // 2.0s
            baseIso = 100,
            maxIso = 1600,
            targetLuma = 108f,
            focusInfinity = true,
            captureRawWhenSupported = false,
            suggestedTrailWeight = 0.35f,
            suggestedDeflickerStrength = 0.78f
        ),
        LapsePreset(
            id = LapsePresetId.SUNRISE,
            name = "SUNRISE",
            fieldGuide = "Holy Grail night→day: drops ISO first, then speeds up shutter.",
            intervalMs = 4_000L,
            targetShots = 450,
            rampDirection = RampDirection.NIGHT_TO_DAY,
            startExposureNs = 1_000_000_000L,  // 1.0s
            minExposureNs = 100_000L,          // 1/10000s
            maxExposureNs = 4_000_000_000L,    // 4.0s
            baseIso = 100,
            maxIso = 1600,
            targetLuma = 105f,
            focusInfinity = true,
            captureRawWhenSupported = false,
            suggestedTrailWeight = 0.30f,
            suggestedDeflickerStrength = 0.80f
        ),
        LapsePreset(
            id = LapsePresetId.ASTRO,
            name = "ASTRO",
            fieldGuide = "Pinpoint Milky Way stars (15s cap — zero star-trail blur). Use tripod.",
            intervalMs = 18_000L,
            targetShots = 300,
            rampDirection = RampDirection.NONE,
            startExposureNs = 8_000_000_000L, // 8s pinpoint star baseline
            minExposureNs = 1_000_000_000L,
            maxExposureNs = 15_000_000_000L, // 15s hard cap to avoid star trailing
            baseIso = 800,
            maxIso = 3200,
            targetLuma = 58f,
            focusInfinity = true,
            captureRawWhenSupported = false,
            suggestedTrailWeight = 0.62f,
            suggestedDeflickerStrength = 0.45f
        ),
        LapsePreset(
            id = LapsePresetId.CLOUDS,
            name = "CLOUDS",
            fieldGuide = "Fast 2s interval for drifting skies; add Motion Blur in Export Studio.",
            intervalMs = 2_000L,
            targetShots = 360,
            rampDirection = RampDirection.AUTO,
            startExposureNs = 2_000_000L,      // 1/500s
            minExposureNs = 50_000L,
            maxExposureNs = 500_000_000L,
            baseIso = 100,
            maxIso = 800,
            targetLuma = 118f,
            focusInfinity = true,
            captureRawWhenSupported = false,
            suggestedTrailWeight = 0.50f,
            suggestedDeflickerStrength = 0.65f
        ),
        LapsePreset(
            id = LapsePresetId.TRAILS,
            name = "TRAILS",
            fieldGuide = "City traffic & light streaks — 1.5s interval, silky trails at 60fps.",
            intervalMs = 1_500L,
            targetShots = 480,
            rampDirection = RampDirection.DAY_TO_NIGHT,
            startExposureNs = 250_000_000L,    // 1/4s
            minExposureNs = 1_000_000L,
            maxExposureNs = 1_000_000_000L,    // 1.0s
            baseIso = 100,
            maxIso = 1200,
            targetLuma = 92f,
            focusInfinity = true,
            captureRawWhenSupported = false,
            suggestedTrailWeight = 0.72f,
            suggestedDeflickerStrength = 0.70f
        )
    )

    fun byId(id: LapsePresetId): LapsePreset = all.first { it.id == id }
}

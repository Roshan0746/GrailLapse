package com.roshan.graillapse.engine

import kotlin.math.abs

/**
 * Standard 1/3-EV DSLR / mirrorless shutter speed ladder so sliders feel
 * silky smooth from 1/8000s through 1/125s, 1/60s, 1/15s, 0.5s, 1s up to 30s
 * instead of jumping straight from 1/1000s to 1s.
 */
object ShutterStops {

    val ALL_STOPS_NS: List<Long> = listOf(
        125_000L,        // 1/8000
        156_250L,        // 1/6400
        200_000L,        // 1/5000
        250_000L,        // 1/4000
        312_500L,        // 1/3200
        400_000L,        // 1/2500
        500_000L,        // 1/2000
        625_000L,        // 1/1600
        800_000L,        // 1/1250
        1_000_000L,      // 1/1000
        1_250_000L,      // 1/800
        1_562_500L,      // 1/640
        2_000_000L,      // 1/500
        2_500_000L,      // 1/400
        3_125_000L,      // 1/320
        4_000_000L,      // 1/250
        5_000_000L,      // 1/200
        6_250_000L,      // 1/160
        8_000_000L,      // 1/125
        10_000_000L,     // 1/100
        12_500_000L,     // 1/80
        16_666_667L,     // 1/60
        20_000_000L,     // 1/50
        25_000_000L,     // 1/40
        33_333_333L,     // 1/30
        40_000_000L,     // 1/25
        50_000_000L,     // 1/20
        66_666_667L,     // 1/15
        76_923_077L,     // 1/13
        100_000_000L,    // 1/10
        125_000_000L,    // 1/8
        166_666_667L,    // 1/6
        200_000_000L,    // 1/5
        250_000_000L,    // 1/4
        300_000_000L,    // 0.3s
        400_000_000L,    // 0.4s
        500_000_000L,    // 0.5s
        600_000_000L,    // 0.6s
        800_000_000L,    // 0.8s
        1_000_000_000L,  // 1.0s
        1_300_000_000L,  // 1.3s
        1_600_000_000L,  // 1.6s
        2_000_000_000L,  // 2.0s
        2_500_000_000L,  // 2.5s
        3_200_000_000L,  // 3.2s
        4_000_000_000L,  // 4.0s
        5_000_000_000L,  // 5.0s
        6_000_000_000L,  // 6.0s
        8_000_000_000L,  // 8.0s
        10_000_000_000L, // 10s
        13_000_000_000L, // 13s
        15_000_000_000L, // 15s
        20_000_000_000L, // 20s
        25_000_000_000L, // 25s
        30_000_000_000L  // 30s
    )

    fun supportedStops(minNs: Long, maxNs: Long): List<Long> {
        val filtered = ALL_STOPS_NS.filter { it in minNs..maxNs }
        if (filtered.size >= 2) return filtered
        return listOf(minNs, maxNs).distinct().sorted()
    }

    fun nearestIndex(stops: List<Long>, targetNs: Long): Int {
        if (stops.isEmpty()) return 0
        var bestIdx = 0
        var bestDiff = Long.MAX_VALUE
        stops.forEachIndexed { idx, v ->
            val diff = abs(v - targetNs)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIdx = idx
            }
        }
        return bestIdx
    }
}

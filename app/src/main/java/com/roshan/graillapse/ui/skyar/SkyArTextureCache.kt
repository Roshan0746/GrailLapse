package com.roshan.graillapse.ui.skyar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.roshan.graillapse.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Holds decoded ARGB_8888 RGBA textures for Sky AR plus a pre-built BitmapShader
 * for the Milky Way band so Canvas draw passes perform zero allocations per frame.
 */
data class SkyArTextures(
    val milkyWay: Bitmap? = null,
    val milkyWayShader: BitmapShader? = null,
    val moon: Bitmap? = null,
    val sun: Bitmap? = null
) {
    val isReady: Boolean
        get() = milkyWay != null || moon != null || sun != null
}

/**
 * Process-level singleton cache that decodes the 3 photorealistic Sky AR WebP textures
 * strictly once on Dispatchers.IO with ARGB_8888 (preserving alpha) and inScaled = false.
 */
object SkyArTextureCache {
    @Volatile
    private var cached: SkyArTextures? = null

    @Volatile
    var monoBold: Typeface? = null
        private set

    @Volatile
    var monoMedium: Typeface? = null
        private set

    fun peek(): SkyArTextures? = cached

    suspend fun loadOnce(context: Context): SkyArTextures {
        cached?.let { return it }
        val appCtx = context.applicationContext
        return withContext(Dispatchers.IO) {
            cached?.let { return@withContext it }
            if (monoBold == null) {
                monoBold = runCatching { ResourcesCompat.getFont(appCtx, R.font.geist_mono_bold) }.getOrNull()
                    ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            if (monoMedium == null) {
                monoMedium = runCatching { ResourcesCompat.getFont(appCtx, R.font.geist_mono_medium) }.getOrNull()
                    ?: Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            }
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inScaled = false
            }
            val mw = runCatching {
                BitmapFactory.decodeResource(appCtx.resources, R.drawable.skyar_milkyway_band, opts)
            }.getOrNull()
            val mwShader = mw?.let {
                BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            val moon = runCatching {
                BitmapFactory.decodeResource(appCtx.resources, R.drawable.skyar_moon_surface, opts)
            }.getOrNull()
            val sun = runCatching {
                BitmapFactory.decodeResource(appCtx.resources, R.drawable.skyar_sun_surface, opts)
            }.getOrNull()

            SkyArTextures(
                milkyWay = mw,
                milkyWayShader = mwShader,
                moon = moon,
                sun = sun
            ).also { loaded ->
                if (loaded.isReady) {
                    cached = loaded
                }
            }
        }
    }
}

package br.com.redesurftank.havalshisuku.projectors

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.util.Log
import java.util.concurrent.Executors

/**
 * Off-main-thread pieces of the display-3 global mask (wallpaper × d3_mask composite).
 *
 * The composite used to be built on the main thread when the theme page finished and again when
 * D1 reported its wallpaper: decode + scale + a Kotlin per-pixel luminance loop over 1920×720,
 * 0.4–1.4 s of frozen cluster per build on the car (stall monitor, 2026-12-04/05). Builds now run
 * on [execute]'s single daemon thread, started as soon as the projector exists, so the composite
 * is ready before the theme page finishes (1.2–8 s later on the measured boots).
 */
internal object ClusterMaskComposer {
    private const val TAG = "ClusterMaskComposer"
    const val WIDTH = 1920
    const val HEIGHT = 720

    private val executor =
            Executors.newSingleThreadExecutor { r ->
                Thread(r, "cluster-mask-build").apply { isDaemon = true }
            }

    fun execute(task: Runnable) = executor.execute(task)

    /**
     * Rows of an Android [ColorMatrix] (unpremultiplied, 0–255 offsets): colour white, alpha from
     * the luminance weights the per-pixel loop used (0.299 R + 0.587 G + 0.114 B). For an opaque
     * mask this is the loop's result; Skia rounds where the loop truncated (at most 1/255).
     */
    internal val LUMINANCE_TO_ALPHA_MATRIX =
            floatArrayOf(
                    0f, 0f, 0f, 0f, 255f,
                    0f, 0f, 0f, 0f, 255f,
                    0f, 0f, 0f, 0f, 255f,
                    0.299f, 0.587f, 0.114f, 0f, 0f
            )

    private val bundledLock = Any()
    @Volatile private var bundledAlphaMask: Bitmap? = null
    @Volatile private var bundledMissing = false

    /**
     * `assets/d3_mask.png` as a [WIDTH]×[HEIGHT] alpha mask, built once per process: the asset
     * never changes and is fully opaque (checked 2026-12-06: alpha 255 everywhere), so the native
     * colour filter is exact. Null when the asset is missing. Never recycle the returned bitmap.
     */
    fun bundledAlphaMask(context: Context, scale: (Bitmap) -> Bitmap): Bitmap? {
        bundledAlphaMask?.let { if (!it.isRecycled) return it }
        if (bundledMissing) return null
        synchronized(bundledLock) {
            bundledAlphaMask?.let { if (!it.isRecycled) return it }
            val decoded =
                    try {
                        context.assets.open("d3_mask.png").use { BitmapFactory.decodeStream(it) }
                    } catch (e: Exception) {
                        null
                    }
            if (decoded == null) {
                bundledMissing = true
                return null
            }
            val alpha = luminanceToAlphaOpaque(scale(decoded))
            bundledAlphaMask = alpha
            return alpha
        }
    }

    /** Luminance → alpha for an opaque [mask], drawn natively; see [LUMINANCE_TO_ALPHA_MATRIX]. */
    fun luminanceToAlphaOpaque(mask: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(mask.width, mask.height, Bitmap.Config.ARGB_8888)
        val paint =
                Paint().apply {
                    colorFilter = ColorMatrixColorFilter(ColorMatrix(LUMINANCE_TO_ALPHA_MATRIX))
                }
        Canvas(result).drawBitmap(mask, 0f, 0f, paint)
        return result
    }

    fun logFailure(what: String, e: Throwable) {
        Log.w(TAG, "Global mask $what failed", e)
    }
}

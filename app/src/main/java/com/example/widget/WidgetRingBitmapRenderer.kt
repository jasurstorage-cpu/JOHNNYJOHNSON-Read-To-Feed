package com.example.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.example.ui.theme.AppTheme

/**
 * Lightweight renderer for the 2x2 compact widget circular progress ring.
 * Uses a tiny 160x160 ARGB_8888 bitmap (~100 KB) cached by theme + percentage
 * so repeated widget updates avoid allocations and frame drops on 2-3 GB RAM devices.
 */
object WidgetRingBitmapRenderer {

    const val RING_BITMAP_SIZE_PX = 160

    private const val COLOR_CHARCOAL_TRACK = 0xFF3A332C.toInt()
    private const val COLOR_GOLD = 0xFFC89D54.toInt()
    private const val COLOR_CREAM_TRACK = 0xFFD5CCB9.toInt()
    private const val COLOR_FOREST_PINE = 0xFF355042.toInt()
    private const val COLOR_GOLD_HAIRLINE = 0xAAC89D54.toInt()

    private data class CacheKey(
        val theme: AppTheme,
        val festive: Boolean,
        val progressPercent: Int
    )

    private val cacheLock = Any()
    private var darkCachedKey: CacheKey? = null
    private var darkCachedBitmap: Bitmap? = null
    private var lightCachedKey: CacheKey? = null
    private var lightCachedBitmap: Bitmap? = null

    fun getOrCreateRingBitmap(
        theme: AppTheme,
        progressFraction: Float,
        isFestiveEnabled: Boolean
    ): Bitmap {
        val percent = (progressFraction.coerceIn(0f, 1f) * 100f).toInt().coerceIn(0, 100)
        val key = CacheKey(
            theme = theme,
            festive = isFestiveEnabled,
            progressPercent = percent
        )
        synchronized(cacheLock) {
            if (theme == AppTheme.WARM_CHARCOAL) {
                if (darkCachedKey == key && darkCachedBitmap?.isRecycled == false) {
                    return darkCachedBitmap!!
                }
            } else {
                if (lightCachedKey == key && lightCachedBitmap?.isRecycled == false) {
                    return lightCachedBitmap!!
                }
            }

            val rendered = renderBitmap(
                theme = theme,
                progressFraction = percent / 100f,
                isFestiveEnabled = isFestiveEnabled
            )
            if (theme == AppTheme.WARM_CHARCOAL) {
                darkCachedKey = key
                darkCachedBitmap = rendered
            } else {
                lightCachedKey = key
                lightCachedBitmap = rendered
            }
            return rendered
        }
    }

    internal fun renderBitmap(
        theme: AppTheme,
        progressFraction: Float,
        isFestiveEnabled: Boolean
    ): Bitmap {
        val size = RING_BITMAP_SIZE_PX
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val strokeWidth = 10f
        val inset = strokeWidth / 2f + 6f
        val arcBounds = RectF(inset, inset, size - inset, size - inset)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            color = if (theme.isDark) COLOR_CHARCOAL_TRACK else COLOR_CREAM_TRACK
        }
        canvas.drawOval(arcBounds, trackPaint)

        // Subtle antique gold outer hairline in Crisp Cream (and festive accent)
        if (!theme.isDark || isFestiveEnabled) {
            val hairlineInset = inset - strokeWidth / 2f - 1.5f
            val hairlineBounds = RectF(
                hairlineInset,
                hairlineInset,
                size - hairlineInset,
                size - hairlineInset
            )
            val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                this.strokeWidth = 2f
                color = COLOR_GOLD_HAIRLINE
            }
            canvas.drawOval(hairlineBounds, hairlinePaint)
        }

        val clampedProgress = progressFraction.coerceIn(0f, 1f)
        if (clampedProgress > 0f) {
            val sweepAngle = (360f * clampedProgress).coerceAtLeast(6f)
            val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                this.strokeWidth = strokeWidth
                strokeCap = Paint.Cap.ROUND
                color = if (theme.isDark) COLOR_GOLD else COLOR_FOREST_PINE
            }
            canvas.drawArc(arcBounds, -90f, sweepAngle, false, progressPaint)
        }

        return bitmap
    }
}

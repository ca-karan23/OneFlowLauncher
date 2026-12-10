/*
 * One UI Squircle Icon Engine (superellipse n = 4.2)
 * Integrates Per-App Custom Icons -> Active Icon Pack (APK/ZIP) -> Built-in One UI Icons -> Adaptive Squircle Mask
 */
package com.oneflow.launcher.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.content.ContextCompat
import com.oneflow.launcher.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

class OneUiIconProcessor(
    private val context: Context,
    private val iconPackManager: IconPackManager
) {
    private val iconPx: Int = (58 * context.resources.displayMetrics.density).toInt().coerceAtLeast(116)

    private data class BuiltInIconSpec(
        val drawableRes: Int,
        val startColor: Int,
        val endColor: Int
    )

    fun processIcon(
        packageName: String,
        activityName: String,
        rawDrawable: Drawable,
        activeIconPack: String,
        useSquircle: Boolean,
        useBuiltInSystemIcons: Boolean
    ): Bitmap {
        // 1. Per-app user-selected custom icon always wins
        iconPackManager.loadPerAppCustomIcon(packageName)?.let { customBmp ->
            return if (useSquircle) maskBitmapToSquircle(customBmp) else customBmp
        }

        // 2. Active third-party APK or imported .zip icon pack
        if (activeIconPack != "builtin") {
            iconPackManager.getIconFromActivePack(activeIconPack, packageName, activityName)?.let { packDrawable ->
                val bmp = drawableToBitmap(packDrawable, iconPx)
                return if (useSquircle) maskBitmapToSquircle(bmp) else bmp
            }
        }

        // 3. Built-in modern One UI-inspired vector icons for core apps
        if (useBuiltInSystemIcons && activeIconPack == "builtin") {
            matchBuiltInSpec(packageName)?.let { spec ->
                return renderBuiltInSquircle(spec)
            }
        }

        // 4. Adaptive / legacy icon squircle masking
        return if (useSquircle) {
            renderSquircleFromDrawable(rawDrawable)
        } else {
            drawableToBitmap(rawDrawable, iconPx)
        }
    }

    fun createFolderPreview(icons: List<Bitmap>): Bitmap {
        val output = Bitmap.createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val squirclePath = buildSquirclePath(iconPx.toFloat(), iconPx.toFloat(), 2f)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, 26, 28, 38)
            style = Paint.Style.FILL
        }
        canvas.drawPath(squirclePath, bgPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(75, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = iconPx * 0.024f
        }
        canvas.drawPath(squirclePath, strokePaint)

        val padding = (iconPx * 0.16f).toInt()
        val gap = (iconPx * 0.08f).toInt()
        val cellSize = (iconPx - padding * 2 - gap) / 2
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        icons.take(4).forEachIndexed { index, bmp ->
            val col = index % 2
            val row = index / 2
            val left = padding + col * (cellSize + gap)
            val top = padding + row * (cellSize + gap)
            canvas.drawBitmap(bmp, null, Rect(left, top, left + cellSize, top + cellSize), paint)
        }
        return output
    }

    private fun matchBuiltInSpec(pkg: String): BuiltInIconSpec? {
        val lower = pkg.lowercase()
        return when {
            lower.contains("dialer") || lower.contains("telecom") || lower.endsWith(".phone") ->
                BuiltInIconSpec(R.drawable.ic_oneui_phone, Color.parseColor("#24C674"), Color.parseColor("#11995A"))
            lower.contains("messaging") || lower.contains("mms") || lower.endsWith(".messages") ->
                BuiltInIconSpec(R.drawable.ic_oneui_messages, Color.parseColor("#3574F0"), Color.parseColor("#2354C4"))
            lower.contains("camera") ->
                BuiltInIconSpec(R.drawable.ic_oneui_camera, Color.parseColor("#F0476F"), Color.parseColor("#C9244A"))
            lower.contains("gallery") || lower.contains("photos") ->
                BuiltInIconSpec(R.drawable.ic_oneui_gallery, Color.parseColor("#FF5E7E"), Color.parseColor("#E8345A"))
            lower.contains("settings") ->
                BuiltInIconSpec(R.drawable.ic_oneui_settings, Color.parseColor("#6B7792"), Color.parseColor("#47516B"))
            lower.contains("deskclock") || lower.contains(".clock") ->
                BuiltInIconSpec(R.drawable.ic_oneui_clock, Color.parseColor("#5363EC"), Color.parseColor("#3542B5"))
            lower.contains("chrome") || lower.contains("browser") || lower.contains("sbrowser") ->
                BuiltInIconSpec(R.drawable.ic_oneui_browser, Color.parseColor("#635BFF"), Color.parseColor("#26D0CE"))
            lower.contains("documentsui") || lower.contains("filemanager") || lower.contains("myfiles") ->
                BuiltInIconSpec(R.drawable.ic_oneui_files, Color.parseColor("#F59E0B"), Color.parseColor("#D97706"))
            lower.contains("calculator") ->
                BuiltInIconSpec(R.drawable.ic_oneui_calculator, Color.parseColor("#14B8A6"), Color.parseColor("#0D9488"))
            else -> null
        }
    }

    private fun renderBuiltInSquircle(spec: BuiltInIconSpec): Bitmap {
        val bmp = Bitmap.createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val path = buildSquirclePath(iconPx.toFloat(), iconPx.toFloat(), 1f)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, iconPx.toFloat(), iconPx.toFloat(),
                spec.startColor, spec.endColor, Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(path, bgPaint)

        val glyph = ContextCompat.getDrawable(context, spec.drawableRes)
        if (glyph != null) {
            val inset = (iconPx * 0.16f).toInt()
            glyph.setBounds(inset, inset, iconPx - inset, iconPx - inset)
            glyph.draw(canvas)
        }
        return bmp
    }

    private fun renderSquircleFromDrawable(drawable: Drawable): Bitmap {
        val raw = Bitmap.createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
        val rawCanvas = Canvas(raw)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable is AdaptiveIconDrawable) {
            val overshoot = (iconPx * 0.22f).toInt()
            drawable.background?.let { bg ->
                bg.setBounds(-overshoot, -overshoot, iconPx + overshoot, iconPx + overshoot)
                bg.draw(rawCanvas)
            }
            drawable.foreground?.let { fg ->
                fg.setBounds(-overshoot, -overshoot, iconPx + overshoot, iconPx + overshoot)
                fg.draw(rawCanvas)
            }
        } else {
            val temp = drawableToBitmap(drawable, iconPx)
            val dominantBg = extractEdgeColor(temp)
            rawCanvas.drawColor(dominantBg)
            val pad = (iconPx * 0.10f).toInt()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            rawCanvas.drawBitmap(temp, null, Rect(pad, pad, iconPx - pad, iconPx - pad), paint)
            temp.recycle()
        }
        return maskBitmapToSquircle(raw)
    }

    private fun maskBitmapToSquircle(source: Bitmap): Bitmap {
        val scaled = if (source.width != iconPx || source.height != iconPx) {
            Bitmap.createScaledBitmap(source, iconPx, iconPx, true)
        } else {
            source
        }
        val masked = Bitmap.createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
        val outCanvas = Canvas(masked)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val squirclePath = buildSquirclePath(iconPx.toFloat(), iconPx.toFloat(), 1f)

        outCanvas.drawPath(squirclePath, maskPaint)
        maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        outCanvas.drawBitmap(scaled, 0f, 0f, maskPaint)
        if (scaled !== source) scaled.recycle()
        return masked
    }

    private fun drawableToBitmap(drawable: Drawable, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bmp
    }

    private fun extractEdgeColor(bitmap: Bitmap): Int {
        val samples = listOf(
            bitmap.getPixel(bitmap.width / 2, 4),
            bitmap.getPixel(bitmap.width / 2, bitmap.height - 5),
            bitmap.getPixel(4, bitmap.height / 2),
            bitmap.getPixel(bitmap.width - 5, bitmap.height / 2)
        ).filter { Color.alpha(it) > 200 }

        if (samples.isEmpty()) return Color.parseColor("#222634")
        val avgR = samples.sumOf { Color.red(it) } / samples.size
        val avgG = samples.sumOf { Color.green(it) } / samples.size
        val avgB = samples.sumOf { Color.blue(it) } / samples.size
        return Color.rgb(avgR, avgG, avgB)
    }

    private fun buildSquirclePath(width: Float, height: Float, inset: Float): Path {
        val path = Path()
        val cx = width / 2f
        val cy = height / 2f
        val rx = cx - inset
        val ry = cy - inset
        val n = 4.2
        val exp = 2.0 / n
        val steps = 72

        for (i in 0..steps) {
            val theta = (2.0 * Math.PI * i) / steps
            val cosT = cos(theta)
            val sinT = sin(theta)
            val x = cx + (rx * sign(cosT) * abs(cosT).pow(exp)).toFloat()
            val y = cy + (ry * sign(sinT) * abs(sinT).pow(exp)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }
}

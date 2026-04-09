package com.mentra.core.dashboard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.mentra.core.Bridge
import com.mentra.core.GlassesStore
import com.mentra.core.utils.BitmapJavaUtils
import java.util.zip.CRC32

/**
 * Renders a two-column dashboard into a 576x136 1-bit BMP for the G1 display.
 *
 * Layout (Even-inspired):
 *   LEFT (~50%):  Large time (row 1)
 *                 Date | [weather icon] temp | Battery (row 2)
 *                 Calendar event (row 3)
 *                 Now playing (row 4)
 *   RIGHT (~50%): Widget title + separator
 *                 Widget content (health/stocks/news/notes)
 *   DIVIDER:      Solid vertical line between columns
 */
class DashboardRenderer {

    companion object {
        const val DISPLAY_WIDTH = 576
        const val DISPLAY_HEIGHT = 136

        private const val PAD_H = 8
        private const val BOTTOM_PAD = 2
        private const val DIVIDER_X_RATIO = 0.50f

        private const val TIME_SIZE = 48f
        private const val META_SIZE = 17f
        private const val INFO_SIZE = 16f
        private const val WIDGET_TITLE_SIZE = 17f
        private const val WIDGET_BODY_SIZE = 16f

        private val FONT_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        private val FONT_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD)
        private val FONT_REGULAR = Typeface.create("sans-serif", Typeface.NORMAL)

        @Volatile
        private var lastLoggedPad: Pair<Int, Int>? = null

        /**
         * Height (0-8) → top padding in BMP.
         * Formula: (30 - height*3), clamped [4, 30].
         * Default height=5 → 15px pad → 119px usable.
         * height=8 → 6px pad (very high). height=0 → 30px pad (low).
         */
        fun getTopPad(): Int {
            val height = (GlassesStore.get("core", "dashboard_height") as? Number)?.toInt() ?: 5
            val pad = (30 - (height * 3)).coerceIn(4, 30)
            val snap = height to pad
            if (snap != lastLoggedPad) {
                lastLoggedPad = snap
                Bridge.log("DashboardRenderer.getTopPad: height=$height -> pad=$pad")
            }
            return pad
        }

        /**
         * Depth (1-9) → scale factor. INVERTED to match G1 firmware:
         * depth=1 (close) → 0.72 (smaller), depth=5 → 0.87, depth=9 (far) → 1.0 (full).
         */
        fun getDepthScale(): Float {
            val depth = (GlassesStore.get("core", "dashboard_depth") as? Number)?.toInt() ?: 5
            return (0.72f + (depth - 1) * 0.035f).coerceIn(0.72f, 1.0f)
        }
    }

    fun render(data: DashboardData): ByteArray? {
        return try {
            val pad = getTopPad()
            val scale = getDepthScale()
            var bitmap = renderToBitmap(data)

            if (scale < 0.99f) {
                bitmap = applyDepthScale(bitmap, scale)
            }

            val bytes = BitmapJavaUtils.convertBitmapTo1BitBmpBytes(bitmap, false)
            Bridge.log(
                "DashboardRenderer.render: pad=$pad scale=${"%.2f".format(scale)} crc=${CRC32().apply { update(bytes) }.value}"
            )
            bytes
        } catch (e: Exception) {
            Bridge.log("DashboardRenderer: Error: ${e.message}")
            null
        }
    }

    private fun applyDepthScale(source: Bitmap, scale: Float): Bitmap {
        val output = Bitmap.createBitmap(DISPLAY_WIDTH, DISPLAY_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)

        val scaledW = (DISPLAY_WIDTH * scale).toInt()
        val scaledH = (DISPLAY_HEIGHT * scale).toInt()
        val offsetX = (DISPLAY_WIDTH - scaledW) / 2
        val offsetY = ((DISPLAY_HEIGHT - scaledH) * 0.35f).toInt()

        val srcRect = Rect(0, 0, source.width, source.height)
        val dstRect = Rect(offsetX, offsetY, offsetX + scaledW, offsetY + scaledH)
        canvas.drawBitmap(source, srcRect, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))

        return output
    }

    private fun renderToBitmap(data: DashboardData): Bitmap {
        val bitmap = Bitmap.createBitmap(DISPLAY_WIDTH, DISPLAY_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val dividerX = (DISPLAY_WIDTH * DIVIDER_X_RATIO).toInt()

        drawDivider(canvas, dividerX)
        drawLeftColumn(canvas, data, dividerX)
        drawRightColumn(canvas, data, dividerX)

        return bitmap
    }

    private fun drawDivider(canvas: Canvas, x: Int) {
        val paint = Paint().apply {
            color = Color.BLACK
            strokeWidth = 2f
        }
        val top = getTopPad().toFloat() + 4f
        val bottom = (DISPLAY_HEIGHT - BOTTOM_PAD - 4).toFloat()
        canvas.drawLine(x.toFloat(), top, x.toFloat(), bottom, paint)
    }

    private fun drawLeftColumn(canvas: Canvas, data: DashboardData, dividerX: Int) {
        val colWidth = dividerX - PAD_H * 2
        var y = getTopPad().toFloat()

        // Row 1: Large time
        val timePaint = createPaint(TIME_SIZE, FONT_BOLD)
        canvas.drawText(data.time, PAD_H.toFloat(), y + TIME_SIZE, timePaint)
        y += TIME_SIZE + 1f

        // Row 2: Date | weather icon+temp | battery
        val metaPaint = createPaint(META_SIZE, FONT_REGULAR)
        var metaX = PAD_H.toFloat()

        canvas.drawText(data.date, metaX, y + META_SIZE, metaPaint)
        metaX += metaPaint.measureText(data.date) + 8f

        if (data.weatherCode >= 0 && data.weatherTemp != null) {
            val iconSize = 14f
            drawWeatherIcon(canvas, metaX, y + 2f, iconSize, data.weatherCode)
            metaX += iconSize + 3f
            canvas.drawText(data.weatherTemp, metaX, y + META_SIZE, metaPaint)
            metaX += metaPaint.measureText(data.weatherTemp) + 8f
        }

        if (data.batteryPercent >= 0) {
            canvas.drawText("${data.batteryPercent}%", metaX, y + META_SIZE, metaPaint)
        }

        y += META_SIZE + 3f

        // Row 3: Calendar event (reduce to 1 line if now playing also present)
        if (data.nextEvent != null) {
            val eventPaint = createTextPaint(INFO_SIZE, FONT_REGULAR)
            val maxEventLines = if (data.nowPlaying != null) 1 else 2
            val layout = buildStaticLayout(data.nextEvent, eventPaint, colWidth, maxEventLines)
            canvas.save()
            canvas.translate(PAD_H.toFloat(), y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 2f
        }

        // Row 4: Now playing
        if (data.nowPlaying != null && y + INFO_SIZE < DISPLAY_HEIGHT - BOTTOM_PAD) {
            val musicPaint = createTextPaint(INFO_SIZE, FONT_REGULAR)
            val layout = buildStaticLayout("\u266A ${data.nowPlaying}", musicPaint, colWidth, 1)
            canvas.save()
            canvas.translate(PAD_H.toFloat(), y)
            layout.draw(canvas)
            canvas.restore()
        }
    }

    private fun drawRightColumn(canvas: Canvas, data: DashboardData, dividerX: Int) {
        val startX = dividerX + PAD_H + 2
        val colWidth = DISPLAY_WIDTH - startX - PAD_H
        var y = getTopPad().toFloat()

        val widget = data.activeWidget ?: return

        val titlePaint = createPaint(WIDGET_TITLE_SIZE, FONT_BOLD)
        canvas.drawText(widget.title, startX.toFloat(), y + WIDGET_TITLE_SIZE, titlePaint)
        y += WIDGET_TITLE_SIZE + 3f

        // Separator line under title
        val sepPaint = Paint().apply { color = Color.BLACK; strokeWidth = 1f }
        canvas.drawLine(startX.toFloat(), y, (DISPLAY_WIDTH - PAD_H).toFloat(), y, sepPaint)
        y += 4f

        val bodyPaint = createTextPaint(WIDGET_BODY_SIZE, FONT_REGULAR)
        for (line in widget.lines) {
            if (y + WIDGET_BODY_SIZE > DISPLAY_HEIGHT - BOTTOM_PAD) break

            // Draw stock arrows as Canvas triangles (^ and v markers)
            if (widget.type == WidgetType.STOCKS && (line.contains("^") || line.contains("v"))) {
                drawStockLine(canvas, line, startX.toFloat(), y, bodyPaint)
                y += WIDGET_BODY_SIZE + 2f
            } else {
                val layout = buildStaticLayout(line, bodyPaint, colWidth, 2)
                canvas.save()
                canvas.translate(startX.toFloat(), y)
                layout.draw(canvas)
                canvas.restore()
                y += layout.height + 2f
            }
        }
    }

    private fun drawStockLine(canvas: Canvas, line: String, x: Float, y: Float, paint: TextPaint) {
        val isUp = line.contains("^")
        val cleaned = line.replace("^", "").replace("v", "")
        canvas.drawText(cleaned, x, y + WIDGET_BODY_SIZE, paint)

        // Draw triangle arrow after the price
        val parts = line.split(" ")
        val preParts = parts.takeWhile { !it.contains("^") && !it.contains("v") }
        val preText = preParts.joinToString(" ") + " "
        val arrowX = x + paint.measureText(preText)
        val arrowY = y + WIDGET_BODY_SIZE - 4f
        val arrowSize = 5f

        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = if (isUp) Paint.Style.FILL else Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        val path = Path()
        if (isUp) {
            path.moveTo(arrowX, arrowY - arrowSize)
            path.lineTo(arrowX - arrowSize, arrowY + arrowSize)
            path.lineTo(arrowX + arrowSize, arrowY + arrowSize)
        } else {
            path.moveTo(arrowX, arrowY + arrowSize)
            path.lineTo(arrowX - arrowSize, arrowY - arrowSize)
            path.lineTo(arrowX + arrowSize, arrowY - arrowSize)
        }
        path.close()
        canvas.drawPath(path, arrowPaint)
    }

    /**
     * Draws a simple weather icon using Canvas primitives.
     * Works perfectly in 1-bit monochrome.
     */
    private fun drawWeatherIcon(canvas: Canvas, x: Float, y: Float, size: Float, weatherCode: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        val cx = x + size / 2
        val cy = y + size / 2

        when {
            // Clear sky (WMO 0)
            weatherCode == 0 -> {
                p.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, size * 0.25f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.5f
                for (i in 0 until 8) {
                    val angle = Math.toRadians((i * 45).toDouble())
                    val r1 = size * 0.35f
                    val r2 = size * 0.48f
                    canvas.drawLine(
                        cx + (r1 * Math.cos(angle)).toFloat(),
                        cy + (r1 * Math.sin(angle)).toFloat(),
                        cx + (r2 * Math.cos(angle)).toFloat(),
                        cy + (r2 * Math.sin(angle)).toFloat(), p
                    )
                }
            }
            // Partly cloudy (1, 2)
            weatherCode in 1..2 -> {
                p.style = Paint.Style.FILL
                canvas.drawCircle(cx - 2, cy - 3, 2.5f, p)
                drawCloudShape(canvas, x + 1, cy - 1, size * 0.8f, p)
            }
            // Overcast (3)
            weatherCode == 3 -> {
                drawCloudShape(canvas, x, cy - 3, size * 0.9f, p)
            }
            // Fog (45, 48)
            weatherCode in 45..48 -> {
                p.strokeWidth = 1.5f
                p.style = Paint.Style.STROKE
                for (i in 0..2) {
                    val ly = cy - 3 + i * 4f
                    canvas.drawLine(x + 1, ly, x + size - 1, ly, p)
                }
            }
            // Rain (51-65, 80-82)
            weatherCode in 51..65 || weatherCode in 80..82 -> {
                p.style = Paint.Style.FILL
                drawCloudShape(canvas, x, cy - 4, size * 0.8f, p)
                p.strokeWidth = 1.2f
                p.style = Paint.Style.STROKE
                for (i in 0..2) {
                    val lx = x + 3 + i * 4f
                    canvas.drawLine(lx, cy + 3, lx - 1, cy + size * 0.45f, p)
                }
            }
            // Snow (71-77, 85-86)
            weatherCode in 66..77 || weatherCode in 85..86 -> {
                p.style = Paint.Style.FILL
                drawCloudShape(canvas, x, cy - 4, size * 0.8f, p)
                p.strokeWidth = 1.5f
                for (i in 0..2) {
                    val sx = x + 3 + i * 4f
                    canvas.drawPoint(sx, cy + 4, p)
                }
            }
            // Storm (95-99)
            weatherCode in 95..99 -> {
                p.style = Paint.Style.FILL
                drawCloudShape(canvas, x, cy - 4, size * 0.8f, p)
                val path = Path()
                path.moveTo(cx, cy + 1)
                path.lineTo(cx - 2, cy + 5)
                path.lineTo(cx + 1, cy + 5)
                path.lineTo(cx - 1, cy + 9)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.5f
                canvas.drawPath(path, p)
            }
            // Default: cloud
            else -> {
                drawCloudShape(canvas, x, cy - 2, size * 0.8f, p)
            }
        }
    }

    private fun drawCloudShape(canvas: Canvas, x: Float, y: Float, w: Float, paint: Paint) {
        val saved = paint.style
        paint.style = Paint.Style.FILL
        val h = w * 0.5f
        canvas.drawRoundRect(RectF(x, y, x + w, y + h), h * 0.4f, h * 0.4f, paint)
        canvas.drawCircle(x + w * 0.3f, y, h * 0.35f, paint)
        canvas.drawCircle(x + w * 0.6f, y - h * 0.1f, h * 0.3f, paint)
        paint.style = saved
    }

    private fun createPaint(size: Float, face: Typeface): Paint {
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = size
            typeface = face
        }
    }

    private fun createTextPaint(size: Float, face: Typeface): TextPaint {
        return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = size
            typeface = face
        }
    }

    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int, maxLines: Int = 5): StaticLayout {
        val ellipsized = TextUtils.ellipsize(text, paint, (width * maxLines).toFloat(), TextUtils.TruncateAt.END)
        return StaticLayout.Builder
            .obtain(ellipsized, 0, ellipsized.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.0f)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .build()
    }
}

data class DashboardData(
    val time: String = "",
    val date: String = "",
    val batteryPercent: Int = 0,
    val weatherCode: Int = -1,
    val weatherTemp: String? = null,
    val nextEvent: String? = null,
    val nowPlaying: String? = null,
    val activeWidget: WidgetData? = null
)

data class WidgetData(
    val type: WidgetType,
    val title: String,
    val lines: List<String>
)

enum class WidgetType {
    STOCKS,
    NEWS,
    NOTES,
    HEALTH
}

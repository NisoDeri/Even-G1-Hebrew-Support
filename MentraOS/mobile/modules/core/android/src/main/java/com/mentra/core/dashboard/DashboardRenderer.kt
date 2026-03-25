package com.mentra.core.dashboard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.mentra.core.Bridge
import com.mentra.core.utils.BitmapJavaUtils

/**
 * Renders a two-column dashboard into a 576x136 1-bit BMP for the G1 display.
 *
 * Layout:
 *   LEFT COLUMN (~55%): time, date, battery, calendar event, now playing
 *   RIGHT COLUMN (~45%): configurable widget (stocks, weather, news, notes)
 *   Vertical divider separating the two columns
 */
class DashboardRenderer {

    companion object {
        const val DISPLAY_WIDTH = 576
        const val DISPLAY_HEIGHT = 136

        private const val PADDING_H = 8
        private const val PADDING_V = 6
        private const val DIVIDER_X_RATIO = 0.55f
        private const val TIME_FONT_SIZE = 28f
        private const val DATE_FONT_SIZE = 14f
        private const val INFO_FONT_SIZE = 15f
        private const val WIDGET_TITLE_FONT_SIZE = 13f
        private const val WIDGET_BODY_FONT_SIZE = 14f
        private const val LINE_SPACING = 1.1f
    }

    fun render(data: DashboardData): ByteArray? {
        return try {
            val bitmap = renderToBitmap(data)
            BitmapJavaUtils.convertBitmapTo1BitBmpBytes(bitmap, false)
        } catch (e: Exception) {
            Bridge.log("DashboardRenderer: Error: ${e.message}")
            null
        }
    }

    private fun renderToBitmap(data: DashboardData): Bitmap {
        val bitmap = Bitmap.createBitmap(DISPLAY_WIDTH, DISPLAY_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)

        val dividerX = (DISPLAY_WIDTH * DIVIDER_X_RATIO).toInt()

        drawDivider(canvas, dividerX)
        drawLeftColumn(canvas, data, dividerX)
        drawRightColumn(canvas, data, dividerX)

        return bitmap
    }

    private fun drawDivider(canvas: Canvas, x: Int) {
        val paint = Paint().apply {
            color = Color.DKGRAY
            strokeWidth = 1f
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        }
        canvas.drawLine(x.toFloat(), PADDING_V.toFloat(), x.toFloat(), (DISPLAY_HEIGHT - PADDING_V).toFloat(), paint)
    }

    private fun drawLeftColumn(canvas: Canvas, data: DashboardData, dividerX: Int) {
        val colWidth = dividerX - PADDING_H * 2
        var y = PADDING_V.toFloat()

        // Row 1: Time (large) + Date
        val timePaint = createPaint(TIME_FONT_SIZE, bold = true)
        canvas.drawText(data.time, PADDING_H.toFloat(), y + TIME_FONT_SIZE, timePaint)

        val datePaint = createPaint(DATE_FONT_SIZE, bold = false)
        datePaint.color = Color.LTGRAY
        val dateX = PADDING_H + timePaint.measureText(data.time) + 12f
        canvas.drawText(data.date, dateX, y + TIME_FONT_SIZE, datePaint)
        y += TIME_FONT_SIZE + 6f

        // Row 2: Battery
        val infoPaint = createPaint(INFO_FONT_SIZE, bold = false)
        val batteryText = "\u26A1 ${data.batteryPercent}%"
        canvas.drawText(batteryText, PADDING_H.toFloat(), y + INFO_FONT_SIZE, infoPaint)
        y += INFO_FONT_SIZE + 4f

        // Row 3: Next calendar event (with Hebrew support via StaticLayout)
        if (data.nextEvent != null) {
            val eventPaint = createTextPaint(INFO_FONT_SIZE, bold = false)
            val eventText = "\uD83D\uDCC5 ${data.nextEvent}"
            val layout = buildStaticLayout(eventText, eventPaint, colWidth, 1)
            canvas.save()
            canvas.translate(PADDING_H.toFloat(), y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 2f
        }

        // Row 4: Now playing
        if (data.nowPlaying != null) {
            val musicPaint = createTextPaint(INFO_FONT_SIZE, bold = false)
            musicPaint.color = Color.LTGRAY
            val musicText = "\u266A ${data.nowPlaying}"
            val layout = buildStaticLayout(musicText, musicPaint, colWidth, 1)
            canvas.save()
            canvas.translate(PADDING_H.toFloat(), y)
            layout.draw(canvas)
            canvas.restore()
        }
    }

    private fun drawRightColumn(canvas: Canvas, data: DashboardData, dividerX: Int) {
        val startX = dividerX + PADDING_H
        val colWidth = DISPLAY_WIDTH - startX - PADDING_H
        var y = PADDING_V.toFloat()

        val widget = data.activeWidget ?: return

        // Widget title
        val titlePaint = createPaint(WIDGET_TITLE_FONT_SIZE, bold = true)
        titlePaint.color = Color.LTGRAY
        canvas.drawText(widget.title, startX.toFloat(), y + WIDGET_TITLE_FONT_SIZE, titlePaint)
        y += WIDGET_TITLE_FONT_SIZE + 4f

        // Widget content lines (supports Hebrew via StaticLayout)
        val bodyPaint = createTextPaint(WIDGET_BODY_FONT_SIZE, bold = false)
        for (line in widget.lines) {
            if (y + WIDGET_BODY_FONT_SIZE > DISPLAY_HEIGHT - PADDING_V) break
            val layout = buildStaticLayout(line, bodyPaint, colWidth, 1)
            canvas.save()
            canvas.translate(startX.toFloat(), y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 2f
        }
    }

    private fun createPaint(size: Float, bold: Boolean): Paint {
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun createTextPaint(size: Float, bold: Boolean): TextPaint {
        return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int, maxLines: Int = 5): StaticLayout {
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, LINE_SPACING)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .build()
    }
}

/** Data model aggregating all dashboard content */
data class DashboardData(
    val time: String = "",
    val date: String = "",
    val batteryPercent: Int = 0,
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
    WEATHER,
    NEWS,
    NOTES
}

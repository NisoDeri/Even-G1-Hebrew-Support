package com.mentra.core.hebrew

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.mentra.core.Bridge
import com.mentra.core.utils.BitmapJavaUtils

/**
 * Renders Hebrew (and mixed) text into a 576×136 1-bit BMP suitable for the G1 display.
 *
 * The G1 display is 576×136 monochrome. Text is rendered white-on-black using Android's
 * Canvas with full BiDi/RTL support (handled automatically by StaticLayout).
 * The resulting Bitmap is converted to a 1-bit BMP via BitmapJavaUtils.
 */
class HebrewTextRenderer {

    companion object {
        const val DISPLAY_WIDTH = 576
        const val DISPLAY_HEIGHT = 136

        private const val PADDING_H = 12
        private const val PADDING_V = 8
        private const val TITLE_FONT_SIZE = 22f
        private const val BODY_FONT_SIZE = 20f
        private const val APP_FONT_SIZE = 14f
        private const val LINE_SPACING_MULT = 1.15f

        private val hebrewRange = '\u0590'..'\u05FF'
        private val hebrewExtARange = '\uFB1D'..'\uFB4F'

        @JvmStatic
        fun containsHebrew(text: String): Boolean {
            return text.any { it in hebrewRange || it in hebrewExtARange }
        }

        @JvmStatic
        fun renderText(text: String): ByteArray? {
            return HebrewTextRenderer().renderPlainText(text)
        }
    }

    /**
     * Renders a notification into a 1-bit BMP byte array ready for the G1.
     *
     * @param appName  Source app label (e.g. "WhatsApp")
     * @param title    Notification title / sender name
     * @param body     Message body
     * @param pageIndex  Which page to render (0-based) when text overflows one screen
     * @param totalPages Total number of pages (set after first render)
     * @return 1-bit BMP byte array, or null on error
     */
    fun renderNotification(
        appName: String,
        title: String,
        body: String,
        pageIndex: Int = 0,
        totalPages: Int = 1
    ): ByteArray? {
        return try {
            val bitmap = renderToBitmap(appName, title, body, pageIndex, totalPages)
            BitmapJavaUtils.convertBitmapTo1BitBmpBytes(bitmap, false)
        } catch (e: Exception) {
            Bridge.log("HebrewRenderer: Error rendering notification: ${e.message}")
            null
        }
    }

    /**
     * Calculates how many pages a notification body needs at the current font size.
     */
    fun calculatePageCount(title: String, body: String): Int {
        val textWidth = DISPLAY_WIDTH - 2 * PADDING_H
        val availableHeight = DISPLAY_HEIGHT - 2 * PADDING_V - APP_FONT_SIZE.toInt() - 4

        val titlePaint = createTextPaint(TITLE_FONT_SIZE, bold = true)
        val titleLayout = buildStaticLayout(title, titlePaint, textWidth)
        val titleHeight = titleLayout.height + 4

        val bodyAvailable = availableHeight - titleHeight
        if (bodyAvailable <= 0) return 1

        val bodyPaint = createTextPaint(BODY_FONT_SIZE, bold = false)
        val fullBodyLayout = buildStaticLayout(body, bodyPaint, textWidth)
        val fullBodyHeight = fullBodyLayout.height

        return if (fullBodyHeight <= bodyAvailable) 1
        else ((fullBodyHeight + bodyAvailable - 1) / bodyAvailable)
    }

    /**
     * Enhanced notification renderer matching Even app style.
     * Adds notification count badge, separator line, and cleaner layout.
     */
    fun renderNotificationV2(
        appName: String,
        title: String,
        body: String,
        pageIndex: Int = 0,
        totalPages: Int = 1,
        unreadCount: Int = 0
    ): ByteArray? {
        return try {
            val bitmap = Bitmap.createBitmap(DISPLAY_WIDTH, DISPLAY_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.BLACK)

            val textWidth = DISPLAY_WIDTH - 2 * PADDING_H
            var yOffset = PADDING_V.toFloat()

            // Header row: bell icon + app name on left, count badge on right
            val headerPaint = createTextPaint(APP_FONT_SIZE, bold = true)
            headerPaint.color = Color.LTGRAY
            val bellChar = "\uD83D\uDD14"
            val headerText = "$bellChar $appName"
            canvas.drawText(headerText, PADDING_H.toFloat(), yOffset + APP_FONT_SIZE, headerPaint)

            if (unreadCount > 0) {
                val badgePaint = createTextPaint(APP_FONT_SIZE, bold = true)
                val badgeText = "\uD83D\uDD14 $unreadCount"
                val badgeWidth = badgePaint.measureText(badgeText)
                canvas.drawText(badgeText, (DISPLAY_WIDTH - PADDING_H - badgeWidth), yOffset + APP_FONT_SIZE, badgePaint)
            }

            if (totalPages > 1) {
                val pagePaint = createTextPaint(APP_FONT_SIZE - 2, bold = false)
                pagePaint.color = Color.GRAY
                val pageText = "${pageIndex + 1}/$totalPages"
                val pageWidth = pagePaint.measureText(pageText)
                val pageX = if (unreadCount > 0) DISPLAY_WIDTH - PADDING_H - 60f - pageWidth else DISPLAY_WIDTH - PADDING_H - pageWidth
                canvas.drawText(pageText, pageX, yOffset + APP_FONT_SIZE, pagePaint)
            }

            yOffset += APP_FONT_SIZE + 4f

            // Separator line
            val linePaint = Paint().apply { color = Color.DKGRAY; strokeWidth = 1f }
            canvas.drawLine(PADDING_H.toFloat(), yOffset, (DISPLAY_WIDTH - PADDING_H).toFloat(), yOffset, linePaint)
            yOffset += 4f

            // Title (bold, sender/conversation name)
            if (title.isNotBlank()) {
                val titlePaint = createTextPaint(TITLE_FONT_SIZE, bold = true)
                val titleLayout = buildStaticLayout(title, titlePaint, textWidth)
                val maxTitleLines = 1
                val titleLinesToDraw = minOf(titleLayout.lineCount, maxTitleLines)
                canvas.save()
                canvas.translate(PADDING_H.toFloat(), yOffset)
                canvas.clipRect(0f, 0f, textWidth.toFloat(), titleLayout.getLineBottom(titleLinesToDraw - 1).toFloat())
                titleLayout.draw(canvas)
                canvas.restore()
                yOffset += titleLayout.getLineBottom(titleLinesToDraw - 1) + 3
            }

            // Body (paged)
            val bodyPaint = createTextPaint(BODY_FONT_SIZE, bold = false)
            val fullBodyLayout = buildStaticLayout(body, bodyPaint, textWidth)
            val bodyAvailableHeight = (DISPLAY_HEIGHT - PADDING_V - yOffset).toInt()

            if (bodyAvailableHeight > 0) {
                val linesPerPage = calculateLinesForHeight(fullBodyLayout, bodyAvailableHeight)
                val startLine = pageIndex * linesPerPage
                val endLine = minOf(startLine + linesPerPage, fullBodyLayout.lineCount)

                if (startLine < fullBodyLayout.lineCount) {
                    val topPixel = fullBodyLayout.getLineTop(startLine)
                    canvas.save()
                    canvas.translate(PADDING_H.toFloat(), yOffset - topPixel)
                    canvas.clipRect(
                        0f,
                        topPixel.toFloat(),
                        textWidth.toFloat(),
                        fullBodyLayout.getLineBottom(endLine - 1).toFloat()
                    )
                    fullBodyLayout.draw(canvas)
                    canvas.restore()
                }
            }

            BitmapJavaUtils.convertBitmapTo1BitBmpBytes(bitmap, false)
        } catch (e: Exception) {
            Bridge.log("HebrewRenderer: Error rendering V2 notification: ${e.message}")
            null
        }
    }

    /**
     * Renders plain text (no app/title structure) into a BMP. Useful for dashboard,
     * navigation, transcription, or any arbitrary Hebrew text display.
     */
    fun renderPlainText(text: String, fontSize: Float = BODY_FONT_SIZE): ByteArray? {
        return try {
            val bitmap = Bitmap.createBitmap(DISPLAY_WIDTH, DISPLAY_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.BLACK)

            val paint = createTextPaint(fontSize, bold = false)
            val textWidth = DISPLAY_WIDTH - 2 * PADDING_H
            val layout = buildStaticLayout(text, paint, textWidth)

            canvas.save()
            canvas.translate(PADDING_H.toFloat(), PADDING_V.toFloat())
            layout.draw(canvas)
            canvas.restore()

            BitmapJavaUtils.convertBitmapTo1BitBmpBytes(bitmap, false)
        } catch (e: Exception) {
            Bridge.log("HebrewRenderer: Error rendering plain text: ${e.message}")
            null
        }
    }

    private fun renderToBitmap(
        appName: String,
        title: String,
        body: String,
        pageIndex: Int,
        totalPages: Int
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(DISPLAY_WIDTH, DISPLAY_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)

        val textWidth = DISPLAY_WIDTH - 2 * PADDING_H
        var yOffset = PADDING_V.toFloat()

        // App name + page indicator (small, top line)
        val appPaint = createTextPaint(APP_FONT_SIZE, bold = false)
        appPaint.color = Color.LTGRAY
        val appText = if (totalPages > 1) "$appName  (${pageIndex + 1}/$totalPages)" else appName
        canvas.drawText(appText, PADDING_H.toFloat(), yOffset + APP_FONT_SIZE, appPaint)
        yOffset += APP_FONT_SIZE + 4

        // Title (bold)
        val titlePaint = createTextPaint(TITLE_FONT_SIZE, bold = true)
        val titleLayout = buildStaticLayout(title, titlePaint, textWidth)
        val maxTitleLines = 2
        val titleLinesToDraw = minOf(titleLayout.lineCount, maxTitleLines)
        canvas.save()
        canvas.translate(PADDING_H.toFloat(), yOffset)
        canvas.clipRect(0f, 0f, textWidth.toFloat(), titleLayout.getLineBottom(titleLinesToDraw - 1).toFloat())
        titleLayout.draw(canvas)
        canvas.restore()
        yOffset += titleLayout.getLineBottom(titleLinesToDraw - 1) + 4

        // Body (paged)
        val bodyPaint = createTextPaint(BODY_FONT_SIZE, bold = false)
        val fullBodyLayout = buildStaticLayout(body, bodyPaint, textWidth)
        val bodyAvailableHeight = (DISPLAY_HEIGHT - PADDING_V - yOffset).toInt()

        if (bodyAvailableHeight > 0) {
            // Find which lines belong to this page
            val linesPerPage = calculateLinesForHeight(fullBodyLayout, bodyAvailableHeight)
            val startLine = pageIndex * linesPerPage
            val endLine = minOf(startLine + linesPerPage, fullBodyLayout.lineCount)

            if (startLine < fullBodyLayout.lineCount) {
                val topPixel = fullBodyLayout.getLineTop(startLine)
                canvas.save()
                canvas.translate(PADDING_H.toFloat(), yOffset - topPixel)
                canvas.clipRect(
                    0f,
                    topPixel.toFloat(),
                    textWidth.toFloat(),
                    fullBodyLayout.getLineBottom(endLine - 1).toFloat()
                )
                fullBodyLayout.draw(canvas)
                canvas.restore()
            }
        }

        return bitmap
    }

    private fun calculateLinesForHeight(layout: StaticLayout, availableHeight: Int): Int {
        for (i in 0 until layout.lineCount) {
            if (layout.getLineBottom(i) > availableHeight) {
                return maxOf(1, i)
            }
        }
        return layout.lineCount
    }

    private fun createTextPaint(size: Float, bold: Boolean): TextPaint {
        return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        // StaticLayout handles BiDi automatically — Hebrew text will be RTL,
        // Latin text will be LTR, and mixed content will be handled correctly.
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, LINE_SPACING_MULT)
            .setIncludePad(false)
            .build()
    }
}

package com.mentra.core.hebrew

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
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

        private const val PADDING_H = 8
        private const val TITLE_FONT_SIZE = 22f

    fun getVerticalPad(): Int {
                val height = (com.mentra.core.GlassesStore.get("core", "dashboard_height") as? Number)?.toInt() ?: 5
                return (30 - (height * 3)).coerceIn(4, 30)
            }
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

        // Medium weight survives 1-bit thresholding better than Regular (review section 7).
        private val FACE_REGULAR: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        private val FACE_BOLD: Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)

        /**
         * Paint for 1-bit output: no anti-aliasing, no subpixel positioning, pure black.
         * Anti-aliased grey edges were thresholded at 128 afterwards, which broke thin
         * strokes of letters like ו / י / ׳.
         */
        @JvmStatic
        fun crispTextPaint(size: Float, bold: Boolean): TextPaint {
            return TextPaint().apply {
                isAntiAlias = false
                isSubpixelText = false
                isLinearText = false
                color = Color.BLACK
                textSize = size
                typeface = if (bold) FACE_BOLD else FACE_REGULAR
            }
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
        val availableHeight = DISPLAY_HEIGHT - 2 * getVerticalPad() - APP_FONT_SIZE.toInt() - 4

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
        unreadCount: Int = 0,
        packageName: String = ""
    ): ByteArray? {
        return try {
            val bitmap = Bitmap.createBitmap(DISPLAY_WIDTH, DISPLAY_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)

            val textWidth = DISPLAY_WIDTH - 2 * PADDING_H
            var yOffset = getVerticalPad().toFloat()

            // App icon (drawn as Canvas shapes for 1-bit compatibility)
            val iconSize = APP_FONT_SIZE + 2f
            if (packageName.isNotBlank()) {
                drawAppIcon(canvas, packageName, PADDING_H.toFloat(), yOffset, iconSize)
            }

            // Header row: app name on left (offset by icon), count badge on right
            val headerPaint = createTextPaint(APP_FONT_SIZE, bold = true)
            val appNameX = if (packageName.isNotBlank()) PADDING_H + iconSize + 4f else PADDING_H.toFloat()
            drawSingleLine(canvas, appName, headerPaint, appNameX, yOffset, (DISPLAY_WIDTH / 2).toFloat())

            if (unreadCount > 0) {
                val badgePaint = createTextPaint(APP_FONT_SIZE, bold = true)
                val badgeText = "($unreadCount)"
                val badgeWidth = badgePaint.measureText(badgeText)
                canvas.drawText(badgeText, (DISPLAY_WIDTH - PADDING_H - badgeWidth), yOffset + APP_FONT_SIZE, badgePaint)
            }

            if (totalPages > 1) {
                val pagePaint = createTextPaint(APP_FONT_SIZE - 2, bold = false)
                val pageText = "${pageIndex + 1}/$totalPages"
                val pageWidth = pagePaint.measureText(pageText)
                val pageX = if (unreadCount > 0) DISPLAY_WIDTH - PADDING_H - 60f - pageWidth else DISPLAY_WIDTH - PADDING_H - pageWidth
                canvas.drawText(pageText, pageX, yOffset + APP_FONT_SIZE, pagePaint)
            }

            yOffset += APP_FONT_SIZE + 4f

            // Separator line
            val linePaint = Paint().apply { color = Color.BLACK; strokeWidth = 1f; isAntiAlias = false }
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
            val bodyAvailableHeight = (DISPLAY_HEIGHT - getVerticalPad() - yOffset).toInt()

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
            canvas.drawColor(Color.WHITE)

            val paint = createTextPaint(fontSize, bold = false)
            paint.color = Color.BLACK
            val textWidth = DISPLAY_WIDTH - 2 * PADDING_H
            val layout = buildStaticLayout(text, paint, textWidth)

            canvas.save()
            canvas.translate(PADDING_H.toFloat(), getVerticalPad().toFloat())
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
        canvas.drawColor(Color.WHITE)

        val textWidth = DISPLAY_WIDTH - 2 * PADDING_H
        var yOffset = getVerticalPad().toFloat()

        // App name + page indicator (small, top line)
        val appPaint = createTextPaint(APP_FONT_SIZE, bold = false)
        val appText = if (totalPages > 1) "$appName  (${pageIndex + 1}/$totalPages)" else appName
        drawSingleLine(canvas, appText, appPaint, PADDING_H.toFloat(), yOffset, (DISPLAY_WIDTH - 2 * PADDING_H).toFloat())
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
        val bodyAvailableHeight = (DISPLAY_HEIGHT - getVerticalPad() - yOffset).toInt()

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

    /**
     * Draws a small monochrome app icon next to the app name in notification header.
     * Icons are drawn as simple Canvas shapes (no bitmaps) for 1-bit display compatibility.
     */
    private fun drawAppIcon(canvas: Canvas, packageName: String, x: Float, y: Float, size: Float) {
        val p = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            isAntiAlias = false
        }

        val lowerPkg = packageName.lowercase()
        when {
            "whatsapp" in lowerPkg -> {
                // Phone handset / speech bubble
                canvas.drawRoundRect(x + 2, y + 2, x + size - 2, y + size - 2, 4f, 4f, p)
                p.style = Paint.Style.FILL
                canvas.drawCircle(x + size * 0.45f, y + size * 0.5f, 2f, p)
            }
            "instagram" in lowerPkg -> {
                // Camera square with circle lens
                canvas.drawRoundRect(x + 1, y + 1, x + size - 1, y + size - 1, 3f, 3f, p)
                canvas.drawCircle(x + size / 2, y + size / 2, size * 0.25f, p)
                p.style = Paint.Style.FILL
                canvas.drawCircle(x + size - 4, y + 4, 1.5f, p)
            }
            "telegram" in lowerPkg -> {
                // Paper plane
                val path = android.graphics.Path()
                path.moveTo(x + 1, y + size / 2)
                path.lineTo(x + size - 1, y + 2)
                path.lineTo(x + size * 0.6f, y + size - 2)
                path.close()
                canvas.drawPath(path, p)
            }
            "facebook" in lowerPkg || "messenger" in lowerPkg -> {
                // f in a rounded square
                canvas.drawRoundRect(x + 1, y + 1, x + size - 1, y + size - 1, 3f, 3f, p)
                val textP = Paint().apply {
                    color = Color.BLACK
                    textSize = size * 0.65f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("f", x + size / 2, y + size * 0.72f, textP)
            }
            "gmail" in lowerPkg || "email" in lowerPkg || "mail" in lowerPkg -> {
                // Envelope
                canvas.drawRect(x + 1, y + 3, x + size - 1, y + size - 3, p)
                canvas.drawLine(x + 1, y + 3, x + size / 2, y + size / 2, p)
                canvas.drawLine(x + size - 1, y + 3, x + size / 2, y + size / 2, p)
            }
            "sms" in lowerPkg || "messaging" in lowerPkg || "messages" in lowerPkg || "mms" in lowerPkg -> {
                // Speech bubble
                canvas.drawRoundRect(x + 1, y + 1, x + size - 1, y + size - 4, 3f, 3f, p)
                val tailPath = android.graphics.Path()
                tailPath.moveTo(x + 4, y + size - 4)
                tailPath.lineTo(x + 2, y + size - 1)
                tailPath.lineTo(x + 8, y + size - 4)
                canvas.drawPath(tailPath, p)
            }
            "phone" in lowerPkg || "dialer" in lowerPkg || "call" in lowerPkg -> {
                // Phone receiver
                val path = android.graphics.Path()
                path.moveTo(x + 2, y + 4)
                path.quadTo(x + 2, y + 2, x + 5, y + 2)
                path.lineTo(x + 7, y + 4)
                path.lineTo(x + size - 7, y + size - 4)
                path.lineTo(x + size - 5, y + size - 2)
                path.quadTo(x + size - 2, y + size - 2, x + size - 2, y + size - 4)
                canvas.drawPath(path, p)
            }
            "slack" in lowerPkg -> {
                // Hash symbol
                val textP = Paint().apply {
                    color = Color.BLACK
                    textSize = size * 0.7f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("#", x + size / 2, y + size * 0.72f, textP)
            }
            "teams" in lowerPkg -> {
                // T in square
                canvas.drawRoundRect(x + 1, y + 1, x + size - 1, y + size - 1, 2f, 2f, p)
                val textP = Paint().apply {
                    color = Color.BLACK
                    textSize = size * 0.6f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("T", x + size / 2, y + size * 0.7f, textP)
            }
            "signal" in lowerPkg -> {
                // Speech bubble with dot
                canvas.drawRoundRect(x + 1, y + 1, x + size - 1, y + size - 4, 3f, 3f, p)
                p.style = Paint.Style.FILL
                canvas.drawCircle(x + size / 2, y + size / 2 - 1, 2f, p)
            }
            else -> {
                // Default: bell/notification icon
                canvas.drawRoundRect(x + 2, y + 1, x + size - 2, y + size - 3, 3f, 3f, p)
                canvas.drawLine(x + size / 2, y + 1, x + size / 2, y - 1, p)
                p.style = Paint.Style.FILL
                canvas.drawCircle(x + size / 2, y + size - 2, 1.5f, p)
            }
        }
    }

    private fun calculateLinesForHeight(layout: StaticLayout, availableHeight: Int): Int {
        for (i in 0 until layout.lineCount) {
            if (layout.getLineBottom(i) > availableHeight) {
                return maxOf(1, i)
            }
        }
        return layout.lineCount
    }

    private fun createTextPaint(size: Float, bold: Boolean): TextPaint = crispTextPaint(size, bold)

    /**
     * Paragraph direction defaults to RTL when the first strong character is not LTR, so a
     * Hebrew message starting with a number, emoji or English word keeps RTL layout and
     * punctuation lands on the correct side. ALIGN_NORMAL then follows the paragraph.
     */
    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        val heuristic = if (containsHebrew(text)) TextDirectionHeuristics.FIRSTSTRONG_RTL
                        else TextDirectionHeuristics.FIRSTSTRONG_LTR
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(heuristic)
            .setLineSpacing(0f, LINE_SPACING_MULT)
            .setIncludePad(false)
            .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .build()
    }

    /** One line of (possibly Hebrew) text at (x, top), ellipsized to maxWidth. */
    private fun drawSingleLine(canvas: Canvas, text: String, paint: TextPaint, x: Float, top: Float, maxWidth: Float) {
        val fitted = TextUtils.ellipsize(text, paint, maxWidth, TextUtils.TruncateAt.END).toString()
        val layout = StaticLayout.Builder.obtain(fitted, 0, fitted.length, paint, maxWidth.toInt().coerceAtLeast(1))
            .setTextDirection(if (containsHebrew(fitted)) TextDirectionHeuristics.FIRSTSTRONG_RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(1)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(x, top)
        layout.draw(canvas)
        canvas.restore()
    }

}

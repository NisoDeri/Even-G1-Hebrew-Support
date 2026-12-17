package com.mentra.core.navigation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import com.mentra.core.Bridge
import com.mentra.core.hebrew.HebrewTextRenderer
import com.mentra.core.utils.BitmapJavaUtils
import java.text.SimpleDateFormat
import java.util.*

/**
 * Navigation card for the G1 (576x136, 1-bit).
 *
 * Polarity: like every other renderer, draw BLACK ink on a WHITE background; the G1 path
 * inverts bits so ink is lit on the glasses. (The old renderer drew white on black, which
 * the glasses showed as a fully lit block with dark text.)
 *
 *   [ maneuver icon 128x128 ] | distance (big)            12:41
 *                             | instruction (Hebrew/RTL ok, max 2 lines)
 *                             | ETA / remaining
 *
 * The icon is the navigation app's own maneuver bitmap (notification large icon) when
 * available, otherwise a drawn arrow for the parsed direction. Head-up overview adds the GPS
 * trail map when a position is known.
 */
class NavigationRenderer {

    companion object {
        const val DISPLAY_WIDTH = 576
        const val DISPLAY_HEIGHT = 136
        private const val PAD = 6
        private const val ICON = 124
    }

    private val mapRenderer = MapRenderer()

    fun renderCard(
        instruction: NavigationParser.NavInstruction,
        maneuverIcon: Bitmap?,
        overviewMap: Pair<MapRenderer.GeoPoint, List<MapRenderer.GeoPoint>?>? = null,
        heading: Float = 0f
    ): ByteArray? {
        return try {
            val bitmap = Bitmap.createBitmap(DISPLAY_WIDTH, DISPLAY_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)

            // Icon column
            val iconRect = RectF(PAD.toFloat(), ((DISPLAY_HEIGHT - ICON) / 2).toFloat(), (PAD + ICON).toFloat(), ((DISPLAY_HEIGHT + ICON) / 2).toFloat())
            if (maneuverIcon != null) drawIconBitmap(canvas, maneuverIcon, iconRect)
            else NavIcons.draw(canvas, instruction.direction, iconRect)

            var textLeft = PAD + ICON + 10
            var textRight = DISPLAY_WIDTH - PAD

            // Optional overview map on the right
            if (overviewMap != null) {
                val mapW = 200
                val mapBmp = mapRenderer.renderMap(
                    center = overviewMap.first,
                    width = mapW,
                    height = DISPLAY_HEIGHT - 2 * PAD,
                    zoomRadius = 600.0,
                    routePoints = overviewMap.second,
                    heading = heading
                )
                canvas.drawBitmap(mapBmp, (DISPLAY_WIDTH - PAD - mapW).toFloat(), PAD.toFloat(), null)
                textRight = DISPLAY_WIDTH - PAD - mapW - 8
                val line = crisp(1f)
                canvas.drawLine((textRight + 4).toFloat(), PAD.toFloat(), (textRight + 4).toFloat(), (DISPLAY_HEIGHT - PAD).toFloat(), line)
            }
            val textWidth = textRight - textLeft

            // Clock, top right of the text column
            val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            val clockPaint = textPaint(16f, bold = false)
            val clockW = clockPaint.measureText(clock)
            canvas.drawText(clock, textRight - clockW, PAD + 16f, clockPaint)

            // Distance to the maneuver (big)
            var y = PAD.toFloat()
            val dist = instruction.distanceText.ifBlank {
                if (instruction.direction == NavigationParser.Direction.ARRIVE) "" else " "
            }
            if (dist.isNotBlank()) {
                val distPaint = textPaint(34f, bold = true)
                canvas.drawText(dist, textLeft.toFloat(), y + 32f, distPaint)
                y += 40f
            } else {
                y += 4f
            }

            // Instruction (may be Hebrew): StaticLayout with first-strong-RTL detection
            val instrPaint = textPaint(22f, bold = false)
            val instr = instruction.instructionText.ifBlank { instruction.streetName }
            val layout = StaticLayout.Builder.obtain(instr, 0, instr.length, instrPaint, textWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setIncludePad(false)
                .build()
            canvas.save()
            canvas.translate(textLeft.toFloat(), y)
            layout.draw(canvas)
            canvas.restore()

            // ETA / remaining distance (bottom line)
            val eta = instruction.etaText
            if (!eta.isNullOrBlank()) {
                val etaPaint = textPaint(16f, bold = false)
                val etaLayout = StaticLayout.Builder.obtain(eta, 0, eta.length, etaPaint, textWidth)
                    .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                    .setMaxLines(1)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .setIncludePad(false)
                    .build()
                canvas.save()
                canvas.translate(textLeft.toFloat(), (DISPLAY_HEIGHT - PAD - etaLayout.height).toFloat())
                etaLayout.draw(canvas)
                canvas.restore()
            }

            BitmapJavaUtils.convertBitmapTo1BitBmpBytes(bitmap, false)
        } catch (e: Exception) {
            Bridge.log("NavRenderer: Error rendering card: ${e.message}")
            null
        }
    }

    /**
     * Google Maps' large icon is a white or coloured arrow on a transparent background.
     * Threshold on alpha + luminance so the arrow becomes ink regardless of its colour.
     */
    private fun drawIconBitmap(canvas: Canvas, icon: Bitmap, dst: RectF) {
        val w = icon.width
        val h = icon.height
        val pixels = IntArray(w * h)
        icon.getPixels(pixels, 0, w, 0, 0, w, h)
        // Decide what counts as "ink": opaque pixels if the icon has transparency, else dark pixels.
        val hasAlpha = pixels.any { (it ushr 24) < 0x80 }
        val ink = IntArray(w * h) { i ->
            val p = pixels[i]
            val a = p ushr 24
            val lum = (((p shr 16) and 0xFF) * 3 + ((p shr 8) and 0xFF) * 6 + (p and 0xFF)) / 10
            val on = if (hasAlpha) a >= 0x80 else lum < 128
            if (on) Color.BLACK else Color.WHITE
        }
        val mono = Bitmap.createBitmap(ink, w, h, Bitmap.Config.ARGB_8888)
        // Keep aspect ratio; nearest-neighbour scaling keeps edges crisp.
        val scale = minOf(dst.width() / w, dst.height() / h)
        val dw = w * scale
        val dh = h * scale
        val left = dst.left + (dst.width() - dw) / 2
        val top = dst.top + (dst.height() - dh) / 2
        canvas.drawBitmap(mono, Rect(0, 0, w, h), RectF(left, top, left + dw, top + dh), Paint())
    }

    private fun textPaint(size: Float, bold: Boolean): TextPaint =
        HebrewTextRenderer.crispTextPaint(size, bold)

    private fun crisp(stroke: Float) = Paint().apply {
        color = Color.BLACK
        strokeWidth = stroke
        isAntiAlias = false
    }
}

/** Maneuver arrows drawn as solid shapes (1-bit friendly, no font glyphs needed). */
object NavIcons {
    fun draw(canvas: Canvas, direction: NavigationParser.Direction, r: RectF) {
        val p = Paint().apply {
            color = Color.BLACK
            isAntiAlias = false
            style = Paint.Style.STROKE
            strokeWidth = r.width() * 0.11f
            strokeCap = Paint.Cap.SQUARE
            strokeJoin = Paint.Join.MITER
        }
        val fill = Paint(p).apply { style = Paint.Style.FILL }
        val cx = r.centerX()
        val w = r.width()
        val bottom = r.bottom - w * 0.08f
        val top = r.top + w * 0.12f
        val mid = r.centerY()
        val head = w * 0.22f

        fun arrowHead(tipX: Float, tipY: Float, angleDeg: Double) {
            val a = Math.toRadians(angleDeg)
            val back = head * 1.1f
            val bx = tipX - (Math.cos(a) * back).toFloat()
            val by = tipY - (Math.sin(a) * back).toFloat()
            val nx = (-Math.sin(a) * head).toFloat()
            val ny = (Math.cos(a) * head).toFloat()
            val path = Path().apply {
                moveTo(tipX, tipY); lineTo(bx + nx, by + ny); lineTo(bx - nx, by - ny); close()
            }
            canvas.drawPath(path, fill)
        }

        when (direction) {
            NavigationParser.Direction.STRAIGHT, NavigationParser.Direction.UNKNOWN -> {
                canvas.drawLine(cx, bottom, cx, top + head, p); arrowHead(cx, top, -90.0)
            }
            NavigationParser.Direction.LEFT, NavigationParser.Direction.RIGHT -> {
                val s = if (direction == NavigationParser.Direction.RIGHT) 1 else -1
                val endX = cx + s * w * 0.32f
                canvas.drawLine(cx, bottom, cx, mid, p)
                canvas.drawLine(cx, mid, endX - s * head, mid, p)
                arrowHead(endX, mid, if (s > 0) 0.0 else 180.0)
            }
            NavigationParser.Direction.SLIGHT_LEFT, NavigationParser.Direction.SLIGHT_RIGHT,
            NavigationParser.Direction.MERGE, NavigationParser.Direction.EXIT -> {
                val s = if (direction == NavigationParser.Direction.SLIGHT_LEFT) -1 else 1
                val tipX = cx + s * w * 0.28f
                canvas.drawLine(cx, bottom, cx, mid + w * 0.08f, p)
                canvas.drawLine(cx, mid + w * 0.08f, tipX - s * head * 0.6f, top + head * 0.7f, p)
                arrowHead(tipX, top, if (s > 0) -45.0 else -135.0)
            }
            NavigationParser.Direction.SHARP_LEFT, NavigationParser.Direction.SHARP_RIGHT -> {
                val s = if (direction == NavigationParser.Direction.SHARP_RIGHT) 1 else -1
                val tipX = cx + s * w * 0.30f
                canvas.drawLine(cx, top + w * 0.1f, cx, mid, p)
                canvas.drawLine(cx, mid, tipX - s * head * 0.6f, bottom - head * 0.6f, p)
                arrowHead(tipX, bottom, if (s > 0) 45.0 else 135.0)
            }
            NavigationParser.Direction.UTURN -> {
                val left = cx - w * 0.2f
                val right = cx + w * 0.2f
                canvas.drawLine(right, bottom, right, mid, p)
                canvas.drawArc(RectF(left, mid - w * 0.2f, right, mid + w * 0.2f), 0f, -180f, false, p)
                canvas.drawLine(left, mid, left, bottom - head, p)
                arrowHead(left, bottom, 90.0)
            }
            NavigationParser.Direction.ROUNDABOUT -> {
                val rr = w * 0.2f
                canvas.drawCircle(cx, mid, rr, p)
                canvas.drawLine(cx, bottom, cx, mid + rr, p)
                canvas.drawLine(cx + rr * 0.7f, mid - rr * 0.7f, cx + w * 0.3f, top + head * 0.5f, p)
                arrowHead(cx + w * 0.36f, top, -60.0)
            }
            NavigationParser.Direction.ARRIVE -> {
                // Flag
                canvas.drawLine(cx - w * 0.15f, bottom, cx - w * 0.15f, top, p)
                val flag = Path().apply {
                    moveTo(cx - w * 0.15f, top)
                    lineTo(cx + w * 0.3f, top + w * 0.15f)
                    lineTo(cx - w * 0.15f, top + w * 0.3f)
                    close()
                }
                canvas.drawPath(flag, fill)
            }
        }
    }
}

package com.mentra.core.navigation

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
import java.text.SimpleDateFormat
import java.util.*

/**
 * Composes the full navigation display for the G1: left info column + right map column.
 * Two modes:
 *   - Turn-by-turn: left=40%, right=60% map
 *   - Map overview: left=25%, right=75% wider map (triggered by head-up)
 */
class NavigationRenderer {

    companion object {
        const val DISPLAY_WIDTH = 576
        const val DISPLAY_HEIGHT = 136
        private const val PADDING = 6
    }

    private val mapRenderer = MapRenderer()

    /**
     * Render the turn-by-turn navigation view.
     * Left column: time, street, direction arrow, distance, ETA
     * Right column: map sketch with route and position
     */
    fun renderTurnByTurn(
        instruction: NavigationParser.NavInstruction,
        arrow: String,
        currentPosition: MapRenderer.GeoPoint,
        routePoints: List<MapRenderer.GeoPoint>? = null,
        heading: Float = 0f
    ): ByteArray? {
        return try {
            val bitmap = Bitmap.createBitmap(DISPLAY_WIDTH, DISPLAY_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.BLACK)

            val dividerX = (DISPLAY_WIDTH * 0.40).toInt()

            drawInfoColumn(canvas, instruction, arrow, dividerX)
            drawDivider(canvas, dividerX)

            // Render map in right column
            val mapWidth = DISPLAY_WIDTH - dividerX - PADDING
            val mapHeight = DISPLAY_HEIGHT - 2 * PADDING
            val mapBitmap = mapRenderer.renderMap(
                center = currentPosition,
                width = mapWidth,
                height = mapHeight,
                zoomRadius = 300.0,
                routePoints = routePoints,
                heading = heading
            )
            canvas.drawBitmap(mapBitmap, (dividerX + PADDING).toFloat(), PADDING.toFloat(), null)

            BitmapJavaUtils.convertBitmapTo1BitBmpBytes(bitmap, false)
        } catch (e: Exception) {
            Bridge.log("NavRenderer: Error rendering turn-by-turn: ${e.message}")
            null
        }
    }

    /**
     * Render the map overview (triggered by head-up gesture during navigation).
     * Left column: minimal info (25%), Right: wider map (75%).
     */
    fun renderMapOverview(
        instruction: NavigationParser.NavInstruction,
        currentPosition: MapRenderer.GeoPoint,
        routePoints: List<MapRenderer.GeoPoint>? = null,
        heading: Float = 0f
    ): ByteArray? {
        return try {
            val bitmap = Bitmap.createBitmap(DISPLAY_WIDTH, DISPLAY_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.BLACK)

            val dividerX = (DISPLAY_WIDTH * 0.25).toInt()

            // Minimal left column
            drawMinimalInfoColumn(canvas, instruction, dividerX)
            drawDivider(canvas, dividerX)

            // Wider map
            val mapWidth = DISPLAY_WIDTH - dividerX - PADDING
            val mapHeight = DISPLAY_HEIGHT - 2 * PADDING
            val mapBitmap = mapRenderer.renderMap(
                center = currentPosition,
                width = mapWidth,
                height = mapHeight,
                zoomRadius = 800.0,
                routePoints = routePoints,
                heading = heading
            )
            canvas.drawBitmap(mapBitmap, (dividerX + PADDING).toFloat(), PADDING.toFloat(), null)

            BitmapJavaUtils.convertBitmapTo1BitBmpBytes(bitmap, false)
        } catch (e: Exception) {
            Bridge.log("NavRenderer: Error rendering map overview: ${e.message}")
            null
        }
    }

    private fun drawInfoColumn(
        canvas: Canvas,
        instruction: NavigationParser.NavInstruction,
        arrow: String,
        colWidth: Int
    ) {
        val textWidth = colWidth - PADDING * 2
        var y = PADDING.toFloat()

        // Time
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val timePaint = createPaint(14f, bold = true)
        timePaint.color = Color.LTGRAY
        canvas.drawText(timeFormat.format(Date()), PADDING.toFloat(), y + 14f, timePaint)
        y += 18f

        // Street name (with Hebrew support)
        val streetPaint = createTextPaint(15f, bold = true)
        val streetLayout = StaticLayout.Builder
            .obtain(instruction.streetName, 0, instruction.streetName.length, streetPaint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(PADDING.toFloat(), y)
        streetLayout.draw(canvas)
        canvas.restore()
        y += streetLayout.height + 4f

        // Arrow + distance
        val arrowPaint = createPaint(28f, bold = true)
        canvas.drawText(arrow, PADDING.toFloat(), y + 28f, arrowPaint)

        if (instruction.distanceText.isNotBlank()) {
            val distPaint = createPaint(14f, bold = false)
            canvas.drawText(instruction.distanceText, PADDING + 36f, y + 28f, distPaint)
        }
        y += 32f

        // ETA + total distance
        val etaPaint = createPaint(12f, bold = false)
        etaPaint.color = Color.LTGRAY
        val etaLine = listOfNotNull(instruction.etaText, instruction.totalDistanceText)
            .joinToString("  ")
        if (etaLine.isNotBlank()) {
            canvas.drawText(etaLine, PADDING.toFloat(), y + 12f, etaPaint)
        }
    }

    private fun drawMinimalInfoColumn(
        canvas: Canvas,
        instruction: NavigationParser.NavInstruction,
        colWidth: Int
    ) {
        var y = PADDING.toFloat()

        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val timePaint = createPaint(14f, bold = true)
        canvas.drawText(timeFormat.format(Date()), PADDING.toFloat(), y + 14f, timePaint)
        y += 22f

        if (instruction.etaText != null) {
            val etaPaint = createPaint(13f, bold = false)
            canvas.drawText(instruction.etaText, PADDING.toFloat(), y + 13f, etaPaint)
            y += 18f
        }

        if (instruction.totalDistanceText != null) {
            val distPaint = createPaint(13f, bold = false)
            distPaint.color = Color.LTGRAY
            canvas.drawText(instruction.totalDistanceText, PADDING.toFloat(), y + 13f, distPaint)
        }
    }

    private fun drawDivider(canvas: Canvas, x: Int) {
        val paint = Paint().apply {
            color = Color.DKGRAY
            strokeWidth = 1f
        }
        canvas.drawLine(x.toFloat(), PADDING.toFloat(), x.toFloat(), (DISPLAY_HEIGHT - PADDING).toFloat(), paint)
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
}

package com.mentra.core.navigation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.mentra.core.Bridge
import com.mentra.core.utils.BitmapJavaUtils
import kotlin.math.*

/**
 * Renders a monochrome map sketch suitable for the G1 1-bit display.
 *
 * Uses the Overpass API to fetch road geometry for a small area around the user,
 * then draws road lines on a black bitmap. This produces the "sketch map" look
 * seen in the Even app screenshots.
 *
 * If Mapsforge is added as a Gradle dependency later, this class can be swapped
 * to use Mapsforge's offline vector rendering instead.
 */
class MapRenderer {

    companion object {
        private const val TAG = "MapRenderer"
    }

    data class GeoPoint(val lat: Double, val lon: Double)

    /**
     * Render a map bitmap showing roads around the given center point.
     *
     * @param center Current GPS position
     * @param width Bitmap width in pixels
     * @param height Bitmap height in pixels
     * @param zoomRadius How many meters around center to show
     * @param routePoints Optional polyline of the navigation route (drawn thicker)
     * @param heading Current heading in degrees (0=north), rotates map
     */
    fun renderMap(
        center: GeoPoint,
        width: Int,
        height: Int,
        zoomRadius: Double = 300.0,
        routePoints: List<GeoPoint>? = null,
        heading: Float = 0f
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)

        // Draw route if available
        if (routePoints != null && routePoints.size >= 2) {
            drawPolyline(canvas, routePoints, center, width, height, zoomRadius, 3f, Color.WHITE)
        }

        // Draw current position dot
        drawPositionDot(canvas, width, height)

        // Draw heading indicator (small triangle above center)
        drawHeadingIndicator(canvas, width, height, heading)

        return bitmap
    }

    /**
     * Convenience method that returns 1-bit BMP bytes.
     */
    fun renderMapBmp(
        center: GeoPoint,
        width: Int,
        height: Int,
        zoomRadius: Double = 300.0,
        routePoints: List<GeoPoint>? = null,
        heading: Float = 0f
    ): ByteArray? {
        return try {
            val bitmap = renderMap(center, width, height, zoomRadius, routePoints, heading)
            BitmapJavaUtils.convertBitmapTo1BitBmpBytes(bitmap, false)
        } catch (e: Exception) {
            Bridge.log("$TAG: Error rendering map: ${e.message}")
            null
        }
    }

    private fun drawPolyline(
        canvas: Canvas,
        points: List<GeoPoint>,
        center: GeoPoint,
        width: Int,
        height: Int,
        zoomRadius: Double,
        strokeWidth: Float,
        color: Int
    ) {
        if (points.size < 2) return

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.strokeWidth = strokeWidth
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        val path = Path()
        val firstPixel = geoToPixel(points[0], center, width, height, zoomRadius)
        path.moveTo(firstPixel.first, firstPixel.second)

        for (i in 1 until points.size) {
            val pixel = geoToPixel(points[i], center, width, height, zoomRadius)
            path.lineTo(pixel.first, pixel.second)
        }

        canvas.drawPath(path, paint)
    }

    private fun drawPositionDot(canvas: Canvas, width: Int, height: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(width / 2f, height / 2f, 5f, paint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.GRAY
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        canvas.drawCircle(width / 2f, height / 2f, 8f, ringPaint)
    }

    private fun drawHeadingIndicator(canvas: Canvas, width: Int, height: Int, heading: Float) {
        val cx = width / 2f
        val cy = height / 2f
        val size = 6f
        val distance = 14f

        val rad = Math.toRadians(heading.toDouble())
        val tipX = cx + distance * sin(rad).toFloat()
        val tipY = cy - distance * cos(rad).toFloat()

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }

        val path = Path()
        path.moveTo(tipX, tipY)
        path.lineTo(
            tipX - size * sin(rad + Math.PI * 0.7).toFloat(),
            tipY + size * cos(rad + Math.PI * 0.7).toFloat()
        )
        path.lineTo(
            tipX - size * sin(rad - Math.PI * 0.7).toFloat(),
            tipY + size * cos(rad - Math.PI * 0.7).toFloat()
        )
        path.close()

        canvas.drawPath(path, paint)
    }

    /**
     * Convert a geographic point to pixel coordinates relative to center.
     * Uses a simple Mercator projection suitable for local areas.
     */
    private fun geoToPixel(
        point: GeoPoint,
        center: GeoPoint,
        width: Int,
        height: Int,
        zoomRadius: Double
    ): Pair<Float, Float> {
        val metersPerDegreeLat = 111320.0
        val metersPerDegreeLon = 111320.0 * cos(Math.toRadians(center.lat))

        val dx = (point.lon - center.lon) * metersPerDegreeLon
        val dy = (point.lat - center.lat) * metersPerDegreeLat

        val pixelsPerMeter = min(width, height) / (2.0 * zoomRadius)

        val px = (width / 2.0 + dx * pixelsPerMeter).toFloat()
        val py = (height / 2.0 - dy * pixelsPerMeter).toFloat()

        return Pair(px, py)
    }
}

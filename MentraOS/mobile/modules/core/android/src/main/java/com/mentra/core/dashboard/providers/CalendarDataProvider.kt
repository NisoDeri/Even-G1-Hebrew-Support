package com.mentra.core.dashboard.providers

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract
import com.mentra.core.Bridge
import java.text.SimpleDateFormat
import java.util.*

/**
 * Reads upcoming calendar events from Android's CalendarContract.
 * Requires READ_CALENDAR permission.
 */
class CalendarDataProvider(private val context: Context) {

    data class CalendarEvent(
        val title: String,
        val startTime: Long,
        val endTime: Long,
        val location: String?
    )

    fun getUpcomingEvents(count: Int = 3): List<CalendarEvent> {
        return try {
            queryEvents(count)
        } catch (e: Exception) {
            Bridge.log("CalendarProvider: Error reading calendar: ${e.message}")
            emptyList()
        }
    }

    fun getNextEventFormatted(): String? {
        val events = getUpcomingEvents(1)
        if (events.isEmpty()) return null
        val event = events[0]
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val timeStr = timeFormat.format(Date(event.startTime))
        val remainStr = formatTimeRemaining(event.startTime)
        return if (remainStr != null) {
            "${event.title} $timeStr ($remainStr)"
        } else {
            "${event.title} $timeStr"
        }
    }

    private fun formatTimeRemaining(startTime: Long): String? {
        val now = System.currentTimeMillis()
        val diffMs = startTime - now
        if (diffMs <= 0) return null
        val diffMin = diffMs / 60000
        return when {
            diffMin < 60 -> "in ${diffMin}min"
            diffMin < 1440 -> "in ${diffMin / 60}h"
            else -> null
        }
    }

    private fun queryEvents(count: Int): List<CalendarEvent> {
        val resolver: ContentResolver = context.contentResolver
        val now = System.currentTimeMillis()
        val endOfDay = now + 24 * 60 * 60 * 1000L

        val projection = arrayOf(
            CalendarContract.Events.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Events.EVENT_LOCATION
        )

        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(now.toString())
            .appendPath(endOfDay.toString())
            .build()

        val selection = "${CalendarContract.Instances.BEGIN} >= ?"
        val selectionArgs = arrayOf(now.toString())
        val sortOrder = "${CalendarContract.Instances.BEGIN} ASC"

        val cursor: Cursor? = resolver.query(uri, projection, selection, selectionArgs, sortOrder)
        val events = mutableListOf<CalendarEvent>()

        cursor?.use {
            val titleIdx = it.getColumnIndex(CalendarContract.Events.TITLE)
            val beginIdx = it.getColumnIndex(CalendarContract.Instances.BEGIN)
            val endIdx = it.getColumnIndex(CalendarContract.Instances.END)
            val locationIdx = it.getColumnIndex(CalendarContract.Events.EVENT_LOCATION)

            while (it.moveToNext() && events.size < count) {
                events.add(
                    CalendarEvent(
                        title = it.getString(titleIdx) ?: "No title",
                        startTime = it.getLong(beginIdx),
                        endTime = it.getLong(endIdx),
                        location = it.getString(locationIdx)
                    )
                )
            }
        }

        return events
    }
}

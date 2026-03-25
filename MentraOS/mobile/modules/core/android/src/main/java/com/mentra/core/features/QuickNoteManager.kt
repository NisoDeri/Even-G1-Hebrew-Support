package com.mentra.core.features

import com.mentra.core.Bridge
import com.mentra.core.CoreManager
import com.mentra.core.hebrew.HebrewDisplayPipeline
import com.mentra.core.sgcs.G1
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Quick note capture and display for G1 glasses.
 *
 * Notes can be created:
 * - Via phone UI (text typed in app)
 * - Via voice (reuses AI audio capture -> ASR -> text)
 * - Via triple tap gesture (future)
 *
 * Notes are stored locally and displayed on the dashboard or on-demand.
 * Full Hebrew support via BMP rendering.
 */
class QuickNoteManager private constructor() {

    companion object {
        private const val TAG = "QuickNoteMgr"
        private const val MAX_NOTES = 100

        @Volatile
        private var instance: QuickNoteManager? = null

        @JvmStatic
        fun getInstance(): QuickNoteManager {
            return instance ?: synchronized(this) {
                instance ?: QuickNoteManager().also { instance = it }
            }
        }
    }

    data class Note(
        val id: String,
        val text: String,
        val timestamp: Long,
        val source: String
    )

    private val notes = CopyOnWriteArrayList<Note>()

    fun addNote(text: String, source: String = "phone") {
        val note = Note(
            id = UUID.randomUUID().toString(),
            text = text,
            timestamp = System.currentTimeMillis(),
            source = source
        )
        notes.add(0, note)
        while (notes.size > MAX_NOTES) {
            notes.removeAt(notes.size - 1)
        }
        Bridge.log("$TAG: Note added: ${text.take(50)}")

        // Show confirmation on glasses
        HebrewDisplayPipeline.displayText("\u2705 Note saved:\n$text", 18f)
    }

    fun getNotes(): List<Map<String, Any>> {
        return notes.map { note ->
            mapOf(
                "id" to note.id,
                "text" to note.text,
                "timestamp" to note.timestamp,
                "source" to note.source
            )
        }
    }

    fun deleteNote(id: String) {
        notes.removeAll { it.id == id }
    }

    fun clearNotes() {
        notes.clear()
    }

    fun getNotesForDashboard(): List<String> {
        return notes.take(3).map { note ->
            val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
            "${timeFormat.format(Date(note.timestamp))} ${note.text.take(30)}"
        }
    }

    fun displayNotesOnGlasses() {
        if (notes.isEmpty()) {
            HebrewDisplayPipeline.displayText("No notes yet", 20f)
            return
        }
        val displayText = notes.take(5).joinToString("\n") { note ->
            val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
            "\u2022 ${timeFormat.format(Date(note.timestamp))}: ${note.text.take(40)}"
        }
        HebrewDisplayPipeline.displayText(displayText, 16f)
    }
}

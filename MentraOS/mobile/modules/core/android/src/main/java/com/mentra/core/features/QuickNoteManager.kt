package com.mentra.core.features

import android.content.Context
import com.mentra.core.Bridge
import com.mentra.core.display.DisplayArbiter.Owner
import com.mentra.core.hebrew.HebrewDisplayPipeline
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Quick notes: captured on the phone (or by voice), shown on the glasses on demand and in the
 * dashboard's Notes widget. Notes persist across app restarts (SharedPreferences, JSON).
 */
class QuickNoteManager private constructor() {

    companion object {
        private const val TAG = "QuickNoteMgr"
        private const val MAX_NOTES = 100
        private const val PREFS = "g1_quick_notes"
        private const val KEY = "notes"
        private const val SHOW_MS = 8000L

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
    @Volatile private var loaded = false

    private fun prefs() = Bridge.getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                val raw = prefs().getString(KEY, null)
                if (raw != null) {
                    val arr = JSONArray(raw)
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        notes.add(Note(o.getString("id"), o.getString("text"), o.getLong("timestamp"), o.optString("source", "phone")))
                    }
                }
            } catch (e: Exception) {
                Bridge.log("$TAG: failed to load notes: ${e.message}")
            }
            loaded = true
        }
    }

    private fun persist() {
        try {
            val arr = JSONArray()
            notes.forEach { n ->
                arr.put(JSONObject().put("id", n.id).put("text", n.text).put("timestamp", n.timestamp).put("source", n.source))
            }
            prefs().edit().putString(KEY, arr.toString()).apply()
        } catch (e: Exception) {
            Bridge.log("$TAG: failed to save notes: ${e.message}")
        }
    }

    fun addNote(text: String, source: String = "phone") {
        ensureLoaded()
        val clean = text.trim()
        if (clean.isEmpty()) return
        notes.add(0, Note(UUID.randomUUID().toString(), clean, System.currentTimeMillis(), source))
        while (notes.size > MAX_NOTES) notes.removeAt(notes.size - 1)
        persist()
        Bridge.log("$TAG: Note added: ${clean.take(50)}")
        // 1-bit display: no emoji, plain text only.
        HebrewDisplayPipeline.showTransient(Owner.QUICKNOTE, "Note saved:\n$clean", 18f, SHOW_MS)
    }

    fun getNotes(): List<Map<String, Any>> {
        ensureLoaded()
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
        ensureLoaded()
        notes.removeAll { it.id == id }
        persist()
    }

    fun clearNotes() {
        ensureLoaded()
        notes.clear()
        persist()
    }

    fun getNotesForDashboard(): List<String> {
        ensureLoaded()
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        return notes.take(3).map { note -> "${timeFormat.format(Date(note.timestamp))} ${note.text.take(30)}" }
    }

    fun displayNotesOnGlasses() {
        ensureLoaded()
        if (notes.isEmpty()) {
            HebrewDisplayPipeline.showTransient(Owner.QUICKNOTE, "No notes yet", 20f, SHOW_MS)
            return
        }
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val displayText = notes.take(5).joinToString("\n") { note ->
            "• ${timeFormat.format(Date(note.timestamp))}: ${note.text.take(40)}"
        }
        HebrewDisplayPipeline.showTransient(Owner.QUICKNOTE, displayText, 16f, 15_000L)
    }
}

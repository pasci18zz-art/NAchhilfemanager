package de.nachhilfemanager.skizze

import android.app.Application
import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.nachhilfemanager.skizze.export.NotesExport
import de.nachhilfemanager.skizze.model.PageBackground
import de.nachhilfemanager.skizze.model.PageFormat
import de.nachhilfemanager.skizze.model.SketchDocument
import de.nachhilfemanager.skizze.model.Stroke
import de.nachhilfemanager.skizze.ui.Tool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Zustand der App: aktuelle Skizze, Werkzeug, Rückgängig/Wiederholen und automatisches Speichern. */
class SketchViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("einstellungen", Context.MODE_PRIVATE)
    private val file = AtomicFile(File(app.filesDir, "aktuelle_skizze.bin"))

    val document: SketchDocument = load()

    /** Steigt bei jeder Änderung am Dokument – die Zeichenfläche zeichnet dann neu. */
    var version by mutableIntStateOf(0)
        private set

    var tool by mutableStateOf(Tool.entries.getOrElse(prefs.getInt("werkzeug", 0)) { Tool.PEN })
        private set
    var penColor by mutableIntStateOf(prefs.getInt("farbe", PEN_COLORS[0]))
        private set
    var penSize by mutableFloatStateOf(prefs.getFloat("groesse", PEN_SIZES[1]))
        private set
    var background by mutableStateOf(PageBackground.entries.getOrElse(prefs.getInt("hintergrund", 1)) { PageBackground.GRID })
        private set
    var stylusOnly by mutableStateOf(prefs.getBoolean("nurStift", true))
        private set
    var showNotesHint by mutableStateOf(prefs.getBoolean("hinweisNotes", true))
        private set

    /** Zuletzt gesichertes Format (für die Zeichenfläche: Seite neu einpassen, wenn es sich ändert). */
    val format: PageFormat get() = document.format

    private data class Snapshot(val format: PageFormat, val strokes: List<Stroke>)

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()
    private var committed = snapshot()
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private var saveJob: Job? = null

    private fun snapshot() = Snapshot(document.format, document.strokes.toList())

    private fun load(): SketchDocument =
        runCatching { file.openRead().use { SketchDocument.readFrom(it) } }.getOrElse { SketchDocument() }

    // -----------------------------------------------------------------------------------------
    // Bearbeiten
    // -----------------------------------------------------------------------------------------

    fun onStrokeAdded(stroke: Stroke) {
        document.strokes.add(stroke)
        commit()
    }

    /** Die Zeichenfläche hat die Striche bereits entfernt (sofortige Rückmeldung beim Radieren). */
    fun onStrokesErased() = commit()

    fun clear() {
        if (document.isEmpty) return
        document.strokes.clear()
        commit()
    }

    /** Seitenformat wechseln; Striche außerhalb der neuen Seite werden entfernt (Rückgängig möglich). */
    fun setFormat(newFormat: PageFormat) {
        if (newFormat == document.format) return
        document.format = newFormat
        document.strokes.removeAll { isOutside(it, newFormat) }
        commit()
    }

    /** Wie viele Striche beim Wechsel auf [newFormat] verloren gingen. */
    fun strokesOutside(newFormat: PageFormat): Int = document.strokes.count { isOutside(it, newFormat) }

    private fun isOutside(s: Stroke, f: PageFormat): Boolean {
        val b = s.bounds
        return b[2] > f.width + 0.5f || b[3] > f.height + 0.5f
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(snapshot())
        restore(prev)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(snapshot())
        restore(next)
    }

    private fun restore(s: Snapshot) {
        document.format = s.format
        document.strokes.clear()
        document.strokes.addAll(s.strokes)
        committed = s
        changed()
    }

    private fun commit() {
        undoStack.addLast(committed)
        while (undoStack.size > MAX_UNDO) undoStack.removeFirst()
        redoStack.clear()
        committed = snapshot()
        changed()
    }

    private fun changed() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
        version++
        scheduleSave()
    }

    // -----------------------------------------------------------------------------------------
    // Werkzeug & Einstellungen
    // -----------------------------------------------------------------------------------------

    fun selectTool(t: Tool) { tool = t; prefs.edit().putInt("werkzeug", t.ordinal).apply() }

    fun selectColor(c: Int) {
        penColor = c
        if (tool == Tool.ERASER) selectTool(Tool.PEN)
        prefs.edit().putInt("farbe", c).apply()
    }

    fun selectSize(s: Float) {
        penSize = s
        if (tool == Tool.ERASER) selectTool(Tool.PEN)
        prefs.edit().putFloat("groesse", s).apply()
    }

    fun selectBackground(b: PageBackground) { background = b; prefs.edit().putInt("hintergrund", b.ordinal).apply() }

    fun changeStylusOnly(v: Boolean) { stylusOnly = v; prefs.edit().putBoolean("nurStift", v).apply() }

    fun hideNotesHint() { showNotesHint = false; prefs.edit().putBoolean("hinweisNotes", false).apply() }

    // -----------------------------------------------------------------------------------------
    // Speichern
    // -----------------------------------------------------------------------------------------

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(400)
            saveNow()
        }
    }

    suspend fun saveNow() {
        val copy = SketchDocument(document.format, document.strokes.toMutableList())
        withContext(Dispatchers.IO) {
            val out = file.startWrite()
            try {
                copy.writeTo(out)
                file.finishWrite(out)
            } catch (t: Throwable) {
                file.failWrite(out)
            }
        }
    }

    /** Für den Export: Kopie des aktuellen Stands (der Export läuft im Hintergrund). */
    fun exportCopy(): SketchDocument = SketchDocument(document.format, document.strokes.toMutableList())

    suspend fun export(): NotesExport.Exported {
        val copy = exportCopy()
        return withContext(Dispatchers.IO) { NotesExport.export(getApplication(), copy) }
    }

    companion object {
        const val MAX_UNDO = 200

        val PEN_COLORS = listOf(
            0xFF000000.toInt(), // Schwarz
            0xFF6B7280.toInt(), // Grau
            0xFF1E5BD8.toInt(), // Blau
            0xFF0C9BB0.toInt(), // Türkis
            0xFF1E9E55.toInt(), // Grün
            0xFFF08A00.toInt(), // Orange
            0xFFE0352B.toInt(), // Rot
            0xFF8B3FD9.toInt(), // Lila
        )

        /** Stiftbreiten in Samsung-Notes-Seiteneinheiten. */
        val PEN_SIZES = listOf(1.0f, 2.0f, 3.5f, 6f, 10f)
    }
}

package de.nachhilfemanager.app.ui.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.nachhilfemanager.app.data.db.DocumentEntity
import de.nachhilfemanager.app.data.ink.DocumentInk
import de.nachhilfemanager.app.data.ink.InkStroke
import de.nachhilfemanager.app.di.AppContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Rückgängig-/Wiederholen-fähige Änderung an den Notizen. */
sealed interface InkAction {
    data class Add(val page: Int, val stroke: InkStroke) : InkAction
    data class Remove(val removed: Map<Int, List<InkStroke>>) : InkAction
}

class ReaderViewModel(private val c: AppContainer, ids: List<Long>, startIndex: Int) : ViewModel() {

    companion object {
        /** Öffnet eine PDF zur Anzeige (in Tests austauschbar, da Robolectric kein PDFium enthält). */
        @Volatile
        var opener: suspend (java.io.File) -> PdfPages = { PdfSession.open(it) }
    }

    var documents by mutableStateOf<List<DocumentEntity>>(emptyList())
        private set
    var index by mutableIntStateOf(startIndex)
        private set
    var session by mutableStateOf<PdfPages?>(null)
        private set
    var ink by mutableStateOf(DocumentInk())
        private set
    var startPage by mutableIntStateOf(0)
        private set
    var currentPage by mutableIntStateOf(0)
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** Wird erhöht, wenn sich Notizen außerhalb der View geändert haben (Undo/Redo). */
    var inkVersion by mutableIntStateOf(0)
        private set
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    // Werkzeuge
    var tool by mutableStateOf(ReaderTool.PEN)
    var penColor by mutableIntStateOf(0xFF1F2A44.toInt())
    var penWidth by mutableFloatStateOf(1.6f)
    var highlighterColor by mutableIntStateOf(0x66FFE14D)
    var highlighterWidth by mutableFloatStateOf(12f)
    var highlighterStraight by mutableStateOf(true)

    private val undo = ArrayDeque<InkAction>()
    private val redo = ArrayDeque<InkAction>()
    private var saveJob: Job? = null
    private var pageJob: Job? = null
    private var dirty = false
    private var loadJob: Job? = null

    val currentDocument: DocumentEntity? get() = documents.getOrNull(index)

    init {
        viewModelScope.launch {
            val s = c.settings.current()
            penColor = s.penColor
            penWidth = s.penWidth
            highlighterColor = s.highlighterColor
            highlighterWidth = s.highlighterWidth
            val docs = c.documents.getMany(ids).associateBy { it.id }
            documents = ids.mapNotNull { docs[it] }
            if (documents.isEmpty()) {
                loading = false
                error = "Dokument nicht gefunden."
            } else {
                open(startIndex.coerceIn(0, documents.size - 1))
            }
        }
    }

    fun open(newIndex: Int) {
        if (newIndex !in documents.indices) return
        saveNow()
        loadJob?.cancel()
        session?.close()
        session = null
        index = newIndex
        undo.clear(); redo.clear(); updateUndo()
        loading = true
        error = null
        val doc = documents[newIndex]
        loadJob = viewModelScope.launch {
            try {
                val file = c.documents.fileOf(doc)
                if (!file.exists()) error("Die PDF-Datei fehlt im App-Speicher.")
                val loadedInk = c.annotations.load(doc.id)
                val fresh = c.documents.get(doc.id) ?: doc
                val s = opener(file)
                ink = loadedInk
                startPage = fresh.lastPage.coerceIn(0, (s.pageCount - 1).coerceAtLeast(0))
                currentPage = startPage
                session = s
                c.documents.markOpened(doc.id, startPage)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                error = t.message ?: "Die PDF konnte nicht geöffnet werden."
            } finally {
                loading = false
            }
        }
    }

    // -----------------------------------------------------------------------------------------
    // Notizen
    // -----------------------------------------------------------------------------------------

    fun onStrokeAdded(page: Int, stroke: InkStroke) {
        push(InkAction.Add(page, stroke))
    }

    fun onStrokesErased(removed: Map<Int, List<InkStroke>>) {
        push(InkAction.Remove(removed.mapValues { it.value.toList() }))
    }

    private fun push(a: InkAction) {
        undo.addLast(a)
        if (undo.size > 200) undo.removeFirst()
        redo.clear()
        updateUndo()
        markDirty()
    }

    fun undo() {
        val a = undo.removeLastOrNull() ?: return
        apply(a, inverse = true)
        redo.addLast(a)
        updateUndo()
    }

    fun redo() {
        val a = redo.removeLastOrNull() ?: return
        apply(a, inverse = false)
        undo.addLast(a)
        updateUndo()
    }

    private fun apply(a: InkAction, inverse: Boolean) {
        when (a) {
            is InkAction.Add -> if (inverse) ink.remove(a.page, setOf(a.stroke.id)) else ink.add(a.page, a.stroke)
            is InkAction.Remove -> a.removed.forEach { (page, strokes) ->
                if (inverse) strokes.forEach { ink.add(page, it) } else ink.remove(page, strokes.map { it.id }.toSet())
            }
        }
        inkVersion++
        markDirty()
    }

    private fun updateUndo() {
        canUndo = undo.isNotEmpty()
        canRedo = redo.isNotEmpty()
    }

    fun clearPage(page: Int) {
        val strokes = ink.strokes(page).toList()
        if (strokes.isEmpty()) return
        ink.remove(page, strokes.map { it.id }.toSet())
        push(InkAction.Remove(mapOf(page to strokes)))
        inkVersion++
    }

    // Jede Momentaufnahme erhält eine Versionsnummer; ältere Stände überschreiben nie neuere.
    private var version = 0L
    private val savedVersions = HashMap<Long, Long>()
    private val saveLock = Any()

    private fun write(docId: Long, v: Long, snapshot: DocumentInk) = synchronized(saveLock) {
        if (v > (savedVersions[docId] ?: 0L)) {
            c.annotations.saveBlocking(docId, snapshot)
            savedVersions[docId] = v
        }
    }

    private fun markDirty() {
        dirty = true
        val doc = currentDocument ?: return
        val snapshot = ink.deepCopy()
        val v = ++version
        saveJob?.cancel()
        saveJob = c.appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            delay(600)
            runCatching { write(doc.id, v, snapshot) }
        }
    }

    /** Synchrones Speichern – beim Verlassen, Dokumentwechsel, Sperren des Tablets. */
    fun saveNow() {
        val doc = currentDocument ?: return
        if (!dirty) return
        saveJob?.cancel()
        val v = ++version
        runCatching { write(doc.id, v, ink.deepCopy()) }
        dirty = false
    }

    fun onPageChanged(page: Int) {
        currentPage = page
        val doc = currentDocument ?: return
        pageJob?.cancel()
        pageJob = c.appScope.launch {
            delay(800)
            c.documents.setLastPage(doc.id, page)
        }
    }

    fun persistToolSettings() {
        c.appScope.launch {
            c.settings.setPen(penColor, penWidth)
            c.settings.setHighlighter(highlighterColor, highlighterWidth)
        }
    }

    override fun onCleared() {
        saveNow()
        persistToolSettings()
        session?.close()
        super.onCleared()
    }
}

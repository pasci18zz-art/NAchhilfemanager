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
import de.nachhilfemanager.skizze.model.Item
import de.nachhilfemanager.skizze.model.ItemRender
import de.nachhilfemanager.skizze.model.PageBackground
import de.nachhilfemanager.skizze.model.PageFormat
import de.nachhilfemanager.skizze.model.PageStyle
import de.nachhilfemanager.skizze.model.PageTemplate
import de.nachhilfemanager.skizze.model.PenType
import de.nachhilfemanager.skizze.model.SketchDocument
import de.nachhilfemanager.skizze.ui.EraserMode
import de.nachhilfemanager.skizze.ui.RulerKind
import de.nachhilfemanager.skizze.ui.SelectMode
import de.nachhilfemanager.skizze.ui.SelectionInfo
import de.nachhilfemanager.skizze.ui.ShapeTool
import de.nachhilfemanager.skizze.ui.Tool
import de.nachhilfemanager.skizze.ui.ToolConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import android.graphics.Bitmap
import de.nachhilfemanager.skizze.export.TemplateImport
import de.nachhilfemanager.skizze.model.ObjectLibrary
import de.nachhilfemanager.skizze.model.NoteStore
import de.nachhilfemanager.skizze.model.NoteInfo
import de.nachhilfemanager.skizze.model.FolderInfo
import kotlin.math.roundToInt

/** Gespeicherte Stift-Kombination (wie die Favoriten in Samsung Notes). */
data class PenFavorite(val pen: PenType, val color: Int, val size: Float)

/** Zustand der App: Skizze, Werkzeuge, Rückgängig/Wiederholen, Zwischenablage, automatisches Speichern. */
class SketchViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("einstellungen", Context.MODE_PRIVATE)
    /** Notizen und Ordner (Startseite wie in Samsung Notes). */
    private val store = NoteStore(File(app.filesDir, "notizen"))

    /** Geöffnete Notiz. */
    var currentNoteId by mutableStateOf(initNoteId(app))
        private set
    private var file = AtomicFile(store.file(currentNoteId))

    val document: SketchDocument = load()

    var notes by mutableStateOf(store.notes())
        private set
    var folders by mutableStateOf(store.folders())
        private set

    /** Startseite (Notizen-Übersicht) sichtbar – beim Öffnen der App wie in Samsung Notes. */
    var showLibrary by mutableStateOf(true)
        private set

    /** Gewählter Ordner der Startseite (null = alle Notizen). */
    var libraryFolder by mutableStateOf<String?>(null)
        private set

    /** Steigt, wenn eine andere Notiz geöffnet wurde (die Zeichenfläche setzt dann Ansicht und Auswahl zurück). */
    var openCounter by mutableIntStateOf(0)
        private set

    /** Vorschaubilder der ersten Seite je Notiz. */
    var noteThumbs by mutableStateOf<Map<String, Bitmap>>(emptyMap())
        private set

    val currentNote: NoteInfo? get() = notes.firstOrNull { it.id == currentNoteId }

    /** Erste Notiz bestimmen; beim ersten Start mit Notizen wird die bisherige Skizze übernommen. */
    private fun initNoteId(app: Application): String {
        val list = store.notes()
        prefs.getString("aktuelleNotiz", null)?.let { id -> if (list.any { it.id == id }) return id }
        if (list.isNotEmpty()) return list.first().id
        val old = File(app.filesDir, "aktuelle_skizze.bin")
        val doc = runCatching { AtomicFile(old).openRead().use { SketchDocument.readFrom(it) } }.getOrNull()
        val n = store.create(if (doc != null && !doc.isEmpty) "Meine Skizze" else "Notiz 1", null, doc ?: SketchDocument(
            pageStyle = PageStyle.entries.getOrElse(prefs.getInt("seitenstil", 0)) { PageStyle.PAGES },
        ))
        prefs.edit().putString("aktuelleNotiz", n.id).apply()
        return n.id
    }

    /** Steigt bei jeder Änderung am Dokument – die Zeichenfläche zeichnet dann neu. */
    var version by mutableIntStateOf(0)
        private set

    /** Seite leer? (beobachtbar – Knöpfe wie „In Samsung Notes öffnen“ hängen davon ab) */
    var empty by mutableStateOf(document.isEmpty)
        private set

    var config by mutableStateOf(loadConfig())
        private set

    var background by mutableStateOf(PageBackground.entries.getOrElse(prefs.getInt("hintergrund", 1)) { PageBackground.GRID })
        private set
    /** Papierfarbe (wird auch an Samsung Notes übergeben). */
    var pageColor by mutableIntStateOf(prefs.getInt("papierfarbe", PAPER_COLORS[0]))
        private set

    /** Werkzeugleiste unten statt oben (wie in den Samsung-Notes-Einstellungen). */
    var toolbarBottom by mutableStateOf(prefs.getBoolean("leisteUnten", false))
        private set

    /** Angezeigter Farbsatz der Palette. */
    var colorSet by mutableIntStateOf(prefs.getInt("farbsatz", 0).coerceIn(0, COLOR_SETS.size - 1))
        private set

    /** Seitenzahl und -stil (beobachtbar für die Oberfläche). */
    var pageCount by mutableIntStateOf(document.pageCount)
        private set
    var pageStyle by mutableStateOf(document.pageStyle)
        private set

    /** Seitenvorlage als Hilfslinien nach Samsung Notes mitnehmen. */
    var exportTemplate by mutableStateOf(prefs.getBoolean("vorlageExport", true))
        private set

    var showNotesHint by mutableStateOf(prefs.getBoolean("hinweisNotes", true))
        private set

    /** Formen beim Übertragen als Samsung-Formen markieren (experimentell). */
    var markShapes by mutableStateOf(prefs.getBoolean("formenMarkieren", false))
        private set

    /** Vier feste Farben je Werkzeug (stift, marker, form) – vom Nutzer festgelegt, Reihenfolge bleibt. */
    var colorSlots by mutableStateOf(
        listOf("stift", "marker", "form").associateWith { loadSlots(it) },
    )
        private set

    /** Eigene, gespeicherte Farben (Farbvorrat im Farb-Menü). */
    var customColors by mutableStateOf(loadColors("eigeneFarben", emptyList()))
        private set

    /** Die drei Stärken-Stufen der Leiste je Stift/Textmarker/Form (Größen in Seiteneinheiten). */
    var presetVersion by mutableIntStateOf(0)
        private set

    var favorites by mutableStateOf(loadFavorites())
        private set

    /** Füllung: Grundfarbe (0 = keine) und Deckkraft. */
    var fillBase by mutableIntStateOf(prefs.getInt("fuellBasis", 0))
        private set
    var fillAlpha by mutableFloatStateOf(prefs.getFloat("fuellDeckkraft", 0.35f))
        private set

    /** Aktuelle Auswahl auf der Zeichenfläche (für die Aktionsleiste). */
    var selection by mutableStateOf<SelectionInfo?>(null)
        private set

    /** Interne Zwischenablage für Kopieren/Einfügen von Elementen. */
    var clipboard by mutableStateOf<List<Item>>(emptyList())
        private set

    val format: PageFormat get() = document.format

    private data class Snapshot(
        val format: PageFormat, val items: List<Item>, val pages: Int, val style: PageStyle, val templates: List<PageTemplate>,
    )

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()
    private var committed = snapshot()
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private var saveJob: Job? = null

    private fun snapshot() = Snapshot(document.format, document.items.toList(), document.pageCount, document.pageStyle, document.templates.toList())

    private fun load(): SketchDocument =
        runCatching { file.openRead().use { SketchDocument.readFrom(it) } }.getOrElse {
            SketchDocument(pageStyle = PageStyle.entries.getOrElse(prefs.getInt("seitenstil", 0)) { PageStyle.PAGES })
        }

    // -----------------------------------------------------------------------------------------
    // Notizen und Ordner
    // -----------------------------------------------------------------------------------------

    fun openLibrary() {
        writeCurrentNow()
        refreshNoteThumb(currentNoteId)
        showLibrary = true
    }

    fun closeLibrary() { showLibrary = false }

    fun selectLibraryFolder(id: String?) { libraryFolder = id }

    /** Andere Notiz öffnen: aktuelle sofort sichern, neue laden, Rückgängig-Verlauf neu beginnen. */
    fun openNote(id: String) {
        if (id != currentNoteId) {
            writeCurrentNow()
            refreshNoteThumb(currentNoteId)
            val doc = runCatching { store.file(id).inputStream().use { SketchDocument.readFrom(it) } }.getOrElse { SketchDocument() }
            saveJob?.cancel()
            currentNoteId = id
            file = AtomicFile(store.file(id))
            prefs.edit().putString("aktuelleNotiz", id).apply()
            document.replaceWith(doc)
            document.normalizeTemplates(defaultTemplate())
            undoStack.clear(); redoStack.clear()
            committed = snapshot()
            selectedPages = emptySet()
            openCounter++
            changed()
        }
        showLibrary = false
    }

    /** Neue Notiz im gewählten Ordner, gleich geöffnet. */
    fun newNote(folderId: String? = libraryFolder) {
        val doc = SketchDocument(
            pageStyle = PageStyle.entries.getOrElse(prefs.getInt("seitenstil", 0)) { PageStyle.PAGES },
            templates = mutableListOf(defaultTemplate()),
        )
        val n = store.create("Notiz ${notes.size + 1}", folderId, doc)
        notes = store.notes()
        openNote(n.id)
    }

    /** Meldung nach einem Import: [ok] = Notiz geöffnet (kurze Leiste unten), sonst Fehlerdialog. */
    class ImportNotice(val ok: Boolean, val text: String)

    /** Gerade läuft ein Import (Fortschrittsanzeige). */
    var importBusy by mutableStateOf(false)
        private set
    var importNotice by mutableStateOf<ImportNotice?>(null)

    /**
     * Import starten, der unabhängig von der Oberfläche zu Ende läuft (sie kann sich dabei neu aufbauen,
     * z. B. wenn die App über „Teilen“ startet).
     */
    fun requestImport(uri: android.net.Uri) {
        importBusy = true
        viewModelScope.launch {
            val text = try { importSdocx(uri) } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                "Datei konnte nicht geöffnet werden: ${t.message ?: t.javaClass.simpleName}"
            } finally { importBusy = false }
            importNotice = ImportNotice(!text.startsWith("Datei konnte nicht"), text)
        }
    }

    /**
     * Samsung-Notes-Datei (`.sdocx`) als neue Notiz übernehmen und öffnen. Liefert eine Meldung für die Leiste unten.
     */
    suspend fun importSdocx(uri: android.net.Uri): String {
        val app = getApplication<Application>()
        val name = runCatching {
            app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = app.contentResolver.openInputStream(uri)?.use { input ->
                    // Schutz vor riesigen Dateien
                    val buf = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(64 * 1024)
                    while (true) {
                        val r = input.read(chunk); if (r < 0) break
                        buf.write(chunk, 0, r)
                        require(buf.size() <= MAX_IMPORT_BYTES) { "Datei ist zu groß" }
                    }
                    buf.toByteArray()
                } ?: error("Datei lässt sich nicht lesen")
                de.nachhilfemanager.skizze.export.SdocxImport.read(bytes)
            }
        }
        return result.fold(
            onSuccess = { r ->
                r.document.changeStyle(PageStyle.entries.getOrElse(prefs.getInt("seitenstil", 0)) { PageStyle.PAGES })
                val title = name?.removeSuffix(".sdocx")?.removeSuffix(".SDOCX")?.trim()?.takeIf { it.isNotEmpty() } ?: "Importierte Notiz"
                // Samsungs Papier (PDF/Bild) als eigene Vorlage aller Seiten – so sieht es aus wie dort
                val paper = r.paper
                if (paper != null && r.paperName != null) {
                    val file = File(templateDir, "vorlage_${System.currentTimeMillis()}.png")
                    val ok = withContext(Dispatchers.IO) {
                        runCatching { TemplateImport.importBytes(app, r.paperName, paper, file, r.document.format) }.getOrDefault(false)
                    }
                    if (ok) {
                        for (k in r.document.templates.indices) r.document.templates[k] = r.document.templates[k].copy(custom = file.name)
                        customTemplates = listTemplates()
                        withContext(Dispatchers.IO) { TemplateImport.thumbnail(file) }?.let { templateThumbs = templateThumbs + (file.name to it) }
                    }
                }
                val n = store.create(title, libraryFolder, r.document)
                notes = store.notes()
                openNote(n.id)
                refreshNoteThumb(n.id)
                if (r.strokes == 0) "„$title“ geöffnet – keine Handschrift gefunden (Text und Bilder werden nicht übernommen)"
                else "„$title“ importiert: ${r.pages} ${if (r.pages == 1) "Seite" else "Seiten"}, ${r.strokes} Striche"
            },
            onFailure = {
                val why = when (it) {
                    is SecurityException -> "keine Leseberechtigung für die Datei"
                    is java.util.zip.ZipException -> "das ist keine Samsung-Notes-Datei (.sdocx)"
                    else -> it.message ?: it.javaClass.simpleName
                }
                "Datei konnte nicht geöffnet werden: $why" + (name?.let { n -> "\n\nDatei: $n" } ?: "")
            },
        )
    }

    fun renameNote(id: String, title: String) { store.update(id) { it.copy(title = title.trim().ifEmpty { it.title }) }; notes = store.notes() }

    fun setCover(id: String, color: Int, icon: Int) { store.update(id) { it.copy(coverColor = color, coverIcon = icon) }; notes = store.notes() }

    fun moveNote(id: String, folderId: String?) { store.update(id) { it.copy(folderId = folderId) }; notes = store.notes() }

    fun deleteNote(id: String) {
        if (id == currentNoteId) {
            val other = notes.firstOrNull { it.id != id }
            if (other != null) openNote(other.id) else newNote(null)
            showLibrary = true
        }
        store.delete(id)
        notes = store.notes()
        noteThumbs = noteThumbs - id
    }

    fun createFolder(name: String, color: Int): FolderInfo { val f = store.createFolder(name, color); folders = store.folders(); return f }
    fun renameFolder(id: String, name: String) { store.updateFolder(id) { it.copy(name = name.trim().ifEmpty { it.name }) }; folders = store.folders() }
    fun recolorFolder(id: String, color: Int) { store.updateFolder(id) { it.copy(color = color) }; folders = store.folders() }
    fun deleteFolder(id: String) {
        store.deleteFolder(id)
        if (libraryFolder == id) libraryFolder = null
        folders = store.folders(); notes = store.notes()
    }

    /** Aktuelle Notiz sofort schreiben (beim Wechseln, synchron, damit nichts verloren geht). */
    private fun writeCurrentNow() {
        saveJob?.cancel()
        val out = file.startWrite()
        try { document.writeTo(out); file.finishWrite(out) } catch (t: Throwable) { file.failWrite(out) }
        store.touch(currentNoteId)
        notes = store.notes()
    }

    private fun refreshNoteThumb(id: String) {
        val copy = if (id == currentNoteId) exportCopy() else return
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                val w = copy.format.width.toFloat(); val h = copy.format.height.toFloat()
                runCatching { NotesExport.renderItems(copy.itemsOnPage(0), floatArrayOf(0f, 0f, w, h), maxSide = 480, transparent = true) }.getOrNull()
            }
            if (bmp != null) {
                withContext(Dispatchers.IO) { runCatching { store.thumbnail(id).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
                noteThumbs = noteThumbs + (id to bmp)
            } else {
                store.thumbnail(id).delete()
                noteThumbs = noteThumbs - id
            }
        }
    }

    private fun loadNoteThumbs() {
        viewModelScope.launch {
            val ids = notes.map { it.id }
            val map = withContext(Dispatchers.IO) { ids.associateWith { id -> store.thumbnail(id).takeIf { it.exists() }?.let { TemplateImport.load(it) } } }
            noteThumbs = map.filterValues { it != null }.mapValues { it.value!! }
        }
    }

    /** Vorlage der ersten Seite einer Notiz (für die Karte auf der Startseite). */
    fun firstTemplateOf(id: String): PageTemplate =
        if (id == currentNoteId) document.templateOf(0)
        else runCatching { store.file(id).inputStream().use { SketchDocument.readFrom(it).templateOf(0) } }.getOrDefault(defaultTemplate())

    // -----------------------------------------------------------------------------------------
    // Bearbeiten
    // -----------------------------------------------------------------------------------------

    /** Die Zeichenfläche hat das Dokument verändert. */
    fun onEdited() = commit()

    fun onSelectionChanged(info: SelectionInfo?) { selection = info }

    fun clear() {
        if (document.isEmpty) return
        document.items.clear()
        commit()
    }

    /** Seitenformat wechseln; jedes Element bleibt auf seiner Seite, was danach außerhalb liegt, wird entfernt. */
    fun setFormat(newFormat: PageFormat) {
        if (newFormat == document.format) return
        val moved = document.items.map { remap(it, newFormat) }
        document.items.clear()
        document.items.addAll(moved)
        document.format = newFormat
        document.items.removeAll { isOutside(it, newFormat) }
        commit()
    }

    fun itemsOutside(newFormat: PageFormat): Int = document.items.count { isOutside(remap(it, newFormat), newFormat) }

    private fun remap(item: Item, f: PageFormat): Item {
        val k = document.pageOf(item)
        val dy = k * (f.height - document.format.height).toFloat()
        return if (k == 0 || dy == 0f) item else item.transformed(de.nachhilfemanager.skizze.model.Affine.translate(0f, dy))
    }

    private fun isOutside(item: Item, f: PageFormat): Boolean {
        val b = ItemRender.bounds(ItemRender.strokes(item))
        val step = f.height + document.gap
        val k = ((b[1] + b[3]) / 2f / step).toInt().coerceIn(0, document.pageCount - 1)
        return b[0] > f.width || b[1] - k * step > f.height
    }

    // -----------------------------------------------------------------------------------------
    // Seiten
    // -----------------------------------------------------------------------------------------

    /** In der Seitenleiste ausgewählte Seiten (leer = Vorlagen gelten für alle Seiten). */
    var selectedPages by mutableStateOf<Set<Int>>(emptySet())
        private set

    /** Seitenleiste links sichtbar. */
    var showPageBar by mutableStateOf(prefs.getBoolean("seitenleiste", false))
        private set

    fun togglePageBar() { showPageBar = !showPageBar; prefs.edit().putBoolean("seitenleiste", showPageBar).apply(); if (showPageBar) refreshPageThumbs() }

    fun selectPage(k: Int, add: Boolean = false) {
        selectedPages = if (add) { if (k in selectedPages) selectedPages - k else selectedPages + k } else setOf(k)
    }

    fun clearPageSelection() { selectedPages = emptySet() }

    /** Seiten, für die eine Vorlagenwahl gilt. */
    private fun targetPages(): List<Int> =
        selectedPages.filter { it in 0 until document.pageCount }.ifEmpty { (0 until document.pageCount).toList() }

    /** Vorlage, die das Seiten-Menü als gewählt zeigt (erste Zielseite). */
    val shownTemplate: PageTemplate get() { @Suppress("UNUSED_EXPRESSION") version; return document.templateOf(targetPages().first()) }

    /** Beschriftung, wofür die Vorlagenwahl gilt. */
    fun templateTargetLabel(): String {
        val t = selectedPages.filter { it in 0 until document.pageCount }.sorted()
        return when {
            t.isEmpty() -> if (document.pageCount == 1) "für die Seite" else "für alle ${document.pageCount} Seiten"
            t.size == 1 -> "für Seite ${t[0] + 1}"
            else -> "für ${t.size} Seiten"
        }
    }

    private fun defaultTemplate() = PageTemplate(background, customTemplate)

    fun addPage() = addPageAfter(document.pageCount - 1)

    fun addPageAfter(k: Int) {
        if (document.pageCount >= SketchDocument.MAX_PAGES) return
        document.normalizeTemplates(defaultTemplate())
        document.insertPage(k)
        selectedPages = setOf(k + 1)
        commit()
    }

    fun itemsOnPage(k: Int): Int = document.itemsOnPage(k).size

    /** Elemente auf der letzten Seite (für die Rückfrage beim Entfernen). */
    fun itemsOnLastPage(): Int = itemsOnPage(document.pageCount - 1)

    fun removeLastPage() = deletePage(document.pageCount - 1)

    fun deletePage(k: Int) {
        if (document.pageCount <= 1) return
        document.normalizeTemplates(defaultTemplate())
        document.deletePage(k)
        selectedPages = setOf(k.coerceAtMost(document.pageCount - 1))
        commit()
    }

    /** Seite [k] eine Stelle nach oben (−1) oder unten (+1) verschieben. */
    fun movePage(k: Int, dir: Int) {
        val to = k + dir
        if (to !in 0 until document.pageCount) return
        document.normalizeTemplates(defaultTemplate())
        document.swapPages(k, to)
        selectedPages = setOf(to)
        commit()
    }

    // --- Vorschaubilder der Seiten (Seitenleiste) ---

    var pageThumbs by mutableStateOf<Map<Int, Bitmap>>(emptyMap())
        private set
    private var thumbJob: Job? = null

    /** Zuletzt gezeichnete Elemente je Seite – unveränderte Seiten behalten ihr Vorschaubild. */
    private var thumbItems: List<List<Item>> = emptyList()
    private var thumbWidth = 0
    /** Seite je Element (Berechnung der Umrisse ist bei vielen Strichen teuer). */
    private val pageOfCache = java.util.IdentityHashMap<Item, Int>()
    private var pageOfKey = Triple(0f, 0f, 0)

    private fun pageBuckets(doc: SketchDocument): List<List<Item>> {
        val key = Triple(doc.format.height.toFloat(), doc.gap, doc.pageCount)
        if (key != pageOfKey) { pageOfCache.clear(); pageOfKey = key }
        val present = java.util.IdentityHashMap<Item, Boolean>()
        val buckets = List(doc.pageCount) { ArrayList<Item>() }
        for (item in doc.items) {
            present[item] = true
            val k = pageOfCache.getOrPut(item) { doc.pageOf(item) }.coerceIn(0, doc.pageCount - 1)
            buckets[k] += item
        }
        pageOfCache.keys.retainAll { present.containsKey(it) }
        return buckets
    }

    fun refreshPageThumbs() {
        if (!showPageBar) return
        thumbJob?.cancel()
        val copy = exportCopy()
        val buckets = pageBuckets(copy)
        thumbJob = viewModelScope.launch {
            delay(250)
            val w = copy.format.width.toFloat(); val h = copy.format.height.toFloat()
            val old = pageThumbs
            val oldItems = if (thumbWidth == copy.format.width) thumbItems else emptyList()
            val map = withContext(Dispatchers.Default) {
                (0 until copy.pageCount).associateWith { k ->
                    val items = buckets[k]
                    val prev = oldItems.getOrNull(k)
                    if (prev != null && prev.size == items.size && items.indices.all { prev[it] === items[it] } && (old.containsKey(k) || items.isEmpty())) {
                        old[k]
                    } else {
                        val top = copy.pageTop(k)
                        runCatching { NotesExport.renderItems(items, floatArrayOf(0f, top, w, top + h), maxSide = 720, transparent = true) }.getOrNull()
                    }
                }
            }
            thumbItems = buckets
            thumbWidth = copy.format.width
            pageThumbs = map.filterValues { it != null }.mapValues { it.value!! }
        }
    }

    fun changePageStyle(style: PageStyle) {
        if (style == document.pageStyle) return
        document.changeStyle(style)
        prefs.edit().putInt("seitenstil", style.ordinal).apply()
        commit()
    }

    fun selectPageColor(c: Int) { pageColor = c; prefs.edit().putInt("papierfarbe", c).apply() }

    fun changeToolbarBottom(v: Boolean) {
        toolbarBottom = v
        barX = -1f; barY = -1f
        prefs.edit().putBoolean("leisteUnten", v).remove("leisteX").remove("leisteY").apply()
    }

    /** Position der schwebenden Leiste (Anteil der Bildschirmbreite/-höhe für die linke obere Ecke; −1 = Standard). */
    var barX by mutableFloatStateOf(prefs.getFloat("leisteX", -1f))
        private set
    var barY by mutableFloatStateOf(prefs.getFloat("leisteY", -1f))
        private set

    fun setBarPosition(x: Float, y: Float) {
        barX = x; barY = y
        prefs.edit().putFloat("leisteX", x).putFloat("leisteY", y).apply()
    }

    fun selectColorSet(i: Int) { colorSet = i.coerceIn(0, COLOR_SETS.size - 1); prefs.edit().putInt("farbsatz", colorSet).apply() }

    /** Endlosseite: wird unten weitergeschrieben, wächst die Seite mit (wie in Samsung Notes). */
    private val bottomCache = java.util.IdentityHashMap<Item, Float>()

    private fun extendEndless() {
        if (document.pageStyle != PageStyle.ENDLESS) return
        val present = java.util.IdentityHashMap<Item, Boolean>()
        val bottom = document.items.maxOfOrNull { item ->
            present[item] = true
            bottomCache.getOrPut(item) { ItemRender.bounds(ItemRender.strokes(item))[3] }
        } ?: return
        bottomCache.keys.retainAll { present.containsKey(it) }
        while (document.pageCount < SketchDocument.MAX_PAGES && bottom > document.sheetHeight - document.pageHeight * 0.3f) {
            document.pageCount++
        }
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
        document.pageCount = s.pages
        document.pageStyle = s.style
        document.templates.clear(); document.templates.addAll(s.templates)
        document.items.clear()
        document.items.addAll(s.items)
        document.ensureIdsAbove(s.items.maxOfOrNull { it.id } ?: 0L)
        committed = s
        changed()
    }

    private fun commit() {
        extendEndless()
        document.normalizeTemplates(defaultTemplate())
        undoStack.addLast(committed)
        while (undoStack.size > MAX_UNDO) undoStack.removeFirst()
        redoStack.clear()
        committed = snapshot()
        changed()
    }

    private fun changed() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
        empty = document.isEmpty
        if (selectedPages.any { it >= document.pageCount }) selectedPages = selectedPages.filter { it < document.pageCount }.toSet()
        refreshTemplateBitmaps()
        refreshPageThumbs()
        pageCount = document.pageCount
        pageStyle = document.pageStyle
        version++
        scheduleSave()
    }

    fun copyToClipboard(items: List<Item>) { if (items.isNotEmpty()) clipboard = items }

    // -----------------------------------------------------------------------------------------
    // Werkzeuge
    // -----------------------------------------------------------------------------------------

    private fun update(c: ToolConfig) {
        config = c
        prefs.edit()
            .putInt("werkzeug", c.tool.ordinal)
            .putInt("stiftart", c.penType.ordinal)
            .putInt("farbe_${c.penType.name}", c.penColor)
            .putFloat("groesse_${c.penType.name}", c.penSize)
            .putInt("markerFarbe", c.highlighterColor)
            .putFloat("markerGroesse", c.highlighterSize)
            .putFloat("markerDeckkraft", c.highlighterAlpha)
            .putInt("radierModus", c.eraserMode.ordinal)
            .putFloat("radierGroesse", c.eraserSize)
            .putBoolean("nurMarker", c.eraseHighlighterOnly)
            .putBoolean("formenRadieren", c.eraseShapes)
            .putInt("auswahlModus", c.selectMode.ordinal)
            .putInt("form", c.shapeTool.ordinal)
            .putInt("formFarbe", c.shapeColor)
            .putFloat("formBreite", c.shapeWidth)
            .putInt("formFuellung", c.shapeFill)
            .putBoolean("autoFormen", c.autoShape)
            .putBoolean("nurStift", c.stylusOnly)
            .putBoolean("zoomSperre", c.zoomLocked)
            .putBoolean("hilfslinien", c.guides)
            .putBoolean("autoAusrichten", c.autoAlign)
            .putInt("laserFarbe", c.laserColor)
            .putBoolean("markerGerade", c.highlighterStraight)
            .putBoolean("schnellSchreiben", c.fastInk)
            .putBoolean("schwebeVorschau", c.hoverPreview)
            .putBoolean("stiftPopup", c.penPopup)
            .apply()
    }

    fun selectTool(t: Tool) = update(config.copy(tool = t, readMode = false))

    /** Stiftart wechseln – jede Stiftart behält ihre eigene Farbe und Größe. */
    fun selectPenType(p: PenType) = update(
        config.copy(
            tool = Tool.PEN,
            penType = p,
            penColor = prefs.getInt("farbe_${p.name}", config.penColor),
            penSize = prefs.getFloat("groesse_${p.name}", defaultSize(p)),
        ),
    )

    fun setPenColor(c: Int) = update(config.copy(penColor = c))
    fun setPenSize(s: Float) = update(config.copy(penSize = s))
    fun setHighlighterColor(c: Int) = update(config.copy(highlighterColor = c))
    fun setHighlighterSize(s: Float) = update(config.copy(highlighterSize = s))
    fun setHighlighterAlpha(a: Float) = update(config.copy(highlighterAlpha = a.coerceIn(0.15f, 0.8f)))
    fun setEraserMode(m: EraserMode) = update(config.copy(eraserMode = m))
    fun setEraserSize(s: Float) = update(config.copy(eraserSize = s))
    fun setEraseHighlighterOnly(v: Boolean) = update(config.copy(eraseHighlighterOnly = v))
    fun setEraseShapes(v: Boolean) = update(config.copy(eraseShapes = v))
    fun setSelectMode(m: SelectMode) = update(config.copy(selectMode = m))
    fun setShapeTool(t: ShapeTool) = update(config.copy(shapeTool = t, tool = Tool.SHAPES))
    fun setShapeColor(c: Int) = update(config.copy(shapeColor = c))
    fun setShapeWidth(w: Float) = update(config.copy(shapeWidth = w))
    fun setAutoShape(v: Boolean) = update(config.copy(autoShape = v))
    fun changeStylusOnly(v: Boolean) = update(config.copy(stylusOnly = v))
    fun toggleZoomLock() = update(config.copy(zoomLocked = !config.zoomLocked))
    fun toggleReadMode() = update(config.copy(readMode = !config.readMode, padActive = false))
    fun setGuides(v: Boolean) = update(config.copy(guides = v))
    fun setAutoAlign(v: Boolean) = update(config.copy(autoAlign = v))
    fun setLaserColor(c: Int) = update(config.copy(laserColor = c))
    fun setHighlighterStraight(v: Boolean) = update(config.copy(highlighterStraight = v))
    fun setFastInk(v: Boolean) = update(config.copy(fastInk = v))
    fun setHoverPreview(v: Boolean) = update(config.copy(hoverPreview = v))
    fun setPenPopup(v: Boolean) = update(config.copy(penPopup = v))
    fun setRuler(k: RulerKind) = update(config.copy(ruler = k))
    fun setRulerLocked(v: Boolean) = update(config.copy(rulerLocked = v))

    /** Pipette: das nächste Antippen auf der Seite übernimmt die Farbe für das aktive Werkzeug. */
    fun startColorPick() = update(config.copy(pickColor = true, readMode = false))
    fun cancelColorPick() { if (config.pickColor) update(config.copy(pickColor = false)) }

    fun colorPicked(color: Int) {
        update(config.copy(pickColor = false))
        quickColor(color or 0xFF000000.toInt())
    }

    /** Schreibfeld öffnen/schließen (zum Schreiben wird der Stift aktiviert). */
    fun setPadActive(v: Boolean) = update(
        config.copy(padActive = v, tool = if (v) Tool.PEN else config.tool, penType = if (v && config.penType == PenType.TEXTMARKER) PenType.STIFT else config.penType, readMode = false),
    )

    fun setFill(base: Int, alpha: Float = fillAlpha) {
        fillBase = base; fillAlpha = alpha.coerceIn(0.1f, 1f)
        prefs.edit().putInt("fuellBasis", base).putFloat("fuellDeckkraft", fillAlpha).apply()
        update(config.copy(shapeFill = fillColor(base, fillAlpha)))
    }

    fun changeExportTemplate(v: Boolean) { exportTemplate = v; prefs.edit().putBoolean("vorlageExport", v).apply() }

    fun changeMarkShapes(v: Boolean) { markShapes = v; prefs.edit().putBoolean("formenMarkieren", v).apply() }

    /** Farbe aus der Schnellwahl für das aktive Werkzeug. */
    fun quickColor(c: Int) = when (config.tool) {
        Tool.HIGHLIGHTER -> setHighlighterColor(c)
        Tool.SHAPES -> setShapeColor(c)
        Tool.LASER -> setLaserColor(c)
        else -> { if (config.tool != Tool.PEN) selectTool(Tool.PEN); setPenColor(c) }
    }

    // --- Stärken-Stufen und Größe 0–100 -------------------------------------------------------

    /** Schlüssel der Stärken-Stufen des aktiven Werkzeugs. */
    private fun sizeKey(): String = when (config.tool) {
        Tool.HIGHLIGHTER -> "marker"
        Tool.SHAPES -> "form"
        else -> "stift_${config.penType.name}"
    }

    private fun sizeRange(): ClosedFloatingPointRange<Float> = when (config.tool) {
        Tool.HIGHLIGHTER -> sizeRangeFor(PenType.TEXTMARKER)
        Tool.SHAPES -> SHAPE_RANGE
        else -> sizeRangeFor(config.penType)
    }

    /** Größe des aktiven Werkzeugs als Wert 0–100 (wie der Regler in Samsung Notes). */
    fun currentPercent(): Int = toPercent(currentSize(), sizeRange())

    fun setPercent(p: Int) = applySize(fromPercent(p, sizeRange()))

    fun percentOf(size: Float): Int = toPercent(size, sizeRange())

    /** Die drei Stufen der Leiste; vom Nutzer festgelegt und gespeichert. */
    fun sizePresets(): List<Float> {
        @Suppress("UNUSED_EXPRESSION") presetVersion
        val key = sizeKey()
        val defaults = defaultPresets()
        return List(3) { prefs.getFloat("stufe_${key}_$it", defaults[it]) }
    }

    private fun defaultPresets(): List<Float> = when (config.tool) {
        Tool.HIGHLIGHTER -> HIGHLIGHTER_PRESETS
        Tool.SHAPES -> SHAPE_PRESETS
        else -> when (config.penType) {
            PenType.PINSEL -> listOf(3f, 6f, 12f)
            PenType.FUELLER -> listOf(1.5f, 3f, 5f)
            PenType.KALLIGRAFIE -> listOf(2.5f, 4f, 7f)
            else -> PEN_PRESETS
        }
    }

    /** Stufe [index] auf Wert 0–100 setzen und gleich anwenden. */
    fun setPreset(index: Int, percent: Int) {
        val size = fromPercent(percent, sizeRange())
        prefs.edit().putFloat("stufe_${sizeKey()}_$index", size).apply()
        presetVersion++
        applySize(size)
    }

    fun currentSize(): Float = when (config.tool) {
        Tool.HIGHLIGHTER -> config.highlighterSize
        Tool.SHAPES -> config.shapeWidth
        else -> config.penSize
    }

    private fun applySize(s: Float) = when (config.tool) {
        Tool.HIGHLIGHTER -> setHighlighterSize(s)
        Tool.SHAPES -> setShapeWidth(s)
        else -> setPenSize(s)
    }

    fun quickSize(s: Float) = when (config.tool) {
        Tool.HIGHLIGHTER -> setHighlighterSize(s)
        Tool.SHAPES -> setShapeWidth(s)
        else -> { if (config.tool != Tool.PEN) selectTool(Tool.PEN); setPenSize(s) }
    }

    // --- Vier feste Farben + eigene Farben ---------------------------------------------------

    private fun slotKey(): String? = when (config.tool) {
        Tool.HIGHLIGHTER -> "marker"
        Tool.SHAPES -> "form"
        Tool.LASER, Tool.ERASER, Tool.SELECT -> null
        else -> "stift"
    }

    /** Die vier Farben der Leiste für das aktive Werkzeug (Laserpointer: feste Farben). */
    fun slots(): List<Int> = if (config.tool == Tool.LASER) LASER_COLORS else colorSlots[slotKey() ?: "stift"].orEmpty()

    /** Farbe im Platz [index] festlegen und gleich benutzen. Die Reihenfolge der anderen bleibt. */
    fun setSlot(index: Int, color: Int) {
        val key = slotKey() ?: return
        val list = colorSlots.getValue(key).toMutableList()
        if (index !in list.indices) return
        list[index] = color or 0xFF000000.toInt()
        colorSlots = colorSlots + (key to list)
        prefs.edit().putString("farben_$key", list.joinToString(",")).apply()
        quickColor(list[index])
    }

    fun addCustomColor(c: Int) {
        val v = c or 0xFF000000.toInt()
        if (v in customColors) return
        customColors = (customColors + v).takeLast(MAX_CUSTOM_COLORS)
        prefs.edit().putString("eigeneFarben", customColors.joinToString(",")).apply()
    }

    fun removeCustomColor(c: Int) {
        customColors = customColors - c
        prefs.edit().putString("eigeneFarben", customColors.joinToString(",")).apply()
    }

    private fun loadSlots(key: String): List<Int> {
        val default = when (key) {
            "marker" -> HIGHLIGHTER_COLORS.take(4)
            else -> DEFAULT_PEN_RECENTS.take(4)
        }
        val saved = loadColors("farben_$key", default)
        return if (saved.size == 4) saved else default
    }

    fun addFavorite() {
        val f = PenFavorite(config.penType, config.penColor, config.penSize)
        if (f in favorites) return
        favorites = (favorites + f).takeLast(MAX_FAVORITES)
        saveFavorites()
    }

    fun removeFavorite(f: PenFavorite) { favorites = favorites - f; saveFavorites() }

    fun applyFavorite(f: PenFavorite) {
        update(config.copy(tool = Tool.PEN, penType = f.pen, penColor = f.color, penSize = f.size))
    }

    /** Eingebaute Vorlage für die gewählten Seiten (oder alle) – merkt sie auch als Vorgabe für neue Seiten. */
    fun selectBackground(b: PageBackground) {
        background = b
        customTemplate = null
        prefs.edit().putInt("hintergrund", b.ordinal).putString("eigeneVorlage", null).apply()
        document.normalizeTemplates(defaultTemplate())
        for (k in targetPages()) document.templates[k] = PageTemplate(b, null)
        commit()
    }

    // --- Objekte-Bibliothek (wie die Elemente in GoodNotes) ---------------------------------

    private val library = ObjectLibrary(File(app.filesDir, "objekte"))

    var objects by mutableStateOf(library.list())
        private set

    var objectThumbs by mutableStateOf<Map<String, Bitmap>>(emptyMap())
        private set

    private fun loadObjectThumbs() {
        viewModelScope.launch {
            val list = objects
            val thumbs = withContext(Dispatchers.IO) {
                list.associate { o -> o.id to TemplateImport.load(library.thumbnailFile(o.id)) }
            }
            objectThumbs = thumbs.filterValues { it != null }.mapValues { it.value!! }
        }
    }

    /** Ausgewähltes als Objekt speichern (mit Vorschaubild). */
    fun saveObject(name: String, items: List<Item>) {
        if (items.isEmpty()) return
        val obj = library.save(name, items)
        objects = library.list()
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) { runCatching { NotesExport.renderItems(library.load(obj.id), maxSide = 360) }.getOrNull() }
            if (bmp != null) {
                withContext(Dispatchers.IO) { runCatching { library.thumbnailFile(obj.id).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
                objectThumbs = objectThumbs + (obj.id to bmp)
            }
        }
    }

    /** Elemente eines Objekts zum Einfügen (rückt in der Liste nach vorne). */
    fun takeObject(id: String): List<Item> {
        val items = library.load(id)
        if (items.isNotEmpty()) { library.touch(id); objects = library.list() }
        return items
    }

    fun renameObject(id: String, name: String) { library.rename(id, name); objects = library.list() }

    fun deleteObject(id: String) { library.delete(id); objects = library.list(); objectThumbs = objectThumbs - id }

    /** Zuletzt benutzte Notizzettel-Farbe. */
    var lastStickyColor by mutableIntStateOf(prefs.getInt("zettelFarbe", de.nachhilfemanager.skizze.model.StickyItem.COLORS[0]))
        private set

    fun rememberStickyColor(c: Int) { lastStickyColor = c; prefs.edit().putInt("zettelFarbe", c).apply() }

    /** Vorschlag für den Namen eines neuen Objekts. */
    fun nextObjectName(): String = "Objekt ${objects.size + 1}"

    // --- Eigene Seitenvorlagen (Bild oder PDF, z. B. aus Samsung Notes als PDF geteilt) ------

    private val templateDir = File(app.filesDir, "vorlagen").apply { mkdirs() }

    /** Dateinamen der eigenen Vorlagen (neueste zuletzt). */
    var customTemplates by mutableStateOf(listTemplates())
        private set

    /** Gewählte eigene Vorlage (überdeckt die eingebaute Vorlage) oder null. */
    var customTemplate by mutableStateOf(prefs.getString("eigeneVorlage", null)?.takeIf { File(templateDir, it).exists() })
        private set

    /** Bilder der eigenen Vorlagen, die auf Seiten benutzt werden (Name → Bild). */
    var templateBitmaps by mutableStateOf<Map<String, Bitmap>>(emptyMap())
        private set

    private fun refreshTemplateBitmaps() {
        val used = document.templates.mapNotNull { it.custom }.toSet()
        val missing = used - templateBitmaps.keys
        if (missing.isEmpty() && templateBitmaps.keys.all { it in used }) return
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { missing.associateWith { TemplateImport.load(File(templateDir, it)) } }
            templateBitmaps = (templateBitmaps.filterKeys { it in used } + loaded.filterValues { it != null }.mapValues { it.value!! })
        }
    }

    /** Kleine Vorschaubilder der eigenen Vorlagen. */
    var templateThumbs by mutableStateOf<Map<String, Bitmap>>(emptyMap())
        private set

    init {
        loadObjectThumbs()
        loadNoteThumbs()
        viewModelScope.launch {
            val thumbs = withContext(Dispatchers.IO) { customTemplates.associateWith { TemplateImport.thumbnail(File(templateDir, it)) } }
            templateThumbs = thumbs.filterValues { it != null }.mapValues { it.value!! }
        }
        // Ältere Skizzen ohne Vorlage je Seite: die bisher gewählte Vorlage für alle Seiten übernehmen
        document.normalizeTemplates(PageTemplate(background, customTemplate))
        committed = snapshot()
        refreshTemplateBitmaps()
    }

    private fun listTemplates(): List<String> =
        templateDir.listFiles()?.filter { it.name.endsWith(".png") }?.sortedBy { it.lastModified() }?.map { it.name }.orEmpty()

    /** Eigene Vorlage für die gewählten Seiten (oder alle); null = zurück zur eingebauten Vorlage. */
    fun selectCustomTemplate(name: String?) {
        if (name == null) { selectBackground(background); return }
        customTemplate = name
        prefs.edit().putString("eigeneVorlage", name).apply()
        document.normalizeTemplates(defaultTemplate())
        for (k in targetPages()) document.templates[k] = PageTemplate(document.templateOf(k).background, name)
        commit()
    }

    /** Bild oder PDF (erste Seite) als eigene Vorlage übernehmen und gleich benutzen. */
    suspend fun importTemplate(uri: android.net.Uri, format: PageFormat = document.format): Boolean {
        val name = "vorlage_${System.currentTimeMillis()}.png"
        val file = File(templateDir, name)
        val ok = withContext(Dispatchers.IO) {
            runCatching { TemplateImport.import(getApplication(), uri, file, format) }.getOrDefault(false)
        }
        if (!ok) return false
        customTemplates = listTemplates()
        withContext(Dispatchers.IO) { TemplateImport.thumbnail(file) }?.let { templateThumbs = templateThumbs + (name to it) }
        selectCustomTemplate(name)
        return true
    }

    fun deleteCustomTemplate(name: String) {
        File(templateDir, name).delete()
        if (customTemplate == name) customTemplate = null
        // Seiten mit dieser Vorlage bekommen wieder ihre eingebaute Vorlage
        if (document.templates.any { it.custom == name }) {
            for (k in document.templates.indices) if (document.templates[k].custom == name) document.templates[k] = document.templates[k].copy(custom = null)
            commit()
        }
        customTemplates = listTemplates()
        templateThumbs = templateThumbs - name
    }

    fun hideNotesHint() { showNotesHint = false; prefs.edit().putBoolean("hinweisNotes", false).apply() }
    fun changeShowNotesHint(v: Boolean) { showNotesHint = v; prefs.edit().putBoolean("hinweisNotes", v).apply() }

    private fun loadColors(key: String, default: List<Int>): List<Int> =
        prefs.getString(key, null)?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.isNotEmpty() } ?: default

    private fun saveFavorites() {
        prefs.edit().putString("favoriten", favorites.joinToString(";") { "${it.pen.ordinal}:${it.color}:${it.size}" }).apply()
    }

    private fun loadFavorites(): List<PenFavorite> =
        prefs.getString("favoriten", null)?.split(';')?.mapNotNull { e ->
            val p = e.split(':')
            if (p.size != 3) null else runCatching {
                PenFavorite(PenType.entries[p[0].toInt()], p[1].toInt(), p[2].toFloat())
            }.getOrNull()
        } ?: emptyList()

    private fun loadConfig(): ToolConfig {
        val pen = PenType.entries.getOrElse(prefs.getInt("stiftart", PenType.STIFT.ordinal)) { PenType.STIFT }
            .let { if (it == PenType.TEXTMARKER) PenType.STIFT else it }
        return ToolConfig(
            tool = Tool.entries.getOrElse(prefs.getInt("werkzeug", 0)) { Tool.PEN }.let { if (it == Tool.SELECT || it == Tool.LASER) Tool.PEN else it },
            penType = pen,
            penColor = prefs.getInt("farbe_${pen.name}", 0xFF000000.toInt()),
            penSize = prefs.getFloat("groesse_${pen.name}", defaultSize(pen)),
            highlighterColor = prefs.getInt("markerFarbe", HIGHLIGHTER_COLORS[0]),
            highlighterSize = prefs.getFloat("markerGroesse", 14f),
            highlighterAlpha = prefs.getFloat("markerDeckkraft", ItemRender.HIGHLIGHT_ALPHA),
            eraserMode = EraserMode.entries.getOrElse(prefs.getInt("radierModus", 0)) { EraserMode.STROKE },
            eraserSize = prefs.getFloat("radierGroesse", 14f),
            eraseHighlighterOnly = prefs.getBoolean("nurMarker", false),
            eraseShapes = prefs.getBoolean("formenRadieren", false),
            selectMode = SelectMode.entries.getOrElse(prefs.getInt("auswahlModus", 0)) { SelectMode.LASSO },
            shapeTool = ShapeTool.entries.getOrElse(prefs.getInt("form", ShapeTool.RECT.ordinal)) { ShapeTool.RECT },
            shapeColor = prefs.getInt("formFarbe", 0xFF000000.toInt()),
            shapeWidth = prefs.getFloat("formBreite", 2f),
            shapeFill = prefs.getInt("formFuellung", 0),
            autoShape = prefs.getBoolean("autoFormen", false),
            stylusOnly = prefs.getBoolean("nurStift", true),
            zoomLocked = prefs.getBoolean("zoomSperre", false),
            guides = prefs.getBoolean("hilfslinien", false),
            autoAlign = prefs.getBoolean("autoAusrichten", false),
            laserColor = prefs.getInt("laserFarbe", 0xFFFF3B30.toInt()),
            highlighterStraight = prefs.getBoolean("markerGerade", false),
            fastInk = prefs.getBoolean("schnellSchreiben", true),
            hoverPreview = prefs.getBoolean("schwebeVorschau", true),
            penPopup = prefs.getBoolean("stiftPopup", true),
        )
    }

    private fun defaultSize(p: PenType) = when (p) {
        PenType.FUELLER -> 3f
        PenType.STIFT -> 2f
        PenType.BLEISTIFT -> 2.5f
        PenType.TEXTMARKER -> 14f
        PenType.PINSEL -> 6f
        PenType.KALLIGRAFIE -> 4f
    }

    // -----------------------------------------------------------------------------------------
    // Speichern & Export
    // -----------------------------------------------------------------------------------------

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(400)
            saveNow()
        }
    }

    suspend fun saveNow() {
        val copy = exportCopy()
        val target = file
        val id = currentNoteId
        withContext(Dispatchers.IO) {
            val out = target.startWrite()
            try {
                copy.writeTo(out)
                target.finishWrite(out)
            } catch (t: Throwable) {
                target.failWrite(out)
            }
            store.touch(id)
        }
        notes = store.notes()
        refreshNoteThumb(id)
    }

    /** Kopie des aktuellen Stands (Export/Speichern laufen im Hintergrund). */
    fun exportCopy(): SketchDocument =
        SketchDocument(document.format, document.items.toMutableList(), document.pageCount, document.pageStyle, document.templates.toMutableList())

    /**
     * Kopie nur mit den Seiten [pages] (in ihrer Reihenfolge, lückenlos hintereinander) – für „Seiten an Samsung
     * Notes“ und „Seiten als Bild kopieren“.
     */
    fun pagesCopy(pages: Collection<Int>): SketchDocument {
        val order = pages.filter { it in 0 until document.pageCount }.distinct().sorted()
        val step = document.format.height + document.gap
        val items = ArrayList<Item>()
        order.forEachIndexed { i, k ->
            val move = de.nachhilfemanager.skizze.model.Affine.translate(0f, (i - k) * step)
            document.itemsOnPage(k).forEach { items += if (i == k) it else it.transformed(move) }
        }
        return SketchDocument(
            document.format, items, order.size.coerceAtLeast(1), document.pageStyle,
            order.map { document.templateOf(it) }.toMutableList(),
        )
    }

    /** Seiten [pages] (null = alle) als PNG in die Galerie; Anzahl der gespeicherten Bilder. */
    suspend fun savePagesAsImages(pages: Collection<Int>?): Int {
        val copy = exportCopy()
        val list = pages?.toList() ?: (0 until copy.pageCount).filter { copy.itemsOnPage(it).isNotEmpty() }
        val title = currentNote?.title ?: "Skizze"
        val color = pageColor
        val templates = templateBitmaps
        return withContext(Dispatchers.Default) {
            NotesExport.savePagesAsImages(getApplication(), copy, list, title, color, templates)
        }
    }

    /** Sind auf den Seiten [pages] Elemente? */
    fun pagesEmpty(pages: Collection<Int>): Boolean = pages.all { document.itemsOnPage(it).isEmpty() }

    suspend fun export(pages: Collection<Int>? = null): NotesExport.Exported {
        val copy = if (pages == null) exportCopy() else pagesCopy(pages)
        val mark = markShapes
        val paper = pageColor
        val templates = exportTemplate
        val title = currentNote?.title?.let { t ->
            if (pages == null) t else t + " – " + pages.sorted().let { p -> if (p.size == 1) "Seite ${p[0] + 1}" else "Seiten " + p.joinToString(", ") { "${it + 1}" } }
        }
        return withContext(Dispatchers.IO) { NotesExport.export(getApplication(), copy, mark, paper, templates, title) }
    }

    companion object {
        const val MAX_UNDO = 200
        const val MAX_IMPORT_BYTES = 64 * 1024 * 1024
        const val RECENT_COUNT = 5
        const val MAX_FAVORITES = 8
        const val MAX_CUSTOM_COLORS = 16
        val SHAPE_RANGE = 0.5f..14f

        /** Größenbereich je Stift (Seiteneinheiten); der Regler läuft darüber von 0 bis 100. */
        fun sizeRangeFor(p: PenType): ClosedFloatingPointRange<Float> = when (p) {
            PenType.STIFT -> 0.3f..10f
            PenType.FUELLER -> 0.5f..12f
            PenType.BLEISTIFT -> 0.5f..12f
            PenType.KALLIGRAFIE -> 1f..14f
            PenType.PINSEL -> 1f..24f
            PenType.TEXTMARKER -> 4f..50f
        }

        fun toPercent(size: Float, r: ClosedFloatingPointRange<Float>): Int =
            (((size - r.start) / (r.endInclusive - r.start)) * 100f).roundToInt().coerceIn(0, 100)

        fun fromPercent(p: Int, r: ClosedFloatingPointRange<Float>): Float =
            r.start + (r.endInclusive - r.start) * p.coerceIn(0, 100) / 100f

        /** Farbpalette wie in Samsung Notes: 2 Reihen. */
        val PALETTE = listOf(
            0xFF000000, 0xFF545454, 0xFF9E9E9E, 0xFFFFFFFF, 0xFF8D5524, 0xFFE00000, 0xFFFB8C00, 0xFFFDD835,
            0xFF7CB342, 0xFF077D55, 0xFF00897B, 0xFF29B5E8, 0xFF0D4B9B, 0xFF3949AB, 0xFF8E24AA, 0xFFD81B60,
        ).map { it.toInt() }

        /** Farbsätze zum Durchblättern (wie die Farbsätze in Samsung Notes). */
        val COLOR_SETS: List<Pair<String, List<Int>>> = listOf(
            "Standard" to PALETTE,
            "Pastell" to listOf(
                0xFF5F6368, 0xFFB0B4BA, 0xFFF28B82, 0xFFFBBC9A, 0xFFFDD663, 0xFFFFF59D, 0xFFCCFF90, 0xFFA7FFEB,
                0xFF81C995, 0xFF80DEEA, 0xFFAECBFA, 0xFF90A4F4, 0xFFD7AEFB, 0xFFFDCFE8, 0xFFE6C9A8, 0xFFE8EAED,
            ).map { it.toInt() },
            "Kräftig" to listOf(
                0xFF1B1B1B, 0xFFB71C1C, 0xFFE65100, 0xFFF9A825, 0xFF33691E, 0xFF1B5E20, 0xFF006064, 0xFF01579B,
                0xFF0D47A1, 0xFF1A237E, 0xFF4A148C, 0xFF880E4F, 0xFF3E2723, 0xFF263238, 0xFFFF1744, 0xFF00E676,
            ).map { it.toInt() },
        )

        /** Papierfarben (hell, damit Schrift lesbar bleibt). */
        val PAPER_COLORS = listOf(0xFFFFFFFF, 0xFFFFF8E7, 0xFFF3F3F3, 0xFFEAF6EF, 0xFFEAF2FB, 0xFFFCEEF0).map { it.toInt() }

        val HIGHLIGHTER_COLORS = listOf(0xFFFFE600, 0xFF76FF03, 0xFF18FFFF, 0xFFFF4081, 0xFFFFAB40, 0xFFE040FB).map { it.toInt() }

        val LASER_COLORS = listOf(0xFFFF3B30, 0xFF34C759, 0xFF0A84FF, 0xFFFF9F0A).map { it.toInt() }

        /** Die fünf Farben der Samsung-Notes-Leiste. */
        val DEFAULT_PEN_RECENTS = listOf(0xFF000000, 0xFF0D4B9B, 0xFF29B5E8, 0xFF077D55, 0xFFE00000).map { it.toInt() }

        val PEN_PRESETS = listOf(1.2f, 2.2f, 4f)
        val HIGHLIGHTER_PRESETS = listOf(8f, 14f, 24f)
        val SHAPE_PRESETS = listOf(1f, 2f, 4f)

        /** Füllfarbe mit Deckkraft (durchsichtig, damit Linien und Text darunter lesbar bleiben). */
        fun fillColor(base: Int, alpha: Float): Int = if (base == 0) 0 else ItemRender.withAlpha(base, alpha)
    }
}

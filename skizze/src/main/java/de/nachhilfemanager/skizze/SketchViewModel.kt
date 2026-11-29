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
import de.nachhilfemanager.skizze.model.PenType
import de.nachhilfemanager.skizze.model.SketchDocument
import de.nachhilfemanager.skizze.ui.EraserMode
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

/** Gespeicherte Stift-Kombination (wie die Favoriten in Samsung Notes). */
data class PenFavorite(val pen: PenType, val color: Int, val size: Float)

/** Zustand der App: Skizze, Werkzeuge, Rückgängig/Wiederholen, Zwischenablage, automatisches Speichern. */
class SketchViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("einstellungen", Context.MODE_PRIVATE)
    private val file = AtomicFile(File(app.filesDir, "aktuelle_skizze.bin"))

    val document: SketchDocument = load()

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
    var showNotesHint by mutableStateOf(prefs.getBoolean("hinweisNotes", true))
        private set

    /** Formen beim Übertragen als Samsung-Formen markieren (experimentell). */
    var markShapes by mutableStateOf(prefs.getBoolean("formenMarkieren", false))
        private set

    var penRecents by mutableStateOf(loadColors("zuletztStift", DEFAULT_PEN_RECENTS))
        private set
    var highlighterRecents by mutableStateOf(loadColors("zuletztMarker", HIGHLIGHTER_COLORS.take(5)))
        private set
    var shapeRecents by mutableStateOf(loadColors("zuletztForm", DEFAULT_PEN_RECENTS))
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

    private data class Snapshot(val format: PageFormat, val items: List<Item>)

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()
    private var committed = snapshot()
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private var saveJob: Job? = null

    private fun snapshot() = Snapshot(document.format, document.items.toList())

    private fun load(): SketchDocument =
        runCatching { file.openRead().use { SketchDocument.readFrom(it) } }.getOrElse { SketchDocument() }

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

    /** Seitenformat wechseln; Elemente außerhalb der neuen Seite werden entfernt (Rückgängig möglich). */
    fun setFormat(newFormat: PageFormat) {
        if (newFormat == document.format) return
        document.format = newFormat
        document.items.removeAll { isOutside(it, newFormat) }
        commit()
    }

    fun itemsOutside(newFormat: PageFormat): Int = document.items.count { isOutside(it, newFormat) }

    private fun isOutside(item: Item, f: PageFormat): Boolean {
        val b = ItemRender.bounds(ItemRender.strokes(item))
        return b[0] > f.width || b[1] > f.height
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
        document.items.clear()
        document.items.addAll(s.items)
        document.ensureIdsAbove(s.items.maxOfOrNull { it.id } ?: 0L)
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
        empty = document.isEmpty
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

    fun setPenColor(c: Int) { update(config.copy(penColor = c)); penRecents = rememberColor("zuletztStift", penRecents, c) }
    fun setPenSize(s: Float) = update(config.copy(penSize = s))
    fun setHighlighterColor(c: Int) { update(config.copy(highlighterColor = c)); highlighterRecents = rememberColor("zuletztMarker", highlighterRecents, c) }
    fun setHighlighterSize(s: Float) = update(config.copy(highlighterSize = s))
    fun setHighlighterAlpha(a: Float) = update(config.copy(highlighterAlpha = a.coerceIn(0.15f, 0.8f)))
    fun setEraserMode(m: EraserMode) = update(config.copy(eraserMode = m))
    fun setEraserSize(s: Float) = update(config.copy(eraserSize = s))
    fun setEraseHighlighterOnly(v: Boolean) = update(config.copy(eraseHighlighterOnly = v))
    fun setEraseShapes(v: Boolean) = update(config.copy(eraseShapes = v))
    fun setSelectMode(m: SelectMode) = update(config.copy(selectMode = m))
    fun setShapeTool(t: ShapeTool) = update(config.copy(shapeTool = t, tool = Tool.SHAPES))
    fun setShapeColor(c: Int) { update(config.copy(shapeColor = c)); shapeRecents = rememberColor("zuletztForm", shapeRecents, c) }
    fun setShapeWidth(w: Float) = update(config.copy(shapeWidth = w))
    fun setAutoShape(v: Boolean) = update(config.copy(autoShape = v))
    fun changeStylusOnly(v: Boolean) = update(config.copy(stylusOnly = v))
    fun toggleZoomLock() = update(config.copy(zoomLocked = !config.zoomLocked))
    fun toggleReadMode() = update(config.copy(readMode = !config.readMode, padActive = false))
    fun setGuides(v: Boolean) = update(config.copy(guides = v))
    fun setAutoAlign(v: Boolean) = update(config.copy(autoAlign = v))
    fun setLaserColor(c: Int) = update(config.copy(laserColor = c))

    /** Schreibfeld öffnen/schließen (zum Schreiben wird der Stift aktiviert). */
    fun setPadActive(v: Boolean) = update(
        config.copy(padActive = v, tool = if (v) Tool.PEN else config.tool, penType = if (v && config.penType == PenType.TEXTMARKER) PenType.STIFT else config.penType, readMode = false),
    )

    fun setFill(base: Int, alpha: Float = fillAlpha) {
        fillBase = base; fillAlpha = alpha.coerceIn(0.1f, 1f)
        prefs.edit().putInt("fuellBasis", base).putFloat("fuellDeckkraft", fillAlpha).apply()
        update(config.copy(shapeFill = fillColor(base, fillAlpha)))
    }

    fun changeMarkShapes(v: Boolean) { markShapes = v; prefs.edit().putBoolean("formenMarkieren", v).apply() }

    /** Farbe aus der Schnellwahl für das aktive Werkzeug. */
    fun quickColor(c: Int) = when (config.tool) {
        Tool.HIGHLIGHTER -> setHighlighterColor(c)
        Tool.SHAPES -> setShapeColor(c)
        Tool.LASER -> setLaserColor(c)
        else -> { if (config.tool != Tool.PEN) selectTool(Tool.PEN); setPenColor(c) }
    }

    /** Drei Strichstärken-Voreinstellungen je Werkzeug (wie in der Samsung-Notes-Leiste). */
    fun sizePresets(): List<Float> = when (config.tool) {
        Tool.HIGHLIGHTER -> HIGHLIGHTER_PRESETS
        Tool.SHAPES -> SHAPE_PRESETS
        else -> when (config.penType) {
            PenType.PINSEL -> listOf(3f, 6f, 12f)
            PenType.FUELLER -> listOf(1.5f, 3f, 5f)
            else -> PEN_PRESETS
        }
    }

    fun currentSize(): Float = when (config.tool) {
        Tool.HIGHLIGHTER -> config.highlighterSize
        Tool.SHAPES -> config.shapeWidth
        else -> config.penSize
    }

    fun quickSize(s: Float) = when (config.tool) {
        Tool.HIGHLIGHTER -> setHighlighterSize(s)
        Tool.SHAPES -> setShapeWidth(s)
        else -> { if (config.tool != Tool.PEN) selectTool(Tool.PEN); setPenSize(s) }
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
        penRecents = rememberColor("zuletztStift", penRecents, f.color)
    }

    fun selectBackground(b: PageBackground) { background = b; prefs.edit().putInt("hintergrund", b.ordinal).apply() }

    fun hideNotesHint() { showNotesHint = false; prefs.edit().putBoolean("hinweisNotes", false).apply() }

    private fun rememberColor(key: String, list: List<Int>, c: Int): List<Int> {
        val l = (listOf(c) + list.filter { it != c }).take(RECENT_COUNT)
        prefs.edit().putString(key, l.joinToString(",")).apply()
        return l
    }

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
        )
    }

    private fun defaultSize(p: PenType) = when (p) {
        PenType.FUELLER -> 3f
        PenType.STIFT -> 2f
        PenType.BLEISTIFT -> 2.5f
        PenType.TEXTMARKER -> 14f
        PenType.PINSEL -> 6f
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

    /** Kopie des aktuellen Stands (Export/Speichern laufen im Hintergrund). */
    fun exportCopy(): SketchDocument = SketchDocument(document.format, document.items.toMutableList())

    suspend fun export(): NotesExport.Exported {
        val copy = exportCopy()
        val mark = markShapes
        return withContext(Dispatchers.IO) { NotesExport.export(getApplication(), copy, mark) }
    }

    companion object {
        const val MAX_UNDO = 200
        const val RECENT_COUNT = 5
        const val MAX_FAVORITES = 8

        /** Farbpalette wie in Samsung Notes: 2 Reihen. */
        val PALETTE = listOf(
            0xFF000000, 0xFF545454, 0xFF9E9E9E, 0xFFFFFFFF, 0xFF8D5524, 0xFFE00000, 0xFFFB8C00, 0xFFFDD835,
            0xFF7CB342, 0xFF077D55, 0xFF00897B, 0xFF29B5E8, 0xFF0D4B9B, 0xFF3949AB, 0xFF8E24AA, 0xFFD81B60,
        ).map { it.toInt() }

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

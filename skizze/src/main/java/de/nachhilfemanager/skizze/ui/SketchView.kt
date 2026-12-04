package de.nachhilfemanager.skizze.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderNode
import android.os.SystemClock
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import androidx.input.motionprediction.MotionEventPredictor
import de.nachhilfemanager.skizze.model.Affine
import de.nachhilfemanager.skizze.model.FloatList
import de.nachhilfemanager.skizze.model.HandwritingCleanup
import de.nachhilfemanager.skizze.model.InkItem
import de.nachhilfemanager.skizze.model.Item
import de.nachhilfemanager.skizze.model.ItemRender
import de.nachhilfemanager.skizze.model.PageBackground
import de.nachhilfemanager.skizze.model.PageStyle
import de.nachhilfemanager.skizze.model.PenType
import de.nachhilfemanager.skizze.model.RFill
import de.nachhilfemanager.skizze.model.RKind
import de.nachhilfemanager.skizze.model.RStroke
import de.nachhilfemanager.skizze.model.ShapeItem
import de.nachhilfemanager.skizze.model.ShapeKind
import de.nachhilfemanager.skizze.model.ShapeRecognizer
import de.nachhilfemanager.skizze.model.SketchDocument
import de.nachhilfemanager.skizze.model.StrokeFont
import de.nachhilfemanager.skizze.model.StrokeGeometry
import de.nachhilfemanager.skizze.model.StickyItem
import de.nachhilfemanager.skizze.model.TextItem
import java.util.IdentityHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * Zeichenfläche: eine Samsung-Notes-Seite (720 Einheiten breit).
 *
 * - S Pen zeichnet, Finger verschieben/zoomen (abschaltbar, Zoom-Sperre), S-Pen-Seitentaste = Radierer.
 * - Zeichnen und am Ende halten: Linien werden gerade, Formen sauber, Kurven bearbeitbar, „V“ an Linien = Pfeil.
 * - Formen haben Kontrollpunkte (wie in GoodNotes): Punkte ziehen verändert die Form bzw. die Kurve.
 * - Auswahl (Lasso/Rechteck): verschieben, skalieren, drehen; Aktionsleiste in der Oberfläche.
 * - Laserpointer, Schreibhilfe (Hilfslinien, Zeilen automatisch begradigen), Schreibfeld-Position.
 */
class SketchView(context: Context) : View(context) {

    interface Listener {
        /** Eine Bearbeitung ist abgeschlossen – Stand für Rückgängig sichern und speichern. */
        fun onEdited()
        fun onSelectionChanged(info: SelectionInfo?)
        /** Pipette: Farbe eines angetippten Elements. */
        fun onColorPicked(color: Int) {}
        /** „Seite hinzufügen“ unter der letzten Seite angetippt. */
        fun onAddPage() {}
        /** Stifttaste wurde gedrückt, während der S Pen schwebte (x, y in px der Zeichenfläche). */
        fun onPenButton(x: Float, y: Float) {}
    }

    /** Schnelles Schreiben (Front Buffer); null, wenn das Gerät es nicht kann. */
    var wetInk: WetInk? = null

    private val predictor: MotionEventPredictor? = runCatching { MotionEventPredictor.newInstance(this) }.getOrNull()

    var listener: Listener? = null

    var document: SketchDocument = SketchDocument()
        set(value) {
            field = value
            renderCache.clear()
            clearSelectionInternal()
            nodeDirty = true
            fitPending = true
            requestFit()
        }

    var config = ToolConfig()
        set(value) {
            val toolChanged = value.tool != field.tool
            if (value.ruler != field.ruler) {
                if (field.ruler == RulerKind.NONE && width > 0) {
                    // Gerät mitten in die sichtbare Seite legen, gerade ausgerichtet
                    ruler.cx = clampX(px(width / 2f)); ruler.cy = clampY(py(height / 2f)); ruler.angle = 0f
                }
                ruler.kind = value.ruler
            }
            val old = field
            field = value
            if (toolChanged) {
                flushWet()
                finishAutoAlignLine()
                clearSelectionInternal()
                notifySelection()
            }
            if (value.readMode && !old.readMode) { clearSelectionInternal(); notifySelection() }
            invalidate()
        }

    /** Bilder der eigenen Vorlagen (Name → Bild); welche Seite welche Vorlage hat, steht im Dokument. */
    var templateBitmaps: Map<String, android.graphics.Bitmap> = emptyMap()
        set(value) { if (field !== value) { field = value; invalidate() } }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /** Papierfarbe der Seiten. */
    var pageColor = 0xFFFFFFFF.toInt()
        set(value) { field = value; pagePaint.color = value; invalidate() }
    var darkSurroundings = false
        set(value) { field = value; invalidate() }

    /** Platz, den Leisten oben/unten verdecken (px). */
    var paddingTopPx = 0f
        set(value) { if (field != value) { field = value; paddingChanged() } }
    var paddingBottomPx = 0f
        set(value) { if (field != value) { field = value; paddingChanged() } }
    /** Hat der Nutzer die Ansicht schon selbst verschoben/gezoomt? Dann nicht mehr neu einpassen. */
    private var userMoved = false

    private fun paddingChanged() {
        if (!userMoved) { fitPending = true; requestFit() } else if (width > 0) { clampOffset(); invalidate() }
    }

    private val density = resources.displayMetrics.density
    private val marginPx = 16f * density
    private val handleTouch = 22f * density
    private val handleRadius = 7.5f * density

    // Ansicht: Seite bei (offsetX, offsetY), scale px pro Einheit
    private var fitScale = 1f
    private var zoom = 1f
    private val scale get() = fitScale * zoom
    private var offsetX = 0f
    private var offsetY = 0f
    private var fitPending = true
    private val pageW get() = document.format.width.toFloat()
    /** Höhe aller Seiten zusammen (Seiteneinheiten). */
    private val pageH get() = document.sheetHeight
    private val onePageH get() = document.format.height.toFloat()
    /** „Seite hinzufügen“ unter der letzten Seite (nur bei einzelnen Seiten). */
    private val showAddPage get() = document.pageStyle == PageStyle.PAGES && !config.readMode && document.pageCount < SketchDocument.MAX_PAGES
    private val addPageSpace get() = if (showAddPage) 76f * density else 0f

    // Darstellung
    private class Rendered(
        val strokes: List<RStroke>, val paths: List<Path>, val fills: List<Pair<RFill, Path>>, val bounds: FloatArray,
        /** Strich mit fließender Breite als eine Fläche (Füller, Pinsel, Kalligrafie) – statt der Stücke. */
        val body: Path? = null, val bodyColor: Int = 0,
    )
    private val renderCache = IdentityHashMap<Item, Rendered>()
    private var nodeDirty = true
    private var nodeExcluded: Set<Long> = emptySet()

    /** Aufgezeichnete Elemente einer Seite; neu aufgezeichnet wird nur, wenn sich ihre Elemente ändern. */
    private class PageNode(val node: RenderNode) {
        var items: List<Item> = emptyList()
        var count = 0
        var top = 0f
        var bottom = 0f
        var width = -1
    }
    private val pageNodes = ArrayList<PageNode>()

    /** Elemente nach Seiten (Mitte des Elements) verteilen und geänderte Seiten neu aufzeichnen. */
    private fun syncPageNodes(items: List<Item>, live: Set<Long>) {
        if (!nodeDirty && nodeExcluded == live && pageNodes.size == document.pageCount && pageNodes.all { it.width == pageW.toInt() }) return
        val n = document.pageCount
        val buckets = List(n) { ArrayList<Item>() }
        for (item in items) {
            val b = rendered(item).bounds
            buckets[document.pageAt((b[1] + b[3]) / 2f)] += item
        }
        while (pageNodes.size < n) pageNodes += PageNode(RenderNode("seite${pageNodes.size}").apply { setClipToBounds(false) })
        while (pageNodes.size > n) pageNodes.removeAt(pageNodes.size - 1).node.discardDisplayList()
        val w = pageW.toInt()
        for (k in 0 until n) {
            val pn = pageNodes[k]
            val list = buckets[k]
            val same = pn.width == w && pn.items.size == list.size && list.indices.all { pn.items[it] === list[it] }
            if (same) continue
            var top = Float.MAX_VALUE; var bottom = -Float.MAX_VALUE
            for (item in list) {
                val r = rendered(item)
                val pad = (r.strokes.maxOfOrNull { it.width } ?: 0f) + 4f
                top = min(top, r.bounds[1] - pad); bottom = max(bottom, r.bounds[3] + pad)
            }
            pn.node.setPosition(0, 0, w, pageH.toInt().coerceAtLeast(1))
            val rc = pn.node.beginRecording()
            drawItems(rc, list)
            pn.node.endRecording()
            pn.items = list; pn.count = list.size; pn.top = top; pn.bottom = bottom; pn.width = w
        }
        nodeDirty = false
        nodeExcluded = live
    }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val surroundPaint = Paint()
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        setShadowLayer(14f * resources.displayMetrics.density, 0f, 3f * resources.displayMetrics.density, 0x33000000)
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val addPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val addText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 14f * resources.displayMetrics.density; textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    }
    private val hoverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var zoomBadgeUntil = 0L
    private val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2B2D33.toInt() }
    private val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    }
    private val accent = 0xFF3E7BFA.toInt()
    private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.4f * density; color = accent
        pathEffect = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
    }
    private val lassoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.6f * density; color = 0xFF5B6475.toInt()
        pathEffect = DashPathEffect(floatArrayOf(5f * density, 5f * density), 0f)
    }
    private val lassoFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x143E7BFA }
    private val handleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val handleStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.8f * density; color = accent
    }
    private val pointFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.5f * density; color = 0x99505A70.toInt()
    }
    private val eraserFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22505A70 }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = 0x803E7BFA.toInt()
    }
    private val laserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val caretPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }

    // Eingabe
    private enum class Mode { NONE, DRAW, HOLD, SHAPE, ERASE, LASSO, TRANSFORM, HANDLE, NAVIGATE, LASER, CARET, PICK, BUTTON, RULER, IGNORE }

    /** Lineal/Geodreieck (Lage in Seiteneinheiten). */
    val ruler = Ruler()
    /** Kante, an der der aktuelle Strich entlangläuft. */
    private var rulerEdge: Ruler.Edge? = null
    private var rulerCount = 0
    private var rulerFx = 0f
    private var rulerFy = 0f
    private var rulerTurn = 0f
    private var rulerRawAngle = 0f
    private var rulerSnapped = false
    private var mode = Mode.NONE
    private var activePointerId = -1
    private var drawPen = PenType.STIFT
    private var drawColor = 0
    private var drawSize = 2f
    private var drawStylus = true
    private val activePoints = FloatList()
    private val activePressures = FloatList()
    /** Der aktuelle Strich geht in den schnellen Puffer; so viele Punkte sind schon dort. */
    private var wetStroke = false
    private var wetSent = 0
    private val clearWet = Runnable { wetInk?.clear() }
    private val livePath = Path()
    /** Geglätteter Stiftdruck (S-Pen-Druck schwankt sonst von Punkt zu Punkt → Breite zittert). */
    private var smoothPressure = -1f

    // Schwebender S Pen (Stiftvorschau)
    private var hoverX = -1f
    private var hoverY = -1f
    private var hoverErase = false
    private var holdShape: ShapeItem? = null
    private var shapeStartX = 0f
    private var shapeStartY = 0f
    private var shapePreview: Item? = null
    private var eraseAll = false
    private var eraserX = -1f
    private var eraserY = -1f
    private var erasedSomething = false
    private val lasso = FloatList()

    // Halten erkennen
    private var holdAnchorX = 0f
    private var holdAnchorY = 0f
    private val holdRunnable = Runnable { onHold() }

    // Auswahl
    private val selected = LinkedHashSet<Long>()
    /** Form mit sichtbaren Kontrollpunkten in Stift-/Formwerkzeug (ohne Auswahlrahmen). */
    private var editShapeId: Long? = null

    private enum class TKind { MOVE, SCALE, ROTATE }
    private var tKind = TKind.MOVE
    private var tHandle = 0
    private var tStartX = 0f
    private var tStartY = 0f
    private var tBox = FloatArray(4)
    private var liveMatrix: Affine? = null

    private var handleShapeId = -1L
    private var handleIndex = -1
    private var handleOriginal: ShapeItem? = null
    private var handleMoved = false
    private var lastHandleTapTime = 0L
    private var lastHandleTapIndex = -1

    // Laserpointer: Spur (x, y in px, Zeit)
    private class LaserPoint(val x: Float, val y: Float, val t: Long)
    private val laserTrail = ArrayList<LaserPoint>()

    // Schreibhilfe
    private var guideRowTop = Float.NaN
    private var guideUntil = 0L
    private val alignLineIds = ArrayList<Long>()
    private var alignBand = FloatArray(2)

    // Schreibfeld: Einfügeposition (Seiteneinheiten, Grundlinie)
    var caretX = 40f
        private set
    var caretY = 80f
        private set
    private var caretLineStart = 40f

    /** Gesten-Erkennung (ohne Doppeltipp-Zoom); Verschieben und Zoomen macht [navigate]. */
    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        // Kein Doppeltipp-Zoom: ein versehentlicher Doppeltipp mit Handballen oder Finger ließ die Seite nach oben
        // springen (Samsung Notes hat das auch nicht). Zoomen geht mit zwei Fingern.
    })

    // Verschieben + Zoomen mit denselben Fingern, danach läuft die Seite weiter (Fling)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val maxFling = ViewConfiguration.get(context).scaledMaximumFlingVelocity.toFloat()
    private val minFling = ViewConfiguration.get(context).scaledMinimumFlingVelocity.toFloat()
    private val scroller = OverScroller(context)
    private var velocity: VelocityTracker? = null
    private var navCount = 0
    private var navCx = 0f
    private var navCy = 0f
    private var navSpan = 0f
    private var navStartX = 0f
    private var navStartY = 0f
    private var navStartTime = 0L
    private var navMoved = false
    private var navMulti = false
    private val flingRunnable = object : Runnable {
        override fun run() {
            if (scroller.computeScrollOffset()) {
                offsetX = scroller.currX.toFloat(); offsetY = scroller.currY.toFloat()
                viewportChanged()
                postOnAnimation(this)
            }
        }
    }

    init {
        isFocusable = true
        isClickable = true
    }

    // -----------------------------------------------------------------------------------------
    // Öffentliche API
    // -----------------------------------------------------------------------------------------

    /** Nach Änderungen von außen (Rückgängig, Leeren, Format …). */
    fun documentChanged(formatChanged: Boolean = false) {
        val present = IdentityHashMap<Item, Boolean>()
        document.items.forEach { present[it] = true }
        renderCache.keys.retainAll { present.containsKey(it) }
        val ids = document.items.mapTo(HashSet()) { it.id }
        if (selected.retainAll(ids)) notifySelection()
        if (editShapeId != null && editShapeId !in ids) editShapeId = null
        alignLineIds.retainAll(ids)
        nodeDirty = true
        flushWet()
        if (formatChanged) stopFling()
        if (formatChanged) { fitPending = true; requestFit() } else if (width > 0) clampOffset()
        invalidate()
    }

    fun fitToScreen() {
        userMoved = false
        zoom = 1f
        fitPending = true
        requestFit()
    }

    val hasSelection: Boolean get() = selected.isNotEmpty()

    fun selectAll() {
        selected.clear()
        document.items.forEach { selected += it.id }
        editShapeId = null
        notifySelection(); invalidate()
    }

    fun clearSelection() {
        clearSelectionInternal()
        notifySelection()
        invalidate()
    }

    fun selectedItems(): List<Item> = document.items.filter { it.id in selected }

    /** Handschrift für „In Text“ und „Begradigen“: Auswahl oder – ohne Auswahl – die ganze Seite. */
    fun inkTargets(): List<InkItem> =
        (if (selected.isNotEmpty()) selectedItems() else document.items).filterIsInstance<InkItem>().filter { it.pen != PenType.TEXTMARKER }

    fun deleteSelection() {
        if (selected.isEmpty()) return
        document.items.removeAll { it.id in selected }
        clearSelectionInternal()
        edited()
    }

    fun duplicateSelection() {
        val copies = selectedItems().map { it.transformed(Affine.translate(18f, 18f)).withId(document.newId()) }
        if (copies.isEmpty()) return
        document.items.addAll(copies)
        selected.clear(); copies.forEach { selected += it.id }
        edited()
    }

    /** Fügt Elemente (z. B. aus der Zwischenablage) leicht versetzt ein und wählt sie aus. */
    /** Lineal/Geodreieck gerade in die Mitte des sichtbaren Ausschnitts legen. */
    fun centerRuler() {
        ruler.cx = clampX(px(width / 2f)); ruler.cy = clampY(py(height / 2f)); ruler.angle = 0f
        invalidate()
    }

    /** Zu Seite [k] scrollen (Seitenleiste): Oberkante der Seite oben in den sichtbaren Bereich, sanft. */
    fun scrollToPage(k: Int) {
        if (width == 0) return
        stopFling()
        val target = paddingTopPx + marginPx - document.pageTop(k.coerceIn(0, document.pageCount - 1)) * scale
        val b = offsetBounds()
        val y = target.coerceIn(b[2], max(b[2], b[3]))
        scroller.startScroll(offsetX.toInt(), offsetY.toInt(), 0, (y - offsetY).toInt(), 380)
        postOnAnimation(flingRunnable)
    }

    /** Seite, die gerade oben im sichtbaren Bereich liegt. */
    fun visiblePage(): Int = document.pageAt(py(height / 3f))

    /** Notizzettel ausgewählt → was darauf liegt (Handschrift, Formen) gehört dazu und wandert mit. */
    private fun expandStickySelection() {
        val notes = document.items.filter { it is StickyItem && it.id in selected }.map { it as StickyItem }
        if (notes.isEmpty()) return
        for (n in notes) {
            val poly = n.corners()
            val idx = document.indexOf(n.id)
            for (k in idx + 1 until document.items.size) {
                val item = document.items[k]
                if (item.id in selected) continue
                val b = rendered(item).bounds
                val cx = (b[0] + b[2]) / 2; val cy = (b[1] + b[3]) / 2
                if (ItemRender.pointInPolygon(poly, cx, cy)) selected += item.id
            }
        }
    }

    /** Neuen Notizzettel mitten in den sichtbaren Ausschnitt legen (ausgewählt). Gibt seine ID zurück. */
    fun insertSticky(text: String, color: Int): Long {
        val size = StickyItem.SIZE
        val cx = clampX(px(width / 2f)) - size / 2f; val cy = clampY(py(height / 2f)) - size / 2f
        val note = StickyItem(document.newId(), text, color, size, size, Affine.translate(cx.coerceAtLeast(0f), cy.coerceAtLeast(0f)))
        document.items.add(note)
        selected.clear(); selected += note.id
        editShapeId = null
        edited()
        return note.id
    }

    fun sticky(id: Long): StickyItem? = document.find(id) as? StickyItem

    /** Text und Farbe eines Notizzettels ändern. */
    fun updateSticky(id: Long, text: String, color: Int) {
        val i = document.indexOf(id)
        val n = document.items.getOrNull(i) as? StickyItem ?: return
        document.items[i] = n.withText(text).withColor(color)
        edited()
    }

    /**
     * Objekt aus der Bibliothek einfügen: in die Mitte des sichtbaren Seitenausschnitts, mit neuen IDs, gleich
     * ausgewählt (zum Verschieben und Skalieren).
     */
    fun insertItems(items: List<Item>) {
        if (items.isEmpty()) return
        val b = ItemRender.bounds(items.flatMap { ItemRender.strokes(it) })
        val cx = clampX(px(width / 2f)); val cy = clampY(py(height / 2f))
        val move = Affine.translate(cx - (b[0] + b[2]) / 2f, cy - (b[1] + b[3]) / 2f)
        val copies = items.map { it.transformed(move).withId(document.newId()) }
        document.items.addAll(copies)
        selected.clear(); copies.forEach { selected += it.id }
        editShapeId = null
        edited()
    }

    fun paste(items: List<Item>) {
        if (items.isEmpty()) return
        val copies = items.map { it.transformed(Affine.translate(18f, 18f)).withId(document.newId()) }
        document.items.addAll(copies)
        selected.clear(); copies.forEach { selected += it.id }
        editShapeId = null
        edited()
    }

    fun recolorSelection(color: Int) = replaceSelected {
        // Textmarker behält seine Durchsichtigkeit
        if (it is InkItem && it.pen == PenType.TEXTMARKER) it.recolored((it.color and 0xFF000000.toInt()) or (color and 0xFFFFFF))
        else it.recolored(color)
    }

    /** Strichstärke der Auswahl ändern (Handschrift, Formen-Umriss, Text). */
    fun restyleSelection(width: Float) = replaceSelected {
        when (it) {
            is InkItem -> InkItem(it.id, it.pen, it.color, if (it.pen == PenType.TEXTMARKER) width * 5f else width, it.points, it.pressures)
            is ShapeItem -> it.copy(strokeWidth = width)
            is TextItem -> it.withWeight(width / max(0.01f, it.m.scale))
            is StickyItem -> it
        }
    }

    fun fillSelection(fill: Int) = replaceSelected { if (it is ShapeItem && it.canFill) it.copy(fillColor = fill) else it }

    /** Pfeilspitzen der ausgewählten Linien/Kurven reihum: keine → Ende → beide Enden → keine. */
    fun cycleArrowsSelection() = replaceSelected {
        if (it is ShapeItem && it.canArrow) when {
            !it.arrowEnd && !it.arrowStart -> it.copy(arrowEnd = true)
            it.arrowEnd && !it.arrowStart -> it.copy(arrowStart = true)
            else -> it.copy(arrowStart = false, arrowEnd = false)
        } else it
    }

    /** Fügt einer ausgewählten Kurve/einem Vieleck in der Mitte des längsten Abschnitts einen Punkt hinzu. */
    fun addPointToSelection() = replaceSelected {
        if (it is ShapeItem && (it.kind == ShapeKind.CURVE || it.kind == ShapeKind.POLYGON)) {
            val n = it.pts.size / 2
            val segs = if (it.kind == ShapeKind.POLYGON) n else n - 1
            var best = 0; var bl = -1f
            for (i in 0 until segs) {
                val j = (i + 1) % n
                val l = hypot(it.pts[2 * j] - it.pts[2 * i], it.pts[2 * j + 1] - it.pts[2 * i + 1])
                if (l > bl) { bl = l; best = i }
            }
            val j = (best + 1) % n
            ItemRender.insertPoint(it, best, (it.pts[2 * best] + it.pts[2 * j]) / 2, (it.pts[2 * best + 1] + it.pts[2 * j + 1]) / 2)
        } else it
    }

    fun bringSelectionToFront() {
        val sel = selectedItems()
        if (sel.isEmpty()) return
        document.items.removeAll { it.id in selected }
        document.items.addAll(sel)
        edited()
    }

    fun sendSelectionToBack() {
        val sel = selectedItems()
        if (sel.isEmpty()) return
        document.items.removeAll { it.id in selected }
        document.items.addAll(0, sel)
        edited()
    }

    /** Ersetzt Elemente (gleiche IDs), z. B. nach „Handschrift begradigen“. */
    fun replaceItems(replacements: Map<Long, Item>) {
        if (replacements.isEmpty()) return
        for (i in document.items.indices) replacements[document.items[i].id]?.let { document.items[i] = it }
        edited()
    }

    private fun replaceSelected(f: (Item) -> Item) {
        if (selected.isEmpty()) return
        var changed = false
        for (i in document.items.indices) {
            val it = document.items[i]
            if (it.id in selected) {
                val n = f(it)
                if (n !== it) { document.items[i] = n; changed = true }
            }
        }
        if (changed) edited()
    }

    private fun edited() {
        nodeDirty = true
        listener?.onEdited()
        notifySelection()
        invalidate()
    }

    private fun clearSelectionInternal() {
        selected.clear()
        editShapeId = null
        liveMatrix = null
    }

    // --- Schreibfeld --------------------------------------------------------------------------

    /** Zeilenhöhe der Schrift aus dem Schreibfeld in Seiteneinheiten. */
    val padLineHeight = 26f

    /**
     * Übernimmt Striche aus dem Schreibfeld: [strokes] in Schreibfeld-px (x, y), [pressures] je Punkt,
     * [padLine] = Höhe von Oberlinie bis Grundlinie im Schreibfeld, [padBaseline] = y der Grundlinie.
     */
    fun commitPad(strokes: List<FloatArray>, pressures: List<FloatArray>, padLine: Float, padBaseline: Float) {
        if (strokes.isEmpty()) return
        val s = padLineHeight / padLine
        var left = Float.MAX_VALUE; var right = -Float.MAX_VALUE
        strokes.forEach { p -> for (i in 0 until p.size / 2) { left = min(left, p[2 * i]); right = max(right, p[2 * i]) } }
        val chunkW = (right - left) * s
        if (caretX + chunkW > pageW - 24f && caretX > caretLineStart + 1f) newPadLine()
        val pen = if (config.penType == PenType.TEXTMARKER) PenType.STIFT else config.penType
        val added = ArrayList<Item>()
        strokes.forEachIndexed { k, p ->
            val pts = FloatArray(p.size) { i -> if (i % 2 == 0) caretX + (p[i] - left) * s else caretY + (p[i] - padBaseline) * s }
            val (sm, pr) = if (pts.size >= 6) StrokeGeometry.smooth(pts, pressures[k]) else pts to pressures[k]
            val usesPressure = pen == PenType.FUELLER || pen == PenType.PINSEL
            added += InkItem(document.newId(), pen, config.penColor, config.penSize, sm, if (usesPressure) pr else null)
        }
        document.items.addAll(added)
        caretX += chunkW + padLineHeight * 0.35f
        edited()
    }

    fun padSpace() { caretX += padLineHeight * 0.6f; invalidate() }

    fun newPadLine() {
        caretX = caretLineStart
        caretY += padLineHeight * 1.7f
        if (caretY > pageH - 20f) caretY = pageH - 20f
        invalidate()
    }

    // -----------------------------------------------------------------------------------------
    // Ansicht
    // -----------------------------------------------------------------------------------------

    private fun requestFit() {
        if (width > 0 && height > 0) applyFit()
        invalidate()
    }

    /**
     * Größe der Zeichenfläche ändert sich (Tastatur, Systemleisten im Vollbild, Werkzeugleiste, Drehen):
     * Ausschnitt halten statt neu einpassen – sonst springt die Seite nach oben und der Zoom geht verloren.
     */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (oldw <= 0 || oldh <= 0 || fitPending) {
            fitPending = true
            applyFit()
            return
        }
        stopFling()
        if (w != oldw) {
            // Breite geändert (z. B. gedreht): Einpassung neu berechnen, Zoom behalten,
            // der Seitenpunkt oben in der Mitte bleibt oben in der Mitte
            val ux = (oldw / 2f - offsetX) / scale
            val uy = (paddingTopPx - offsetY) / scale
            fitFor(w, h)?.let { fitScale = it }
            offsetX = w / 2f - ux * scale
            offsetY = paddingTopPx - uy * scale
        }
        clampOffset()
        viewportChanged()
    }

    private fun fitFor(w: Int, h: Int): Float? {
        val availW = w - 2 * marginPx
        val availH = h - paddingTopPx - paddingBottomPx - 2 * marginPx
        if (availW <= 0 || availH <= 0) return null
        return min(availW / pageW, availH / onePageH)
    }

    private fun applyFit() {
        val availW = width - 2 * marginPx
        val availH = height - paddingTopPx - paddingBottomPx - 2 * marginPx
        if (availW <= 0 || availH <= 0) return
        val newFit = min(availW / pageW, availH / onePageH)
        if (fitPending) {
            fitScale = newFit
            zoom = 1f
            offsetX = (width - pageW * scale) / 2f
            offsetY = paddingTopPx + marginPx + max(0f, (availH - pageH * scale - addPageSpace) / 2f)
            fitPending = false
            clampOffset()
        } else {
            // Kein neues Einpassen: Maßstab bleibt, nur in den erlaubten Bereich schieben
            clampOffset()
        }
        viewportChanged()
    }

    private fun zoomAround(newZoom: Float, fx: Float, fy: Float) {
        // Wie Samsung Notes: 50 % bis 600 % (100 % = Seite eingepasst)
        val z = newZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (abs(z - zoom) > 0.0005f) { zoomBadgeUntil = SystemClock.uptimeMillis() + 900; postInvalidateOnAnimation() }
        val ux = (fx - offsetX) / scale
        val uy = (fy - offsetY) / scale
        zoom = z
        offsetX = fx - ux * scale
        offsetY = fy - uy * scale
        clampOffset()
        viewportChanged()
    }

    /** Erlaubter Bereich für die Seitenposition: minX, maxX, minY, maxY (px). */
    private fun offsetBounds(): FloatArray {
        val w = pageW * scale; val h = pageH * scale + addPageSpace
        val top = paddingTopPx + marginPx
        val bottom = height - paddingBottomPx - marginPx
        val fixedX = w <= width - 2 * marginPx
        val minX = if (fixedX) (width - w) / 2f else width - marginPx - w
        val maxX = if (fixedX) (width - w) / 2f else marginPx
        val smallY = h <= bottom - top
        val minY = if (smallY) top else bottom - h
        val maxY = if (smallY) bottom - h else top
        return floatArrayOf(minX, maxX, minY, maxY)
    }

    private fun clampOffset() {
        val b = offsetBounds()
        offsetX = offsetX.coerceIn(b[0], b[1])
        offsetY = offsetY.coerceIn(b[2], max(b[2], b[3]))
    }

    private fun viewportChanged() {
        flushWet()
        if (selected.isNotEmpty()) notifySelection()
        invalidate()
    }

    private fun sx(x: Float) = offsetX + x * scale
    private fun sy(y: Float) = offsetY + y * scale
    private fun px(x: Float) = (x - offsetX) / scale
    private fun py(y: Float) = (y - offsetY) / scale

    // -----------------------------------------------------------------------------------------
    // Zeichnen
    // -----------------------------------------------------------------------------------------

    private fun pathOf(pts: FloatArray, close: Boolean = false) = Path().apply {
        moveTo(pts[0], pts[1])
        for (i in 1 until pts.size / 2) lineTo(pts[2 * i], pts[2 * i + 1])
        if (close) close()
    }

    private fun rendered(item: Item): Rendered = renderCache.getOrPut(item) {
        val strokes = ItemRender.strokes(item)
        val visible = strokes.filter { !it.exportOnly }
        val fills = ItemRender.fills(item).map { it to pathOf(it.poly, close = true) }
        val profile = (item as? InkItem)?.let { ItemRender.widthProfile(it) }
        val body = if (item is InkItem && profile != null) Path().also { InkBody.add(it, item.points, profile) } else null
        Rendered(visible, visible.map { pathOf(it.pts) }, fills, ItemRender.bounds(strokes), body, (item as? InkItem)?.color ?: 0)
    }

    private fun paintFor(s: RStroke): Paint {
        strokePaint.strokeWidth = s.width
        strokePaint.color = s.color
        if (s.kind == RKind.PENCIL) strokePaint.alpha = (255 * ItemRender.pencilAlpha(s.color)).toInt()
        return strokePaint
    }

    /** Elemente in Reihenfolge: zuerst die (durchsichtigen) Flächen, dann die Striche jedes Elements. */
    private fun drawItems(canvas: Canvas, items: List<Item>) {
        for (item in items) {
            val r = rendered(item)
            for ((f, p) in r.fills) { fillPaint.color = f.color; canvas.drawPath(p, fillPaint) }
            if (r.body != null) { fillPaint.color = r.bodyColor; canvas.drawPath(r.body, fillPaint); continue }
            for (i in r.strokes.indices) canvas.drawPath(r.paths[i], paintFor(r.strokes[i]))
        }
    }

    /**
     * Frosted Glass: Bereiche (px dieser Ansicht, abgerundet), hinter denen die schwebenden Leisten liegen. Dort wird
     * eine weichgezeichnete, leicht gesättigte Kopie der Seite gezeichnet – die Leiste darüber ist durchscheinend.
     */
    var glassRects: List<RectF> = emptyList()
        set(value) { if (field != value) { field = value; invalidate() } }
    var glassRadiusPx = 0f
    private var sceneNode: RenderNode? = null
    /** Eine RenderNode je Glasfläche (eine gezeichnete RenderNode darf im selben Bild nicht umgebaut werden). */
    private val glassNodes = ArrayList<RenderNode>()
    private var glassEffect: android.graphics.RenderEffect? = null

    override fun onDraw(canvas: Canvas) {
        if (glassRects.isEmpty() || !canvas.isHardwareAccelerated || width == 0) { drawScene(canvas); return }
        val scene = sceneNode ?: RenderNode("szene").also { sceneNode = it }
        scene.setPosition(0, 0, width, height)
        val rc = scene.beginRecording()
        drawScene(rc)
        scene.endRecording()
        canvas.drawRenderNode(scene)
        val effect = glassEffect ?: runCatching {
            val blur = android.graphics.RenderEffect.createBlurEffect(22f * density, 22f * density, android.graphics.Shader.TileMode.CLAMP)
            val sat = android.graphics.ColorMatrix().apply { setSaturation(1.35f) }
            android.graphics.RenderEffect.createChainEffect(
                android.graphics.RenderEffect.createColorFilterEffect(android.graphics.ColorMatrixColorFilter(sat)), blur,
            )
        }.getOrNull().also { glassEffect = it } ?: return
        val margin = 44f * density
        while (glassNodes.size < glassRects.size) glassNodes += RenderNode("glas${glassNodes.size}")
        for ((i, r) in glassRects.withIndex()) {
            val glass = glassNodes[i]
            val l = (r.left - margin).toInt(); val t = (r.top - margin).toInt()
            val rr = (r.right + margin).toInt(); val b = (r.bottom + margin).toInt()
            glass.setPosition(l, t, rr, b)
            glass.setRenderEffect(effect)
            val g = glass.beginRecording()
            g.translate(-l.toFloat(), -t.toFloat())
            g.drawRenderNode(scene)
            glass.endRecording()
            canvas.save()
            val clip = Path().apply { addRoundRect(r, glassRadiusPx, glassRadiusPx, Path.Direction.CW) }
            canvas.clipPath(clip)
            canvas.drawRenderNode(glass)
            canvas.restore()
        }
    }

    private fun drawScene(canvas: Canvas) {
        // Nur den eigenen Bereich füllen (drawColor würde in Compose auch die Leisten darüber übermalen)
        canvas.clipRect(0, 0, width, height)
        surroundPaint.color = if (darkSurroundings) 0xFF15171D.toInt() else 0xFFEDEDED.toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), surroundPaint)
        if (fitPending) applyFit()
        val sc = scale
        drawPages(canvas, sc)

        // Elemente, die gerade live bearbeitet werden, zeichnen wir gesondert obenauf
        val live: Set<Long> = when (mode) {
            Mode.TRANSFORM -> selected
            Mode.HANDLE -> setOf(handleShapeId)
            else -> emptySet()
        }

        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(sc, sc)
        canvas.clipRect(0f, 0f, pageW, pageH)
        // Einzelne Seiten: nichts in die Lücken zwischen den Seiten zeichnen
        if (document.gap > 0f) for (k in 0 until document.pageCount - 1) {
            canvas.clipOutRect(0f, document.pageTop(k) + onePageH, pageW, document.pageTop(k + 1))
        }
        drawGuides(canvas)
        val staticItems = if (live.isEmpty()) document.items else document.items.filter { it.id !in live }
        if (canvas.isHardwareAccelerated) {
            syncPageNodes(staticItems, live)
            // Nur sichtbare Seiten zeichnen (lange Notizen bleiben flüssig)
            val viewTop = -offsetY / sc - 40f; val viewBottom = (height - offsetY) / sc + 40f
            for (pn in pageNodes) if (pn.count > 0 && pn.bottom >= viewTop && pn.top <= viewBottom) canvas.drawRenderNode(pn.node)
        } else {
            drawItems(canvas, staticItems)
        }
        if (live.isNotEmpty()) {
            val liveItems = document.items.filter { it.id in live }
            val m = liveMatrix
            if (m != null && mode == Mode.TRANSFORM) {
                canvas.save()
                canvas.concat(Matrix().apply { setValues(floatArrayOf(m.a, m.c, m.e, m.b, m.d, m.f, 0f, 0f, 1f)) })
                drawItems(canvas, liveItems)
                canvas.restore()
            } else {
                drawItems(canvas, liveItems)
            }
        }
        drawLive(canvas)
        if (config.padActive) {
            // Schreibposition des Schreibfelds
            caretPaint.strokeWidth = max(1.5f / sc, 0.6f)
            canvas.drawRect(caretX - 0.8f, caretY - padLineHeight, caretX + 0.8f, caretY + 4f, caretPaint)
        }
        canvas.restore()

        ruler.draw(canvas, ::sx, ::sy, scale, density, darkSurroundings, mode == Mode.RULER, config.rulerLocked)
        drawSelectionDecor(canvas)
        if (mode == Mode.LASSO && lasso.size >= 4) drawLasso(canvas)
        if (mode == Mode.ERASE && eraserX >= 0) {
            val r = eraserRadiusPx()
            canvas.drawCircle(eraserX, eraserY, r, eraserFill)
            canvas.drawCircle(eraserX, eraserY, r, eraserPaint)
        }
        drawLaser(canvas)
        drawHover(canvas)
        drawZoomBadge(canvas)
    }

    /** Prozentanzeige beim Zoomen (wie in Samsung Notes), blendet nach kurzer Zeit aus. */
    private fun drawZoomBadge(canvas: Canvas) {
        val left = zoomBadgeUntil - SystemClock.uptimeMillis()
        if (left <= 0) return
        val a = (left / 250f).coerceIn(0f, 1f)
        val label = "${(zoom * 100).roundToIntSafe()} %"
        badgeText.textSize = 15f * density
        val tw = badgeText.measureText(label)
        val cx = width / 2f; val top = paddingTopPx + 14f * density
        val h = 34f * density; val w = tw + 32f * density
        badgeBg.alpha = (210 * a).toInt()
        badgeText.alpha = (255 * a).toInt()
        canvas.drawRoundRect(cx - w / 2, top, cx + w / 2, top + h, h / 2, h / 2, badgeBg)
        canvas.drawText(label, cx, top + h / 2 + badgeText.textSize * 0.35f, badgeText)
        postInvalidateOnAnimation()
    }

    private fun Float.roundToIntSafe() = kotlin.math.round(this).toInt()

    /** Seiten mit Schatten, Papierfarbe und Vorlage; darunter „Seite hinzufügen“. */
    private fun drawPages(canvas: Canvas, sc: Float) {
        val w = pageW * sc
        val step = (onePageH + document.gap) * sc
        val single = document.pageStyle == PageStyle.PAGES
        val first = max(0, floor(-offsetY / step).toInt())
        val last = min(document.pageCount - 1, floor((height - offsetY) / step).toInt())
        if (!single) {
            val top = offsetY; val bottom = offsetY + pageH * sc
            canvas.drawRect(offsetX, top, offsetX + w, bottom, shadowPaint)
            canvas.drawRect(offsetX, top, offsetX + w, bottom, pagePaint)
        }
        for (k in first..last) {
            val top = offsetY + document.pageTop(k) * sc
            if (single) {
                canvas.drawRect(offsetX, top, offsetX + w, top + onePageH * sc, shadowPaint)
                canvas.drawRect(offsetX, top, offsetX + w, top + onePageH * sc, pagePaint)
            }
            canvas.save()
            canvas.clipRect(offsetX, top, offsetX + w, top + onePageH * sc)
            val t = document.templateOf(k)
            val tpl = t.custom?.let { templateBitmaps[it] }
            if (tpl != null) {
                canvas.drawBitmap(tpl, null, RectF(offsetX, top, offsetX + w, top + onePageH * sc), bitmapPaint)
            } else {
                drawTemplate(canvas, sc, top, t.background)
            }
            canvas.restore()
        }
        if (showAddPage) {
            val r = addPageRect()
            if (r.bottom > 0 && r.top < height) {
                addPaint.color = if (darkSurroundings) 0xFF2A2D35.toInt() else 0xFFFFFFFF.toInt()
                canvas.drawRoundRect(r, r.height() / 2, r.height() / 2, shadowPaint)
                canvas.drawRoundRect(r, r.height() / 2, r.height() / 2, addPaint)
                addText.color = if (darkSurroundings) 0xFFE3E3E3.toInt() else 0xFF2B2B2B.toInt()
                val cx = r.centerX(); val cy = r.centerY()
                val plus = 6f * density
                val px0 = r.left + 22f * density
                addText.strokeWidth = 2f * density
                addText.style = Paint.Style.STROKE
                canvas.drawLine(px0 - plus, cy, px0 + plus, cy, addText)
                canvas.drawLine(px0, cy - plus, px0, cy + plus, addText)
                addText.style = Paint.Style.FILL
                canvas.drawText("Seite hinzufügen", cx + 10f * density, cy + addText.textSize * 0.35f, addText)
            }
        }
    }

    private fun addPageRect(): RectF {
        val cx = offsetX + pageW * scale / 2f
        val top = offsetY + pageH * scale + 18f * density
        val hw = 92f * density
        return RectF(cx - hw, top, cx + hw, top + 44f * density)
    }

    /** Stiftvorschau: Kreis in Größe und Farbe des Werkzeugs, solange der S Pen über der Seite schwebt. */
    private fun drawHover(canvas: Canvas) {
        if (hoverX < 0 || mode != Mode.NONE || config.readMode) return
        val x = hoverX; val y = hoverY
        if (config.pickColor) {
            hoverPaint.color = 0xFF2B2B2B.toInt(); hoverPaint.strokeWidth = 1.5f * density
            val r = 12f * density
            canvas.drawCircle(x, y, r, hoverPaint)
            canvas.drawLine(x - r - 4f * density, y, x - r * 0.4f, y, hoverPaint)
            canvas.drawLine(x + r * 0.4f, y, x + r + 4f * density, y, hoverPaint)
            canvas.drawLine(x, y - r - 4f * density, x, y - r * 0.4f, hoverPaint)
            canvas.drawLine(x, y + r * 0.4f, x, y + r + 4f * density, hoverPaint)
            return
        }
        if (!config.hoverPreview) return
        val tool = if (hoverErase) Tool.ERASER else config.tool
        when (tool) {
            Tool.PEN, Tool.HIGHLIGHTER -> {
                if (config.padActive) return
                val hl = tool == Tool.HIGHLIGHTER
                val size = if (hl) config.highlighterSize else config.penSize
                val r = max(2.5f * density, size * scale / 2f)
                fillPaint.color = if (hl) ItemRender.withAlpha(config.highlighterColor, config.highlighterAlpha) else config.penColor
                canvas.drawCircle(x, y, r, fillPaint)
                hoverPaint.color = 0xB3FFFFFF.toInt(); hoverPaint.strokeWidth = 1f * density
                canvas.drawCircle(x, y, r + 0.5f * density, hoverPaint)
                hoverPaint.color = 0x40000000; hoverPaint.strokeWidth = 0.8f * density
                canvas.drawCircle(x, y, r + 1.3f * density, hoverPaint)
            }
            Tool.ERASER -> {
                val r = eraserRadiusPx()
                canvas.drawCircle(x, y, r, eraserFill)
                canvas.drawCircle(x, y, r, eraserPaint)
            }
            Tool.SHAPES -> {
                hoverPaint.color = config.shapeColor; hoverPaint.strokeWidth = 1.2f * density
                val r = 7f * density
                canvas.drawLine(x - r, y, x + r, y, hoverPaint)
                canvas.drawLine(x, y - r, x, y + r, hoverPaint)
            }
            else -> Unit
        }
    }

    override fun onHoverEvent(e: MotionEvent): Boolean {
        val stylus = e.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS || e.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
        if (stylus) {
            if (e.actionMasked == MotionEvent.ACTION_HOVER_EXIT) {
                hoverX = -1f
                penButtonDownAt = 0L
            } else {
                hoverX = e.x; hoverY = e.y
                val pressed = (e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0
                hoverErase = pressed || e.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
                penButton(pressed, e.x, e.y)
            }
            invalidate()
        }
        super.onHoverEvent(e)
        return stylus || super.onHoverEvent(e)
    }

    override fun onGenericMotionEvent(e: MotionEvent): Boolean {
        // Manche Geräte melden die Stifttaste als eigenes Ereignis statt im Schwebe-Zustand
        if (e.actionMasked == MotionEvent.ACTION_BUTTON_PRESS && e.actionButton == MotionEvent.BUTTON_STYLUS_PRIMARY) {
            penButton(true, e.x, e.y); return true
        }
        if (e.actionMasked == MotionEvent.ACTION_BUTTON_RELEASE && e.actionButton == MotionEvent.BUTTON_STYLUS_PRIMARY) {
            penButton(false, e.x, e.y); return true
        }
        return super.onGenericMotionEvent(e)
    }

    // Stifttaste beim Schweben: kurz drücken und loslassen (ohne die Seite zu berühren) = Stift-Pop-up
    private var penButtonDownAt = 0L
    private var penButtonHeld = false

    private fun penButton(pressed: Boolean, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        if (pressed && !penButtonHeld) {
            penButtonHeld = true; penButtonDownAt = now
        } else if (!pressed && penButtonHeld) {
            penButtonHeld = false
            val quick = penButtonDownAt != 0L && now - penButtonDownAt < 800
            penButtonDownAt = 0L
            if (quick && mode == Mode.NONE && config.penPopup && !config.readMode) {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                listener?.onPenButton(x, y)
            }
        }
    }
    /** Schreibhilfe: Hilfslinien der aktuellen Zeile (Ober-, Mittel-, Grundlinie). */
    private fun drawGuides(canvas: Canvas) {
        if (!config.guides || guideRowTop.isNaN()) return
        if (mode != Mode.DRAW && SystemClock.uptimeMillis() > guideUntil) return
        val row = ROW_HEIGHT
        guidePaint.strokeWidth = max(0.8f / scale, 0.4f)
        guidePaint.pathEffect = null
        canvas.drawLine(0f, guideRowTop + row, pageW, guideRowTop + row, guidePaint)
        guidePaint.pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f)
        canvas.drawLine(0f, guideRowTop + row * 0.45f, pageW, guideRowTop + row * 0.45f, guidePaint)
        canvas.drawLine(0f, guideRowTop, pageW, guideRowTop, guidePaint)
        guidePaint.pathEffect = null
        if (mode != Mode.DRAW) postInvalidateDelayed(200)
    }

    private fun drawLive(canvas: Canvas) {
        when (mode) {
            Mode.DRAW -> {
                if (activePoints.size < 2 || wetStroke) return
                val n = activePoints.size / 2
                strokePaint.color = drawColor
                if (drawPen == PenType.BLEISTIFT) strokePaint.alpha = (255 * ItemRender.pencilAlpha(drawColor)).toInt()
                if (drawPen == PenType.TEXTMARKER && config.highlighterStraight && n >= 2) {
                    val (ex, ey) = straightEnd(activePoints.toArray())
                    strokePaint.strokeWidth = drawSize
                    canvas.drawLine(activePoints[0], activePoints[1], ex, ey, strokePaint)
                    return
                }
                if (drawPen == PenType.FUELLER || drawPen == PenType.PINSEL || drawPen == PenType.KALLIGRAFIE) {
                    // Wie der fertige Strich: geglättete Kurve, Breite fließend (eine Fläche statt Stücken)
                    val (sp, spr) = StrokeGeometry.smooth(activePoints.toArray(), activePressures.toArray(), step = max(0.4f, 1.2f / scale))
                    val m = sp.size / 2
                    val raw = when (drawPen) {
                        PenType.KALLIGRAFIE -> ItemRender.calligraphyWidths(sp, drawSize)
                        PenType.FUELLER -> FloatArray(m) { ItemRender.fuellerWidth(drawSize, spr?.getOrNull(it) ?: 0.6f) }
                        else -> FloatArray(m) { ItemRender.pinselWidth(drawSize, spr?.getOrNull(it) ?: 0.6f, 0.5f) }
                    }
                    livePath.rewind()
                    InkBody.add(livePath, sp, ItemRender.smoothWidths(raw, 3))
                    fillPaint.color = drawColor
                    canvas.drawPath(livePath, fillPaint)
                    drawPrediction(canvas, liveWidth(max(0, n - 2), n - 1))
                    return
                }
                strokePaint.strokeWidth = drawSize
                val p = Path()
                p.moveTo(activePoints[0], activePoints[1])
                if (n == 1) p.lineTo(activePoints[0] + 0.0625f, activePoints[1])
                for (i in 1 until n - 1) {
                    val cx = activePoints[i * 2]; val cy = activePoints[i * 2 + 1]
                    p.quadTo(cx, cy, (cx + activePoints[(i + 1) * 2]) / 2f, (cy + activePoints[(i + 1) * 2 + 1]) / 2f)
                }
                if (n > 1) p.lineTo(activePoints[(n - 1) * 2], activePoints[(n - 1) * 2 + 1])
                canvas.drawPath(p, strokePaint)
                if (drawPen != PenType.TEXTMARKER) drawPrediction(canvas, drawSize)
            }
            Mode.HOLD -> holdShape?.let { drawItems(canvas, listOf(it)) }
            Mode.SHAPE -> {
                val prev = shapePreview
                if (prev != null) drawItems(canvas, listOf(prev))
                else if (activePoints.size >= 4) {
                    strokePaint.color = config.shapeColor; strokePaint.strokeWidth = config.shapeWidth
                    canvas.drawPath(pathOf(activePoints.toArray()), strokePaint)
                }
            }
            else -> Unit
        }
    }

    /** Vorhersage: zeichnet das Stück, das der Stift gleich zurücklegt, schon jetzt (wird beim nächsten Bild ersetzt). */
    private fun drawPrediction(canvas: Canvas, w: Float) {
        if (!config.fastInk) return
        val n = activePoints.size / 2
        if (n < 2) return
        val predicted = runCatching { predictor?.predict() }.getOrNull() ?: return
        try {
            val i = predicted.findPointerIndex(activePointerId).takeIf { it >= 0 } ?: 0
            val tx = clampX(px(predicted.getX(i))); val ty = clampY(py(predicted.getY(i)))
            val lx = activePoints[2 * n - 2]; val ly = activePoints[2 * n - 1]
            // Nur kurze, plausible Vorhersagen (höchstens ~ 1 Bild Bewegung)
            if (hypot(tx - lx, ty - ly) * scale < 40f * density) {
                strokePaint.strokeWidth = w
                canvas.drawLine(lx, ly, tx, ty, strokePaint)
            }
        } finally {
            predicted.recycle()
        }
    }

    private fun drawLaser(canvas: Canvas) {
        if (laserTrail.isEmpty()) return
        val now = SystemClock.uptimeMillis()
        laserTrail.removeAll { now - it.t > LASER_FADE_MS }
        if (laserTrail.isEmpty()) return
        val c = config.laserColor
        for (i in 1 until laserTrail.size) {
            val a = laserTrail[i - 1]; val b = laserTrail[i]
            val life = 1f - (now - b.t).toFloat() / LASER_FADE_MS
            laserPaint.color = c
            laserPaint.alpha = (200 * life).toInt().coerceIn(0, 255)
            laserPaint.strokeWidth = 5f * density * (0.4f + 0.6f * life)
            canvas.drawLine(a.x, a.y, b.x, b.y, laserPaint)
        }
        if (mode == Mode.LASER) {
            val last = laserTrail.last()
            fillPaint.color = c
            fillPaint.alpha = 70
            canvas.drawCircle(last.x, last.y, 14f * density, fillPaint)
            fillPaint.alpha = 255
            canvas.drawCircle(last.x, last.y, 6f * density, fillPaint)
        }
        postInvalidateOnAnimation()
    }

    private fun drawLasso(canvas: Canvas) {
        val p = Path()
        if (config.selectMode == SelectMode.RECT) {
            val r = rectOf(lasso.toArray())
            p.addRect(sx(r[0]), sy(r[1]), sx(r[2]), sy(r[3]), Path.Direction.CW)
        } else {
            p.moveTo(sx(lasso[0]), sy(lasso[1]))
            for (i in 1 until lasso.size / 2) p.lineTo(sx(lasso[2 * i]), sy(lasso[2 * i + 1]))
            p.close()
        }
        canvas.drawPath(p, lassoFill)
        canvas.drawPath(p, lassoPaint)
    }

    /** Auswahlrahmen, Griffe, Drehgriff und Kontrollpunkte. */
    private fun drawSelectionDecor(canvas: Canvas) {
        if (selected.isNotEmpty() && config.tool == Tool.SELECT) {
            val q = selectionQuad() ?: return
            val path = Path().apply {
                moveTo(q[0], q[1]); lineTo(q[2], q[3]); lineTo(q[4], q[5]); lineTo(q[6], q[7]); close()
            }
            canvas.drawPath(path, selPaint)
            val hs = boxHandles(q)
            canvas.drawLine(hs[8], hs[9], hs[16], hs[17], handleStroke)
            for (i in 0 until 9) {
                val x = hs[2 * i]; val y = hs[2 * i + 1]
                if (i < 4 || i == 8) {
                    canvas.drawCircle(x, y, handleRadius, handleFill); canvas.drawCircle(x, y, handleRadius, handleStroke)
                } else {
                    val r = handleRadius * 0.8f
                    canvas.drawRect(x - r, y - r, x + r, y + r, handleFill); canvas.drawRect(x - r, y - r, x + r, y + r, handleStroke)
                }
            }
        }
        if (mode == Mode.TRANSFORM) return
        controlShape()?.let { s ->
            val h = ItemRender.handles(s)
            for (i in 0 until h.size / 2) {
                val x = sx(h[2 * i]); val y = sy(h[2 * i + 1])
                canvas.drawCircle(x, y, handleRadius + 1.5f * density, handleFill)
                canvas.drawCircle(x, y, handleRadius, pointFill)
            }
        }
    }

    /**
     * Seitenvorlage einer Seite (Oberkante [top] in px). Maße in Seiteneinheiten: 720 Einheiten ≈ 20 cm,
     * also 18 Einheiten ≈ 5 mm. Nur Anzeige, kein Export.
     */
    private fun drawTemplate(canvas: Canvas, sc: Float, top: Float, bg: PageBackground) {
        if (bg == PageBackground.PLAIN) return
        val left = offsetX
        val visT = max(top, 0f); val visB = min(top + onePageH * sc, height.toFloat())
        if (visT >= visB) return
        val thin = max(1f, 0.6f * density)
        gridPaint.strokeWidth = thin
        gridPaint.color = GRID_COLOR
        dotPaint.color = DOT_COLOR
        val cell = ItemRender.TICK_SPACING

        // Waagerechte Linien im Abstand [gap] zwischen y0 und y1, von x0 bis x1 (Einheiten)
        fun hLines(gap: Float, y0: Float = gap, y1: Float = onePageH, x0: Float = 0f, x1: Float = pageW) {
            if (gap * sc < 2.5f) return
            var j = max(0, ceil(((visT - top) / sc - y0) / gap).toInt())
            while (true) {
                val yu = y0 + j * gap
                if (yu > y1 + 0.01f) break
                val y = top + yu * sc
                if (y > visB) break
                canvas.drawLine(left + x0 * sc, y, left + x1 * sc, y, gridPaint); j++
            }
        }

        fun vLines(gap: Float) {
            if (gap * sc < 2.5f) return
            var i = 1
            while (i * gap < pageW) {
                val x = left + i * gap * sc
                if (x > width) break
                if (x >= 0) canvas.drawLine(x, visT, x, visB, gridPaint)
                i++
            }
        }

        fun dots(gapX: Float, gapY: Float, shiftOdd: Boolean) {
            if (gapY * sc < 5f) return
            val r = max(1.1f * density, 0.9f * sc)
            var j = max(1, floor((visT - top) / sc / gapY).toInt())
            while (true) {
                val yu = j * gapY
                if (yu >= onePageH) break
                val y = top + yu * sc
                if (y > visB) break
                var xu = if (shiftOdd && j % 2 == 1) gapX / 2 else gapX
                while (xu < pageW) {
                    val x = left + xu * sc
                    if (x > width) break
                    if (x >= 0) canvas.drawCircle(x, y, r, dotPaint)
                    xu += gapX
                }
                j++
            }
        }

        fun vLine(xu: Float, color: Int, y0: Float = 0f, y1: Float = onePageH) {
            gridPaint.color = color
            canvas.drawLine(left + xu * sc, max(visT, top + y0 * sc), left + xu * sc, min(visB, top + y1 * sc), gridPaint)
            gridPaint.color = GRID_COLOR
        }

        when (bg) {
            PageBackground.GRID -> { vLines(cell); hLines(cell) }
            PageBackground.GRID_SMALL -> { vLines(cell / 2); hLines(cell / 2) }
            PageBackground.LINES -> hLines(cell * 1.5f)
            PageBackground.LINES_NARROW -> hLines(cell * 1.2f)
            PageBackground.LINES_MARGIN -> {
                hLines(cell * 1.5f, y0 = cell * 5)
                vLine(cell * 5, MARGIN_COLOR)
            }
            PageBackground.DOTS -> dots(cell, cell, false)
            PageBackground.ISO_DOTS -> dots(cell, cell * 0.866f, true)
            PageBackground.CORNELL -> {
                val head = cell * 4; val cue = pageW * 0.28f; val summary = onePageH - cell * 11
                hLines(cell * 1.5f, y0 = head, y1 = summary, x0 = cue)
                gridPaint.color = CORNELL_COLOR; gridPaint.strokeWidth = thin * 1.6f
                canvas.drawLine(left, top + head * sc, left + pageW * sc, top + head * sc, gridPaint)
                canvas.drawLine(left, top + summary * sc, left + pageW * sc, top + summary * sc, gridPaint)
                vLine(cue, CORNELL_COLOR, head, summary)
                gridPaint.strokeWidth = thin
            }
            PageBackground.MUSIC -> {
                gridPaint.color = MUSIC_COLOR
                val line = cell * 0.4f
                var staff = cell * 4
                while (staff + 4 * line < onePageH - cell * 2) {
                    for (l in 0 until 5) {
                        val y = top + (staff + l * line) * sc
                        if (y in visT..visB) canvas.drawLine(left + cell * 2 * sc, y, left + (pageW - cell * 2) * sc, y, gridPaint)
                    }
                    staff += cell * 4.5f
                }
                gridPaint.color = GRID_COLOR
            }
            PageBackground.MILLIMETER -> {
                val mm = cell / 5f
                gridPaint.color = MM_FINE
                if (mm * sc >= 4f) { vLines(mm); hLines(mm) }
                gridPaint.color = MM_MID
                vLines(cell); hLines(cell)
                gridPaint.color = MM_STRONG; gridPaint.strokeWidth = thin * 1.4f
                vLines(cell * 2); hLines(cell * 2)
                gridPaint.color = GRID_COLOR; gridPaint.strokeWidth = thin
            }
            PageBackground.TODO -> {
                val gap = cell * 2
                hLines(gap, y0 = gap * 2)
                gridPaint.color = TODO_BOX
                var yu = gap * 2 - gap * 0.72f
                val box = gap * 0.44f
                while (yu < onePageH) {
                    val y = top + yu * sc
                    if (y > visB) break
                    if (y + box * sc >= visT) canvas.drawRoundRect(left + cell * 1.4f * sc, y, left + (cell * 1.4f + box) * sc, y + box * sc, 2f * density, 2f * density, gridPaint)
                    yu += gap
                }
                gridPaint.color = GRID_COLOR
            }
            PageBackground.PLAIN -> Unit
        }
    }

    // -----------------------------------------------------------------------------------------
    // Auswahl-Geometrie
    // -----------------------------------------------------------------------------------------

    /** Seitenrechteck der Auswahl (ohne Live-Transformation). */
    private fun selectionBox(): FloatArray? {
        if (selected.isEmpty()) return null
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (item in document.items) {
            if (item.id !in selected) continue
            val bb = rendered(item).bounds
            l = min(l, bb[0]); t = min(t, bb[1]); r = max(r, bb[2]); b = max(b, bb[3])
        }
        if (l > r) return null
        val pad = 4f
        return floatArrayOf(l - pad, t - pad, r + pad, b + pad)
    }

    /** Ecken des Auswahlrahmens auf dem Bildschirm (TL, TR, BR, BL), inkl. Live-Transformation. */
    private fun selectionQuad(): FloatArray? {
        val b = if (mode == Mode.TRANSFORM) tBox else selectionBox() ?: return null
        val corners = floatArrayOf(b[0], b[1], b[2], b[1], b[2], b[3], b[0], b[3])
        val m = if (mode == Mode.TRANSFORM) liveMatrix else null
        val c = m?.apply(corners) ?: corners
        return FloatArray(8) { if (it % 2 == 0) sx(c[it]) else sy(c[it]) }
    }

    /** Griffe: 0–3 Ecken, 4 oben, 5 rechts, 6 unten, 7 links, 8 Drehgriff. */
    private fun boxHandles(q: FloatArray): FloatArray {
        fun mid(i: Int, j: Int) = floatArrayOf((q[2 * i] + q[2 * j]) / 2, (q[2 * i + 1] + q[2 * j + 1]) / 2)
        val top = mid(0, 1); val right = mid(1, 2); val bottom = mid(2, 3); val left = mid(3, 0)
        val ex = q[2] - q[0]; val ey = q[3] - q[1]
        val el = max(1e-3f, hypot(ex, ey))
        val nx = ey / el; val ny = -ex / el
        val rot = floatArrayOf(top[0] + nx * 30f * density, top[1] + ny * 30f * density)
        return floatArrayOf(q[0], q[1], q[2], q[3], q[4], q[5], q[6], q[7]) + top + right + bottom + left + rot
    }

    private fun controlShape(): ShapeItem? {
        if (config.tool == Tool.SELECT) {
            if (selected.size != 1) return null
            return document.find(selected.first()) as? ShapeItem
        }
        val id = editShapeId ?: return null
        return document.find(id) as? ShapeItem
    }

    private fun notifySelection() {
        if (selected.isEmpty() || config.tool != Tool.SELECT) { listener?.onSelectionChanged(null); return }
        val q = selectionQuad() ?: run { listener?.onSelectionChanged(null); return }
        val items = selectedItems()
        val shapes = items.filterIsInstance<ShapeItem>()
        listener?.onSelectionChanged(
            SelectionInfo(
                count = items.size,
                left = min(min(q[0], q[2]), min(q[4], q[6])),
                top = min(min(q[1], q[3]), min(q[5], q[7])),
                right = max(max(q[0], q[2]), max(q[4], q[6])),
                bottom = max(max(q[1], q[3]), max(q[5], q[7])),
                canFill = shapes.any { it.canFill },
                canArrow = shapes.any { it.canArrow },
                canAddPoint = items.size == 1 && shapes.size == 1 && (shapes[0].kind == ShapeKind.CURVE || shapes[0].kind == ShapeKind.POLYGON),
                hasInk = items.any { it is InkItem && it.pen != PenType.TEXTMARKER },
                stickyId = items.filterIsInstance<StickyItem>().singleOrNull()?.id,
            ),
        )
    }

    // -----------------------------------------------------------------------------------------
    // Eingabe
    // -----------------------------------------------------------------------------------------

    private fun eraserRadiusPx() = config.eraserSize * density

    private fun isStylus(e: MotionEvent, i: Int): Boolean {
        val t = e.getToolType(i)
        return t == MotionEvent.TOOL_TYPE_STYLUS || t == MotionEvent.TOOL_TYPE_ERASER
    }

    private fun stylusErases(e: MotionEvent, i: Int): Boolean =
        isStylus(e, i) && ((e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0 || e.getToolType(i) == MotionEvent.TOOL_TYPE_ERASER)

    /** Entscheidet beim Aufsetzen von Stift/Finger, was passiert. false = verschieben/zoomen. */
    private fun begin(e: MotionEvent, idx: Int): Boolean {
        val x = e.getX(idx); val y = e.getY(idx)
        activePointerId = e.getPointerId(idx)
        val stylus = isStylus(e, idx)
        if (config.readMode) {
            // Lesemodus: nichts verändern – nur der Laserpointer zeigt
            if (config.tool == Tool.LASER && (stylus || !config.stylusOnly)) { grab(e); startLaser(x, y); return true }
            return false
        }
        hoverX = -1f
        penButtonDownAt = 0L // Taste beim Aufsetzen gehalten = Radierer, kein Pop-up
        if (stylusErases(e, idx)) { flushWet(); startErase(x, y, sideButton = true); grab(e); return true }
        if (config.pickColor) { grab(e); mode = Mode.PICK; return true }
        if (!stylus && config.stylusOnly) return false
        grab(e)
        drawStylus = stylus
        if (config.tool != Tool.PEN && config.tool != Tool.HIGHLIGHTER) flushWet()
        when (config.tool) {
            Tool.PEN, Tool.HIGHLIGHTER, Tool.SHAPES -> {
                if (tryStartHandle(x, y)) return true
                editShapeId = null
                if (config.padActive && config.tool == Tool.PEN) { mode = Mode.CARET; return true }
                if (config.tool == Tool.SHAPES) startShape(x, y) else startDraw(e, idx)
            }
            Tool.ERASER -> startErase(x, y, sideButton = false)
            Tool.SELECT -> {
                if (selected.isNotEmpty()) {
                    if (tryStartHandle(x, y)) return true
                    if (tryStartTransform(x, y)) return true
                }
                if (selected.isNotEmpty()) { clearSelectionInternal(); notifySelection() }
                mode = Mode.LASSO
                lasso.clear(); lasso.add(px(x)); lasso.add(py(y))
            }
            Tool.LASER -> startLaser(x, y)
        }
        invalidate()
        return true
    }

    private fun grab(e: MotionEvent) {
        requestUnbufferedDispatch(e)
        parent?.requestDisallowInterceptTouchEvent(true)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stopFling()
                predictor?.record(e)
                if (showAddPage && addPageRect().contains(e.x, e.y)) { mode = Mode.BUTTON; return true }
                // Finger auf Lineal/Geodreieck: verschieben (1 Finger), drehen (2 Finger)
                if (ruler.kind != RulerKind.NONE && !config.rulerLocked && !isStylus(e, 0) && ruler.contains(px(e.x), py(e.y))) {
                    mode = Mode.RULER; rulerGesture(e); return true
                }
                if (!begin(e, 0)) {
                    mode = Mode.NAVIGATE
                    gestureDetector.onTouchEvent(e)
                    navigate(e)
                }
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = e.actionIndex
                if (mode == Mode.RULER && !isStylus(e, idx)) { rulerGesture(e); return true }
                // Handfläche lag zuerst auf – der danach aufgesetzte S Pen arbeitet trotzdem
                if ((mode == Mode.NAVIGATE || mode == Mode.RULER) && isStylus(e, idx)) {
                    if (begin(e, idx)) return true
                }
                // Zweiter Finger beim Fingerzeichnen → abbrechen, zoomen/verschieben
                val activeIdx = e.findPointerIndex(activePointerId)
                if (mode != Mode.NAVIGATE && mode != Mode.NONE && activeIdx >= 0 && !isStylus(e, activeIdx)) {
                    cancelGesture()
                    mode = Mode.NAVIGATE
                    navigate(e, restart = true)
                    return true
                }
                if (mode == Mode.NAVIGATE) navigate(e)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (mode == Mode.NAVIGATE) { navigate(e); return true }
                if (mode == Mode.RULER) { rulerGesture(e); return true }
                if (mode == Mode.IGNORE || mode == Mode.BUTTON || mode == Mode.PICK) return true
                val i = e.findPointerIndex(activePointerId)
                if (i < 0) return true
                if (mode == Mode.DRAW) predictor?.record(e)
                for (h in 0 until e.historySize) move(e.getHistoricalX(i, h), e.getHistoricalY(i, h), e.getHistoricalPressure(i, h))
                move(e.getX(i), e.getY(i), e.getPressure(i))
                if (mode == Mode.DRAW && wetStroke) sendWet() else invalidate()
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (mode == Mode.RULER) {
                    rulerGesture(e)
                } else if (mode == Mode.NAVIGATE) {
                    navigate(e)
                } else if (e.getPointerId(e.actionIndex) == activePointerId && mode != Mode.IGNORE) {
                    val i = e.actionIndex
                    move(e.getX(i), e.getY(i), e.getPressure(i))
                    finish(e.getX(i), e.getY(i))
                    mode = Mode.NONE
                    activePointerId = -1
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (mode == Mode.BUTTON) {
                    if (addPageRect().contains(e.x, e.y)) {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        listener?.onAddPage()
                    }
                } else if (mode == Mode.NAVIGATE) {
                    gestureDetector.onTouchEvent(e)
                    navigate(e)
                } else if (mode != Mode.NONE && mode != Mode.IGNORE) {
                    move(e.x, e.y, e.pressure)
                    finish(e.x, e.y)
                }
                mode = Mode.NONE
                activePointerId = -1
                invalidate()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (mode == Mode.NAVIGATE) endNavigate(fling = false)
                cancelGesture()
                mode = Mode.NONE
                activePointerId = -1
                invalidate()
                return true
            }
            else -> return true
        }
    }

    // --- Verschieben, Zoomen, Nachlauf ---------------------------------------------------------

    /** Lineal/Geodreieck mit den Fingern verschieben und drehen (rastet bei 15°-Schritten ein). */
    private fun rulerGesture(e: MotionEvent) {
        val m = measure(e)
        val count = m[3].toInt()
        val skip = if (e.actionMasked == MotionEvent.ACTION_POINTER_UP || e.actionMasked == MotionEvent.ACTION_UP) e.actionIndex else -1
        val idx = (0 until e.pointerCount).filter { it != skip }
        val turn = if (idx.size >= 2) Ruler.angleOf(e.getX(idx[0]), e.getY(idx[0]), e.getX(idx[1]), e.getY(idx[1])) else 0f
        if (e.actionMasked != MotionEvent.ACTION_MOVE || count != rulerCount) {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) rulerRawAngle = ruler.angle
            rulerCount = count; rulerFx = m[0]; rulerFy = m[1]; rulerTurn = turn
            invalidate()
            return
        }
        ruler.cx += (m[0] - rulerFx) / scale
        ruler.cy += (m[1] - rulerFy) / scale
        if (count >= 2) {
            var d = turn - rulerTurn
            if (d > Math.PI) d -= (2 * Math.PI).toFloat()
            if (d < -Math.PI) d += (2 * Math.PI).toFloat()
            // Um den Schwerpunkt der Finger drehen
            val fx = px(m[0]); val fy = py(m[1])
            val c = kotlin.math.cos(d); val s = kotlin.math.sin(d)
            val dx = ruler.cx - fx; val dy = ruler.cy - fy
            ruler.cx = fx + c * dx - s * dy; ruler.cy = fy + s * dx + c * dy
            rulerRawAngle += d
            ruler.angle = rulerRawAngle
            val snapped = ruler.snapAngle()
            if (snapped && !rulerSnapped) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            rulerSnapped = snapped
        }
        rulerFx = m[0]; rulerFy = m[1]; rulerTurn = turn
        invalidate()
    }

    private fun stopFling() {
        removeCallbacks(flingRunnable)
        scroller.forceFinished(true)
    }

    /** Schwerpunkt und mittlerer Abstand aller aufliegenden Finger (ohne den, der gerade abgehoben wird). */
    private fun measure(e: MotionEvent): FloatArray {
        val skip = if (e.actionMasked == MotionEvent.ACTION_POINTER_UP || e.actionMasked == MotionEvent.ACTION_UP) e.actionIndex else -1
        var n = 0; var cx = 0f; var cy = 0f
        for (i in 0 until e.pointerCount) if (i != skip) { cx += e.getX(i); cy += e.getY(i); n++ }
        if (n == 0) return floatArrayOf(0f, 0f, 0f, 0f)
        cx /= n; cy /= n
        var span = 0f
        for (i in 0 until e.pointerCount) if (i != skip) span += hypot(e.getX(i) - cx, e.getY(i) - cy)
        return floatArrayOf(cx, cy, span / n, n.toFloat())
    }

    /**
     * Ein Finger verschiebt, zwei Finger verschieben und zoomen gleichzeitig – auch wenn ein Finger dazukommt
     * oder abgehoben wird, bleibt die Bewegung durchgehend. Mit Zoom-Sperre verschieben nur zwei Finger, ohne Zoom.
     */
    private fun navigate(e: MotionEvent, restart: Boolean = false) {
        val m = measure(e)
        val count = m[3].toInt()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                velocity?.recycle(); velocity = VelocityTracker.obtain()
                navStartX = e.x; navStartY = e.y; navStartTime = e.eventTime
                navMoved = false; navMulti = false
                navCx = m[0]; navCy = m[1]; navSpan = m[2]; navCount = count
                velocity?.addMovement(e)
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                // Fingerzahl ändert sich: neu ansetzen, damit nichts springt
                if (restart || velocity == null) { velocity?.recycle(); velocity = VelocityTracker.obtain() }
                navMulti = true
                navCx = m[0]; navCy = m[1]; navSpan = m[2]; navCount = count
                velocity?.clear()
            }
            MotionEvent.ACTION_MOVE -> {
                userMoved = true
                if (count != navCount) { navCx = m[0]; navCy = m[1]; navSpan = m[2]; navCount = count; return }
                if (!navMoved && hypot(e.x - navStartX, e.y - navStartY) > touchSlop) navMoved = true
                if (count >= 2) navMoved = true
                val canPan = !config.zoomLocked || count >= 2
                if (canPan && (navMoved)) {
                    offsetX += m[0] - navCx; offsetY += m[1] - navCy
                    if (count >= 2 && !config.zoomLocked && navSpan > 8f && m[2] > 8f) {
                        zoomAround(zoom * m[2] / navSpan, m[0], m[1])
                    } else {
                        clampOffset(); viewportChanged()
                    }
                    velocity?.addMovement(e)
                }
                navCx = m[0]; navCy = m[1]; navSpan = m[2]
            }
            MotionEvent.ACTION_UP -> {
                velocity?.addMovement(e)
                val tap = !navMoved && !navMulti && e.eventTime - navStartTime < 300
                if (tap) onFingerTap(e.x, e.y)
                endNavigate(fling = navMoved && (!config.zoomLocked || navMulti))
            }
        }
    }

    private fun endNavigate(fling: Boolean) {
        val v = velocity ?: return
        if (fling) {
            v.computeCurrentVelocity(1000, maxFling)
            val vx = v.xVelocity; val vy = v.yVelocity
            if (hypot(vx, vy) > minFling * 2) {
                val b = offsetBounds()
                scroller.fling(offsetX.toInt(), offsetY.toInt(), vx.toInt(), vy.toInt(), b[0].toInt(), b[1].toInt(), b[2].toInt(), b[3].toInt())
                postOnAnimation(flingRunnable)
            }
        }
        v.recycle(); velocity = null
    }

    /** Ein Fingertipp: beendet die Auswahl bzw. die Kontrollpunkte einer Form (Stift muss dafür nicht benutzt werden). */
    private fun onFingerTap(x: Float, y: Float) {
        if (selected.isNotEmpty()) {
            val q = selectionQuad()
            val inside = q != null && pointInQuad(q, x, y)
            if (!inside) { clearSelectionInternal(); notifySelection(); invalidate() }
        } else if (editShapeId != null) {
            editShapeId = null; invalidate()
        }
    }

    private fun pointInQuad(q: FloatArray, x: Float, y: Float): Boolean {
        var inside = false
        var j = 3
        for (i in 0 until 4) {
            val xi = q[2 * i]; val yi = q[2 * i + 1]; val xj = q[2 * j]; val yj = q[2 * j + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        return inside
    }

    private fun cancelGesture() {
        removeCallbacks(holdRunnable)
        if (mode == Mode.DRAW) flushWet()
        when (mode) {
            Mode.ERASE -> finishErase()
            Mode.HANDLE -> handleOriginal?.let { orig ->
                val i = document.indexOf(orig.id)
                if (i >= 0) document.items[i] = orig
                nodeDirty = true
            }
            else -> Unit
        }
        activePoints.clear(); activePressures.clear()
        holdShape = null; shapePreview = null; liveMatrix = null
        lasso.clear()
    }

    private fun move(x: Float, y: Float, pressure: Float) {
        when (mode) {
            Mode.DRAW -> {
                addPoint(x, y, pressure)
                if (hypot(x - holdAnchorX, y - holdAnchorY) > 5f * density) {
                    holdAnchorX = x; holdAnchorY = y
                    removeCallbacks(holdRunnable)
                    postDelayed(holdRunnable, HOLD_MS)
                }
            }
            Mode.HOLD -> {
                val s = holdShape ?: return
                if (s.kind == ShapeKind.LINE) {
                    val (ex, ey) = ItemRender.angleSnap(s.pts[0], s.pts[1], clampX(px(x)), clampY(py(y)))
                    holdShape = s.copy(pts = floatArrayOf(s.pts[0], s.pts[1], ex, ey))
                }
            }
            Mode.SHAPE -> updateShape(x, y)
            Mode.ERASE -> eraseAt(x, y)
            Mode.LASSO -> {
                val lx = px(x); val ly = py(y)
                val n = lasso.size / 2
                if (n == 0 || hypot(lasso[2 * n - 2] - lx, lasso[2 * n - 1] - ly) * scale > 2f) { lasso.add(lx); lasso.add(ly) }
            }
            Mode.TRANSFORM -> updateTransform(x, y)
            Mode.HANDLE -> updateHandle(x, y)
            Mode.LASER -> laserTrail += LaserPoint(x, y, SystemClock.uptimeMillis())
            else -> Unit
        }
    }

    private fun finish(x: Float, y: Float) {
        removeCallbacks(holdRunnable)
        when (mode) {
            Mode.DRAW -> finishDraw()
            Mode.HOLD -> finishHold()
            Mode.SHAPE -> finishShape()
            Mode.ERASE -> finishErase()
            Mode.LASSO -> finishLasso(x, y)
            Mode.TRANSFORM -> finishTransform()
            Mode.HANDLE -> finishHandle()
            Mode.CARET -> {
                caretX = clampX(px(x)); caretY = clampY(py(y)); caretLineStart = caretX
                invalidate()
            }
            Mode.PICK -> pickColorAt(x, y)
            else -> Unit
        }
    }

    /** Pipette: Farbe des obersten Elements unter dem Finger/Stift. */
    private fun pickColorAt(x: Float, y: Float) {
        val ux = px(x); val uy = py(y)
        val r = 8f * density / scale
        for (item in document.items.asReversed()) {
            val strokes = rendered(item).strokes
            val color = when {
                ItemRender.hitTest(item, strokes, ux, uy, r) -> when (item) {
                    is InkItem -> item.color
                    is ShapeItem -> item.strokeColor
                    is TextItem -> item.color
                    is StickyItem -> item.color
                }
                item is ShapeItem && item.hasFill && ItemRender.fillPolygon(item)?.let { ItemRender.pointInPolygon(it, ux, uy) } == true -> item.fillColor
                else -> continue
            }
            performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            listener?.onColorPicked(color)
            return
        }
    }

    // --- Schnelles Schreiben ---------------------------------------------------------------------

    /** Schneller Puffer leeren (z. B. vor dem Verschieben oder nach Rückgängig). */
    private fun flushWet() {
        removeCallbacks(clearWet)
        if (wetStroke) wetStroke = false
        wetInk?.clear()
    }

    private fun wetAllowed(): Boolean {
        val w = wetInk ?: return false
        if (!config.fastInk || (drawColor ushr 24) != 0xFF) return false
        if (drawPen == PenType.TEXTMARKER || drawPen == PenType.BLEISTIFT) return false
        return w.isValid
    }

    /**
     * Neue Punkte des Strichs als Stück in den schnellen Puffer zeichnen. Der Strich läuft wie der fertige Strich
     * als Kurve durch die Mittelpunkte der Rohpunkte (ohne Knicke); das letzte Stück bis zur Stiftspitze wird
     * vorläufig gerade gezogen und beim nächsten Stück von der Kurve überdeckt.
     */
    private fun sendWet() {
        val w = wetInk ?: return
        val n = activePoints.size / 2
        if (n == 0 || n == wetSent) return
        val out = FloatList(64)
        val widths = FloatList(32)
        fun px0(i: Int) = sx(activePoints[2 * i])
        fun py0(i: Int) = sy(activePoints[2 * i + 1])
        if (n == 1) {
            out.add(px0(0)); out.add(py0(0)); widths.add(liveWidth(0, 0) * scale)
        } else {
            // Kurvenstücke i = max(1, wetSent-1) … n-2 (jedes von Mitte(i-1,i) über i nach Mitte(i,i+1))
            val firstQuad = max(1, wetSent - 1)
            var sxp = if (firstQuad == 1) px0(0) else (px0(firstQuad - 1) + px0(firstQuad)) / 2f
            var syp = if (firstQuad == 1) py0(0) else (py0(firstQuad - 1) + py0(firstQuad)) / 2f
            out.add(sxp); out.add(syp)
            for (i in firstQuad..n - 2) {
                val cx = px0(i); val cy = py0(i)
                val ex = (cx + px0(i + 1)) / 2f; val ey = (cy + py0(i + 1)) / 2f
                val len = hypot(cx - sxp, cy - syp) + hypot(ex - cx, ey - cy)
                val steps = max(1, ceil(len / 3f).toInt())
                val wd = liveWidth(i, i + 1) * scale
                for (k in 1..steps) {
                    val t = k.toFloat() / steps; val u = 1f - t
                    out.add(u * u * sxp + 2 * u * t * cx + t * t * ex)
                    out.add(u * u * syp + 2 * u * t * cy + t * t * ey)
                    widths.add(wd)
                }
                sxp = ex; syp = ey
            }
            // vorläufiges Ende bis zur Stiftspitze
            out.add(px0(n - 1)); out.add(py0(n - 1)); widths.add(liveWidth(n - 2, n - 1) * scale)
        }
        w.render(WetSegment(out.toArray(), widths.toArray(), drawColor))
        wetSent = n
    }

    /** Breite der Teilstrecke i→j beim Schreiben (Seiteneinheiten). */
    private fun liveWidth(i: Int, j: Int): Float {
        val p = (activePressures[i] + activePressures[j]) / 2
        return when (drawPen) {
            PenType.FUELLER -> ItemRender.fuellerWidth(drawSize, p)
            PenType.PINSEL -> ItemRender.pinselWidth(drawSize, p, 0.5f)
            PenType.KALLIGRAFIE -> {
                val n = activePoints.size / 2
                val a = max(0, i - 2); val b = min(n - 1, j + 2)
                ItemRender.calligraphyWidth(drawSize, activePoints[2 * b] - activePoints[2 * a], activePoints[2 * b + 1] - activePoints[2 * a + 1])
            }
            else -> drawSize
        }
    }


    private fun clampX(v: Float) = v.coerceIn(0f, pageW)
    private fun clampY(v: Float) = v.coerceIn(0f, pageH)

    // --- Laserpointer ---------------------------------------------------------------------------

    private fun startLaser(x: Float, y: Float) {
        mode = Mode.LASER
        laserTrail.clear()
        laserTrail += LaserPoint(x, y, SystemClock.uptimeMillis())
        invalidate()
    }

    // --- Stift & Textmarker ------------------------------------------------------------------

    private fun startDraw(e: MotionEvent, idx: Int) {
        mode = Mode.DRAW
        if (config.tool == Tool.HIGHLIGHTER) {
            drawPen = PenType.TEXTMARKER
            drawColor = ItemRender.withAlpha(config.highlighterColor, config.highlighterAlpha)
            drawSize = config.highlighterSize
        } else {
            drawPen = config.penType; drawColor = config.penColor; drawSize = config.penSize
        }
        activePoints.clear(); activePressures.clear()
        // Am Lineal/Geodreieck: Strich läuft an der nächsten Kante entlang
        rulerEdge = if (ruler.kind != RulerKind.NONE) ruler.snapEdge(clampX(px(e.getX(idx))), clampY(py(e.getY(idx))), 24f * density / scale) else null
        addPoint(e.getX(idx), e.getY(idx), e.getPressure(idx))
        removeCallbacks(clearWet)
        wetStroke = wetAllowed() && !(drawPen == PenType.TEXTMARKER && config.highlighterStraight)
        if (wetStroke) {
            wetInk?.clipTop = paddingTopPx
            wetInk?.clipBottom = height - paddingBottomPx
            wetSent = 0
            sendWet()
        } else {
            wetInk?.clear()
        }
        holdAnchorX = e.getX(idx); holdAnchorY = e.getY(idx)
        removeCallbacks(holdRunnable)
        postDelayed(holdRunnable, HOLD_MS)
        // Schreibhilfe: neue Zeile? Dann die vorige automatisch begradigen
        if (drawPen != PenType.TEXTMARKER) {
            val y0 = activePoints[1]
            guideRowTop = floor(y0 / ROW_HEIGHT) * ROW_HEIGHT
            if (config.autoAlign && alignLineIds.isNotEmpty() && (y0 < alignBand[0] - ROW_HEIGHT * 0.6f || y0 > alignBand[1] + ROW_HEIGHT * 0.6f)) {
                finishAutoAlignLine()
            }
        }
    }

    private fun addPoint(x: Float, y: Float, pressure: Float) {
        var px = clampX(px(x)); var py = clampY(py(y))
        rulerEdge?.let { edge ->
            val (rx, ry) = ruler.snapPoint(edge, px, py, drawSize / 2f + 0.6f)
            px = clampX(rx); py = clampY(ry)
        }
        val n = activePoints.size / 2
        if (n > 0) {
            val lx = activePoints[(n - 1) * 2]; val ly = activePoints[(n - 1) * 2 + 1]
            if (abs(px - lx) * scale < 0.5f && abs(py - ly) * scale < 0.5f) return
        }
        activePoints.add(px); activePoints.add(py)
        val p = if (drawStylus) pressure.coerceIn(0.05f, 1f) else 0.6f
        smoothPressure = if (n == 0 || smoothPressure < 0f) p else smoothPressure + 0.35f * (p - smoothPressure)
        activePressures.add(smoothPressure)
    }

    private fun finishDraw() {
        if (activePoints.size < 2) return
        var raw = activePoints.toArray()
        val rawP = activePressures.toArray()
        activePoints.clear(); activePressures.clear()
        if (wetStroke) { wetStroke = false; postDelayed(clearWet, WET_CLEAR_MS) }
        rulerEdge = null
        // Textmarker „Gerade Linien“: von Anfang bis Ende, fast waagerecht → ganz waagerecht
        if (drawPen == PenType.TEXTMARKER && config.highlighterStraight && raw.size >= 4) {
            val (ex, ey) = straightEnd(raw)
            raw = floatArrayOf(raw[0], raw[1], ex, ey)
            val item = InkItem(document.newId(), drawPen, drawColor, drawSize, raw)
            document.items.add(insertIndexFor(item), item)
            edited()
            return
        }
        // Formen automatisch korrigieren (ohne Halten): nur deutliche, größere Formen
        if (config.autoShape && drawPen != PenType.TEXTMARKER) {
            val r = ShapeRecognizer.recognize(raw)
            val bb = ItemRender.boundsOf(raw)
            val diag = hypot(bb[2] - bb[0], bb[3] - bb[1])
            if (r != null && r.kind != ShapeKind.CURVE && diag > 40f) {
                val shape = ShapeItem(document.newId(), r.kind, r.pts, drawColor, strokeWidthFor(), arrowEnd = r.arrowEnd)
                document.items.add(shape)
                editShapeId = shape.id
                flushWet()
                edited()
                return
            }
        }
        val keep = StrokeGeometry.thinIndices(raw, 0.8f / scale)
        val thinned = FloatArray(keep.size * 2) { raw[keep[it / 2] * 2 + it % 2] }
        val thinnedP = FloatArray(keep.size) { rawP[keep[it]] }
        val (pts, pr) = if (keep.size == 1) {
            floatArrayOf(thinned[0], thinned[1], thinned[0] + 0.0625f, thinned[1]) to floatArrayOf(thinnedP[0], thinnedP[0])
        } else StrokeGeometry.smooth(thinned, thinnedP)
        val usesPressure = drawPen == PenType.FUELLER || drawPen == PenType.PINSEL
        val item = InkItem(document.newId(), drawPen, drawColor, drawSize, pts, if (usesPressure) pr else null)
        document.items.add(insertIndexFor(item), item)
        guideUntil = SystemClock.uptimeMillis() + 1500
        if (config.autoAlign && drawPen != PenType.TEXTMARKER) {
            val bb = ItemRender.boundsOf(pts)
            if (alignLineIds.isEmpty()) { alignBand[0] = bb[1]; alignBand[1] = bb[3] }
            else { alignBand[0] = min(alignBand[0], bb[1]); alignBand[1] = max(alignBand[1], bb[3]) }
            alignLineIds += item.id
        }
        edited()
    }

    /** Textmarker liegt immer hinter Schrift, Formen und Text (hinter allem außer anderem Textmarker). */
    private fun insertIndexFor(item: Item): Int {
        if (item !is InkItem || item.pen != PenType.TEXTMARKER) return document.items.size
        val first = document.items.indexOfFirst { !(it is InkItem && it.pen == PenType.TEXTMARKER) }
        return if (first < 0) document.items.size else first
    }

    private fun strokeWidthFor() = when (drawPen) {
        PenType.FUELLER, PenType.PINSEL -> drawSize * 0.85f
        PenType.KALLIGRAFIE -> drawSize * 0.6f
        else -> drawSize
    }

    /** Endpunkt eines geraden Textmarker-Strichs: unter 8° Neigung wird er waagerecht. */
    private fun straightEnd(raw: FloatArray): Pair<Float, Float> {
        val n = raw.size / 2
        val ex = raw[2 * n - 2]; val ey = raw[2 * n - 1]
        val angle = abs(atan2(ey - raw[1], ex - raw[0]))
        val flat = angle < 0.14f || angle > PI.toFloat() - 0.14f
        return if (flat) ex to raw[1] else ex to ey
    }

    /** Schreibhilfe: die zuletzt geschriebene Zeile begradigen (wenn eine neue Zeile beginnt). */
    private fun finishAutoAlignLine() {
        if (alignLineIds.isEmpty()) return
        val ids = alignLineIds.toSet()
        alignLineIds.clear()
        val ink = document.items.filter { it.id in ids }.filterIsInstance<InkItem>()
        if (ink.size < 2) return
        val result = HandwritingCleanup.straighten(ink)
        if (result.isNotEmpty()) replaceItems(result)
    }

    /** Stift wurde am Ende des Strichs gehalten: Form erkennen. */
    private fun onHold() {
        if (mode != Mode.DRAW || activePoints.size < 4) return
        if (drawPen == PenType.TEXTMARKER && config.highlighterStraight) return
        if (rulerEdge != null) return // am Lineal ist der Strich schon gerade
        flushWet()
        val raw = activePoints.toArray()
        // „V“ an das Ende einer Linie/Kurve gezeichnet → Pfeilspitze an dieser Linie
        if (drawPen != PenType.TEXTMARKER) ShapeRecognizer.vee(raw)?.let { v ->
            val reach = max(10f, v.size * 0.8f)
            for (i in document.items.indices.reversed()) {
                val s = document.items[i] as? ShapeItem ?: continue
                if (!s.canArrow) continue
                val n = s.pts.size / 2
                val atEnd = hypot(s.pts[2 * n - 2] - v.tipX, s.pts[2 * n - 1] - v.tipY) < reach
                val atStart = hypot(s.pts[0] - v.tipX, s.pts[1] - v.tipY) < reach
                if (atEnd || atStart) {
                    document.items[i] = if (atEnd) s.copy(arrowEnd = true) else s.copy(arrowStart = true)
                    activePoints.clear(); activePressures.clear()
                    mode = Mode.IGNORE
                    performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    editShapeId = s.id
                    edited()
                    return
                }
            }
        }
        val r = ShapeRecognizer.recognize(raw) ?: return
        if (drawPen == PenType.TEXTMARKER && r.kind != ShapeKind.LINE) return
        holdShape = ShapeItem(document.newId(), r.kind, r.pts, drawColor, strokeWidthFor(), arrowEnd = r.arrowEnd)
        mode = Mode.HOLD
        performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        invalidate()
    }

    private fun finishHold() {
        val s = holdShape ?: return
        holdShape = null
        activePoints.clear(); activePressures.clear()
        if (drawPen == PenType.TEXTMARKER) {
            // Textmarker bleibt Textmarker – nur gerade
            document.items.add(InkItem(s.id, PenType.TEXTMARKER, drawColor, drawSize, s.pts.copyOf()))
        } else {
            document.items.add(s)
            editShapeId = s.id // Kontrollpunkte sofort zeigen
        }
        edited()
    }

    // --- Formen -------------------------------------------------------------------------------

    private fun startShape(x: Float, y: Float) {
        mode = Mode.SHAPE
        shapeStartX = clampX(px(x)); shapeStartY = clampY(py(y))
        shapePreview = null
        activePoints.clear(); activePressures.clear()
        activePoints.add(shapeStartX); activePoints.add(shapeStartY)
    }

    private fun updateShape(x: Float, y: Float) {
        val cx = clampX(px(x)); val cy = clampY(py(y))
        val st = config.shapeTool
        if (st == ShapeTool.CURVE || st == ShapeTool.CURVE_ARROW) {
            val n = activePoints.size / 2
            if (hypot(activePoints[2 * n - 2] - cx, activePoints[2 * n - 1] - cy) * scale > 1.5f) { activePoints.add(cx); activePoints.add(cy) }
            return
        }
        shapePreview = buildShape(st, shapeStartX, shapeStartY, cx, cy, -1L)
    }

    private fun buildShape(st: ShapeTool, x0: Float, y0: Float, x1in: Float, y1in: Float, id: Long): ShapeItem? {
        var x1 = x1in; var y1 = y1in
        val c = config
        fun shape(kind: ShapeKind, pts: FloatArray, fill: Boolean = false, a0: Boolean = false, a1: Boolean = false) =
            ShapeItem(id, kind, pts, c.shapeColor, c.shapeWidth, if (fill) c.shapeFill else 0, a0, a1)
        when (st) {
            ShapeTool.LINE, ShapeTool.ARROW, ShapeTool.DOUBLE_ARROW -> {
                if (hypot(x1 - x0, y1 - y0) < 2f) return null
                val (ex, ey) = ItemRender.angleSnap(x0, y0, x1, y1)
                return shape(ShapeKind.LINE, floatArrayOf(x0, y0, ex, ey), a0 = st == ShapeTool.DOUBLE_ARROW, a1 = st != ShapeTool.LINE)
            }
            else -> Unit
        }
        var w = x1 - x0; var h = y1 - y0
        if (abs(w) < 2f && abs(h) < 2f) return null
        if (abs(abs(w) - abs(h)) < 0.06f * max(abs(w), abs(h)) && st != ShapeTool.AXES) {
            val m = max(abs(w), abs(h)); w = if (w < 0) -m else m; h = if (h < 0) -m else m
            x1 = x0 + w; y1 = y0 + h
        }
        val l = min(x0, x1); val r = max(x0, x1); val t = min(y0, y1); val b = max(y0, y1)
        val mx = (l + r) / 2; val my = (t + b) / 2
        return when (st) {
            ShapeTool.RECT -> shape(ShapeKind.POLYGON, floatArrayOf(l, t, r, t, r, b, l, b), fill = true)
            ShapeTool.ELLIPSE -> shape(ShapeKind.ELLIPSE, floatArrayOf(mx, my, r, my, mx, b), fill = true)
            ShapeTool.TRIANGLE -> shape(ShapeKind.POLYGON, floatArrayOf(l, b, mx, t, r, b), fill = true)
            ShapeTool.RHOMBUS -> shape(ShapeKind.POLYGON, floatArrayOf(mx, t, r, my, mx, b, l, my), fill = true)
            ShapeTool.AXES -> shape(ShapeKind.AXES, floatArrayOf(l, my, r, my, mx, b, mx, t))
            else -> null
        }
    }

    private fun finishShape() {
        val st = config.shapeTool
        val item: ShapeItem? = if (st == ShapeTool.CURVE || st == ShapeTool.CURVE_ARROW) {
            val raw = activePoints.toArray()
            activePoints.clear()
            if (raw.size < 4) null else {
                val bb = ItemRender.boundsOf(raw)
                if (hypot(bb[2] - bb[0], bb[3] - bb[1]) < 4f) null
                else ShapeItem(
                    document.newId(), ShapeKind.CURVE, ShapeRecognizer.curvePoints(raw),
                    config.shapeColor, config.shapeWidth, 0, false, st == ShapeTool.CURVE_ARROW,
                )
            }
        } else {
            shapePreview?.let { (it as ShapeItem).copy(id = document.newId()) }
        }
        shapePreview = null
        if (item == null) return
        document.items.add(item)
        editShapeId = item.id
        edited()
    }

    // --- Kontrollpunkte -----------------------------------------------------------------------

    private fun tryStartHandle(x: Float, y: Float): Boolean {
        val s = controlShape() ?: return false
        val h = ItemRender.handles(s)
        // Mit Stift/Formen nur ganz nah am Punkt greifen – sonst würde z. B. eine Pfeilspitze am Linienende den Punkt verschieben
        var best = -1; var bd = if (config.tool == Tool.SELECT) handleTouch else 11f * density
        for (i in 0 until h.size / 2) {
            val d = hypot(sx(h[2 * i]) - x, sy(h[2 * i + 1]) - y)
            if (d < bd) { bd = d; best = i }
        }
        if (best < 0) return false
        startHandle(s, best)
        return true
    }

    private fun startHandle(s: ShapeItem, index: Int) {
        mode = Mode.HANDLE
        handleShapeId = s.id
        handleIndex = index
        handleOriginal = s
        handleMoved = false
    }

    private fun updateHandle(x: Float, y: Float) {
        val i = document.indexOf(handleShapeId)
        if (i < 0) return
        val cur = document.items[i] as? ShapeItem ?: return
        var nx = clampX(px(x)); var ny = clampY(py(y))
        if (cur.kind == ShapeKind.LINE) {
            val other = if (handleIndex == 0) 1 else 0
            val (ex, ey) = ItemRender.angleSnap(cur.pts[2 * other], cur.pts[2 * other + 1], nx, ny, 3f)
            nx = ex; ny = ey
        }
        val orig = handleOriginal ?: return
        val oh = ItemRender.handles(orig)
        if (!handleMoved && hypot(sx(oh[2 * handleIndex]) - x, sy(oh[2 * handleIndex + 1]) - y) < 3f * density) return
        handleMoved = true
        document.items[i] = ItemRender.moveHandle(cur, handleIndex, nx, ny)
    }

    private fun finishHandle() {
        val now = SystemClock.uptimeMillis()
        if (!handleMoved) {
            // Doppeltippen auf einen Punkt entfernt ihn (Kurve/Vieleck)
            if (lastHandleTapIndex == handleIndex && now - lastHandleTapTime < 350) {
                lastHandleTapIndex = -1
                val i = document.indexOf(handleShapeId)
                val s = document.items.getOrNull(i) as? ShapeItem
                val reduced = s?.let { ItemRender.removePoint(it, handleIndex) }
                if (reduced != null) { document.items[i] = reduced; edited() }
            } else {
                lastHandleTapIndex = handleIndex; lastHandleTapTime = now
            }
            handleOriginal = null
            nodeDirty = true
            return
        }
        lastHandleTapIndex = -1
        handleOriginal = null
        edited()
    }

    // --- Auswahl & Transformation ----------------------------------------------------------

    private fun tryStartTransform(x: Float, y: Float): Boolean {
        val box = selectionBox() ?: return false
        val q = selectionQuad() ?: return false
        val hs = boxHandles(q)
        var best = -1; var bd = handleTouch
        for (i in 0 until 9) {
            val d = hypot(hs[2 * i] - x, hs[2 * i + 1] - y)
            if (d < bd) { bd = d; best = i }
        }
        tBox = box
        tStartX = px(x); tStartY = py(y)
        when {
            best == 8 -> { tKind = TKind.ROTATE }
            best >= 0 -> { tKind = TKind.SCALE; tHandle = best }
            else -> {
                val pad = 12f * density / scale
                if (tStartX < box[0] - pad || tStartX > box[2] + pad || tStartY < box[1] - pad || tStartY > box[3] + pad) return false
                tKind = TKind.MOVE
            }
        }
        mode = Mode.TRANSFORM
        liveMatrix = Affine.IDENTITY
        return true
    }

    private fun updateTransform(x: Float, y: Float) {
        val cx = px(x); val cy = py(y)
        val b = tBox
        liveMatrix = when (tKind) {
            TKind.MOVE -> Affine.translate(cx - tStartX, cy - tStartY)
            TKind.ROTATE -> {
                val mx = (b[0] + b[2]) / 2; val my = (b[1] + b[3]) / 2
                var ang = atan2(cy - my, cx - mx) - atan2(tStartY - my, tStartX - mx)
                val step = (PI / 12).toFloat() // 15°-Raster einrasten (±3°)
                val snapped = round(ang / step) * step
                if (abs(ang - snapped) < 3f * PI.toFloat() / 180f) ang = snapped
                Affine.rotate(ang, mx, my)
            }
            TKind.SCALE -> {
                val ax = when (tHandle) { 0, 3, 7 -> b[2]; 1, 2, 5 -> b[0]; else -> (b[0] + b[2]) / 2 }
                val ay = when (tHandle) { 0, 1, 4 -> b[3]; 2, 3, 6 -> b[1]; else -> (b[1] + b[3]) / 2 }
                val hx = when (tHandle) { 0, 3, 7 -> b[0]; 1, 2, 5 -> b[2]; else -> ax }
                val hy = when (tHandle) { 0, 1, 4 -> b[1]; 2, 3, 6 -> b[3]; else -> ay }
                if (tHandle < 4) {
                    // Ecken: gleichmäßig skalieren (Projektion auf die Diagonale)
                    val dx = hx - ax; val dy = hy - ay
                    val s = (((cx - ax) * dx + (cy - ay) * dy) / max(1e-3f, dx * dx + dy * dy)).coerceAtLeast(0.05f)
                    Affine.scale(s, s, ax, ay)
                } else {
                    // Kantenmitten: Breite und Höhe unabhängig
                    val sxv = if (tHandle == 5 || tHandle == 7) ((cx - ax) / (hx - ax)).coerceAtLeast(0.05f) else 1f
                    val syv = if (tHandle == 4 || tHandle == 6) ((cy - ay) / (hy - ay)).coerceAtLeast(0.05f) else 1f
                    Affine.scale(sxv, syv, ax, ay)
                }
            }
        }
        notifySelection()
    }

    private fun finishTransform() {
        val m = liveMatrix
        liveMatrix = null
        mode = Mode.NONE
        if (m == null || (m.a == 1f && m.b == 0f && m.c == 0f && m.d == 1f && abs(m.e) < 0.01f && abs(m.f) < 0.01f)) {
            nodeDirty = true; notifySelection(); return
        }
        for (i in document.items.indices) {
            val it = document.items[i]
            if (it.id in selected) document.items[i] = it.transformed(m)
        }
        edited()
    }

    /** Rechteck aus erstem und letztem Punkt des Lassos. */
    private fun rectOf(pts: FloatArray): FloatArray {
        val n = pts.size / 2
        if (n == 0) return floatArrayOf(0f, 0f, 0f, 0f)
        val x0 = pts[0]; val y0 = pts[1]; val x1 = pts[2 * n - 2]; val y1 = pts[2 * n - 1]
        return floatArrayOf(min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1))
    }

    private fun finishLasso(x: Float, y: Float) {
        val pts = lasso.toArray()
        lasso.clear()
        selected.clear()
        if (pts.size < 2) { notifySelection(); invalidate(); return }
        // Rechteck aus den Punkten berechnen (nicht aus dem bereits geleerten Lasso – das führte zum Absturz)
        val rect = if (config.selectMode == SelectMode.RECT) rectOf(pts) else null
        val bb = rect ?: ItemRender.boundsOf(pts)
        val tiny = hypot(bb[2] - bb[0], bb[3] - bb[1]) * scale < 10f * density
        if (tiny) {
            // Tippen: oberstes Element unter dem Stift
            val r = 8f * density / scale
            val hit = document.items.lastOrNull { ItemRender.hitTest(it, ItemRender.strokes(it), px(x), py(y), r) }
                ?: document.items.lastOrNull { it is StickyItem && ItemRender.pointInPolygon(it.corners(), px(x), py(y)) }
            if (hit != null) selected += hit.id
        } else {
            val poly = rect?.let { floatArrayOf(it[0], it[1], it[2], it[1], it[2], it[3], it[0], it[3]) } ?: pts
            for (item in document.items) {
                val s = ItemRender.samples(ItemRender.strokes(item))
                if (s.isEmpty()) continue
                var inside = 0
                for (i in 0 until s.size / 2) if (ItemRender.pointInPolygon(poly, s[2 * i], s[2 * i + 1])) inside++
                if (inside > 0 && inside >= 0.6f * (s.size / 2)) selected += item.id
            }
        }
        expandStickySelection()
        notifySelection()
        invalidate()
    }

    // --- Radierer -----------------------------------------------------------------------------

    private fun startErase(x: Float, y: Float, sideButton: Boolean) {
        mode = Mode.ERASE
        eraseAll = sideButton
        erasedSomething = false
        if (editShapeId != null) editShapeId = null
        eraseAt(x, y)
    }

    /** Darf der Radierer dieses Element entfernen? Text nie, Formen nur wenn eingeschaltet. */
    private fun erasable(item: Item): Boolean = when (item) {
        is TextItem -> false
        is StickyItem -> config.eraseShapes
        is ShapeItem -> config.eraseShapes
        // „Nur Textmarker radieren“ gilt auch für die S-Pen-Taste (wie in Samsung Notes)
        is InkItem -> !config.eraseHighlighterOnly || item.pen == PenType.TEXTMARKER
    }

    private fun eraseAt(x: Float, y: Float) {
        eraserX = x; eraserY = y
        val ex = px(x); val ey = py(y)
        val r = eraserRadiusPx() / scale
        val area = config.eraserMode == EraserMode.AREA
        var changed = false
        var i = 0
        while (i < document.items.size) {
            val item = document.items[i]
            // Erst die gespeicherte Begrenzung prüfen (billig), erst dann die Striche – und nie neu berechnen
            val rd = rendered(item)
            val bb = rd.bounds
            if (ex < bb[0] - r || ex > bb[2] + r || ey < bb[1] - r || ey > bb[3] + r ||
                !erasable(item) || !ItemRender.hitTest(item, rd.strokes, ex, ey, r)
            ) { i++; continue }
            erasedSomething = true
            changed = true
            if (area && item is InkItem) {
                // Bereichs-Radierer: nur die berührten Punkte entfernen, Rest bleibt als Teilstriche
                val pieces = splitInk(item, ex, ey, r + item.size / 2)
                document.items.removeAt(i)
                document.items.addAll(i, pieces)
                i += pieces.size
            } else {
                document.items.removeAt(i)
                selected.remove(item.id)
            }
        }
        if (changed) nodeDirty = true
    }

    private fun splitInk(item: InkItem, ex: Float, ey: Float, r: Float): List<InkItem> {
        val out = ArrayList<InkItem>()
        var start = -1
        for (k in 0..item.pointCount) {
            val keep = k < item.pointCount && hypot(item.x(k) - ex, item.y(k) - ey) > r
            if (keep && start < 0) start = k
            if (!keep && start >= 0) {
                if (k - 1 > start) out += item.slice(document.newId(), start, k - 1)
                start = -1
            }
        }
        return out
    }

    private fun finishErase() {
        eraserX = -1f; eraserY = -1f
        if (erasedSomething) edited()
        erasedSomething = false
    }

    // -----------------------------------------------------------------------------------------
    // Für Tests
    // -----------------------------------------------------------------------------------------

    fun pageToScreen(x: Float, y: Float): Pair<Float, Float> = sx(x) to sy(y)
    fun pageRect(): RectF = RectF(offsetX, offsetY, offsetX + pageW * scale, offsetY + pageH * scale)

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopFling()
        removeCallbacks(holdRunnable)
        removeCallbacks(clearWet)
    }

    companion object {
        /** So lange muss der Stift am Ende ruhig gehalten werden („Zeichnen und halten“). */
        const val HOLD_MS = 550L
        /** Zeilenhöhe der Schreibhilfe (zwei Kästchen). */
        const val ROW_HEIGHT = 36f
        const val LASER_FADE_MS = 600L
        const val MIN_ZOOM = 0.5f
        const val MAX_ZOOM = 6f
        /** So lange bleibt der schnelle Puffer nach dem Absetzen stehen, bis der fertige Strich sicher gezeichnet ist. */
        const val WET_CLEAR_MS = 90L

        private const val GRID_COLOR = 0xFFDCE3EE.toInt()
        private const val DOT_COLOR = 0xFFB9C3D3.toInt()
        private const val MARGIN_COLOR = 0xFFF2A7A7.toInt()
        private const val CORNELL_COLOR = 0xFF9DB4D6.toInt()
        private const val MUSIC_COLOR = 0xFFA9B3C2.toInt()
        private const val MM_FINE = 0xFFF6D9C8.toInt()
        private const val MM_MID = 0xFFEDB79A.toInt()
        private const val MM_STRONG = 0xFFE0906A.toInt()
        private const val TODO_BOX = 0xFF9AA6B8.toInt()
    }
}

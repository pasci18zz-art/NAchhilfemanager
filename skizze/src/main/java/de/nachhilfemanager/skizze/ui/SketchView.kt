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
import android.view.ScaleGestureDetector
import android.view.View
import de.nachhilfemanager.skizze.model.Affine
import de.nachhilfemanager.skizze.model.FloatList
import de.nachhilfemanager.skizze.model.HandwritingCleanup
import de.nachhilfemanager.skizze.model.InkItem
import de.nachhilfemanager.skizze.model.Item
import de.nachhilfemanager.skizze.model.ItemRender
import de.nachhilfemanager.skizze.model.PageBackground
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
import de.nachhilfemanager.skizze.model.TextItem
import java.util.IdentityHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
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
    }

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
            val old = field
            field = value
            if (toolChanged) {
                finishAutoAlignLine()
                clearSelectionInternal()
                notifySelection()
            }
            if (value.readMode && !old.readMode) { clearSelectionInternal(); notifySelection() }
            invalidate()
        }

    var background = PageBackground.GRID
        set(value) { field = value; invalidate() }
    var darkSurroundings = false
        set(value) { field = value; invalidate() }

    /** Platz, den Leisten oben/unten verdecken (px). */
    var paddingTopPx = 0f
        set(value) { if (field != value) { field = value; fitPending = true; requestFit() } }
    var paddingBottomPx = 0f
        set(value) { if (field != value) { field = value; fitPending = true; requestFit() } }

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
    private val pageH get() = document.format.height.toFloat()

    // Darstellung
    private class Rendered(val strokes: List<RStroke>, val paths: List<Path>, val fills: List<Pair<RFill, Path>>, val bounds: FloatArray)
    private val renderCache = IdentityHashMap<Item, Rendered>()
    private var node: RenderNode? = null
    private var nodeDirty = true
    private var nodeExcluded: Set<Long> = emptySet()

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
    private enum class Mode { NONE, DRAW, HOLD, SHAPE, ERASE, LASSO, TRANSFORM, HANDLE, NAVIGATE, LASER, CARET, IGNORE }
    private var mode = Mode.NONE
    private var activePointerId = -1
    private var drawPen = PenType.STIFT
    private var drawColor = 0
    private var drawSize = 2f
    private var drawStylus = true
    private val activePoints = FloatList()
    private val activePressures = FloatList()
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

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            zoomAround(zoom * d.scaleFactor, d.focusX, d.focusY)
            return true
        }
    }).apply { isQuickScaleEnabled = false }

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (scaleDetector.isInProgress) return false
            offsetX -= dx; offsetY -= dy
            clampOffset(); viewportChanged()
            return true
        }
        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (abs(zoom - 1f) > 0.02f) fitToScreen() else zoomAround(2f, e.x, e.y)
            return true
        }
    })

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
        if (formatChanged) { fitPending = true; requestFit() }
        invalidate()
    }

    fun fitToScreen() {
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

    /**
     * Ersetzt Handschrift durch Text (einstrichige Schrift) an derselben Stelle. Die Schriftgröße richtet sich nach
     * der Zeilenhöhe der Handschrift.
     */
    fun replaceWithText(ink: List<InkItem>, text: String, color: Int) {
        if (ink.isEmpty() || text.isBlank()) return
        val lines = HandwritingCleanup.lines(ink)
        val lineH = lines.map { it.bottom - it.top }.sorted().let { it[it.size / 2] }
        val size = (lineH * 0.95f).coerceIn(10f, 80f)
        val l = lines.minOf { it.left }; val t = lines.minOf { it.top }
        val item = TextItem(document.newId(), text.trim(), size, color, size * StrokeFont.WEIGHT, Affine.translate(l, t))
        val ids = ink.mapTo(HashSet()) { it.id }
        val index = document.items.indexOfFirst { it.id in ids }.coerceAtLeast(0)
        document.items.removeAll { it.id in ids }
        document.items.add(index.coerceAtMost(document.items.size), item)
        selected.clear(); selected += item.id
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

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fitPending = true
        applyFit()
    }

    private fun applyFit() {
        val availW = width - 2 * marginPx
        val availH = height - paddingTopPx - paddingBottomPx - 2 * marginPx
        if (availW <= 0 || availH <= 0) return
        val newFit = min(availW / pageW, availH / pageH)
        if (fitPending) {
            fitScale = newFit
            zoom = 1f
            offsetX = (width - pageW * scale) / 2f
            offsetY = paddingTopPx + marginPx + (availH - pageH * scale) / 2f
            fitPending = false
        } else {
            fitScale = newFit
            clampOffset()
        }
        viewportChanged()
    }

    private fun zoomAround(newZoom: Float, fx: Float, fy: Float) {
        val z = newZoom.coerceIn(0.6f, 8f)
        val ux = (fx - offsetX) / scale
        val uy = (fy - offsetY) / scale
        zoom = z
        offsetX = fx - ux * scale
        offsetY = fy - uy * scale
        clampOffset()
        viewportChanged()
    }

    private fun clampOffset() {
        val w = pageW * scale; val h = pageH * scale
        val top = paddingTopPx + marginPx
        val bottom = height - paddingBottomPx - marginPx
        offsetX = if (w <= width - 2 * marginPx) (width - w) / 2f else offsetX.coerceIn(width - marginPx - w, marginPx)
        offsetY = if (h <= bottom - top) offsetY.coerceIn(top, bottom - h) else offsetY.coerceIn(bottom - h, top)
    }

    private fun viewportChanged() {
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
        Rendered(visible, visible.map { pathOf(it.pts) }, fills, ItemRender.bounds(strokes))
    }

    private fun paintFor(s: RStroke): Paint {
        strokePaint.strokeWidth = s.width
        strokePaint.color = s.color
        if (s.kind == RKind.PENCIL) strokePaint.alpha = (255 * ItemRender.PENCIL_VIEW_ALPHA).toInt()
        return strokePaint
    }

    /** Elemente in Reihenfolge: zuerst die (durchsichtigen) Flächen, dann die Striche jedes Elements. */
    private fun drawItems(canvas: Canvas, items: List<Item>) {
        for (item in items) {
            val r = rendered(item)
            for ((f, p) in r.fills) { fillPaint.color = f.color; canvas.drawPath(p, fillPaint) }
            for (i in r.strokes.indices) canvas.drawPath(r.paths[i], paintFor(r.strokes[i]))
        }
    }

    override fun onDraw(canvas: Canvas) {
        // Nur den eigenen Bereich füllen (drawColor würde in Compose auch die Leisten darüber übermalen)
        canvas.clipRect(0, 0, width, height)
        surroundPaint.color = if (darkSurroundings) 0xFF15171D.toInt() else 0xFFEDEDED.toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), surroundPaint)
        if (fitPending) applyFit()
        val sc = scale
        val w = pageW * sc; val h = pageH * sc
        canvas.drawRect(offsetX, offsetY, offsetX + w, offsetY + h, shadowPaint)
        canvas.drawRect(offsetX, offsetY, offsetX + w, offsetY + h, pagePaint)
        drawBackground(canvas, sc)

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
        drawGuides(canvas)
        val staticItems = if (live.isEmpty()) document.items else document.items.filter { it.id !in live }
        if (canvas.isHardwareAccelerated) {
            val n = node ?: RenderNode("elemente").also { node = it }
            if (nodeDirty || nodeExcluded != live || n.width != pageW.toInt() || n.height != pageH.toInt()) {
                n.setPosition(0, 0, pageW.toInt(), pageH.toInt())
                val rc = n.beginRecording()
                drawItems(rc, staticItems)
                n.endRecording()
                nodeDirty = false
                nodeExcluded = live
            }
            canvas.drawRenderNode(n)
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

        drawSelectionDecor(canvas)
        if (mode == Mode.LASSO && lasso.size >= 4) drawLasso(canvas)
        if (mode == Mode.ERASE && eraserX >= 0) {
            val r = eraserRadiusPx()
            canvas.drawCircle(eraserX, eraserY, r, eraserFill)
            canvas.drawCircle(eraserX, eraserY, r, eraserPaint)
        }
        drawLaser(canvas)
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
                if (activePoints.size < 2) return
                val n = activePoints.size / 2
                strokePaint.color = drawColor
                if (drawPen == PenType.BLEISTIFT) strokePaint.alpha = (255 * ItemRender.PENCIL_VIEW_ALPHA).toInt()
                if (drawPen == PenType.FUELLER || drawPen == PenType.PINSEL) {
                    // Breite nach Druck, abschnittsweise
                    for (i in 0 until max(1, n - 1)) {
                        val j = min(i + 1, n - 1)
                        val p = (activePressures[i] + activePressures[j]) / 2
                        strokePaint.strokeWidth = if (drawPen == PenType.FUELLER) ItemRender.fuellerWidth(drawSize, p)
                        else ItemRender.pinselWidth(drawSize, p, 0.5f)
                        canvas.drawLine(activePoints[2 * i], activePoints[2 * i + 1], activePoints[2 * j] + 0.01f, activePoints[2 * j + 1], strokePaint)
                    }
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

    /** Hilfslinien in Seiteneinheiten (≈ 5-mm-Kästchen). Nur Anzeige, kein Export. */
    private fun drawBackground(canvas: Canvas, sc: Float) {
        if (background == PageBackground.PLAIN) return
        val cell = ItemRender.TICK_SPACING
        val left = offsetX; val top = offsetY
        val right = offsetX + pageW * sc; val bottom = offsetY + pageH * sc
        val visL = max(left, 0f); val visR = min(right, width.toFloat())
        val visT = max(top, 0f); val visB = min(bottom, height.toFloat())
        if (visL >= visR || visT >= visB) return
        gridPaint.strokeWidth = max(1f, 0.6f * density)
        gridPaint.color = 0xFFDCE3EE.toInt()
        dotPaint.color = 0xFFB9C3D3.toInt()
        val firstCol = max(1, ((visL - left) / (cell * sc)).toInt())
        val firstRow = max(1, ((visT - top) / (cell * sc)).toInt())
        when (background) {
            PageBackground.GRID -> {
                var i = firstCol
                while (true) {
                    val x = left + i * cell * sc
                    if (x > visR || i * cell >= pageW) break
                    canvas.drawLine(x, visT, x, visB, gridPaint); i++
                }
                var j = firstRow
                while (true) {
                    val y = top + j * cell * sc
                    if (y > visB || j * cell >= pageH) break
                    canvas.drawLine(visL, y, visR, y, gridPaint); j++
                }
            }
            PageBackground.LINES -> {
                val line = cell * 1.5f
                var j = max(1, ((visT - top) / (line * sc)).toInt())
                while (true) {
                    val y = top + j * line * sc
                    if (y > visB || j * line >= pageH) break
                    canvas.drawLine(visL, y, visR, y, gridPaint); j++
                }
            }
            PageBackground.DOTS -> {
                val r = max(1.1f * density, 0.9f * sc)
                var j = firstRow
                while (true) {
                    val y = top + j * cell * sc
                    if (y > visB || j * cell >= pageH) break
                    var i = firstCol
                    while (true) {
                        val x = left + i * cell * sc
                        if (x > visR || i * cell >= pageW) break
                        canvas.drawCircle(x, y, r, dotPaint); i++
                    }
                    j++
                }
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
        if (stylusErases(e, idx)) { startErase(x, y, sideButton = true); grab(e); return true }
        if (!stylus && config.stylusOnly) return false
        grab(e)
        drawStylus = stylus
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
                if (!begin(e, 0)) {
                    // Zoom-Sperre: Finger bewegen die Ansicht nicht
                    mode = if (config.zoomLocked) Mode.IGNORE else Mode.NAVIGATE
                    if (mode == Mode.NAVIGATE) { scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e) }
                }
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = e.actionIndex
                // Handfläche lag zuerst auf – der danach aufgesetzte S Pen arbeitet trotzdem
                if ((mode == Mode.NAVIGATE || mode == Mode.IGNORE) && isStylus(e, idx)) {
                    if (begin(e, idx)) return true
                }
                // Zweiter Finger beim Fingerzeichnen → abbrechen, zoomen/verschieben
                val activeIdx = e.findPointerIndex(activePointerId)
                if (mode != Mode.NAVIGATE && mode != Mode.NONE && mode != Mode.IGNORE && activeIdx >= 0 && !isStylus(e, activeIdx)) {
                    cancelGesture()
                    mode = if (config.zoomLocked) Mode.IGNORE else Mode.NAVIGATE
                }
                if (mode == Mode.NAVIGATE) { scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e) }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (mode == Mode.NAVIGATE) { scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e); return true }
                if (mode == Mode.IGNORE) return true
                val i = e.findPointerIndex(activePointerId)
                if (i < 0) return true
                for (h in 0 until e.historySize) move(e.getHistoricalX(i, h), e.getHistoricalY(i, h), e.getHistoricalPressure(i, h))
                move(e.getX(i), e.getY(i), e.getPressure(i))
                invalidate()
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (e.getPointerId(e.actionIndex) == activePointerId && mode != Mode.NAVIGATE && mode != Mode.IGNORE) {
                    val i = e.actionIndex
                    move(e.getX(i), e.getY(i), e.getPressure(i))
                    finish(e.getX(i), e.getY(i))
                    mode = Mode.NONE
                    activePointerId = -1
                    invalidate()
                } else if (mode == Mode.NAVIGATE) {
                    scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (mode == Mode.NAVIGATE) {
                    scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e)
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
                if (mode == Mode.NAVIGATE) { scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e) }
                cancelGesture()
                mode = Mode.NONE
                activePointerId = -1
                invalidate()
                return true
            }
            else -> {
                if (mode == Mode.NAVIGATE) { scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e) }
                return true
            }
        }
    }

    private fun cancelGesture() {
        removeCallbacks(holdRunnable)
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
            else -> Unit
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
        addPoint(e.getX(idx), e.getY(idx), e.getPressure(idx))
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
        val px = clampX(px(x)); val py = clampY(py(y))
        val n = activePoints.size / 2
        if (n > 0) {
            val lx = activePoints[(n - 1) * 2]; val ly = activePoints[(n - 1) * 2 + 1]
            if (abs(px - lx) * scale < 0.5f && abs(py - ly) * scale < 0.5f) return
        }
        activePoints.add(px); activePoints.add(py)
        activePressures.add(if (drawStylus) pressure.coerceIn(0.05f, 1f) else 0.6f)
    }

    private fun finishDraw() {
        if (activePoints.size < 2) return
        val raw = activePoints.toArray()
        val rawP = activePressures.toArray()
        activePoints.clear(); activePressures.clear()
        // Formen automatisch korrigieren (ohne Halten): nur deutliche, größere Formen
        if (config.autoShape && drawPen != PenType.TEXTMARKER) {
            val r = ShapeRecognizer.recognize(raw)
            val bb = ItemRender.boundsOf(raw)
            val diag = hypot(bb[2] - bb[0], bb[3] - bb[1])
            if (r != null && r.kind != ShapeKind.CURVE && diag > 40f) {
                val shape = ShapeItem(document.newId(), r.kind, r.pts, drawColor, strokeWidthFor(), arrowEnd = r.arrowEnd)
                document.items.add(shape)
                editShapeId = shape.id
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
        document.items.add(item)
        guideUntil = SystemClock.uptimeMillis() + 1500
        if (config.autoAlign && drawPen != PenType.TEXTMARKER) {
            val bb = ItemRender.boundsOf(pts)
            if (alignLineIds.isEmpty()) { alignBand[0] = bb[1]; alignBand[1] = bb[3] }
            else { alignBand[0] = min(alignBand[0], bb[1]); alignBand[1] = max(alignBand[1], bb[3]) }
            alignLineIds += item.id
        }
        edited()
    }

    private fun strokeWidthFor() = if (drawPen == PenType.FUELLER || drawPen == PenType.PINSEL) drawSize * 0.85f else drawSize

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
        is ShapeItem -> config.eraseShapes
        is InkItem -> !(config.eraseHighlighterOnly && !eraseAll) || item.pen == PenType.TEXTMARKER
    }

    private fun eraseAt(x: Float, y: Float) {
        eraserX = x; eraserY = y
        val ex = px(x); val ey = py(y)
        val r = eraserRadiusPx() / scale
        val area = config.eraserMode == EraserMode.AREA
        var i = 0
        while (i < document.items.size) {
            val item = document.items[i]
            if (!erasable(item) || !ItemRender.hitTest(item, ItemRender.strokes(item), ex, ey, r)) { i++; continue }
            erasedSomething = true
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
            nodeDirty = true
        }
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
        removeCallbacks(holdRunnable)
    }

    companion object {
        /** So lange muss der Stift am Ende ruhig gehalten werden („Zeichnen und halten“). */
        const val HOLD_MS = 550L
        /** Zeilenhöhe der Schreibhilfe (zwei Kästchen). */
        const val ROW_HEIGHT = 36f
        const val LASER_FADE_MS = 600L
    }
}

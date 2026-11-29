package de.nachhilfemanager.skizze.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderNode
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import de.nachhilfemanager.skizze.model.FloatList
import de.nachhilfemanager.skizze.model.PageBackground
import de.nachhilfemanager.skizze.model.SketchDocument
import de.nachhilfemanager.skizze.model.Stroke
import de.nachhilfemanager.skizze.model.StrokeGeometry
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Werkzeuge der Zeichenfläche. */
enum class Tool { PEN, LINE, ERASER }

/**
 * Zeichenfläche: eine Samsung-Notes-Seite (720 Einheiten breit), die der S Pen beschreibt.
 *
 * - S Pen zeichnet, Finger verschieben und zoomen (abschaltbar: „Mit Finger zeichnen“).
 * - S-Pen-Seitentaste gedrückt halten = Radierer (wie in Samsung Notes).
 * - Striche werden mit konstanter Breite gezeichnet – genau so stellt Samsung Notes sie nach dem Import dar.
 */
class SketchView(context: Context) : View(context) {

    interface Listener {
        fun onStrokeAdded(stroke: Stroke)
        fun onStrokesErased(strokes: List<Stroke>)
    }

    var listener: Listener? = null

    var document: SketchDocument = SketchDocument()
        set(value) {
            field = value
            pathCache.clear()
            strokesDirty = true
            fitPending = true
            requestLayoutFit()
        }

    var tool = Tool.PEN
    var penColor = 0xFF1B1B1F.toInt()
    var penSize = 2.5f
    var stylusOnly = true
    var background = PageBackground.GRID
        set(value) { field = value; invalidate() }
    var darkSurroundings = false
        set(value) { field = value; invalidate() }

    /** Platz, den Werkzeugleisten oben/unten verdecken (px). Beim Einpassen bleibt die Seite darin sichtbar. */
    var paddingTopPx = 0f
        set(value) { if (field != value) { field = value; fitPending = true; requestLayoutFit() } }
    var paddingBottomPx = 0f
        set(value) { if (field != value) { field = value; fitPending = true; requestLayoutFit() } }

    private val density = resources.displayMetrics.density
    private val marginPx = 16f * density

    // Ansicht: Seite liegt bei (offsetX, offsetY) mit scale px pro Einheit
    private var fitScale = 1f
    private var zoom = 1f
    private val scale get() = fitScale * zoom
    private var offsetX = 0f
    private var offsetY = 0f
    private var fitPending = true

    private val pageW get() = document.format.width.toFloat()
    private val pageH get() = document.format.height.toFloat()

    // Darstellung
    private val pathCache = HashMap<Long, Path>()
    private var strokesNode: RenderNode? = null
    private var strokesDirty = true
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x00000000
        setShadowLayer(14f * resources.displayMetrics.density, 0f, 3f * resources.displayMetrics.density, 0x33000000)
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.5f * density; color = 0x99505A70.toInt()
    }
    private val eraserFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22505A70 }

    // Eingabe
    private enum class Mode { NONE, DRAW, ERASE, NAVIGATE }
    private var mode = Mode.NONE
    private var activePointerId = -1
    private var activeTool = Tool.PEN
    private val activePoints = FloatList()
    private val erased = ArrayList<Stroke>()
    private var eraserX = -1f
    private var eraserY = -1f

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
            clampOffset()
            invalidate()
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

    /** Nach Änderungen am Dokument (Rückgängig, Leeren, Formatwechsel …) aufrufen. */
    fun documentChanged(formatChanged: Boolean = false) {
        val ids = document.strokes.mapTo(HashSet()) { it.id }
        pathCache.keys.retainAll(ids)
        strokesDirty = true
        if (formatChanged) { fitPending = true; requestLayoutFit() }
        invalidate()
    }

    fun fitToScreen() {
        zoom = 1f
        fitPending = true
        requestLayoutFit()
    }

    private fun requestLayoutFit() {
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
    }

    private fun zoomAround(newZoom: Float, fx: Float, fy: Float) {
        val z = newZoom.coerceIn(0.6f, 8f)
        val ux = (fx - offsetX) / scale
        val uy = (fy - offsetY) / scale
        zoom = z
        offsetX = fx - ux * scale
        offsetY = fy - uy * scale
        clampOffset()
        invalidate()
    }

    private fun clampOffset() {
        val w = pageW * scale; val h = pageH * scale
        val top = paddingTopPx + marginPx
        val bottom = height - paddingBottomPx - marginPx
        offsetX = if (w <= width - 2 * marginPx) (width - w) / 2f
        else offsetX.coerceIn(width - marginPx - w, marginPx)
        offsetY = if (h <= bottom - top) offsetY.coerceIn(top, bottom - h)
        else offsetY.coerceIn(bottom - h, top)
    }

    // -----------------------------------------------------------------------------------------
    // Zeichnen
    // -----------------------------------------------------------------------------------------

    private fun pathOf(stroke: Stroke): Path = pathCache.getOrPut(stroke.id) {
        Path().apply {
            moveTo(stroke.x(0), stroke.y(0))
            if (stroke.pointCount == 1) lineTo(stroke.x(0) + 0.0625f, stroke.y(0))
            for (i in 1 until stroke.pointCount) lineTo(stroke.x(i), stroke.y(i))
        }
    }

    private fun drawStrokes(canvas: Canvas) {
        for (s in document.strokes) {
            strokePaint.color = s.color
            strokePaint.strokeWidth = s.size
            canvas.drawPath(pathOf(s), strokePaint)
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(if (darkSurroundings) 0xFF15171D.toInt() else 0xFFE9ECF2.toInt())
        if (fitPending) applyFit()
        val sc = scale
        val w = pageW * sc; val h = pageH * sc
        // Papier mit weichem Schatten
        canvas.drawRect(offsetX, offsetY, offsetX + w, offsetY + h, shadowPaint)
        canvas.drawRect(offsetX, offsetY, offsetX + w, offsetY + h, pagePaint)
        drawBackground(canvas, sc)

        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(sc, sc)
        canvas.clipRect(0f, 0f, pageW, pageH)
        if (canvas.isHardwareAccelerated) {
            // Display-Liste der fertigen Striche: nur bei Änderungen neu aufzeichnen, bei jedem Zoom gestochen scharf
            val node = strokesNode ?: RenderNode("strokes").also { strokesNode = it }
            if (strokesDirty || node.width != pageW.toInt() || node.height != pageH.toInt()) {
                node.setPosition(0, 0, pageW.toInt(), pageH.toInt())
                val rc = node.beginRecording()
                drawStrokes(rc)
                node.endRecording()
                strokesDirty = false
            }
            canvas.drawRenderNode(node)
        } else {
            drawStrokes(canvas)
        }
        drawLiveStroke(canvas)
        canvas.restore()

        if (mode == Mode.ERASE && eraserX >= 0) {
            val r = eraserRadiusPx()
            canvas.drawCircle(eraserX, eraserY, r, eraserFill)
            canvas.drawCircle(eraserX, eraserY, r, eraserPaint)
        }
    }

    /** Hilfslinien in Seiteneinheiten (≈ 5-mm-Kästchen bei A4-Breite). Nur Anzeige, kein Export. */
    private fun drawBackground(canvas: Canvas, sc: Float) {
        if (background == PageBackground.PLAIN) return
        val cell = 18f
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

    private fun drawLiveStroke(canvas: Canvas) {
        if (mode != Mode.DRAW || activePoints.size < 2) return
        strokePaint.color = penColor
        strokePaint.strokeWidth = penSize
        val p = Path()
        val n = activePoints.size / 2
        p.moveTo(activePoints[0], activePoints[1])
        if (activeTool == Tool.LINE) {
            p.lineTo(activePoints[(n - 1) * 2], activePoints[(n - 1) * 2 + 1])
        } else if (n == 1) {
            p.lineTo(activePoints[0] + 0.0625f, activePoints[1])
        } else {
            for (i in 1 until n - 1) {
                val cx = activePoints[i * 2]; val cy = activePoints[i * 2 + 1]
                p.quadTo(cx, cy, (cx + activePoints[(i + 1) * 2]) / 2f, (cy + activePoints[(i + 1) * 2 + 1]) / 2f)
            }
            p.lineTo(activePoints[(n - 1) * 2], activePoints[(n - 1) * 2 + 1])
        }
        canvas.drawPath(p, strokePaint)
    }

    // -----------------------------------------------------------------------------------------
    // Eingabe
    // -----------------------------------------------------------------------------------------

    private fun eraserRadiusPx() = 12f * density

    private fun isStylus(e: MotionEvent, i: Int = e.actionIndex): Boolean {
        val t = e.getToolType(i)
        return t == MotionEvent.TOOL_TYPE_STYLUS || t == MotionEvent.TOOL_TYPE_ERASER
    }

    private fun stylusErases(e: MotionEvent, i: Int): Boolean =
        isStylus(e, i) && ((e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0 || e.getToolType(i) == MotionEvent.TOOL_TYPE_ERASER)

    private fun beginDrawOrErase(e: MotionEvent, index: Int, erase: Boolean) {
        activePointerId = e.getPointerId(index)
        requestUnbufferedDispatch(e)
        parent?.requestDisallowInterceptTouchEvent(true)
        if (erase) {
            mode = Mode.ERASE
            erased.clear()
            eraseAt(e.getX(index), e.getY(index))
        } else {
            mode = Mode.DRAW
            activeTool = tool
            activePoints.clear()
            addPoint(e.getX(index), e.getY(index))
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val stylus = isStylus(e, 0)
                val canDraw = stylus || !stylusOnly
                when {
                    stylusErases(e, 0) -> beginDrawOrErase(e, 0, erase = true)
                    canDraw -> beginDrawOrErase(e, 0, erase = tool == Tool.ERASER)
                    else -> {
                        mode = Mode.NAVIGATE
                        scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e)
                    }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = e.actionIndex
                // Handfläche lag zuerst auf – der danach aufgesetzte S Pen schreibt trotzdem
                if (mode == Mode.NAVIGATE && isStylus(e, idx)) {
                    beginDrawOrErase(e, idx, erase = tool == Tool.ERASER || stylusErases(e, idx))
                    invalidate()
                    return true
                }
                // Zweiter Finger beim Fingerzeichnen → Strich verwerfen, zoomen/verschieben
                val activeIdx = e.findPointerIndex(activePointerId)
                if ((mode == Mode.DRAW || mode == Mode.ERASE) && activeIdx >= 0 && !isStylus(e, activeIdx)) {
                    if (mode == Mode.ERASE) finishErase()
                    activePoints.clear()
                    mode = Mode.NAVIGATE
                    invalidate()
                }
                if (mode == Mode.NAVIGATE) { scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e) }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                when (mode) {
                    Mode.DRAW -> { addPoints(e); invalidate() }
                    Mode.ERASE -> {
                        val i = e.findPointerIndex(activePointerId)
                        if (i >= 0) {
                            for (h in 0 until e.historySize) eraseAt(e.getHistoricalX(i, h), e.getHistoricalY(i, h))
                            eraseAt(e.getX(i), e.getY(i))
                        }
                        invalidate()
                    }
                    Mode.NAVIGATE -> { scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e) }
                    Mode.NONE -> Unit
                }
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (e.getPointerId(e.actionIndex) == activePointerId && (mode == Mode.DRAW || mode == Mode.ERASE)) {
                    if (mode == Mode.DRAW) { addPoints(e); finishStroke() } else finishErase()
                    mode = Mode.NONE
                    activePointerId = -1
                    invalidate()
                } else if (mode == Mode.NAVIGATE) {
                    scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                when (mode) {
                    Mode.DRAW -> { addPoints(e); finishStroke() }
                    Mode.ERASE -> finishErase()
                    Mode.NAVIGATE -> { scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e) }
                    Mode.NONE -> Unit
                }
                mode = Mode.NONE
                activePointerId = -1
                invalidate()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (mode == Mode.ERASE) finishErase()
                if (mode == Mode.NAVIGATE) { scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e) }
                activePoints.clear()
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

    private fun addPoints(e: MotionEvent) {
        val i = e.findPointerIndex(activePointerId).let { if (it < 0) 0 else it }
        for (h in 0 until e.historySize) addPoint(e.getHistoricalX(i, h), e.getHistoricalY(i, h))
        addPoint(e.getX(i), e.getY(i))
    }

    private fun addPoint(x: Float, y: Float) {
        val px = ((x - offsetX) / scale).coerceIn(0f, pageW)
        val py = ((y - offsetY) / scale).coerceIn(0f, pageH)
        val n = activePoints.size / 2
        if (n > 0) {
            val lx = activePoints[(n - 1) * 2]; val ly = activePoints[(n - 1) * 2 + 1]
            if (abs(px - lx) * scale < 0.5f && abs(py - ly) * scale < 0.5f) return
        }
        activePoints.add(px); activePoints.add(py)
    }

    private fun finishStroke() {
        if (activePoints.size < 2) return
        val raw = activePoints.toArray()
        activePoints.clear()
        val n = raw.size / 2
        val pts = when {
            activeTool == Tool.LINE -> floatArrayOf(raw[0], raw[1], raw[(n - 1) * 2], raw[(n - 1) * 2 + 1])
            n == 1 -> floatArrayOf(raw[0], raw[1], raw[0] + 0.0625f, raw[1])
            else -> StrokeGeometry.smooth(StrokeGeometry.thin(raw, 0.8f / scale))
        }
        val stroke = Stroke(document.newId(), penColor, penSize, pts)
        listener?.onStrokeAdded(stroke)
        strokesDirty = true // sofort mitzeichnen, kein Flackern bis zur nächsten Aktualisierung
    }

    private fun eraseAt(x: Float, y: Float) {
        eraserX = x; eraserY = y
        val px = (x - offsetX) / scale
        val py = (y - offsetY) / scale
        val r = eraserRadiusPx() / scale
        val hits = document.strokes.filter { it.hitTest(px, py, r) }
        if (hits.isNotEmpty()) {
            document.strokes.removeAll(hits.toSet())
            hits.forEach { pathCache.remove(it.id) }
            erased.addAll(hits)
            strokesDirty = true
        }
    }

    private fun finishErase() {
        eraserX = -1f; eraserY = -1f
        if (erased.isNotEmpty()) listener?.onStrokesErased(erased.toList())
        erased.clear()
    }

    /** Für Tests: Bildschirmposition einer Seitenkoordinate. */
    fun pageToScreen(x: Float, y: Float): Pair<Float, Float> = (offsetX + x * scale) to (offsetY + y * scale)

    /** Sichtbares Seitenrechteck in px (für Tests/Layout). */
    fun pageRect(): RectF = RectF(offsetX, offsetY, offsetX + pageW * scale, offsetY + pageH * scale)
}

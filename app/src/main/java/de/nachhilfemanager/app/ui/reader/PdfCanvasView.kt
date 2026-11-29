package de.nachhilfemanager.app.ui.reader

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.LruCache
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.OverScroller
import de.nachhilfemanager.app.data.ink.DocumentInk
import de.nachhilfemanager.app.data.ink.InkStroke
import de.nachhilfemanager.app.data.ink.StrokeKind
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Dokumentansicht des PDF-Readers:
 *  - vertikal gestapelte Seiten, Scrollen/Fling, Pinch-Zoom, Doppeltipp-Zoom
 *  - Seiten-Bitmaps (Basisauflösung) + scharfe Ausschnitte bei starkem Zoom
 *  - Stifteingabe mit S Pen (ungepuffert, inkl. historischer Punkte), Finger scrollt
 *  - S-Pen-Seitentaste gedrückt halten = Radierer
 */
@SuppressLint("ViewConstructor")
class PdfCanvasView(context: Context) : View(context) {

    interface Listener {
        fun onStrokeAdded(page: Int, stroke: InkStroke)
        fun onStrokesErased(removed: Map<Int, List<InkStroke>>)
        fun onPageChanged(page: Int)
        fun onSingleTap()
        fun onZoomChanged(zoom: Float) {}
    }

    var listener: Listener? = null

    // Werkzeugzustand
    var tool: ReaderTool = ReaderTool.PEN
    var penColor: Int = 0xFF1F2A44.toInt()
    var penWidth: Float = 1.6f
    var highlighterColor: Int = 0x66FFE14D
    var highlighterWidth: Float = 12f
    var highlighterStraight: Boolean = true
    var stylusOnly: Boolean = true
    var darkBackground: Boolean = false
        set(value) { field = value; invalidate() }

    private val density = resources.displayMetrics.density

    // Dokument
    private var session: PdfPages? = null
    private var generation = 0
    var ink: DocumentInk = DocumentInk()
        private set

    // Layout in Seiten-Punkten
    private var pageTops = FloatArray(0)
    private var maxPageWidth = 1f
    private var docHeightPt = 1f
    private val gapPx = 18f * density
    private val marginPx = 20f * density

    // Ansicht
    private var baseScale = 1f
    var zoom = 1f
        private set
    private val scale get() = baseScale * zoom
    private var scrollXPx = 0f
    private var scrollYPx = 0f
    private var pendingPage = -1
    private var currentPage = 0
    private var layoutReady = false

    // Rendering
    // Hinweis: Bitmaps werden bewusst nicht manuell recycelt, da sie noch in einer
    // Display-Liste des RenderThreads referenziert sein können (GC gibt sie frei).
    private val pageCache = LruCache<Int, Bitmap>(7)
    private val pending = HashSet<Int>()
    private var baseRenderScale = 1f
    private class Detail(val page: Int, val region: RectF, val scale: Float, val bitmap: Bitmap)
    private val details = HashMap<Int, Detail>()
    private val pendingDetail = HashSet<Int>()
    private var detailGeneration = 0
    private val detailRunnable = Runnable { requestDetails() }

    private val strokeCache = HashMap<Long, StrokeRender>()

    // Paints
    private val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22000000 }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val penPaint = InkRenderer.penPaint(penColor)
    private val hlPaint = InkRenderer.highlighterPaint(highlighterColor)
    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.5f * density; color = 0x99505A70.toInt()
    }
    private val eraserFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22505A70 }
    private val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF1F2F5.toInt() }

    // Eingabe
    private enum class Mode { NONE, DRAW, ERASE, NAVIGATE }
    private var mode = Mode.NONE
    private var activePointerId = -1
    private var activePage = -1
    private var activeKind = StrokeKind.PEN
    private var activeStraight = false
    private var activeColor = 0
    private var activeWidth = 0f
    private var activePoints = FloatArrayBuilder()
    private var erased = HashMap<Int, MutableList<InkStroke>>()
    private var eraserX = -1f
    private var eraserY = -1f
    private var nextStrokeId = 1L

    private val scroller = OverScroller(context)
    private var zoomAnimator: ValueAnimator? = null

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            zoomAround(zoom * d.scaleFactor, d.focusX, d.focusY)
            return true
        }
    }).apply { isQuickScaleEnabled = false }

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            scroller.forceFinished(true)
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (scaleDetector.isInProgress) return false
            scrollBy(dx, dy)
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            val (minX, maxX) = scrollRangeX()
            scroller.fling(scrollXPx.roundToInt(), scrollYPx.roundToInt(), -vx.roundToInt(), -vy.roundToInt(),
                minX.roundToInt(), maxX.roundToInt(), 0, maxScrollY().roundToInt())
            postInvalidateOnAnimation()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            animateZoom(if (zoom < 1.5f) 2.2f else 1f, e.x, e.y)
            return true
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            listener?.onSingleTap()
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

    fun setDocument(session: PdfPages?, ink: DocumentInk, startPage: Int) {
        if (this.session === session && this.ink === ink) return
        generation++
        detailGeneration++
        pageCache.evictAll()
        pending.clear()
        details.clear()
        pendingDetail.clear()
        strokeCache.clear()
        this.session = session
        this.ink = ink
        nextStrokeId = ink.nextId()
        zoom = 1f
        scrollXPx = 0f
        scrollYPx = 0f
        currentPage = startPage
        pendingPage = startPage
        layoutReady = false
        relayout()
        invalidate()
    }

    /** Nach Undo/Redo o. ä. neu zeichnen. */
    fun inkChanged() {
        val ids = ink.pages.values.flatten().map { it.id }.toHashSet()
        strokeCache.keys.retainAll(ids)
        nextStrokeId = max(nextStrokeId, ink.nextId())
        invalidate()
    }

    fun scrollToPage(page: Int, animate: Boolean = true) {
        if (!layoutReady) { pendingPage = page; return }
        val p = page.coerceIn(0, pageTops.size - 1)
        val target = (pageTops[p] * scale - gapPx / 2).coerceIn(0f, maxScrollY())
        if (animate) {
            scroller.forceFinished(true)
            scroller.startScroll(scrollXPx.roundToInt(), scrollYPx.roundToInt(), 0, (target - scrollYPx).roundToInt(), 380)
            postInvalidateOnAnimation()
        } else {
            scrollYPx = target
            afterViewportChange()
        }
    }

    val pageCount: Int get() = pageTops.size

    // -----------------------------------------------------------------------------------------
    // Layout
    // -----------------------------------------------------------------------------------------

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val anchorPage = if (layoutReady) currentPage else pendingPage
        relayout()
        if (anchorPage >= 0 && layoutReady) {
            scrollToPage(anchorPage, animate = false)
            pendingPage = -1
        }
    }

    private fun relayout() {
        val s = session
        if (s == null || width == 0 || height == 0 || s.pageCount == 0) {
            layoutReady = false
            return
        }
        maxPageWidth = s.pageSizes.maxOf { it.width }
        baseScale = (width - 2 * marginPx) / maxPageWidth
        // Basis-Renderauflösung begrenzen (Speicher), Ausschnitte sorgen für Schärfe beim Zoomen
        baseRenderScale = min(baseScale, 1700f / maxPageWidth)
        val gapPt = gapPx / baseScale
        pageTops = FloatArray(s.pageCount)
        var y = gapPt
        for (i in 0 until s.pageCount) {
            pageTops[i] = y
            y += s.pageSizes[i].height + gapPt
        }
        docHeightPt = y + (marginPx * 4) / baseScale
        layoutReady = true
        if (pendingPage >= 0) {
            val p = pendingPage
            pendingPage = -1
            scrollYPx = (pageTops[p.coerceIn(0, pageTops.size - 1)] * scale - gapPx / 2).coerceIn(0f, maxScrollY())
        }
        clampScroll()
        afterViewportChange()
    }

    private fun contentWidthPx() = (maxPageWidth * scale) + 2 * marginPx * zoom
    private fun maxScrollY() = max(0f, docHeightPt * scale - height)
    private fun scrollRangeX(): Pair<Float, Float> {
        val cw = contentWidthPx()
        return if (cw <= width) { val c = -(width - cw) / 2; c to c } else 0f to (cw - width)
    }

    private fun clampScroll() {
        val (minX, maxX) = scrollRangeX()
        scrollXPx = scrollXPx.coerceIn(minX, maxX)
        scrollYPx = scrollYPx.coerceIn(0f, maxScrollY())
    }

    private fun pageLeftPx(i: Int): Float {
        val s = session ?: return 0f
        return (marginPx * zoom) + ((maxPageWidth - s.pageSizes[i].width) / 2f) * scale - scrollXPx
    }

    private fun pageTopPx(i: Int): Float = pageTops[i] * scale - scrollYPx

    private fun scrollBy(dx: Float, dy: Float) {
        scrollXPx += dx
        scrollYPx += dy
        clampScroll()
        afterViewportChange()
    }

    private fun zoomAround(newZoom: Float, fx: Float, fy: Float) {
        val z = newZoom.coerceIn(0.5f, 6f)
        if (z == zoom) return
        val docX = (fx + scrollXPx) / scale
        val docY = (fy + scrollYPx) / scale
        zoom = z
        scrollXPx = docX * scale - fx
        scrollYPx = docY * scale - fy
        clampScroll()
        listener?.onZoomChanged(zoom)
        afterViewportChange()
    }

    private fun animateZoom(target: Float, fx: Float, fy: Float) {
        zoomAnimator?.cancel()
        zoomAnimator = ValueAnimator.ofFloat(zoom, target).apply {
            duration = 260
            interpolator = DecelerateInterpolator()
            addUpdateListener { zoomAround(it.animatedValue as Float, fx, fy) }
            start()
        }
    }

    private fun afterViewportChange() {
        updateCurrentPage()
        removeCallbacks(detailRunnable)
        postDelayed(detailRunnable, 160)
        invalidate()
    }

    private fun updateCurrentPage() {
        if (!layoutReady || pageTops.isEmpty()) return
        val centerPt = (scrollYPx + height * 0.4f) / scale
        var p = 0
        for (i in pageTops.indices) if (pageTops[i] <= centerPt) p = i
        if (p != currentPage) {
            currentPage = p
            listener?.onPageChanged(p)
        }
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollXPx = scroller.currX.toFloat()
            scrollYPx = scroller.currY.toFloat()
            clampScroll()
            afterViewportChange()
            postInvalidateOnAnimation()
        }
    }

    private fun visiblePages(): IntRange {
        if (!layoutReady) return IntRange.EMPTY
        val top = scrollYPx / scale
        val bottom = (scrollYPx + height) / scale
        var first = -1; var last = -1
        val s = session ?: return IntRange.EMPTY
        for (i in pageTops.indices) {
            val t = pageTops[i]; val b = t + s.pageSizes[i].height
            if (b >= top && t <= bottom) { if (first == -1) first = i; last = i }
        }
        return if (first == -1) IntRange.EMPTY else first..last
    }

    // -----------------------------------------------------------------------------------------
    // Rendering
    // -----------------------------------------------------------------------------------------

    private fun requestPage(i: Int) {
        val s = session ?: return
        if (pageCache.get(i) != null || !pending.add(i)) return
        val gen = generation
        val w = (s.pageSizes[i].width * baseRenderScale).roundToInt().coerceAtLeast(1)
        s.renderPage(i, w, { gen == generation }) { bmp ->
            pending.remove(i)
            if (gen == generation) { pageCache.put(i, bmp); invalidate() }
        }
    }

    /** Scharfe Ausschnitte für die sichtbaren Seiten, wenn die Basisauflösung nicht reicht. */
    private fun requestDetails() {
        val s = session ?: return
        if (!layoutReady) return
        val vis = visiblePages()
        details.keys.filter { it !in vis }.forEach { details.remove(it) }
        if (scale <= baseRenderScale * 1.12f) {
            details.clear()
            return
        }
        detailGeneration++
        val dg = detailGeneration
        val gen = generation
        val currentScale = scale
        for (i in vis) {
            val left = pageLeftPx(i); val top = pageTopPx(i)
            val ps = s.pageSizes[i]
            val l = ((0f - left) / currentScale).coerceIn(0f, ps.width)
            val t = ((0f - top) / currentScale).coerceIn(0f, ps.height)
            val r = ((width - left) / currentScale).coerceIn(0f, ps.width)
            val b = ((height - top) / currentScale).coerceIn(0f, ps.height)
            if (r - l < 1f || b - t < 1f) continue
            val region = RectF(l, t, r, b)
            val existing = details[i]
            if (existing != null && existing.scale == currentScale && existing.region.contains(region)) continue
            pendingDetail.add(i)
            s.renderRegion(i, region, currentScale, { gen == generation && dg == detailGeneration }) { bmp ->
                pendingDetail.remove(i)
                details[i] = Detail(i, region, currentScale, bmp)
                invalidate()
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(if (darkBackground) 0xFF1B1E2A.toInt() else 0xFFE7E9EE.toInt())
        val s = session ?: return
        if (!layoutReady) return
        val vis = visiblePages()
        // Nachbarseiten vorladen
        if (!vis.isEmpty()) {
            for (i in max(0, vis.first - 1)..min(s.pageCount - 1, vis.last + 1)) requestPage(i)
        }
        val sc = scale
        for (i in vis) {
            val ps = s.pageSizes[i]
            val left = pageLeftPx(i); val top = pageTopPx(i)
            val w = ps.width * sc; val h = ps.height * sc
            // Seitenschatten + Papier
            canvas.drawRoundRect(left - 1f, top + 2f * density, left + w + 1f, top + h + 4f * density, 6f, 6f, shadowPaint)
            val bmp = pageCache.get(i)
            if (bmp != null && !bmp.isRecycled) {
                canvas.drawBitmap(bmp, null, RectF(left, top, left + w, top + h), bitmapPaint)
            } else {
                canvas.drawRect(left, top, left + w, top + h, placeholderPaint)
            }
            details[i]?.let { d ->
                if (!d.bitmap.isRecycled) {
                    val r = d.region
                    canvas.drawBitmap(d.bitmap, null, RectF(left + r.left * sc, top + r.top * sc, left + r.right * sc, top + r.bottom * sc), bitmapPaint)
                }
            }
            // Annotationen
            canvas.save()
            canvas.translate(left, top)
            canvas.scale(sc, sc)
            canvas.clipRect(0f, 0f, ps.width, ps.height)
            for (stroke in ink.strokes(i)) {
                val r = strokeCache.getOrPut(stroke.id) { InkRenderer.build(stroke) }
                InkRenderer.draw(canvas, stroke, r, penPaint, hlPaint)
            }
            if (mode == Mode.DRAW && activePage == i && activePoints.size >= 3) {
                val live = InkStroke(-1, activeKind, activeColor, activeWidth, livePoints())
                InkRenderer.draw(canvas, live, InkRenderer.build(live), penPaint, hlPaint)
            }
            canvas.restore()
        }
        if (mode == Mode.ERASE && eraserX >= 0) {
            val r = eraserRadiusPx()
            canvas.drawCircle(eraserX, eraserY, r, eraserFill)
            canvas.drawCircle(eraserX, eraserY, r, eraserPaint)
        }
    }

    private fun livePoints(): FloatArray {
        val pts = activePoints.toArray()
        if (!activeStraight || pts.size < 6) return pts
        val n = pts.size / 3
        return floatArrayOf(pts[0], pts[1], pts[2], pts[(n - 1) * 3], pts[(n - 1) * 3 + 1], pts[(n - 1) * 3 + 2])
    }

    // -----------------------------------------------------------------------------------------
    // Eingabe
    // -----------------------------------------------------------------------------------------

    private fun pageAt(x: Float, y: Float): Int {
        val s = session ?: return -1
        if (!layoutReady) return -1
        for (i in visiblePages()) {
            val l = pageLeftPx(i); val t = pageTopPx(i)
            if (x >= l && x <= l + s.pageSizes[i].width * scale && y >= t && y <= t + s.pageSizes[i].height * scale) return i
        }
        return -1
    }

    private fun toPagePt(page: Int, x: Float, y: Float): Pair<Float, Float> =
        ((x - pageLeftPx(page)) / scale) to ((y - pageTopPx(page)) / scale)

    private fun eraserRadiusPx() = 14f * density

    private fun isStylus(e: MotionEvent, i: Int = e.actionIndex): Boolean {
        val t = e.getToolType(i)
        return t == MotionEvent.TOOL_TYPE_STYLUS || t == MotionEvent.TOOL_TYPE_ERASER
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                zoomAnimator?.cancel()
                val stylus = isStylus(e)
                val stylusButton = stylus && (e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0
                val eraserTip = e.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
                val canDraw = tool != ReaderTool.HAND && (stylus || !stylusOnly)
                mode = when {
                    stylus && (stylusButton || eraserTip) -> Mode.ERASE
                    canDraw && tool == ReaderTool.ERASER -> Mode.ERASE
                    canDraw -> Mode.DRAW
                    else -> Mode.NAVIGATE
                }
                activePointerId = e.getPointerId(0)
                when (mode) {
                    Mode.DRAW -> {
                        requestUnbufferedDispatch(e)
                        parent?.requestDisallowInterceptTouchEvent(true)
                        startStroke(e, 0)
                    }
                    Mode.ERASE -> {
                        requestUnbufferedDispatch(e)
                        parent?.requestDisallowInterceptTouchEvent(true)
                        erased = HashMap()
                        eraseAt(e.x, e.y)
                    }
                    else -> {
                        scaleDetector.onTouchEvent(e)
                        gestureDetector.onTouchEvent(e)
                    }
                }
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = e.actionIndex
                // Handfläche lag zuerst auf – der nachträglich aufgesetzte S Pen schreibt trotzdem
                if (mode == Mode.NAVIGATE && isStylus(e, idx) && tool != ReaderTool.HAND) {
                    scroller.forceFinished(true)
                    activePointerId = e.getPointerId(idx)
                    val button = (e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0
                    requestUnbufferedDispatch(e)
                    parent?.requestDisallowInterceptTouchEvent(true)
                    if (tool == ReaderTool.ERASER || button) {
                        mode = Mode.ERASE
                        erased = HashMap()
                        eraseAt(e.getX(idx), e.getY(idx))
                    } else {
                        mode = Mode.DRAW
                        startStroke(e, idx)
                    }
                    invalidate()
                    return true
                }
                // Zweiter Finger beim Fingerzeichnen -> Zeichnen abbrechen und zoomen/scrollen
                if (mode == Mode.DRAW && !isStylus(e, e.findPointerIndex(activePointerId).coerceAtLeast(0))) {
                    activePoints.clear(); activePage = -1
                    mode = Mode.NAVIGATE
                    invalidate()
                }
                if (mode == Mode.NAVIGATE) {
                    scaleDetector.onTouchEvent(e)
                    gestureDetector.onTouchEvent(e)
                }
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
                    Mode.NAVIGATE -> {
                        scaleDetector.onTouchEvent(e)
                        gestureDetector.onTouchEvent(e)
                    }
                    Mode.NONE -> Unit
                }
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                // Zeichnender Stift hebt ab, während z. B. die Handfläche noch aufliegt
                if (e.getPointerId(e.actionIndex) == activePointerId && (mode == Mode.DRAW || mode == Mode.ERASE)) {
                    if (mode == Mode.DRAW) { addPoints(e); finishStroke() } else finishErase()
                    mode = Mode.NONE
                    activePointerId = -1
                    invalidate()
                } else if (mode == Mode.NAVIGATE) {
                    scaleDetector.onTouchEvent(e)
                    gestureDetector.onTouchEvent(e)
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
                invalidate()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (mode == Mode.ERASE) finishErase()
                activePoints.clear(); activePage = -1
                if (mode == Mode.NAVIGATE) { scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e) }
                mode = Mode.NONE
                invalidate()
                return true
            }
            else -> {
                if (mode == Mode.NAVIGATE) { scaleDetector.onTouchEvent(e); gestureDetector.onTouchEvent(e) }
                return true
            }
        }
    }

    private fun startStroke(e: MotionEvent, index: Int) {
        val page = pageAt(e.getX(index), e.getY(index))
        activePage = page
        activePoints.clear()
        if (page < 0) return
        val hl = tool == ReaderTool.HIGHLIGHTER
        activeKind = if (hl) StrokeKind.HIGHLIGHTER else StrokeKind.PEN
        activeStraight = tool == ReaderTool.LINE || (hl && highlighterStraight)
        activeColor = if (hl) highlighterColor else penColor
        activeWidth = if (hl) highlighterWidth else penWidth
        addPoint(e.getX(index), e.getY(index), pressureOf(e, index, e.getPressure(index)))
    }

    private fun pressureOf(e: MotionEvent, index: Int, p: Float): Float =
        if (isStylus(e, index)) p.coerceIn(0.05f, 1f) else 0.65f

    private fun addPoints(e: MotionEvent) {
        if (activePage < 0) return
        val i = e.findPointerIndex(activePointerId).let { if (it < 0) 0 else it }
        for (h in 0 until e.historySize) {
            addPoint(e.getHistoricalX(i, h), e.getHistoricalY(i, h), pressureOf(e, i, e.getHistoricalPressure(i, h)))
        }
        addPoint(e.getX(i), e.getY(i), pressureOf(e, i, e.getPressure(i)))
    }

    private fun addPoint(x: Float, y: Float, p: Float) {
        val (px, py) = toPagePt(activePage, x, y)
        val n = activePoints.size / 3
        if (n > 0) {
            val lx = activePoints[(n - 1) * 3]; val ly = activePoints[(n - 1) * 3 + 1]
            // sehr kleine Bewegungen zusammenfassen (Bildschirm-Pixel-genau)
            if (abs(px - lx) * scale < 0.6f && abs(py - ly) * scale < 0.6f) return
        }
        activePoints.add(px); activePoints.add(py); activePoints.add(p)
    }

    private fun finishStroke() {
        val page = activePage
        if (page < 0 || activePoints.size < 3) { activePoints.clear(); activePage = -1; return }
        var pts = livePoints()
        if (!activeStraight) pts = DocumentInk.simplify(pts, 0.35f / max(zoom, 0.5f))
        if (pts.size == 3) pts = floatArrayOf(pts[0], pts[1], pts[2], pts[0] + 0.01f, pts[1] + 0.01f, pts[2])
        val stroke = InkStroke(nextStrokeId++, activeKind, activeColor, activeWidth, pts)
        ink.add(page, stroke)
        activePoints.clear()
        activePage = -1
        listener?.onStrokeAdded(page, stroke)
    }

    private fun eraseAt(x: Float, y: Float) {
        eraserX = x; eraserY = y
        val page = pageAt(x, y)
        if (page < 0) return
        val (px, py) = toPagePt(page, x, y)
        val r = eraserRadiusPx() / scale
        val hits = ink.strokes(page).filter { it.hitTest(px, py, r) }
        if (hits.isNotEmpty()) {
            ink.remove(page, hits.map { it.id }.toSet())
            hits.forEach { strokeCache.remove(it.id) }
            erased.getOrPut(page) { mutableListOf() }.addAll(hits)
        }
    }

    private fun finishErase() {
        eraserX = -1f; eraserY = -1f
        if (erased.isNotEmpty()) listener?.onStrokesErased(erased)
        erased = HashMap()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(detailRunnable)
        zoomAnimator?.cancel()
        details.clear()
        pageCache.evictAll()
    }
}

/** Kleiner, allokationsarmer Float-Puffer für Stiftpunkte. */
class FloatArrayBuilder {
    private var data = FloatArray(768)
    var size = 0
        private set

    fun add(v: Float) {
        if (size == data.size) data = data.copyOf(size * 2)
        data[size++] = v
    }

    operator fun get(i: Int) = data[i]
    fun clear() { size = 0 }
    fun toArray(): FloatArray = data.copyOf(size)
}

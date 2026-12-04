package de.nachhilfemanager.skizze.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.nachhilfemanager.skizze.model.PenType

/** Linienstärke der Symbole im 24er-Raster (wie die dünnen Linien-Icons von Samsung Notes). */
private const val SW = 1.6f

/** Zeichnet in einem 24×24-Raster, skaliert auf die Größe des Canvas. */
@Composable
fun Glyph(size: Dp = 26.dp, block: DrawScope.() -> Unit) {
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24f, this.size.height / 24f, pivot = Offset.Zero) { block() }
    }
}

private fun poly(vararg p: Float, close: Boolean = true) = Path().apply {
    moveTo(p[0], p[1])
    var i = 2
    while (i < p.size) { lineTo(p[i], p[i + 1]); i += 2 }
    if (close) close()
}

private fun DrawScope.line(c: Color, vararg p: Float, w: Float = SW) =
    drawPath(poly(*p, close = false), c, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))

private fun DrawScope.outline(path: Path, c: Color, w: Float = SW) =
    drawPath(path, c, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))

// ---------------------------------------------------------------------------------------------
// Werkzeuge
// ---------------------------------------------------------------------------------------------

/** Füllfederhalter (Stift-Werkzeug); die Kappe zeigt die aktuelle Farbe. */
fun DrawScope.penGlyph(ink: Color, body: Color) {
    // Kappe (aktuelle Farbe)
    drawPath(poly(15.2f, 5.6f, 18.4f, 8.8f, 20.6f, 6.6f, 17.4f, 3.4f), ink)
    // Schaft
    outline(poly(8.6f, 12.2f, 17.4f, 3.4f, 20.6f, 6.6f, 11.8f, 15.4f), body)
    // Feder
    outline(poly(8.6f, 12.2f, 11.8f, 15.4f, 9.6f, 18.6f, 4.2f, 19.8f, 5.4f, 14.4f), body)
    line(body, 4.4f, 19.6f, 8.3f, 15.7f)
    drawCircle(body, 0.9f, Offset(8.6f, 15.4f))
}

/** Textmarker; die Spitze zeigt die aktuelle Farbe. */
fun DrawScope.highlighterGlyph(ink: Color, body: Color) {
    drawPath(poly(13.6f, 4.6f, 19.4f, 10.4f, 16.6f, 13.2f, 10.8f, 7.4f), ink.copy(alpha = 0.6f))
    outline(poly(10.8f, 7.4f, 14.4f, 3.8f, 20.2f, 9.6f, 16.6f, 13.2f), body)
    outline(poly(7.8f, 10.4f, 10.8f, 7.4f, 16.6f, 13.2f, 13.6f, 16.2f), body)
    outline(poly(7.8f, 10.4f, 13.6f, 16.2f, 9.8f, 19.2f, 6f, 19.8f, 4.8f, 18.6f, 4.8f, 15.2f), body)
}

fun DrawScope.eraserGlyph(body: Color) {
    val p = Path().apply {
        moveTo(12.2f, 4.9f)
        lineTo(19.1f, 11.8f); quadraticTo(20.2f, 12.9f, 19.1f, 14f)
        lineTo(13.9f, 19.2f); quadraticTo(12.8f, 20.3f, 11.7f, 19.2f)
        lineTo(4.8f, 12.3f); quadraticTo(3.7f, 11.2f, 4.8f, 10.1f)
        lineTo(10f, 4.9f); quadraticTo(11.1f, 3.8f, 12.2f, 4.9f); close()
    }
    outline(p, body)
    line(body, 9.4f, 15.9f, 16.1f, 9.2f)
}

fun DrawScope.selectGlyph(body: Color) {
    drawRoundRect(
        body, Offset(4f, 4f), Size(16f, 16f), CornerRadius(3.2f, 3.2f),
        style = Stroke(SW, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.9f, 2.3f), 1f)),
    )
}

/** Eigenes Werkzeug „Formen“: Quadrat und Kreis. */
fun DrawScope.shapesGlyph(ink: Color, body: Color) {
    drawRoundRect(ink.copy(alpha = 0.18f), Offset(3.5f, 10.5f), Size(10f, 10f), CornerRadius(1.2f, 1.2f))
    drawRoundRect(body, Offset(3.5f, 10.5f), Size(10f, 10f), CornerRadius(1.2f, 1.2f), style = Stroke(SW))
    drawCircle(body, 5.4f, Offset(15.4f, 8.6f), style = Stroke(SW))
}

/** Eigenes Werkzeug „Laserpointer“: Stift mit leuchtender Spitze. */
fun DrawScope.laserGlyph(ink: Color, body: Color) {
    outline(poly(9.2f, 11.6f, 16.6f, 4.2f, 19.8f, 7.4f, 12.4f, 14.8f), body)
    outline(poly(9.2f, 11.6f, 12.4f, 14.8f, 10.4f, 16.8f, 7.2f, 13.6f), body)
    drawCircle(ink.copy(alpha = 0.3f), 3.6f, Offset(6.4f, 17.6f))
    drawCircle(ink, 1.9f, Offset(6.4f, 17.6f))
}

fun DrawScope.undoGlyph(c: Color) {
    line(c, 8.6f, 5.4f, 4.4f, 9.6f, 8.6f, 13.8f)
    val p = Path().apply { moveTo(4.8f, 9.6f); lineTo(14.6f, 9.6f); cubicTo(18f, 9.6f, 20f, 11.8f, 20f, 15f); lineTo(20f, 19.2f) }
    outline(p, c)
}

fun DrawScope.redoGlyph(c: Color) {
    line(c, 15.4f, 5.4f, 19.6f, 9.6f, 15.4f, 13.8f)
    val p = Path().apply { moveTo(19.2f, 9.6f); lineTo(9.4f, 9.6f); cubicTo(6f, 9.6f, 4f, 11.8f, 4f, 15f); lineTo(4f, 19.2f) }
    outline(p, c)
}

/** „Schrift-Assistent“: großes, umrandetes A (wie das türkise A in Samsung Notes). */
fun DrawScope.assistGlyph(fill: Color, stroke: Color) {
    val outer = Path().apply {
        moveTo(9.6f, 3.6f); lineTo(14.4f, 3.6f); lineTo(20.6f, 20.4f); lineTo(16.4f, 20.4f); lineTo(15.2f, 16.8f)
        lineTo(8.8f, 16.8f); lineTo(7.6f, 20.4f); lineTo(3.4f, 20.4f); close()
        moveTo(12f, 8.4f); lineTo(10f, 13.4f); lineTo(14f, 13.4f); close()
    }
    drawPath(outer, fill)
    outline(outer, stroke, 1.4f)
}

/** Eigenes Werkzeug „Schreibfeld“: Feld mit Grundlinie und Schrift. */
fun DrawScope.padGlyph(c: Color) {
    drawRoundRect(c, Offset(2.8f, 6f), Size(18.4f, 13f), CornerRadius(2.4f, 2.4f), style = Stroke(SW))
    line(c, 5.6f, 15.4f, 18.4f, 15.4f, w = 1.1f)
    val p = Path().apply { moveTo(6.2f, 13.6f); cubicTo(7.4f, 9.4f, 8.8f, 9.4f, 9f, 12.6f); cubicTo(9.4f, 14.4f, 11f, 10f, 12f, 10.6f); cubicTo(13f, 11.2f, 12.6f, 13.8f, 14.6f, 12f) }
    outline(p, c, 1.3f)
}

/** Eigenes Werkzeug „Zoom-Sperre“: Lupe mit Schloss (geschlossen/offen). */
fun DrawScope.zoomLockGlyph(c: Color, locked: Boolean) {
    drawCircle(c, 5.4f, Offset(9.6f, 9.6f), style = Stroke(SW))
    line(c, 13.4f, 13.4f, 15.2f, 15.2f)
    drawRoundRect(if (locked) c else Color.Transparent, Offset(14.2f, 16f), Size(7.2f, 5.6f), CornerRadius(1f, 1f))
    drawRoundRect(c, Offset(14.2f, 16f), Size(7.2f, 5.6f), CornerRadius(1f, 1f), style = Stroke(1.3f))
    val shackle = if (locked) Path().apply { moveTo(15.8f, 16f); lineTo(15.8f, 14.6f); cubicTo(15.8f, 12.6f, 19.8f, 12.6f, 19.8f, 14.6f); lineTo(19.8f, 16f) }
    else Path().apply { moveTo(15.8f, 16f); lineTo(15.8f, 14.6f); cubicTo(15.8f, 12.6f, 19.8f, 12.6f, 19.8f, 14.2f) }
    outline(shackle, c, 1.3f)
}

// ---------------------------------------------------------------------------------------------
// Titelzeile
// ---------------------------------------------------------------------------------------------

fun DrawScope.bookGlyph(c: Color) {
    val p = Path().apply {
        moveTo(12f, 6.4f); cubicTo(9.8f, 5f, 6.4f, 4.8f, 3.6f, 5.4f); lineTo(3.6f, 18.4f); cubicTo(6.4f, 17.8f, 9.8f, 18f, 12f, 19.4f)
        cubicTo(14.2f, 18f, 17.6f, 17.8f, 20.4f, 18.4f); lineTo(20.4f, 5.4f); cubicTo(17.6f, 4.8f, 14.2f, 5f, 12f, 6.4f); close()
    }
    outline(p, c)
    line(c, 12f, 6.4f, 12f, 19.4f)
}

/** Seite: Blatt mit Zeilen und Auf/Ab-Pfeilen (Seiteneinstellungen). */
fun DrawScope.pageGlyph(c: Color) {
    outline(Path().apply {
        moveTo(14.6f, 19.6f); lineTo(6.6f, 19.6f); quadraticTo(4.6f, 19.6f, 4.6f, 17.6f); lineTo(4.6f, 6.4f)
        quadraticTo(4.6f, 4.4f, 6.6f, 4.4f); lineTo(15.4f, 4.4f); quadraticTo(17.4f, 4.4f, 17.4f, 6.4f); lineTo(17.4f, 11f)
    }, c)
    line(c, 7.8f, 8.6f, 14.2f, 8.6f)
    line(c, 7.8f, 12f, 12.6f, 12f)
    line(c, 7.8f, 15.4f, 11f, 15.4f)
    line(c, 15.4f, 15.2f, 17.4f, 13.4f, 19.4f, 15.2f)
    line(c, 15.4f, 18.4f, 17.4f, 20.2f, 19.4f, 18.4f)
}

/** In Samsung Notes öffnen: Blatt mit Pfeil nach oben rechts. */
fun DrawScope.notesExportGlyph(c: Color) {
    outline(Path().apply {
        moveTo(11.4f, 4.6f); lineTo(6.6f, 4.6f); quadraticTo(4.6f, 4.6f, 4.6f, 6.6f); lineTo(4.6f, 17.4f)
        quadraticTo(4.6f, 19.4f, 6.6f, 19.4f); lineTo(17.4f, 19.4f); quadraticTo(19.4f, 19.4f, 19.4f, 17.4f); lineTo(19.4f, 12.6f)
    }, c)
    line(c, 11.6f, 12.4f, 19.6f, 4.4f)
    line(c, 14.2f, 4.4f, 19.6f, 4.4f, 19.6f, 9.8f)
}

fun DrawScope.fullscreenGlyph(c: Color, exit: Boolean) {
    if (!exit) {
        line(c, 4.6f, 9.4f, 4.6f, 4.6f, 9.4f, 4.6f); line(c, 14.6f, 4.6f, 19.4f, 4.6f, 19.4f, 9.4f)
        line(c, 19.4f, 14.6f, 19.4f, 19.4f, 14.6f, 19.4f); line(c, 9.4f, 19.4f, 4.6f, 19.4f, 4.6f, 14.6f)
    } else {
        line(c, 4.6f, 9.4f, 9.4f, 9.4f, 9.4f, 4.6f); line(c, 14.6f, 4.6f, 14.6f, 9.4f, 19.4f, 9.4f)
        line(c, 19.4f, 14.6f, 14.6f, 14.6f, 14.6f, 19.4f); line(c, 9.4f, 19.4f, 9.4f, 14.6f, 4.6f, 14.6f)
    }
}

fun DrawScope.moreGlyph(c: Color) {
    drawCircle(c, 1.6f, Offset(12f, 5.6f)); drawCircle(c, 1.6f, Offset(12f, 12f)); drawCircle(c, 1.6f, Offset(12f, 18.4f))
}

// ---------------------------------------------------------------------------------------------
// Formen-Menü und Stift-Menü
// ---------------------------------------------------------------------------------------------

/** Kleine Vorschau-Symbole der Formen im Formen-Menü. */
@Composable
fun ShapeGlyph(shape: ShapeTool, color: Color, size: Dp = 30.dp) {
    Glyph(size) {
        val st = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun arrowHead(tx: Float, ty: Float, dx: Float, dy: Float) {
            val l = 4.5f
            val c = 0.89f; val s = 0.45f
            drawPath(
                Path().apply {
                    moveTo(tx - l * (dx * c - dy * s), ty - l * (dx * s + dy * c))
                    lineTo(tx, ty)
                    lineTo(tx - l * (dx * c + dy * s), ty - l * (-dx * s + dy * c))
                },
                color, style = st,
            )
        }
        when (shape) {
            ShapeTool.LINE -> drawLine(color, Offset(4f, 20f), Offset(20f, 4f), strokeWidth = 1.6f, cap = StrokeCap.Round)
            ShapeTool.ARROW -> {
                drawLine(color, Offset(4f, 20f), Offset(20f, 4f), strokeWidth = 1.6f, cap = StrokeCap.Round)
                arrowHead(20f, 4f, 0.707f, -0.707f)
            }
            ShapeTool.DOUBLE_ARROW -> {
                drawLine(color, Offset(4f, 20f), Offset(20f, 4f), strokeWidth = 1.6f, cap = StrokeCap.Round)
                arrowHead(20f, 4f, 0.707f, -0.707f); arrowHead(4f, 20f, -0.707f, 0.707f)
            }
            ShapeTool.CURVE, ShapeTool.CURVE_ARROW -> {
                drawPath(Path().apply { moveTo(3f, 19f); cubicTo(7f, 2f, 15f, 24f, 21f, 6f) }, color, style = st)
                if (shape == ShapeTool.CURVE_ARROW) arrowHead(21f, 6f, 0.32f, -0.95f)
                else {
                    drawCircle(color, 1.8f, Offset(3f, 19f)); drawCircle(color, 1.8f, Offset(12f, 13f)); drawCircle(color, 1.8f, Offset(21f, 6f))
                }
            }
            ShapeTool.RECT -> drawRect(color, Offset(4f, 6f), Size(16f, 12f), style = st)
            ShapeTool.ELLIPSE -> drawOval(color, Offset(3f, 6f), Size(18f, 12f), style = st)
            ShapeTool.TRIANGLE -> drawPath(poly(4f, 19f, 12f, 5f, 20f, 19f), color, style = st)
            ShapeTool.RHOMBUS -> drawPath(poly(12f, 3.5f, 20.5f, 12f, 12f, 20.5f, 3.5f, 12f), color, style = st)
            ShapeTool.AXES -> {
                drawLine(color, Offset(3f, 15f), Offset(21f, 15f), strokeWidth = 1.5f)
                drawLine(color, Offset(9f, 21f), Offset(9f, 3f), strokeWidth = 1.5f)
                arrowHead(21f, 15f, 1f, 0f); arrowHead(9f, 3f, 0f, -1f)
                drawPath(Path().apply { moveTo(4f, 20f); quadraticTo(11f, 2f, 18f, 18f) }, color.copy(alpha = 0.55f), style = Stroke(1.3f))
            }
        }
    }
}

/** Große Stift-Darstellung (senkrecht) für die Stiftauswahl im Stift-Menü – wie in Samsung Notes. */
@Composable
fun PenIllustration(pen: PenType, ink: Color, body: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val cx = w / 2
        val bw = w * 0.42f
        val tipH = h * 0.3f
        // Schaft mit leichtem Glanz
        drawRoundRect(body, Offset(cx - bw / 2, tipH), Size(bw, h - tipH + 8f), CornerRadius(bw * 0.18f, bw * 0.18f))
        drawRect(Color.White.copy(alpha = 0.18f), Offset(cx - bw / 2 + bw * 0.12f, tipH), Size(bw * 0.16f, h - tipH))
        when (pen) {
            PenType.FUELLER -> {
                drawPath(poly(cx - bw / 2, tipH, cx + bw / 2, tipH, cx + bw * 0.16f, tipH * 0.22f, cx, 0f, cx - bw * 0.16f, tipH * 0.22f), ink)
                drawLine(Color.White.copy(alpha = 0.85f), Offset(cx, tipH * 0.2f), Offset(cx, tipH * 0.75f), strokeWidth = w * 0.035f)
                drawCircle(Color.White.copy(alpha = 0.85f), w * 0.04f, Offset(cx, tipH * 0.78f))
            }
            PenType.STIFT -> {
                drawPath(poly(cx - bw / 2, tipH, cx + bw / 2, tipH, cx + bw * 0.12f, tipH * 0.2f, cx - bw * 0.12f, tipH * 0.2f), body.copy(alpha = 0.75f))
                drawPath(poly(cx - bw * 0.12f, tipH * 0.2f, cx + bw * 0.12f, tipH * 0.2f, cx, 0f), ink)
                drawRect(ink, Offset(cx - bw / 2, tipH + h * 0.06f), Size(bw, h * 0.07f))
            }
            PenType.BLEISTIFT -> {
                drawPath(poly(cx - bw / 2, tipH, cx + bw / 2, tipH, cx, 0f), Color(0xFFF2D3A2))
                drawPath(poly(cx - bw * 0.17f, tipH * 0.34f, cx + bw * 0.17f, tipH * 0.34f, cx, 0f), ink)
            }
            PenType.PINSEL -> {
                drawRect(Color(0xFFB8BCC6), Offset(cx - bw / 2, tipH - h * 0.02f), Size(bw, h * 0.08f))
                drawPath(Path().apply {
                    moveTo(cx - bw / 2, tipH); cubicTo(cx - bw / 2, tipH * 0.55f, cx - bw * 0.1f, tipH * 0.25f, cx, 0f)
                    cubicTo(cx + bw * 0.1f, tipH * 0.25f, cx + bw / 2, tipH * 0.55f, cx + bw / 2, tipH); close()
                }, ink)
            }
            PenType.TEXTMARKER -> {
                drawPath(poly(cx - bw / 2, tipH, cx + bw / 2, tipH, cx + bw / 2, tipH * 0.35f, cx - bw / 2, tipH * 0.6f), ink)
            }
            PenType.KALLIGRAFIE -> {
                // Flache, schräg angeschnittene Spitze
                drawPath(poly(cx - bw / 2, tipH, cx + bw / 2, tipH, cx + bw * 0.3f, tipH * 0.4f, cx - bw * 0.3f, tipH * 0.4f), body.copy(alpha = 0.75f))
                drawPath(poly(cx - bw * 0.3f, tipH * 0.4f, cx + bw * 0.3f, tipH * 0.4f, cx + bw * 0.3f, tipH * 0.08f, cx - bw * 0.3f, tipH * 0.26f), ink)
            }
        }
    }
}

/** Eigenes App-Logo „Skizzenblock“ (Blatt mit Handschrift und Stift auf Farbverlauf), wie das Startsymbol. */
@Composable
fun AppLogo(size: Dp = 26.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val k = this.size.width / 72f
        fun o(x: Float, y: Float) = Offset((x - 18f) * k, (y - 18f) * k)
        drawRoundRect(
            Brush.linearGradient(
                0f to Color(0xFFFFA35C), 0.55f to Color(0xFFF2655E), 1f to Color(0xFFB74FD6),
                start = Offset.Zero, end = Offset(this.size.width, this.size.height),
            ),
            cornerRadius = CornerRadius(this.size.width * 0.3f, this.size.width * 0.3f),
        )
        drawRoundRect(Color.White, o(32f, 30f), Size(38f * k, 48f * k), CornerRadius(4f * k, 4f * k))
        drawPath(
            Path().apply {
                val a = o(39f, 50f); moveTo(a.x, a.y)
                val p = listOf(42f to 44f, 45f to 44f, 45.5f to 49f, 46f to 55f, 49f to 55f, 51f to 49f, 53f to 43.5f, 56f to 44f, 56.5f to 49.5f, 57f to 54f, 60f to 54f, 62f to 50f)
                for (i in p.indices step 3) {
                    val c1 = o(p[i].first, p[i].second); val c2 = o(p[i + 1].first, p[i + 1].second); val e = o(p[i + 2].first, p[i + 2].second)
                    cubicTo(c1.x, c1.y, c2.x, c2.y, e.x, e.y)
                }
            },
            Color(0xFF2B2F3A), style = Stroke(2.6f * k, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawLine(Color(0xFFF2655E), o(39f, 62f), o(56f, 62f), strokeWidth = 2.4f * k, cap = StrokeCap.Round)
        fun pts(vararg v: Float) = Path().apply {
            val a = o(v[0], v[1]); moveTo(a.x, a.y)
            var i = 2
            while (i < v.size) { val b = o(v[i], v[i + 1]); lineTo(b.x, b.y); i += 2 }
            close()
        }
        drawPath(pts(77.5f, 52.5f, 82f, 57f, 66f, 73f, 60f, 75f, 62f, 69f), Color(0xFF2B2F3A))
        drawPath(pts(62f, 69f, 66f, 73f, 60f, 75f), Color(0xFFFFD9B8))
    }
}

/** Stern (Favoriten). */
fun DrawScope.starGlyph(c: Color, filled: Boolean = false) {
    val p = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) 9f else 4f
        val a = -Math.PI / 2 + i * Math.PI / 5
        val x = 12f + (r * kotlin.math.cos(a)).toFloat(); val y = 12.6f + (r * kotlin.math.sin(a)).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    if (filled) drawPath(p, c) else drawPath(p, c, style = Stroke(SW, join = StrokeJoin.Round))
}

/** Pipette. */
fun DrawScope.eyedropperGlyph(c: Color) {
    val st = Stroke(SW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(Path().apply { moveTo(13.5f, 6.5f); lineTo(17.5f, 10.5f); lineTo(8.5f, 19.5f); lineTo(5f, 20f); lineTo(4.5f, 16.5f); close() }, c, style = st)
    drawPath(Path().apply { moveTo(15f, 5f); quadraticTo(17.5f, 2.5f, 20f, 5f); quadraticTo(22.5f, 7.5f, 20f, 10f); lineTo(18.5f, 11.5f); lineTo(12.5f, 5.5f); close() }, c)
}

/** Zahnrad (Einstellungen). */
fun DrawScope.gearGlyph(c: Color) {
    val st = Stroke(SW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val p = Path()
    for (i in 0 until 16) {
        val r = if ((i / 2) % 2 == 0) 9f else 7f
        val a = i * Math.PI / 8 - Math.PI / 16
        val x = 12f + (r * kotlin.math.cos(a)).toFloat(); val y = 12f + (r * kotlin.math.sin(a)).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(p, c, style = st)
    drawCircle(c, 3f, Offset(12f, 12f), style = st)
}

/** Lineal (schräg, mit Skala). */
fun DrawScope.rulerGlyph(c: Color) {
    val st = Stroke(SW, join = StrokeJoin.Round)
    drawPath(poly(2.5f, 15.5f, 15.5f, 2.5f, 21.5f, 8.5f, 8.5f, 21.5f), c, style = st)
    for (k in 1..5) {
        val t = k / 6f
        val x = 2.5f + 13f * t; val y = 15.5f - 13f * t
        val len = if (k % 2 == 0) 3.2f else 2f
        drawLine(c, Offset(x, y), Offset(x + len * 0.707f, y + len * 0.707f), strokeWidth = 1.3f, cap = StrokeCap.Round)
    }
}

/** Geodreieck. */
fun DrawScope.setSquareGlyph(c: Color) {
    val st = Stroke(SW, join = StrokeJoin.Round)
    drawPath(poly(2.5f, 19f, 12f, 4.5f, 21.5f, 19f), c, style = st)
    drawArc(c, 180f, 180f, false, Offset(8f, 15f), Size(8f, 8f), style = Stroke(1.3f))
    drawLine(c, Offset(12f, 19f), Offset(12f, 12f), strokeWidth = 1.2f)
}

/** Objekte-Bibliothek: Kreis, Quadrat und Dreieck übereinander (eigene Sammlung). */
fun DrawScope.objectsGlyph(c: Color, accent: Color) {
    val st = Stroke(SW, join = StrokeJoin.Round)
    drawRoundRect(c, Offset(3f, 11f), Size(9.5f, 9.5f), CornerRadius(1.8f, 1.8f), style = st)
    drawCircle(accent, 4.6f, Offset(16.5f, 7.5f))
    drawCircle(c, 4.6f, Offset(16.5f, 7.5f), style = st)
    drawPath(poly(14.5f, 21f, 18f, 14.5f, 21.5f, 21f), c, style = st)
}

/** Notizzettel mit umgeknickter Ecke. */
fun DrawScope.stickyGlyph(c: Color, paper: Color) {
    val p = Path().apply { moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 14.5f); lineTo(14.5f, 20f); lineTo(4f, 20f); close() }
    drawPath(p, paper)
    drawPath(p, c, style = Stroke(SW, join = StrokeJoin.Round))
    drawPath(Path().apply { moveTo(20f, 14.5f); lineTo(14.5f, 14.5f); lineTo(14.5f, 20f) }, c, style = Stroke(SW, join = StrokeJoin.Round))
    drawLine(c, Offset(7.5f, 9f), Offset(16.5f, 9f), strokeWidth = 1.3f, cap = StrokeCap.Round)
    drawLine(c, Offset(7.5f, 12.5f), Offset(12.5f, 12.5f), strokeWidth = 1.3f, cap = StrokeCap.Round)
}

/** ⊕ für weitere Werkzeuge. */
fun DrawScope.moreToolsGlyph(c: Color) {
    val st = Stroke(SW, cap = StrokeCap.Round)
    drawCircle(c, 9f, Offset(12f, 12f), style = st)
    drawLine(c, Offset(12f, 8f), Offset(12f, 16f), strokeWidth = SW, cap = StrokeCap.Round)
    drawLine(c, Offset(8f, 12f), Offset(16f, 12f), strokeWidth = SW, cap = StrokeCap.Round)
}

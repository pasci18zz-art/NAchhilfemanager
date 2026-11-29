package de.nachhilfemanager.skizze.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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

/** Zeichnet in einem 24×24-Raster, skaliert auf die Größe des Canvas. */
@Composable
private fun Glyph(size: Dp, block: DrawScope.() -> Unit) {
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24f, this.size.height / 24f, pivot = Offset.Zero) { block() }
    }
}

private fun poly(vararg p: Float) = Path().apply {
    moveTo(p[0], p[1])
    var i = 2
    while (i < p.size) { lineTo(p[i], p[i + 1]); i += 2 }
    close()
}

/** Werkzeug-Symbol der oberen Leiste; Stift und Textmarker zeigen ihre aktuelle Farbe an der Spitze. */
@Composable
fun ToolGlyph(tool: Tool, ink: Color, body: Color, size: Dp = 26.dp, penType: PenType = PenType.STIFT) {
    Glyph(size) {
        when (tool) {
            Tool.PEN -> {
                if (penType == PenType.BLEISTIFT) {
                    drawPath(poly(16.5f, 3.8f, 20.2f, 7.5f, 8.7f, 19f, 5f, 15.3f), body)
                    drawPath(poly(5f, 15.3f, 8.7f, 19f, 3.6f, 20.4f), Color(0xFFF2D3A2))
                    drawPath(poly(4.3f, 18.1f, 5.9f, 19.7f, 3.6f, 20.4f), ink)
                } else if (penType == PenType.FUELLER) {
                    drawPath(poly(16.8f, 3.5f, 20.5f, 7.2f, 10.5f, 17.2f, 6.8f, 13.5f), body)
                    drawPath(poly(6.8f, 13.5f, 10.5f, 17.2f, 8.4f, 19.6f, 3.4f, 20.6f, 4.4f, 15.6f), ink)
                    drawLine(Color.White, Offset(4.2f, 19.8f), Offset(6.9f, 17.1f), strokeWidth = 0.8f)
                } else {
                    drawPath(poly(16.5f, 3.8f, 20.2f, 7.5f, 8.7f, 19f, 5f, 15.3f), body)
                    drawPath(poly(5f, 15.3f, 8.7f, 19f, 3.4f, 20.6f), ink)
                }
            }
            Tool.HIGHLIGHTER -> {
                drawPath(poly(14.5f, 2.8f, 21.2f, 9.5f, 12.6f, 18.1f, 5.9f, 11.4f), body)
                drawPath(poly(5.9f, 11.4f, 12.6f, 18.1f, 10f, 20.7f, 3.3f, 14f), ink)
                drawLine(ink.copy(alpha = 0.55f), Offset(2.5f, 22.2f), Offset(12.5f, 22.2f), strokeWidth = 2f, cap = StrokeCap.Round)
            }
            Tool.ERASER -> {
                val st = Stroke(width = 1.9f, join = StrokeJoin.Round, cap = StrokeCap.Round)
                drawPath(poly(14.2f, 3.8f, 20.2f, 9.8f, 11f, 19f, 7.4f, 19f, 4f, 15.6f, 4f, 14f), body, style = st)
                drawPath(poly(8.6f, 9.4f, 14.6f, 15.4f, 11f, 19f, 7.4f, 19f, 4f, 15.6f, 4f, 14f), body)
                drawLine(body, Offset(12.5f, 20f), Offset(20f, 20f), strokeWidth = 1.9f, cap = StrokeCap.Round)
            }
            Tool.SELECT -> {
                drawOval(
                    body, Offset(3.5f, 3.2f), Size(17f, 11.5f),
                    style = Stroke(width = 1.9f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.2f, 2.2f))),
                )
                val tail = Path().apply {
                    moveTo(8.5f, 14f); cubicTo(7.5f, 16.5f, 10.5f, 17.5f, 8.8f, 19.2f); cubicTo(7.6f, 20.4f, 6f, 20f, 6.2f, 21.6f)
                }
                drawPath(tail, body, style = Stroke(width = 1.9f, cap = StrokeCap.Round))
            }
            Tool.SHAPES -> {
                drawRect(ink.copy(alpha = 0.22f), Offset(3f, 10f), Size(10.5f, 10.5f))
                drawRect(body, Offset(3f, 10f), Size(10.5f, 10.5f), style = Stroke(width = 1.9f))
                drawCircle(body, 6f, Offset(15f, 9f), style = Stroke(width = 1.9f))
            }
        }
    }
}

/** Kleine Vorschau-Symbole der Formen im Formen-Menü. */
@Composable
fun ShapeGlyph(shape: ShapeTool, color: Color, size: Dp = 30.dp) {
    Glyph(size) {
        val st = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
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
            ShapeTool.LINE -> drawLine(color, Offset(4f, 20f), Offset(20f, 4f), strokeWidth = 1.8f, cap = StrokeCap.Round)
            ShapeTool.ARROW -> {
                drawLine(color, Offset(4f, 20f), Offset(20f, 4f), strokeWidth = 1.8f, cap = StrokeCap.Round)
                arrowHead(20f, 4f, 0.707f, -0.707f)
            }
            ShapeTool.DOUBLE_ARROW -> {
                drawLine(color, Offset(4f, 20f), Offset(20f, 4f), strokeWidth = 1.8f, cap = StrokeCap.Round)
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
                drawLine(color, Offset(3f, 15f), Offset(21f, 15f), strokeWidth = 1.6f)
                drawLine(color, Offset(9f, 21f), Offset(9f, 3f), strokeWidth = 1.6f)
                arrowHead(21f, 15f, 1f, 0f); arrowHead(9f, 3f, 0f, -1f)
                drawPath(Path().apply { moveTo(4f, 20f); quadraticTo(11f, 2f, 18f, 18f) }, color.copy(alpha = 0.55f), style = Stroke(1.3f))
            }
        }
    }
}

/** Große Stift-Darstellung (senkrecht) für die Stiftauswahl im Stift-Menü. */
@Composable
fun PenIllustration(pen: PenType, ink: Color, body: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val cx = w / 2
        val bw = w * 0.36f
        val tipH = h * 0.28f
        // Schaft
        drawRect(body, Offset(cx - bw / 2, tipH), Size(bw, h - tipH))
        when (pen) {
            PenType.FUELLER -> {
                val p = Path().apply {
                    moveTo(cx - bw / 2, tipH); lineTo(cx + bw / 2, tipH); lineTo(cx + bw * 0.18f, tipH * 0.25f)
                    lineTo(cx, 0f); lineTo(cx - bw * 0.18f, tipH * 0.25f); close()
                }
                drawPath(p, ink)
                drawLine(Color.White.copy(alpha = 0.8f), Offset(cx, tipH * 0.2f), Offset(cx, tipH * 0.75f), strokeWidth = w * 0.03f)
            }
            PenType.STIFT -> {
                drawPath(poly(cx - bw / 2, tipH, cx + bw / 2, tipH, cx + bw * 0.12f, tipH * 0.18f, cx - bw * 0.12f, tipH * 0.18f), body.copy(alpha = 0.8f))
                drawPath(poly(cx - bw * 0.12f, tipH * 0.18f, cx + bw * 0.12f, tipH * 0.18f, cx, 0f), ink)
                drawRect(ink, Offset(cx - bw / 2, tipH + h * 0.05f), Size(bw, h * 0.06f))
            }
            PenType.BLEISTIFT -> {
                drawPath(poly(cx - bw / 2, tipH, cx + bw / 2, tipH, cx, 0f), Color(0xFFF2D3A2))
                drawPath(poly(cx - bw * 0.16f, tipH * 0.32f, cx + bw * 0.16f, tipH * 0.32f, cx, 0f), ink)
            }
            PenType.TEXTMARKER -> {
                drawPath(poly(cx - bw / 2, tipH, cx + bw / 2, tipH, cx + bw / 2, tipH * 0.35f, cx - bw / 2, tipH * 0.6f), ink)
            }
        }
    }
}

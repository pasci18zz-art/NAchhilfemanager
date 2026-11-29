package de.nachhilfemanager.app

import de.nachhilfemanager.app.data.ink.DocumentInk
import de.nachhilfemanager.app.data.ink.InkStroke
import de.nachhilfemanager.app.data.ink.StrokeKind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class InkFormatTest {

    private fun stroke(id: Long, kind: StrokeKind = StrokeKind.PEN, vararg xy: Float): InkStroke {
        val pts = FloatArray(xy.size / 2 * 3)
        for (i in 0 until xy.size / 2) {
            pts[i * 3] = xy[i * 2]; pts[i * 3 + 1] = xy[i * 2 + 1]; pts[i * 3 + 2] = 0.5f
        }
        return InkStroke(id, kind, 0xFF112233.toInt(), 1.5f, pts)
    }

    @Test
    fun roundTripKeepsStrokesExactly() {
        val ink = DocumentInk()
        ink.add(0, stroke(1, StrokeKind.PEN, 10f, 10f, 20f, 25f, 30f, 40f))
        ink.add(3, stroke(2, StrokeKind.HIGHLIGHTER, 100f, 200f, 300f, 200f))
        val out = ByteArrayOutputStream()
        ink.writeTo(out)
        val back = DocumentInk.readFrom(ByteArrayInputStream(out.toByteArray()))
        assertEquals(2, back.strokeCount)
        val s0 = back.strokes(0).single()
        assertEquals(StrokeKind.PEN, s0.kind)
        assertEquals(0xFF112233.toInt(), s0.color)
        assertArrayEquals(ink.strokes(0).single().points, s0.points, 0f)
        assertEquals(StrokeKind.HIGHLIGHTER, back.strokes(3).single().kind)
        assertEquals(3L, back.nextId())
    }

    @Test
    fun hitTestFindsStrokeNearSegment() {
        val s = stroke(1, StrokeKind.PEN, 0f, 0f, 100f, 0f)
        assertTrue(s.hitTest(50f, 3f, 3f))
        assertFalse(s.hitTest(50f, 30f, 3f))
    }

    @Test
    fun removeAndUndoWorkPerPage() {
        val ink = DocumentInk()
        val a = stroke(1, StrokeKind.PEN, 0f, 0f, 5f, 5f)
        ink.add(1, a)
        ink.remove(1, setOf(1L))
        assertTrue(ink.isEmpty)
        ink.add(1, a)
        assertEquals(1, ink.strokeCount)
    }

    @Test
    fun simplifyKeepsEndpoints() {
        val pts = FloatArray(30) { i -> if (i % 3 == 2) 0.5f else (i / 3).toFloat() * 0.01f }
        val simple = DocumentInk.simplify(pts, 1f)
        assertEquals(pts[0], simple[0], 0f)
        assertEquals(pts[pts.size - 3], simple[simple.size - 3], 0f)
        assertTrue(simple.size < pts.size)
    }
}

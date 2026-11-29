package de.nachhilfemanager.skizze.ui

import de.nachhilfemanager.skizze.model.PenType

/** Werkzeuge der oberen Leiste (Reihenfolge wie in Samsung Notes, „Formen“ neu). */
enum class Tool { PEN, HIGHLIGHTER, ERASER, SELECT, SHAPES }

enum class EraserMode { STROKE, AREA }

enum class SelectMode { LASSO, RECT }

enum class ShapeTool(val label: String) {
    LINE("Linie"),
    ARROW("Pfeil"),
    DOUBLE_ARROW("Doppelpfeil"),
    CURVE("Kurve"),
    CURVE_ARROW("Kurvenpfeil"),
    RECT("Rechteck"),
    ELLIPSE("Ellipse"),
    TRIANGLE("Dreieck"),
    RHOMBUS("Raute"),
    AXES("Koordinatensystem"),
}

/** Alle Werkzeugeinstellungen, die die Zeichenfläche braucht. */
data class ToolConfig(
    val tool: Tool = Tool.PEN,
    val penType: PenType = PenType.STIFT,
    val penColor: Int = 0xFF000000.toInt(),
    val penSize: Float = 2f,
    val highlighterColor: Int = 0xFFFFE600.toInt(),
    val highlighterSize: Float = 14f,
    val eraserMode: EraserMode = EraserMode.STROKE,
    /** Radiergröße in dp. */
    val eraserSize: Float = 14f,
    val eraseHighlighterOnly: Boolean = false,
    val selectMode: SelectMode = SelectMode.LASSO,
    val shapeTool: ShapeTool = ShapeTool.RECT,
    val shapeColor: Int = 0xFF000000.toInt(),
    val shapeWidth: Float = 2f,
    /** Füllfarbe (deckend) oder 0. */
    val shapeFill: Int = 0,
    val stylusOnly: Boolean = true,
)

/** Was ausgewählt ist – für die Aktionsleiste über der Auswahl. Koordinaten in px der Zeichenfläche. */
data class SelectionInfo(
    val count: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val canFill: Boolean,
    val canArrow: Boolean,
    val canAddPoint: Boolean,
)

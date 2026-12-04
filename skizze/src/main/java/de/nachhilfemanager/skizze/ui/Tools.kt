package de.nachhilfemanager.skizze.ui

import de.nachhilfemanager.skizze.model.PenType

/** Werkzeuge der Leiste (Reihenfolge wie in Samsung Notes; Formen und Laserpointer sind eigene Ergänzungen). */
enum class Tool { PEN, HIGHLIGHTER, ERASER, SELECT, SHAPES, LASER }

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
    /** Deckkraft des Textmarkers (0…1). */
    val highlighterAlpha: Float = 0.4f,
    val eraserMode: EraserMode = EraserMode.STROKE,
    /** Radiergröße in dp. */
    val eraserSize: Float = 14f,
    val eraseHighlighterOnly: Boolean = false,
    /** Radierer entfernt auch Formen (sonst nur Handschrift – Formen und Text bleiben geschützt). */
    val eraseShapes: Boolean = false,
    val selectMode: SelectMode = SelectMode.LASSO,
    val shapeTool: ShapeTool = ShapeTool.RECT,
    val shapeColor: Int = 0xFF000000.toInt(),
    val shapeWidth: Float = 2f,
    /** Füllfarbe inkl. Deckkraft (Alpha) oder 0. */
    val shapeFill: Int = 0,
    /** Formen beim Loslassen automatisch korrigieren (ohne Halten). */
    val autoShape: Boolean = false,
    val stylusOnly: Boolean = true,
    /** Zoom-Sperre: Finger verschieben/zoomen nicht mehr. */
    val zoomLocked: Boolean = false,
    /** Lesemodus: nichts wird verändert. */
    val readMode: Boolean = false,
    /** Schreibhilfe: Hilfslinien beim Schreiben. */
    val guides: Boolean = false,
    /** Schreibhilfe: fertige Zeilen automatisch begradigen. */
    val autoAlign: Boolean = false,
    val laserColor: Int = 0xFFFF3B30.toInt(),
    /** Einfaches Schreibfeld offen: Antippen der Seite setzt die Schreibposition. */
    val padActive: Boolean = false,
    /** Textmarker zieht gerade Linien (wie „Gerade Linien“ beim Samsung-Textmarker). */
    val highlighterStraight: Boolean = false,
    /** Pipette aktiv: Antippen eines Elements übernimmt seine Farbe. */
    val pickColor: Boolean = false,
    /** Schnelles Schreiben: Strich direkt in den Bildschirmpuffer, mit Vorhersage der Stiftbewegung. */
    val fastInk: Boolean = true,
    /** Stiftvorschau: schwebt der S Pen über der Seite, zeigt ein Kreis Größe und Farbe. */
    val hoverPreview: Boolean = true,
    /** Stifttaste drücken, während der S Pen über der Seite schwebt → Stift-Pop-up. */
    val penPopup: Boolean = true,
    /** Lineal oder Geodreieck auf der Seite. */
    val ruler: RulerKind = RulerKind.NONE,
    /** Lineal/Geodreieck festgehalten: Finger bewegen dann die Seite statt des Geräts. */
    val rulerLocked: Boolean = false,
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
    /** Handschrift dabei (für „In Text“ und „Begradigen“). */
    val hasInk: Boolean,
    /** Genau ein Notizzettel ausgewählt (mit dem, was darauf liegt). */
    val stickyId: Long? = null,
)

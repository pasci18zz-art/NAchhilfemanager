package de.nachhilfemanager.skizze.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nachhilfemanager.skizze.SketchViewModel
import de.nachhilfemanager.skizze.model.PenType
import kotlin.math.abs

/**
 * Stift-Pop-up an der Stiftspitze (Stifttaste beim Schweben): Werkzeuge, Stiftarten, die vier festen Farben,
 * die drei Stärken, Rückgängig/Wiederholen und der Weg zu den Stift-Einstellungen – ohne zur Leiste zu greifen.
 */
@Composable
fun PenPopup(
    vm: SketchViewModel,
    onClose: () -> Unit,
    onPenSettings: () -> Unit,
    onMoreColors: () -> Unit,
) {
    val c = vm.config
    val ic = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 14.dp,
        modifier = Modifier.testTag("stiftPopup"),
    ) {
        Column(
            Modifier.width(IntrinsicSize.Max).padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Werkzeuge
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                PopupTool("Stift", c.tool == Tool.PEN, { vm.selectTool(Tool.PEN); onClose() }) { penGlyph(Color(c.penColor), ic) }
                PopupTool("Textmarker", c.tool == Tool.HIGHLIGHTER, { vm.selectTool(Tool.HIGHLIGHTER); onClose() }) { highlighterGlyph(Color(c.highlighterColor), ic) }
                PopupTool("Radierer", c.tool == Tool.ERASER, { vm.selectTool(Tool.ERASER); onClose() }) { eraserGlyph(ic) }
                PopupTool("Auswahl", c.tool == Tool.SELECT, { vm.selectTool(Tool.SELECT); onClose() }) { selectGlyph(ic) }
                PopupTool("Formen", c.tool == Tool.SHAPES, { vm.selectTool(Tool.SHAPES); onClose() }) { shapesGlyph(Color(c.shapeColor), ic) }
                PopupTool("Laserpointer", c.tool == Tool.LASER, { vm.selectTool(Tool.LASER); onClose() }) { laserGlyph(Color(c.laserColor), ic) }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            // Stiftarten (wie die Stiftauswahl in Samsung Notes)
            val body = Color(0xFF5E6168)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                listOf(PenType.FUELLER, PenType.STIFT, PenType.BLEISTIFT, PenType.KALLIGRAFIE, PenType.PINSEL).forEach { p ->
                    val sel = c.tool == Tool.PEN && c.penType == p
                    val bg by animateColorAsState(
                        if (sel) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f),
                        tween(ONE_UI_SHORT), label = "popupStift",
                    )
                    Box(
                        Modifier
                            .size(width = 46.dp, height = 62.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(bg)
                            .clickable(role = Role.RadioButton) { vm.selectPenType(p); onClose() }
                            .semantics { contentDescription = "Stift ${p.label}" },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        PenIllustration(
                            p, Color(if (sel) c.penColor else 0xFF2B2B2B.toInt()), body,
                            Modifier.padding(bottom = if (sel) 6.dp else 0.dp).width(18.dp).height(50.dp),
                        )
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            // Farben und Stärken
            val current = when (c.tool) {
                Tool.HIGHLIGHTER -> c.highlighterColor
                Tool.SHAPES -> c.shapeColor
                Tool.LASER -> c.laserColor
                else -> c.penColor
            }
            val colorTool = c.tool != Tool.ERASER && c.tool != Tool.SELECT
            Row(verticalAlignment = Alignment.CenterVertically) {
                vm.slots().forEach { col ->
                    val sel = colorTool && (col and 0xFFFFFF) == (current and 0xFFFFFF)
                    val ring by animateColorAsState(
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (sel) 0.6f else 0f), tween(ONE_UI_SHORT), label = "popupFarbe",
                    )
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).clickable(role = Role.RadioButton) { vm.quickColor(col) }
                            .semantics { contentDescription = "Farbe" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(32.dp).border(2.dp, ring, CircleShape))
                        Box(Modifier.size(24.dp).clip(CircleShape).background(Color(col)).border(0.6.dp, Color.Black.copy(alpha = 0.12f), CircleShape))
                    }
                }
                Box(
                    Modifier.size(38.dp).clip(CircleShape).clickable(role = Role.Button) { onMoreColors() }
                        .semantics { contentDescription = "Mehr Farben" },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(24.dp).clip(CircleShape).background(
                            androidx.compose.ui.graphics.Brush.sweepGradient(
                                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
                            ),
                        ),
                    )
                }
                Spacer(Modifier.width(8.dp))
                val size = vm.currentSize()
                vm.sizePresets().forEachIndexed { i, st ->
                    val sel = colorTool && abs(st - size) < 0.01f
                    val bg by animateColorAsState(
                        if (sel) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f),
                        tween(ONE_UI_SHORT), label = "popupStaerke",
                    )
                    Box(
                        Modifier.size(width = 36.dp, height = 36.dp).clip(RoundedCornerShape(10.dp)).background(bg)
                            .clickable(role = Role.RadioButton) { vm.quickSize(st) }
                            .semantics { contentDescription = "Stärke ${i + 1}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(width = 22.dp, height = listOf(2.5.dp, 3.5.dp, 4.8.dp)[i]).clip(RoundedCornerShape(50))
                                .background(if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                PopupTool("Rückgängig", false, { vm.undo() }, enabled = vm.canUndo) { undoGlyph(if (vm.canUndo) ic else muted) }
                PopupTool("Wiederholen", false, { vm.redo() }, enabled = vm.canRedo) { redoGlyph(if (vm.canRedo) ic else muted) }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(onClick = onPenSettings)
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                        .semantics { contentDescription = "Stift-Einstellungen" },
                ) { Text("Stift-Einstellungen", fontSize = 14.sp) }
            }
        }
    }
}

@Composable
private fun PopupTool(label: String, selected: Boolean, onClick: () -> Unit, enabled: Boolean = true, glyph: DrawScope.() -> Unit) {
    val bg by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f),
        tween(ONE_UI_SHORT, easing = OneUiEasing), label = "popupWerkzeug",
    )
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Glyph(26.dp, glyph) }
}

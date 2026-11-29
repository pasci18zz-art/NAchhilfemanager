package de.nachhilfemanager.app.ui.screens.lessons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.nachhilfemanager.app.data.db.LessonStatus
import de.nachhilfemanager.app.data.db.LessonWithDetails
import de.nachhilfemanager.app.ui.components.CardShapeSmall
import de.nachhilfemanager.app.ui.components.Dot
import de.nachhilfemanager.app.ui.components.GlassKind
import de.nachhilfemanager.app.ui.components.StatusBadge
import de.nachhilfemanager.app.ui.components.glass
import de.nachhilfemanager.app.ui.components.rememberHaptics
import de.nachhilfemanager.app.ui.components.springClick
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.readableOn
import de.nachhilfemanager.app.ui.theme.softFill
import de.nachhilfemanager.app.ui.util.dateValue
import de.nachhilfemanager.app.ui.util.formatMonthShort
import de.nachhilfemanager.app.ui.util.timeRange
import de.nachhilfemanager.app.ui.util.weekdayShort

fun LessonWithDetails.subjectColor(fallback: Color): Color = subject?.let { Color(it.colorArgb) } ?: fallback

/** Runder Erledigt-Schalter (wie Aufgaben-Checkboxen im Referenzdesign). */
@Composable
fun StatusToggle(status: LessonStatus, color: Color, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val haptics = rememberHaptics()
    val fill by animateColorAsState(
        when (status) {
            LessonStatus.DONE -> colors.success
            LessonStatus.CANCELLED -> colors.danger.copy(alpha = 0.85f)
            LessonStatus.PLANNED -> Color.Transparent
        },
        label = "toggle",
    )
    Box(
        modifier
            .size(34.dp)
            .springClick(pressedScale = 0.8f) {
                if (status == LessonStatus.PLANNED) haptics.confirm() else haptics.tick()
                onToggle()
            }
            .clip(CircleShape)
            .background(fill)
            .border(2.dp, if (status == LessonStatus.PLANNED) color.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            status,
            transitionSpec = { (scaleIn(spring(0.4f, Spring.StiffnessMedium)) + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
            label = "check",
        ) { s ->
            when (s) {
                LessonStatus.DONE -> Icon(Icons.Rounded.Check, "Abgeschlossen", tint = Color.White, modifier = Modifier.size(20.dp))
                LessonStatus.CANCELLED -> Icon(Icons.Rounded.Block, "Ausgefallen", tint = Color.White, modifier = Modifier.size(18.dp))
                LessonStatus.PLANNED -> Spacer(Modifier.size(20.dp))
            }
        }
    }
}

/** Zeile in Terminlisten: Datum, Uhrzeit, Fach, Thema, Schüler, Status. */
@Composable
fun LessonRow(
    item: LessonWithDetails,
    onClick: () -> Unit,
    onToggleDone: () -> Unit,
    modifier: Modifier = Modifier,
    showCourse: Boolean = false,
    showDate: Boolean = true,
) {
    val colors = AppTheme.colors
    val l = item.lesson
    val color = item.subjectColor(AppTheme.accent)
    val date = l.dateValue()
    val muted = l.status != LessonStatus.PLANNED
    Row(
        modifier
            .fillMaxWidth()
            .springClick(pressedScale = 0.985f, onClick = onClick)
            .glass(CardShapeSmall, GlassKind.Card, shadow = false)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showDate) {
            Column(
                Modifier
                    .width(58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(color.softFill(colors, if (muted) 0.6f else 1.2f))
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(date.weekdayShort(), style = AppTheme.type.labelSmall, color = color.readableOn(colors))
                Text(date.dayOfMonth.toString(), style = AppTheme.type.title, color = colors.textPrimary)
                Text(date.formatMonthShort(), style = AppTheme.type.labelSmall, color = colors.textSecondary)
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f).alpha(if (l.status == LessonStatus.CANCELLED) 0.65f else 1f)) {
            Text(
                l.topic.ifBlank { item.subject?.name ?: "Unterrichtsstunde" },
                style = AppTheme.type.titleSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (l.status == LessonStatus.CANCELLED) TextDecoration.LineThrough else null,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(l.timeRange(), style = AppTheme.type.bodySmall, color = colors.textSecondary)
                if (item.subject != null) {
                    Dot(color, 8.dp)
                    Text(item.subject.name, style = AppTheme.type.bodySmall, color = color.readableOn(colors), maxLines = 1)
                }
            }
            val people = item.students.joinToString(", ") { it.name }
            val extra = listOfNotNull(
                if (showCourse) item.course?.name else null,
                people.ifBlank { null },
            ).joinToString("  ·  ")
            if (extra.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(extra, style = AppTheme.type.bodySmall, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusBadge(l.status)
            if (item.documents.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PictureAsPdf, null, tint = colors.textTertiary, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(item.documents.size.toString(), style = AppTheme.type.labelSmall, color = colors.textTertiary)
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        StatusToggle(l.status, color, onToggleDone)
    }
}

fun LessonStatus.toggledDone(): LessonStatus = if (this == LessonStatus.DONE) LessonStatus.PLANNED else LessonStatus.DONE

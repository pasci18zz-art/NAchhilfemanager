package de.nachhilfemanager.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Interests
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import de.nachhilfemanager.app.ui.components.GlassKind
import de.nachhilfemanager.app.ui.components.IconTile
import de.nachhilfemanager.app.ui.components.glass
import de.nachhilfemanager.app.ui.components.springClick
import de.nachhilfemanager.app.ui.theme.AppTheme
import kotlinx.coroutines.delay

@Composable
fun QuickActionMenu(
    visible: Boolean,
    hasCourse: Boolean,
    wide: Boolean,
    onDismiss: () -> Unit,
    onNewLesson: () -> Unit,
    onImport: () -> Unit,
    onNewCourse: () -> Unit,
    onNewSubject: () -> Unit,
) {
    val colors = AppTheme.colors
    AnimatedVisibility(visible, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(if (colors.isDark) Color.Black.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.55f))
                .clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss),
        )
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier
                .navigationBarsPadding()
                .padding(bottom = if (wide) 112.dp else 100.dp)
                // Plus-Knopf sitzt eine halbe Elementbreite links der Mitte
                .offset(x = if (wide) (-56).dp else (-30).dp)
                .width(300.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val items = buildList {
                add(Triple(Icons.Rounded.EventAvailable, if (hasCourse) "Neuer Termin" else "Neuer Termin (erst Kurs anlegen)", onNewLesson))
                add(Triple(Icons.Rounded.UploadFile, "PDFs importieren", onImport))
                add(Triple(Icons.Rounded.School, "Neuer Kurs", onNewCourse))
                add(Triple(Icons.Rounded.Interests, "Neues Fach", onNewSubject))
            }
            items.forEachIndexed { i, (icon, label, action) ->
                StaggeredItem(visible, delayMs = (items.size - 1 - i) * 40) {
                    QuickItem(icon, label, enabled = i != 0 || hasCourse, onClick = if (i == 0 && !hasCourse) onNewCourse else action)
                }
            }
        }
    }
}

@Composable
private fun StaggeredItem(visible: Boolean, delayMs: Int, content: @Composable () -> Unit) {
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) { delay(delayMs.toLong()); show = true } else show = false
    }
    AnimatedVisibility(
        show,
        enter = fadeIn(tween(160)) + slideInVertically(spring(0.6f, Spring.StiffnessMedium)) { it } + scaleIn(spring(0.6f, Spring.StiffnessMedium), initialScale = 0.7f),
        exit = fadeOut(tween(120)) + slideOutVertically(tween(150)) { it / 2 } + scaleOut(tween(150), targetScale = 0.8f),
    ) { content() }
}

@Composable
private fun QuickItem(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .springClick(onClick = onClick)
            .glass(RoundedCornerShape(26.dp), GlassKind.Floating, strong = true)
            .padding(start = 10.dp, end = 22.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, AppTheme.accent, size = 44.dp, solid = enabled)
        Spacer(Modifier.width(14.dp))
        Text(label, style = AppTheme.type.titleSmall, color = if (enabled) colors.textPrimary else colors.textSecondary)
    }
}

package de.nachhilfemanager.app.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.LocalHazeState
import java.time.LocalDate
import java.time.LocalTime

/** Steuert das animierte Schließen eines Dialogs/Sheets. */
class DismissController internal constructor(internal val state: MutableTransitionState<Boolean>) {
    fun dismiss() { state.targetState = false }
}

/**
 * Konfiguriert das Dialogfenster für echten systemweiten Hintergrund-Blur (Android 12+,
 * "cross-window blur"). Fällt bei deaktiviertem Blur (z. B. Energiesparmodus) auf Abdunklung zurück.
 */
@Composable
private fun BlurBehindWindow(dark: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        window.setWindowAnimations(0)
        val wm = view.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val blurOk = wm.isCrossWindowBlurEnabled
        if (blurOk) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = 56 }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(if (blurOk) (if (dark) 0.35f else 0.18f) else (if (dark) 0.6f else 0.4f))
    }
}

/**
 * Glas-Sheet: auf Smartphones von unten einfahrend, auf Tablets als schwebende Karte.
 */
@Composable
fun GlassSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    maxWidth: Dp = 680.dp,
    icon: ImageVector? = null,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.(DismissController) -> Unit,
) {
    val state = remember { MutableTransitionState(false) }
    val controller = remember { DismissController(state) }
    LaunchedEffect(Unit) { state.targetState = true }
    LaunchedEffect(state.currentState, state.isIdle, state.targetState) {
        if (state.isIdle && !state.currentState && !state.targetState) onDismiss()
    }
    val colors = AppTheme.colors
    Dialog(
        onDismissRequest = { controller.dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BlurBehindWindow(colors.isDark)
        CompositionLocalProvider(LocalHazeState provides null) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth > 720.dp
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(remember { MutableInteractionSource() }, null) { controller.dismiss() },
                )
                AnimatedVisibility(
                    visibleState = state,
                    modifier = Modifier
                        .align(if (wide) Alignment.Center else Alignment.BottomCenter)
                        .statusBarsPadding()
                        .imePadding(),
                    enter = if (wide) {
                        fadeIn(tween(220)) + scaleIn(spring(0.72f, Spring.StiffnessMediumLow), initialScale = 0.9f)
                    } else {
                        fadeIn(tween(200)) + slideInVertically(spring(0.85f, Spring.StiffnessMediumLow)) { it / 2 }
                    },
                    exit = if (wide) {
                        fadeOut(tween(160)) + scaleOut(tween(180), targetScale = 0.94f)
                    } else {
                        fadeOut(tween(160)) + slideOutVertically(tween(220)) { it / 2 }
                    },
                ) {
                    val shape = if (wide) RoundedCornerShape(36.dp) else RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)
                    Column(
                        Modifier
                            .widthIn(max = maxWidth)
                            .fillMaxWidth()
                            .heightIn(max = this@BoxWithConstraints.maxHeight * 0.92f)
                            .padding(horizontal = if (wide) 24.dp else 0.dp)
                            .glass(shape, GlassKind.Floating, strong = true)
                            .clickable(remember { MutableInteractionSource() }, null) {}
                            .then(if (wide) Modifier else Modifier.navigationBarsPadding()),
                    ) {
                        if (!wide) {
                            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(width = 44.dp, height = 5.dp).clip(PillShape).background(colors.textTertiary.copy(alpha = 0.35f)))
                            }
                        }
                        if (title != null) {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 28.dp, end = 16.dp, top = if (wide) 22.dp else 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (icon != null) {
                                    IconTile(icon, AppTheme.accent, size = 40.dp)
                                    Spacer(Modifier.width(12.dp))
                                }
                                Text(title, style = AppTheme.type.headline, color = colors.textPrimary, modifier = Modifier.weight(1f))
                                GlassIconButton(Icons.Rounded.Close, "Schließen", { controller.dismiss() }, size = 44.dp, tint = colors.textSecondary)
                            }
                        }
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                                .padding(horizontal = 28.dp, vertical = 20.dp),
                        ) {
                            content(controller)
                        }
                    }
                }
            }
        }
    }
}

/** Bestätigungsdialog (z. B. vor dem Löschen oder Überschreiben). */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
    icon: ImageVector? = null,
    dismissText: String = "Abbrechen",
) {
    val colors = AppTheme.colors
    val state = remember { MutableTransitionState(false) }
    LaunchedEffect(Unit) { state.targetState = true }
    val confirmed = remember { booleanArrayOf(false) }
    LaunchedEffect(state.currentState, state.isIdle) {
        if (state.isIdle && !state.currentState && !state.targetState) {
            if (confirmed[0]) onConfirm() else onDismiss()
        }
    }
    Dialog(
        onDismissRequest = { state.targetState = false },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BlurBehindWindow(colors.isDark)
        CompositionLocalProvider(LocalHazeState provides null) {
            Box(
                Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { state.targetState = false },
                contentAlignment = Alignment.Center,
            ) {
                AnimatedVisibility(
                    visibleState = state,
                    enter = fadeIn(tween(200)) + scaleIn(spring(0.7f, Spring.StiffnessMediumLow), initialScale = 0.88f),
                    exit = fadeOut(tween(150)) + scaleOut(tween(160), targetScale = 0.94f),
                ) {
                    Column(
                        Modifier
                            .padding(24.dp)
                            .widthIn(max = 460.dp)
                            .glass(RoundedCornerShape(34.dp), GlassKind.Floating, strong = true)
                            .clickable(remember { MutableInteractionSource() }, null) {}
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val accent = if (danger) colors.danger else AppTheme.accent
                        if (icon != null) {
                            IconTile(icon, accent, size = 60.dp)
                            Spacer(Modifier.height(16.dp))
                        }
                        Text(title, style = AppTheme.type.title, color = colors.textPrimary, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Text(message, style = AppTheme.type.body, color = colors.textSecondary, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(24.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            GlassButton(dismissText, { state.targetState = false })
                            AccentButton(confirmText, {
                                confirmed[0] = true
                                state.targetState = false
                            }, color = accent)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Native Datums- und Zeitauswahl (Android-System-Dialoge)
// ---------------------------------------------------------------------------------------------

fun showDatePicker(context: Context, initial: LocalDate, onPicked: (LocalDate) -> Unit) {
    DatePickerDialog(
        context,
        { _, y, m, d -> onPicked(LocalDate.of(y, m + 1, d)) },
        initial.year, initial.monthValue - 1, initial.dayOfMonth,
    ).apply { datePicker.firstDayOfWeek = java.util.Calendar.MONDAY }.show()
}

fun showTimePicker(context: Context, initial: LocalTime, onPicked: (LocalTime) -> Unit) {
    TimePickerDialog(context, { _, h, min -> onPicked(LocalTime.of(h, min)) }, initial.hour, initial.minute, true).show()
}

@Composable
fun CloseCircle(onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = AppTheme.colors.textSecondary) {
    Box(
        modifier.size(36.dp).clip(CircleShape).springClick(pressedScale = 0.9f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.Close, "Entfernen", tint = tint, modifier = Modifier.size(18.dp)) }
}

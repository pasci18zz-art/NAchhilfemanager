package de.nachhilfemanager.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.nachhilfemanager.app.ui.LocalAppActions
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.util.WidthClass

/** Abstand am Seitenende, damit Inhalte nicht unter der schwebenden Navigationsleiste liegen. */
val BottomBarSpace: Dp = 132.dp

fun pagePadding(width: WidthClass): Dp = when (width) {
    WidthClass.Compact -> 20.dp
    WidthClass.Medium -> 32.dp
    WidthClass.Expanded -> 40.dp
}

/** Große Seitenüberschrift im Stil des Referenzdesigns (Datum klein, Titel groß). */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    overline: String? = null,
    showBack: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = AppTheme.colors
    Column(modifier.fillMaxWidth().statusBarsPadding().padding(top = 18.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showBack) {
                val actionsApi = LocalAppActions.current
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", { actionsApi.back() }, size = 50.dp, tint = colors.textPrimary)
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                if (overline != null) {
                    Text(overline, style = AppTheme.type.body, color = colors.textSecondary, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                }
                Text(
                    title,
                    style = if (showBack) AppTheme.type.headline else AppTheme.type.display,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

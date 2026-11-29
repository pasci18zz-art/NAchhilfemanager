package de.nachhilfemanager.app.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Interests
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Interests
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.nachhilfemanager.app.ui.components.AccentFab
import de.nachhilfemanager.app.ui.components.GlassKind
import de.nachhilfemanager.app.ui.components.PillShape
import de.nachhilfemanager.app.ui.components.glass
import de.nachhilfemanager.app.ui.components.rememberHaptics
import de.nachhilfemanager.app.ui.components.springClick
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.theme.readableOn
import de.nachhilfemanager.app.ui.theme.softFill
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

enum class Tab(val label: String, val icon: ImageVector, val iconSelected: ImageVector) {
    Courses("Kurse", Icons.Outlined.AutoStories, Icons.Rounded.AutoStories),
    Calendar("Kalender", Icons.Outlined.CalendarMonth, Icons.Rounded.CalendarMonth),
    Subjects("Fächer", Icons.Outlined.Interests, Icons.Rounded.Interests),
    Materials("Materialien", Icons.Outlined.FolderOpen, Icons.Rounded.Folder),
    Settings("Einstellungen", Icons.Outlined.Tune, Icons.Rounded.Tune),
}

/**
 * Schwebende Frosted-Glass-Navigationsleiste mit gleitendem Auswahl-Indikator,
 * animierten Symbolen und zentralem Plus-Knopf.
 */
@Composable
fun GlassBottomBar(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    onPlus: () -> Unit,
    wide: Boolean,
    modifier: Modifier = Modifier,
    plusRotation: Float = 0f,
) {
    val itemWidth: Dp = if (wide) 112.dp else 60.dp
    val fabSlot: Dp = if (wide) 96.dp else 72.dp
    val barHeight: Dp = if (wide) 76.dp else 68.dp
    val tabs = Tab.entries
    val index = tabs.indexOf(selected)
    // Position des Indikators: Slots 0,1 | Plus | 2,3,4
    val slotOffset = if (index >= 2) itemWidth * index + fabSlot else itemWidth * index
    val indicatorOffset by animateDpAsState(slotOffset, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), label = "ind")
    val colors = AppTheme.colors
    val accent = AppTheme.accent

    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .height(barHeight)
                .glass(PillShape, GlassKind.Floating)
                .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            // gleitender Indikator
            Box(
                Modifier
                    .offset(x = indicatorOffset)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(PillShape)
                    .background(accent.softFill(colors, 1.4f))
                    .border(1.dp, accent.copy(alpha = 0.18f), PillShape),
            )
            Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEachIndexed { i, tab ->
                    if (i == 2) Spacer(Modifier.width(fabSlot))
                    NavItem(tab, tab == selected, wide, itemWidth) { onSelect(tab) }
                }
            }
        }
        // zentraler Plus-Knopf, leicht über die Leiste ragend
        AccentFab(
            icon = Icons.Rounded.Add,
            contentDescription = "Neu",
            onClick = onPlus,
            size = if (wide) 70.dp else 62.dp,
            modifier = Modifier
                .testTag("nav_plus")
                .offset(x = (itemWidth * 2 + fabSlot / 2) - (itemWidth * 5 + fabSlot) / 2, y = (-6).dp)
                .rotate(plusRotation),
        )
    }
}

@Composable
private fun NavItem(tab: Tab, selected: Boolean, wide: Boolean, width: Dp, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val accent = AppTheme.accent
    val haptics = rememberHaptics()
    val tint by animateColorAsState(if (selected) accent.readableOn(colors) else colors.textSecondary, tween(250), label = "tint")
    val pop = remember { Animatable(1f) }
    val tilt = remember { Animatable(0f) }
    LaunchedEffect(selected) {
        if (selected) {
            pop.snapTo(0.7f)
            tilt.snapTo(-14f)
            launchBoth(pop, tilt)
        }
    }
    val labelAlpha by animateFloatAsState(if (selected || wide) 1f else 0f, label = "la")
    Column(
        Modifier
            .testTag("nav_${tab.name}")
            .width(width)
            .fillMaxHeight()
            .clip(PillShape)
            .springClick(pressedScale = 0.88f) {
                if (!selected) haptics.tick()
                onClick()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Crossfade(selected, label = "icon", modifier = Modifier.graphicsLayer {
            scaleX = pop.value; scaleY = pop.value; rotationZ = tilt.value
        }) { sel ->
            Icon(if (sel) tab.iconSelected else tab.icon, tab.label, tint = tint, modifier = Modifier.size(if (wide) 26.dp else 25.dp))
        }
        if (wide) {
            Spacer(Modifier.height(3.dp))
            Text(tab.label, style = AppTheme.type.labelSmall, color = tint, maxLines = 1, modifier = Modifier.graphicsLayer { alpha = labelAlpha })
        } else {
            AnimatedVisibility(selected, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                Box(Modifier.padding(top = 3.dp).size(5.dp).clip(PillShape).background(tint))
            }
        }
    }
}

private suspend fun launchBoth(pop: Animatable<Float, *>, tilt: Animatable<Float, *>) = coroutineScope {
    launch { pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium)) }
    launch { tilt.animateTo(0f, spring(dampingRatio = 0.3f, stiffness = Spring.StiffnessMediumLow)) }
}

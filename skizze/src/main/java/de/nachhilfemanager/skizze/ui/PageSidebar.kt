package de.nachhilfemanager.skizze.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nachhilfemanager.skizze.SketchViewModel

/**
 * Seitenleiste links: alle Seiten als Vorschaubilder untereinander. Antippen springt zur Seite und wählt sie aus,
 * lange drücken wählt mehrere. Vorlage und Papier gelten dann nur für die gewählten Seiten. Unten: Seite
 * hinzufügen, nach oben/unten schieben, löschen, Vorlage wählen.
 */
@Composable
fun PageSidebar(
    vm: SketchViewModel,
    onGoTo: (Int) -> Unit,
    onTemplate: (Float) -> Unit,
    onDelete: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onSendPages: (Set<Int>) -> Unit = {},
    onCopyPages: (Set<Int>) -> Unit = {},
    onSavePages: (Set<Int>) -> Unit = {},
) {
    val sel = vm.selectedPages
    val single = sel.singleOrNull()
    val gridState = rememberLazyGridState()
    Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier.width(300.dp).fillMaxHeight().testTag("seitenleiste")) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Seiten", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (sel.isEmpty()) "${vm.pageCount} insgesamt" else if (sel.size == 1) "Seite ${single!! + 1} gewählt" else "${sel.size} gewählt",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SideIcon(Icons.Rounded.Close, "Seitenleiste schließen", true, onClose)
            }
            // Zwei Seiten nebeneinander
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = gridState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(vm.pageCount) { k -> PageThumb(vm, k, k in sel, onClick = { vm.selectPage(k); onGoTo(k) }, onLongClick = { vm.selectPage(k, add = true) }) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                val target = single ?: (vm.pageCount - 1)
                SideIcon(Icons.Rounded.Add, "Seite dahinter einfügen", true) { vm.addPageAfter(target); onGoTo(target + 1) }
                SideIcon(Icons.Rounded.KeyboardArrowUp, "Seite nach oben", single != null && single > 0) { vm.movePage(single!!, -1); onGoTo(single - 1) }
                SideIcon(Icons.Rounded.KeyboardArrowDown, "Seite nach unten", single != null && single < vm.pageCount - 1) { vm.movePage(single!!, 1); onGoTo(single + 1) }
                SideIcon(Icons.Rounded.Delete, "Seite löschen", single != null && vm.pageCount > 1) { onDelete(single!!) }
            }
            // Gewählte Seiten weitergeben (ohne Auswahl: die aktuelle Seite ist gewählt, sobald man eine antippt)
            androidx.compose.animation.AnimatedVisibility(visible = sel.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PageAction(if (sel.size == 1) "Seite an Samsung Notes" else "${sel.size} Seiten an Samsung Notes", Modifier.weight(1f)) { onSendPages(sel) }
                    PageAction("Als Bild kopieren", Modifier.weight(1f)) { onCopyPages(sel) }
                }
            }
            androidx.compose.animation.AnimatedVisibility(visible = sel.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
                    PageAction(if (sel.size == 1) "Als Bild speichern" else "${sel.size} Bilder speichern", Modifier.weight(1f)) { onSavePages(sel) }
                }
            }
            var anchor = 0f
            Box(
                Modifier
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .onGloballyPositioned { anchor = it.positionInRoot().x + it.size.width / 2f }
                    .clickable { onTemplate(anchor) }
                    .padding(vertical = 10.dp)
                    .semantics { contentDescription = "Seitenvorlage" },
                contentAlignment = Alignment.Center,
            ) {
                Text("Vorlage & Papier", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun PageAction(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 9.dp).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer, textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 15.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PageThumb(vm: SketchViewModel, k: Int, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val ring by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        tween(ONE_UI_SHORT, easing = OneUiEasing), label = "seitenring",
    )
    @Suppress("UNUSED_VARIABLE") val v = vm.version // bei Änderungen neu zeichnen
    val t = vm.document.templateOf(k)
    val ratio = vm.format.width.toFloat() / vm.format.height
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(8.dp))
                .border(if (selected) 2.5.dp else 1.dp, ring, RoundedCornerShape(8.dp))
                .background(Color(vm.pageColor))
                .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
                .semantics { contentDescription = "Seite ${k + 1}" },
        ) {
            val custom = t.custom?.let { vm.templateThumbs[it] }
            if (custom != null) {
                Image(custom.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            } else {
                TemplatePreview(t.background, Color(vm.pageColor), Modifier.fillMaxSize())
            }
            vm.pageThumbs[k]?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.clip(CircleShape).background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                .padding(horizontal = 8.dp, vertical = 1.dp),
        ) {
            Text("${k + 1}", fontSize = 12.sp, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SideIcon(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.3f))
    }
}


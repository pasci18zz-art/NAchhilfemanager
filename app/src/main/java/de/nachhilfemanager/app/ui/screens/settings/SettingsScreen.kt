package de.nachhilfemanager.app.ui.screens.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Interests
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.nachhilfemanager.app.BuildConfig
import de.nachhilfemanager.app.data.backup.BackupSummary
import de.nachhilfemanager.app.data.settings.AppSettings
import de.nachhilfemanager.app.data.settings.GlassLevel
import de.nachhilfemanager.app.data.settings.ThemeMode
import de.nachhilfemanager.app.ui.LocalAppActions
import de.nachhilfemanager.app.ui.components.AccentButton
import de.nachhilfemanager.app.ui.components.BottomBarSpace
import de.nachhilfemanager.app.ui.components.ConfirmDialog
import de.nachhilfemanager.app.ui.components.GlassButton
import de.nachhilfemanager.app.ui.components.GlassCard
import de.nachhilfemanager.app.ui.components.GlassSheet
import de.nachhilfemanager.app.ui.components.IconTile
import de.nachhilfemanager.app.ui.components.PillShape
import de.nachhilfemanager.app.ui.components.ScreenHeader
import de.nachhilfemanager.app.ui.components.SegmentedControl
import de.nachhilfemanager.app.ui.components.SelectChip
import de.nachhilfemanager.app.ui.components.pagePadding
import de.nachhilfemanager.app.ui.components.springClick
import de.nachhilfemanager.app.ui.navigation.Tab
import de.nachhilfemanager.app.ui.theme.AppTheme
import de.nachhilfemanager.app.ui.util.ThumbnailMemoryCache
import de.nachhilfemanager.app.ui.util.WidthClass
import de.nachhilfemanager.app.ui.util.appContainer
import de.nachhilfemanager.app.ui.util.durationText
import de.nachhilfemanager.app.ui.util.fileSize
import de.nachhilfemanager.app.ui.util.widthClassOf
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen() {
    val container = appContainer()
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = widthClassOf(maxWidth.value)
        val pad = pagePadding(width)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = pad)) {
            ScreenHeader("Einstellungen", overline = "Version ${BuildConfig.VERSION_NAME}  ·  vollständig offline")
            Spacer(Modifier.height(16.dp))
            if (width == WidthClass.Compact) {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    AppearanceCard(settings); PenCard(settings); ManageCard(); BackupCard(); AboutCard()
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        AppearanceCard(settings); PenCard(settings); ManageCard()
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        BackupCard(); AboutCard()
                    }
                }
            }
            Spacer(Modifier.height(BottomBarSpace))
        }
    }
}

@Composable
private fun CardTitle(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, AppTheme.accent, size = 42.dp)
        Spacer(Modifier.width(14.dp))
        Text(title, style = AppTheme.type.title, color = AppTheme.colors.textPrimary)
    }
    Spacer(Modifier.height(18.dp))
}

@Composable
private fun SettingLabel(text: String, sub: String? = null) {
    Text(text, style = AppTheme.type.label, color = AppTheme.colors.textPrimary)
    if (sub != null) Text(sub, style = AppTheme.type.bodySmall, color = AppTheme.colors.textSecondary)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun AppearanceCard(s: AppSettings) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    GlassCard(Modifier.fillMaxWidth()) {
        CardTitle(Icons.Rounded.Contrast, "Darstellung")
        SettingLabel("Farbschema")
        SegmentedControl(
            ThemeMode.entries.toList(), s.themeMode, { scope.launch { container.settings.setThemeMode(it) } },
            { when (it) { ThemeMode.SYSTEM -> "System"; ThemeMode.LIGHT -> "Hell"; ThemeMode.DARK -> "Dunkel" } },
            Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        SettingLabel("Glas-Effekte", "Reduziert verzichtet auf Unschärfe bei Karten – spart Akku.")
        SegmentedControl(
            GlassLevel.entries.toList(), s.glassLevel, { scope.launch { container.settings.setGlassLevel(it) } },
            { if (it == GlassLevel.FULL) "Liquid Glass" else "Reduziert" },
            Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        ToggleRow(Icons.Rounded.Vibration, "Haptisches Feedback", "Dezente Vibration bei Interaktionen", s.hapticsEnabled) {
            scope.launch { container.settings.setHaptics(it) }
        }
    }
}

@Composable
private fun PenCard(s: AppSettings) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    GlassCard(Modifier.fillMaxWidth()) {
        CardTitle(Icons.Rounded.Draw, "S Pen & Termine")
        ToggleRow(Icons.Rounded.Draw, "Nur mit dem S Pen zeichnen", "Finger scrollen und zoomen im PDF – wie in Samsung Notes", s.stylusOnlyDrawing) {
            scope.launch { container.settings.setStylusOnly(it) }
        }
        Spacer(Modifier.height(16.dp))
        SettingLabel("Standarddauer neuer Termine")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(45, 60, 90, 120).forEach { d ->
                SelectChip(durationText(d), s.defaultDurationMinutes == d, { scope.launch { container.settings.setDefaultDuration(d) } })
            }
        }
    }
}

@Composable
private fun ManageCard() {
    val actions = LocalAppActions.current
    GlassCard(Modifier.fillMaxWidth()) {
        CardTitle(Icons.Rounded.Groups, "Verwaltung")
        NavRow(Icons.Rounded.Groups, "Kurse & Schüler", "Kurse anlegen, bearbeiten, Schüler verwalten") { actions.openManageCourses() }
        NavRow(Icons.Rounded.Interests, "Fächer", "Farben und Symbole anpassen") { actions.goToTab(Tab.Subjects) }
        NavRow(Icons.Rounded.Storage, "PDF-Speicher", "Speicherbelegung, ungenutzte Dateien") { actions.openStorage() }
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    val colors = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).springClick(pressedScale = 0.98f, onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.textSecondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.label, color = colors.textPrimary)
            Text(sub, style = AppTheme.type.bodySmall, color = colors.textSecondary)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.textTertiary)
    }
}

@Composable
private fun ToggleRow(icon: ImageVector, title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).springClick(pressedScale = 0.98f) { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.textSecondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.label, color = colors.textPrimary)
            Text(sub, style = AppTheme.type.bodySmall, color = colors.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        GlassSwitch(checked)
    }
}

@Composable
fun GlassSwitch(checked: Boolean) {
    val colors = AppTheme.colors
    val bg by animateColorAsState(if (checked) AppTheme.accent else colors.chipFill, label = "sw")
    val x by animateDpAsState(if (checked) 24.dp else 2.dp, spring(0.55f, Spring.StiffnessMedium), label = "swx")
    Box(Modifier.size(width = 54.dp, height = 32.dp).clip(PillShape).background(bg)) {
        Box(Modifier.offset(x = x, y = 2.dp).size(28.dp).clip(CircleShape).background(Color.White))
    }
}

// ---------------------------------------------------------------------------------------------
// Datensicherung
// ---------------------------------------------------------------------------------------------

@Composable
private fun BackupCard() {
    val container = appContainer()
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    var busy by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<Pair<Uri, BackupSummary>?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            busy = "Sicherung wird erstellt …"
            container.appScope.launch {
                val r = runCatching { container.backup.export(uri) }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    busy = null
                    r.onSuccess { actions.toast("Backup gespeichert: ${it.courses} Kurse, ${it.lessons} Termine, ${it.documents} PDFs") }
                        .onFailure { actions.toast("Backup fehlgeschlagen: ${it.message}", true) }
                }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = "Sicherung wird geprüft …"
            container.appScope.launch {
                val r = runCatching { container.backup.inspect(uri) }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    busy = null
                    r.onSuccess { pendingRestore = uri to it }.onFailure { actions.toast(it.message ?: "Ungültige Sicherungsdatei", true) }
                }
            }
        }
    }

    GlassCard(Modifier.fillMaxWidth()) {
        CardTitle(Icons.Rounded.Backup, "Datensicherung")
        Text(
            "Da alle Daten nur auf diesem Gerät liegen, solltest du regelmäßig eine Sicherung erstellen – z. B. auf einem USB-Stick, einer SD-Karte oder einem Computer. Die Sicherung enthält Kurse, Schüler, Fächer, Termine, Dokumentation, alle PDFs, Notizen und Einstellungen.",
            style = AppTheme.type.body, color = colors.textSecondary,
        )
        Spacer(Modifier.height(18.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AccentButton("Backup erstellen", {
                val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.GERMANY).format(Date())
                exportLauncher.launch("Nachhilfemanager-Backup_$stamp.zip")
            }, icon = Icons.Rounded.Backup)
            GlassButton("Backup importieren", { importLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }, icon = Icons.Rounded.Restore)
        }
        AnimatedVisibility(busy != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), color = AppTheme.accent, strokeWidth = 2.5.dp)
                Spacer(Modifier.width(12.dp))
                Text(busy ?: "", style = AppTheme.type.body, color = colors.textSecondary)
            }
        }
    }

    pendingRestore?.let { (uri, summary) ->
        val date = if (summary.createdAt > 0) SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.GERMANY).format(Date(summary.createdAt)) else "unbekannt"
        ConfirmDialog(
            title = "Alle Daten ersetzen?",
            message = "Sicherung vom $date mit ${summary.courses} Kursen, ${summary.lessons} Terminen und ${summary.documents} PDFs.\n\nAchtung: Alle aktuellen Daten in der App werden dabei überschrieben. Erstelle vorher ggf. ein Backup des aktuellen Stands.",
            confirmText = "Wiederherstellen",
            danger = true,
            icon = Icons.Rounded.Restore,
            onConfirm = {
                pendingRestore = null
                busy = "Daten werden wiederhergestellt …"
                container.appScope.launch {
                    val r = runCatching { container.backup.restore(uri) }
                    ThumbnailMemoryCache.clear()
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        busy = null
                        r.onSuccess {
                            actions.toast("Wiederhergestellt: ${it.courses} Kurse, ${it.lessons} Termine, ${it.documents} PDFs" + if (it.missingFiles > 0) " (${it.missingFiles} Dateien fehlten)" else "")
                        }.onFailure { actions.toast("Wiederherstellung fehlgeschlagen: ${it.message}", true) }
                    }
                }
            },
            onDismiss = { pendingRestore = null },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Über die App
// ---------------------------------------------------------------------------------------------

@Composable
private fun AboutCard() {
    val colors = AppTheme.colors
    var licenses by remember { mutableStateOf(false) }
    GlassCard(Modifier.fillMaxWidth()) {
        CardTitle(Icons.Rounded.Info, "Über die App")
        Text("Nachhilfemanager ${BuildConfig.VERSION_NAME}", style = AppTheme.type.titleSmall, color = colors.textPrimary)
        Text("Dein persönliches digitales Kursheft für Nachhilfe und Förderkurse.", style = AppTheme.type.body, color = colors.textSecondary)
        Spacer(Modifier.height(16.dp))
        PrivacyRow(Icons.Rounded.CloudOff, "Keine Internet-Berechtigung – die App kann technisch keine Daten senden.")
        PrivacyRow(Icons.Rounded.Lock, "Keine Konten, keine Cloud, keine Werbung, kein Tracking.")
        PrivacyRow(Icons.Rounded.Storage, "Alle Daten bleiben im geschützten App-Speicher dieses Geräts.")
        Spacer(Modifier.height(12.dp))
        GlassButton("Open-Source-Lizenzen", { licenses = true }, compact = true)
    }
    if (licenses) {
        GlassSheet(onDismiss = { licenses = false }, title = "Lizenzen", maxWidth = 640.dp) {
            LicenseItem("Plus Jakarta Sans", "SIL Open Font License 1.1 – Tokotype")
            LicenseItem("AndroidX / Jetpack Compose / Room / DataStore", "Apache License 2.0 – The Android Open Source Project")
            LicenseItem("Kotlin, kotlinx.coroutines, kotlinx.serialization", "Apache License 2.0 – JetBrains")
            LicenseItem("Haze (Glas-Unschärfe)", "Apache License 2.0 – Chris Banes")
            LicenseItem("PdfBox-Android (PDF-Export)", "Apache License 2.0 – Tom Roush / Apache Software Foundation")
            LicenseItem("Material Symbols", "Apache License 2.0 – Google")
            Spacer(Modifier.height(10.dp))
            Text("PDF-Darstellung über den Android-eigenen PdfRenderer (PDFium).", style = AppTheme.type.bodySmall, color = colors.textTertiary)
        }
    }
}

@Composable
private fun ColumnScope.LicenseItem(name: String, license: String) {
    Text(name, style = AppTheme.type.label, color = AppTheme.colors.textPrimary)
    Text(license, style = AppTheme.type.bodySmall, color = AppTheme.colors.textSecondary, modifier = Modifier.padding(bottom = 12.dp))
}

@Composable
private fun PrivacyRow(icon: ImageVector, text: String) {
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = AppTheme.colors.success, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = AppTheme.type.bodySmall, color = AppTheme.colors.textSecondary)
    }
}

// ---------------------------------------------------------------------------------------------
// PDF-Speicherverwaltung
// ---------------------------------------------------------------------------------------------

@Composable
fun StorageScreen() {
    val container = appContainer()
    val actions = LocalAppActions.current
    val colors = AppTheme.colors
    val scope = rememberCoroutineScope()
    val docs by container.documents.documents.collectAsStateWithLifecycle(initialValue = emptyList())
    var confirmUnused by remember { mutableStateOf(false) }
    var deleteOne by remember { mutableStateOf<de.nachhilfemanager.app.data.db.DocumentEntity?>(null) }
    val unused = docs.filter { it.courses.isEmpty() && it.lessons.isEmpty() }
    val total = docs.sumOf { it.document.sizeBytes }
    val inkBytes = container.annotations.totalSize()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pad = pagePadding(widthClassOf(maxWidth.value))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = pad)) {
            ScreenHeader("PDF-Speicher", showBack = true, overline = "Lokaler App-Speicher")
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatBox("PDFs", docs.size.toString(), Modifier.weight(1f))
                StatBox("Belegt", fileSize(total), Modifier.weight(1f))
                StatBox("Notizen", fileSize(inkBytes), Modifier.weight(1f))
            }
            Spacer(Modifier.height(18.dp))
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Ungenutzte PDFs", style = AppTheme.type.title, color = colors.textPrimary)
                Text("Dateien, die keinem Kurs und keinem Termin zugeordnet sind.", style = AppTheme.type.bodySmall, color = colors.textSecondary)
                Spacer(Modifier.height(12.dp))
                if (unused.isEmpty()) {
                    Text("Keine – alles ist zugeordnet. 🎉", style = AppTheme.type.body, color = colors.textSecondary)
                } else {
                    unused.forEach { d -> DocRow(d.document.displayName, d.document.sizeBytes) { deleteOne = d.document } }
                    Spacer(Modifier.height(10.dp))
                    GlassButton("Alle ${unused.size} ungenutzten löschen", { confirmUnused = true }, contentColor = colors.danger, compact = true)
                }
            }
            Spacer(Modifier.height(18.dp))
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Alle Dateien nach Größe", style = AppTheme.type.title, color = colors.textPrimary)
                Spacer(Modifier.height(12.dp))
                docs.sortedByDescending { it.document.sizeBytes }.forEach { d -> DocRow(d.document.displayName, d.document.sizeBytes) { deleteOne = d.document } }
                Spacer(Modifier.height(10.dp))
                GlassButton("Vorschaubilder neu erzeugen", {
                    container.pdfFiles.clearAllThumbs(); ThumbnailMemoryCache.clear(); actions.toast("Vorschau-Cache geleert")
                }, compact = true)
            }
            Spacer(Modifier.height(BottomBarSpace))
        }
    }
    if (confirmUnused) {
        ConfirmDialog(
            title = "${unused.size} PDFs löschen?",
            message = "Die ungenutzten Dateien und ihre Notizen werden endgültig entfernt.",
            confirmText = "Löschen", danger = true,
            onConfirm = {
                confirmUnused = false
                val list = unused.map { it.document }
                scope.launch { list.forEach { container.documents.deletePermanently(it) }; actions.toast("${list.size} PDFs gelöscht") }
            },
            onDismiss = { confirmUnused = false },
        )
    }
    deleteOne?.let { d ->
        ConfirmDialog(
            title = "PDF löschen?",
            message = "\"${d.displayName}\" wird überall entfernt – inklusive Notizen.",
            confirmText = "Löschen", danger = true,
            onConfirm = { deleteOne = null; scope.launch { container.documents.deletePermanently(d) } },
            onDismiss = { deleteOne = null },
        )
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier) {
    GlassCard(modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
        Text(value, style = AppTheme.type.headline, color = AppTheme.colors.textPrimary, maxLines = 1)
        Text(label, style = AppTheme.type.labelSmall, color = AppTheme.colors.textSecondary)
    }
}

@Composable
private fun DocRow(name: String, size: Long, onDelete: () -> Unit) {
    val colors = AppTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = AppTheme.type.body, color = colors.textPrimary, maxLines = 1, modifier = Modifier.weight(1f))
        Text(fileSize(size), style = AppTheme.type.labelSmall, color = colors.textTertiary, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 70.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(38.dp).clip(CircleShape).springClick(onClick = onDelete), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.DeleteOutline, "Löschen", tint = colors.danger, modifier = Modifier.size(20.dp))
        }
    }
}

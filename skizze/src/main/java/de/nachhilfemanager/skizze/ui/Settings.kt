package de.nachhilfemanager.skizze.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nachhilfemanager.skizze.SketchViewModel
import de.nachhilfemanager.skizze.model.PageStyle

/**
 * Einstellungen im One-UI-Stil: großer Titel, Gruppen als abgerundete Karten, Schalter rechts.
 * Aufbau wie die Einstellungen von Samsung Notes (Stift, Seiten, Werkzeugleiste), ergänzt um die eigenen Funktionen.
 */
@Composable
fun SettingsScreen(vm: SketchViewModel, version: String, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val c = vm.config
    Surface(Modifier.fillMaxSize().testTag("einstellungen"), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClose)
                            .semantics { contentDescription = "Zurück" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                }
                // Großer Titel wie in One UI
                Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                    Text("Einstellungen", fontSize = 34.sp, fontWeight = FontWeight.Normal, color = MaterialTheme.colorScheme.onBackground)
                }

                Group("Stift und Schreiben") {
                    SettingSwitch("Schnelles Schreiben", "Der Strich erscheint ohne Verzögerung direkt unter der Stiftspitze. Bei Flackern ausschalten.", c.fastInk, vm::setFastInk)
                    SettingSwitch(
                        "Stift-Pop-up mit der Stifttaste",
                        "S Pen über der Seite halten und die Taste kurz drücken: Werkzeuge, Stifte, Farben und Stärken an der Stiftspitze. " +
                            "Öffnet sich stattdessen Air Command, in den Galaxy-Einstellungen unter S Pen → Air Command „Mit Stifttaste öffnen“ ausschalten.",
                        c.penPopup, vm::setPenPopup,
                    )
                    SettingSwitch("Stiftvorschau", "Schwebt der S Pen über der Seite, zeigt ein Punkt Farbe und Größe", c.hoverPreview, vm::setHoverPreview)
                    SettingSwitch("Mit Finger zeichnen", "Sonst zeichnet nur der S Pen, Finger verschieben und zoomen", !c.stylusOnly, onChange = { vm.changeStylusOnly(!it) })
                    SettingSwitch("Formen automatisch korrigieren", "Kreise, Rechtecke und Pfeile werden beim Loslassen sauber", c.autoShape, vm::setAutoShape)
                    SettingSwitch("Gerade Textmarker-Linien", "Jeder Textmarker-Strich wird gerade", c.highlighterStraight, vm::setHighlighterStraight, last = true)
                }

                Group("Seiten") {
                    SettingChoice("Seitenstil", PageStyle.entries.map { it.label }, vm.pageStyle.ordinal) { vm.changePageStyle(PageStyle.entries[it]) }
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                        Text("Papierfarbe", fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(8.dp))
                        Row { SketchViewModel.PAPER_COLORS.forEach { pc -> Swatch(Color(pc), pc == vm.pageColor, size = 28.dp) { vm.selectPageColor(pc) } } }
                    }
                }

                Group("Werkzeugleiste") {
                    SettingChoice("Position", listOf("Oben", "Unten"), if (vm.toolbarBottom) 1 else 0) { vm.changeToolbarBottom(it == 1) }
                }

                Group("Samsung Notes") {
                    SettingSwitch(
                        "Seitenvorlage mitnehmen",
                        "Kariert, liniert usw. kommen als dünne helle Hilfslinien (je Richtung ein Strich) nach Samsung Notes. Punktraster entfallen.",
                        vm.exportTemplate, vm::changeExportTemplate,
                    )
                    SettingSwitch("Hinweis nach dem Öffnen", "Erklärt, wie die Notiz in Samsung Notes weiterbearbeitet wird", vm.showNotesHint, vm::changeShowNotesHint)
                    SettingSwitch(
                        "Formen als Samsung-Formen (Test)",
                        "Markiert Formen so wie Samsung Notes seine automatisch korrigierten Formen. Nicht geprüft.",
                        vm.markShapes, vm::changeMarkShapes, last = true,
                    )
                }

                Group("Über Skizzenblock") {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppLogo(48.dp)
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("Skizzenblock", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text("Version $version", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        "Eigenständige App, aufgebaut wie Samsung Notes und für die Übergabe dorthin gemacht. Sie stammt nicht " +
                            "von Samsung. Samsung und Samsung Notes sind Marken der Samsung Electronics Co., Ltd.\n\n" +
                            "Enthält: drawconvert (MIT), Schrift „EMS Readability“ (SIL OFL), AndroidX.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Text(
        title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp),
    )
    Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column { content() }
    }
}

@Composable
private fun SettingSwitch(title: String, summary: String?, checked: Boolean, onChange: (Boolean) -> Unit, last: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Switch) { onChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .semantics { contentDescription = title },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
            if (summary != null) Text(summary, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
        )
    }
    if (!last) HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

@Composable
private fun SettingChoice(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
        Box(Modifier.background(Color.Transparent)) { Segmented(options, selected, onSelect) }
    }
}

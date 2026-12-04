package de.nachhilfemanager.skizze

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.content.IntentCompat
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import de.nachhilfemanager.skizze.export.NotesExport
import de.nachhilfemanager.skizze.model.StrokeFont
import de.nachhilfemanager.skizze.ui.ExportDialog
import de.nachhilfemanager.skizze.ui.SketchActions
import de.nachhilfemanager.skizze.ui.SketchScreen
import de.nachhilfemanager.skizze.ui.SkizzeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val vm: SketchViewModel by viewModels()

    /** Datei aus „Öffnen mit“ bzw. „Teilen“ als neue Notiz übernehmen (auch wenn die App schon läuft). */
    private fun takeImport(intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_VIEW && action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return
        val uri = when (action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.firstOrNull()
        } ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        intent.action = null // nach Drehen/Neuaufbau nicht erneut importieren
        if (uri == null) {
            vm.importNotice = SketchViewModel.ImportNotice(false, "Es ist keine Datei angekommen. Bitte in Samsung Notes „Teilen“ → „Samsung Notes-Datei“ wählen.")
            return
        }
        vm.requestImport(uri)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeImport(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Einstrichige Schrift für Text-Elemente (klein, wird einmal geladen)
        runCatching { assets.open("fonts/ems_readability.txt").use { StrokeFont.load(it) } }
        if (savedInstanceState == null) takeImport(intent)
        val downloadsPath = Environment.DIRECTORY_DOWNLOADS + "/" + NotesExport.DOWNLOAD_FOLDER
        setContent {
            SkizzeTheme {
                val snackbar = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                var busy by remember { mutableStateOf(false) }
                var dialog by remember { mutableStateOf(ExportDialog.NONE) }

                fun runExport(pages: Set<Int>? = null, after: (NotesExport.Exported) -> Unit) {
                    if (busy) return
                    if (if (pages == null) vm.empty else vm.pagesEmpty(pages)) {
                        if (pages != null) scope.launch { snackbar.showSnackbar("Auf den gewählten Seiten ist noch nichts") }
                        return
                    }
                    busy = true
                    scope.launch {
                        val result = runCatching { vm.export(pages) }
                        busy = false
                        result.onSuccess(after).onFailure {
                            snackbar.showSnackbar("Export fehlgeschlagen: ${it.message ?: it.javaClass.simpleName}")
                        }
                    }
                }

                val actions = remember {
                    object : SketchActions {
                        fun sendToNotes(exported: NotesExport.Exported) {
                            val opened = NotesExport.openInSamsungNotes(this@MainActivity, exported)
                            dialog = when {
                                !opened -> ExportDialog.NOTES_FALLBACK
                                vm.showNotesHint -> ExportDialog.NOTES_HINT
                                else -> ExportDialog.NONE
                            }
                        }

                        override fun openInNotes() = runExport { sendToNotes(it) }

                        override fun openPagesInNotes(pages: Set<Int>) = runExport(pages) { sendToNotes(it) }

                        override fun savePagesImages(pages: Set<Int>?) {
                            if (if (pages == null) vm.empty else vm.pagesEmpty(pages)) {
                                scope.launch { snackbar.showSnackbar("Da ist noch nichts zum Speichern") }
                                return
                            }
                            scope.launch {
                                val n = runCatching { vm.savePagesAsImages(pages) }.getOrDefault(0)
                                snackbar.showSnackbar(
                                    when (n) {
                                        0 -> "Speichern nicht möglich"
                                        1 -> "1 Bild gespeichert – Galerie › Bilder › Skizzenblock"
                                        else -> "$n Bilder gespeichert – Galerie › Bilder › Skizzenblock"
                                    },
                                )
                            }
                        }

                        override fun copyPagesImage(pages: Set<Int>) {
                            if (vm.pagesEmpty(pages)) {
                                scope.launch { snackbar.showSnackbar("Auf den gewählten Seiten ist noch nichts") }
                                return
                            }
                            val copy = vm.pagesCopy(pages)
                            scope.launch {
                                val ok = withContext(Dispatchers.Default) {
                                    runCatching { NotesExport.copyAsImage(this@MainActivity, copy) }.getOrDefault(false)
                                }
                                snackbar.showSnackbar(
                                    if (ok) "Seiten als Bild kopiert – in Samsung Notes lange tippen und „Einfügen“ wählen"
                                    else "Kopieren nicht möglich",
                                )
                            }
                        }

                        override fun share() = runExport { exported ->
                            runCatching { NotesExport.share(this@MainActivity, exported) }
                                .onFailure { scope.launch { snackbar.showSnackbar("Teilen nicht möglich") } }
                        }

                        override fun copyImage() {
                            if (vm.empty) return
                            val copy = vm.exportCopy()
                            scope.launch {
                                val ok = withContext(Dispatchers.Default) {
                                    runCatching { NotesExport.copyAsImage(this@MainActivity, copy) }.getOrDefault(false)
                                }
                                snackbar.showSnackbar(
                                    if (ok) "Als Bild kopiert – in Samsung Notes lange tippen und „Einfügen“ wählen"
                                    else "Kopieren nicht möglich",
                                )
                            }
                        }
                    }
                }

                SketchScreen(
                    vm = vm,
                    actions = actions,
                    busy = busy,
                    exportDialog = dialog,
                    downloadsPath = downloadsPath,
                    onDismissDialog = { dialog = ExportDialog.NONE },
                    snackbar = snackbar,
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Sofort sichern, wenn die App in den Hintergrund geht oder das Tablet gesperrt wird
        lifecycleScope.launch { vm.saveNow() }
    }
}

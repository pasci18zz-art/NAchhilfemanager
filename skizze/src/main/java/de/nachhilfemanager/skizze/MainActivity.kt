package de.nachhilfemanager.skizze

import android.os.Bundle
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

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Einstrichige Schrift für Text-Elemente (klein, wird einmal geladen)
        runCatching { assets.open("fonts/ems_readability.txt").use { StrokeFont.load(it) } }
        val downloadsPath = Environment.DIRECTORY_DOWNLOADS + "/" + NotesExport.DOWNLOAD_FOLDER
        setContent {
            SkizzeTheme {
                val snackbar = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                var busy by remember { mutableStateOf(false) }
                var dialog by remember { mutableStateOf(ExportDialog.NONE) }

                fun runExport(after: (NotesExport.Exported) -> Unit) {
                    if (busy || vm.empty) return
                    busy = true
                    scope.launch {
                        val result = runCatching { vm.export() }
                        busy = false
                        result.onSuccess(after).onFailure {
                            snackbar.showSnackbar("Export fehlgeschlagen: ${it.message ?: it.javaClass.simpleName}")
                        }
                    }
                }

                val actions = remember {
                    object : SketchActions {
                        override fun openInNotes() = runExport { exported ->
                            val opened = NotesExport.openInSamsungNotes(this@MainActivity, exported)
                            dialog = when {
                                !opened -> ExportDialog.NOTES_FALLBACK
                                vm.showNotesHint -> ExportDialog.NOTES_HINT
                                else -> ExportDialog.NONE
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

package de.nachhilfemanager.app

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import de.nachhilfemanager.app.di.AppContainer
import kotlinx.coroutines.launch

class NachhilfeApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        PDFBoxResourceLoader.init(applicationContext)
        container.appScope.launch {
            // Beim ersten Start sinnvolle Beispielfächer anlegen (frei änder- und löschbar).
            val s = container.settings.current()
            if (!s.seededDefaults) {
                container.subjects.seedDefaultsIfEmpty()
                container.settings.setSeeded(true)
            }
            container.pdfFiles.cleanupIncoming()
        }
    }
}

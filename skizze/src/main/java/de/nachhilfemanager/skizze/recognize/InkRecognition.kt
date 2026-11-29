package de.nachhilfemanager.skizze.recognize

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import de.nachhilfemanager.skizze.model.HandwritingCleanup
import de.nachhilfemanager.skizze.model.InkItem
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Echte Handschrifterkennung (Deutsch) mit Google ML Kit Digital Ink Recognition. Das Sprachmodell (ca. 20 MB) wird
 * beim ersten Mal heruntergeladen und danach offline genutzt. Jede Zeile wird einzeln erkannt.
 */
object InkRecognition {

    private val model: DigitalInkRecognitionModel by lazy {
        val id = DigitalInkRecognitionModelIdentifier.fromLanguageTag("de-DE")
            ?: DigitalInkRecognitionModelIdentifier.fromLanguageTag("de")
            ?: error("Deutsches Erkennungsmodell nicht verfügbar")
        DigitalInkRecognitionModel.builder(id).build()
    }

    private var recognizer: DigitalInkRecognizer? = null

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }

    suspend fun isModelReady(): Boolean = RemoteModelManager.getInstance().isModelDownloaded(model).await()

    /** Lädt das Modell (nur beim ersten Mal nötig, braucht Internet). */
    suspend fun ensureModel() {
        if (!isModelReady()) RemoteModelManager.getInstance().download(model, DownloadConditions.Builder().build()).await()
    }

    /** Erkennt den Text der Striche; mehrere Zeilen werden mit Zeilenumbruch getrennt. */
    suspend fun recognize(items: List<InkItem>): String {
        ensureModel()
        val rec = recognizer ?: DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build()).also { recognizer = it }
        val out = ArrayList<String>()
        for (line in HandwritingCleanup.lines(items)) {
            val ink = Ink.builder()
            var t = 0L
            for (item in line.items) {
                val stroke = Ink.Stroke.builder()
                for (i in 0 until item.pointCount) {
                    stroke.addPoint(Ink.Point.create(item.x(i), item.y(i), t))
                    t += 8
                }
                ink.addStroke(stroke.build())
                t += 120
            }
            val ctx = RecognitionContext.builder()
                .setPreContext(out.lastOrNull()?.takeLast(20) ?: "")
                .setWritingArea(WritingArea(line.right - line.left + 20f, line.bottom - line.top + 20f))
                .build()
            val result = rec.recognize(ink.build(), ctx).await()
            result.candidates.firstOrNull()?.text?.let { if (it.isNotBlank()) out += it }
        }
        return out.joinToString("\n")
    }
}

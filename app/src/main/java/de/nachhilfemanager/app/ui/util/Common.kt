package de.nachhilfemanager.app.ui.util

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.nachhilfemanager.app.NachhilfeApp
import de.nachhilfemanager.app.data.db.DocumentEntity
import de.nachhilfemanager.app.di.AppContainer
import de.nachhilfemanager.app.ui.theme.AppTheme

val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("Kein AppContainer") }

@Composable
fun appContainer(): AppContainer {
    val ctx = LocalContext.current.applicationContext
    return (ctx as? NachhilfeApp)?.container ?: LocalAppContainer.current
}

/** ViewModel mit Zugriff auf den AppContainer erzeugen. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM {
    val container = appContainer()
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
}

/** Speicher-Cache für Vorschaubilder, damit Listen beim Scrollen nicht flackern. */
object ThumbnailMemoryCache {
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bmp: Bitmap) { cache.put(key, bmp) }
    fun clear() = cache.evictAll()
}

@Composable
fun PdfThumbnail(
    doc: DocumentEntity,
    modifier: Modifier = Modifier,
    widthPx: Int = 360,
    page: Int = 0,
) {
    val container = appContainer()
    val key = "${doc.fileName}#$page#$widthPx"
    val bitmap by produceState(ThumbnailMemoryCache.get(key), key) {
        if (value == null) {
            value = container.pdfFiles.thumbnail(doc.fileName, widthPx, page)?.also { ThumbnailMemoryCache.put(key, it) }
        }
    }
    val colors = AppTheme.colors
    Box(modifier.background(if (colors.isDark) Color(0xFFE9EAEE) else Color.White), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) {
            Image(b.asImageBitmap(), doc.displayName, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.PictureAsPdf, null, tint = Color(0xFFE5484D).copy(alpha = 0.6f), modifier = Modifier.size(32.dp))
        }
    }
}

/** Breitenklassen für responsive Layouts (Tablet/Smartphone). */
enum class WidthClass { Compact, Medium, Expanded }

fun widthClassOf(widthDp: Float): WidthClass = when {
    widthDp < 600f -> WidthClass.Compact
    widthDp < 900f -> WidthClass.Medium
    else -> WidthClass.Expanded
}

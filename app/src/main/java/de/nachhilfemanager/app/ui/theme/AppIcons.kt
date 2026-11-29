package de.nachhilfemanager.app.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.EmojiObjects
import androidx.compose.material.icons.rounded.Euro
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Museum
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.SquareFoot
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Eigenes Atom-Symbol (in Material Icons nicht enthalten). */
val AtomIcon: ImageVector by lazy {
    ImageVector.Builder("Atom", 24.dp, 24.dp, 24f, 24f).apply {
        val orbit = "M2.5,12a9.5,3.6 0 1,0 19,0a9.5,3.6 0 1,0 -19,0"
        for (angle in listOf(0f, 60f, 120f)) {
            group(rotate = angle, pivotX = 12f, pivotY = 12f) {
                addPath(
                    pathData = addPathNodes(orbit),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                )
            }
        }
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 9.8f)
            arcTo(2.2f, 2.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 12f, y1 = 14.2f)
            arcTo(2.2f, 2.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 12f, y1 = 9.8f)
            close()
        }
    }.build()
}

data class IconOption(val key: String, val label: String, val vector: ImageVector)

object AppIcons {
    val subjectIcons: List<IconOption> by lazy {
        listOf(
            IconOption("calculate", "Rechnen", Icons.Rounded.Calculate),
            IconOption("functions", "Funktionen", Icons.Rounded.Functions),
            IconOption("square_foot", "Geometrie", Icons.Rounded.SquareFoot),
            IconOption("menu_book", "Buch", Icons.AutoMirrored.Rounded.MenuBook),
            IconOption("edit_note", "Schreiben", Icons.Rounded.EditNote),
            IconOption("spellcheck", "Rechtschreibung", Icons.Rounded.Spellcheck),
            IconOption("translate", "Sprache", Icons.Rounded.Translate),
            IconOption("language", "Welt", Icons.Rounded.Language),
            IconOption("record_voice", "Sprechen", Icons.Rounded.RecordVoiceOver),
            IconOption("atom", "Atom", AtomIcon),
            IconOption("science", "Reagenzglas", Icons.Rounded.Science),
            IconOption("biotech", "Mikroskop", Icons.Rounded.Biotech),
            IconOption("eco", "Natur", Icons.Rounded.Eco),
            IconOption("florist", "Pflanze", Icons.Rounded.LocalFlorist),
            IconOption("pets", "Tiere", Icons.Rounded.Pets),
            IconOption("water", "Wasser", Icons.Rounded.WaterDrop),
            IconOption("bolt", "Energie", Icons.Rounded.Bolt),
            IconOption("rocket", "Rakete", Icons.Rounded.RocketLaunch),
            IconOption("history_edu", "Geschichte", Icons.Rounded.HistoryEdu),
            IconOption("museum", "Museum", Icons.Rounded.Museum),
            IconOption("public", "Erdkunde", Icons.Rounded.Public),
            IconOption("explore", "Kompass", Icons.Rounded.Explore),
            IconOption("gavel", "Recht", Icons.Rounded.Gavel),
            IconOption("bank", "Politik", Icons.Rounded.AccountBalance),
            IconOption("euro", "Wirtschaft", Icons.Rounded.Euro),
            IconOption("trending", "Statistik", Icons.AutoMirrored.Rounded.TrendingUp),
            IconOption("computer", "Computer", Icons.Rounded.Computer),
            IconOption("code", "Code", Icons.Rounded.Code),
            IconOption("terminal", "Terminal", Icons.Rounded.Terminal),
            IconOption("architecture", "Technik", Icons.Rounded.Architecture),
            IconOption("palette", "Kunst", Icons.Rounded.Palette),
            IconOption("brush", "Pinsel", Icons.Rounded.Brush),
            IconOption("music", "Musik", Icons.Rounded.MusicNote),
            IconOption("headphones", "Hören", Icons.Rounded.Headphones),
            IconOption("sports", "Sport", Icons.Rounded.SportsSoccer),
            IconOption("psychology", "Psychologie", Icons.Rounded.Psychology),
            IconOption("self_improvement", "Ethik", Icons.Rounded.SelfImprovement),
            IconOption("lightbulb", "Idee", Icons.Rounded.Lightbulb),
        )
    }

    val courseIcons: List<IconOption> by lazy {
        listOf(
            IconOption("school", "Schule", Icons.Rounded.School),
            IconOption("auto_stories", "Lernheft", Icons.Rounded.AutoStories),
            IconOption("lightbulb", "Idee", Icons.Rounded.Lightbulb),
            IconOption("rocket", "Rakete", Icons.Rounded.RocketLaunch),
            IconOption("star", "Stern", Icons.Rounded.Star),
            IconOption("groups", "Gruppe", Icons.Rounded.Groups),
            IconOption("person", "Einzel", Icons.Rounded.Person),
            IconOption("extension", "Puzzle", Icons.Rounded.Extension),
            IconOption("emoji_objects", "Glühbirne", Icons.Rounded.EmojiObjects),
            IconOption("premium", "Auszeichnung", Icons.Rounded.WorkspacePremium),
            IconOption("trophy", "Pokal", Icons.Rounded.EmojiEvents),
            IconOption("diamond", "Diamant", Icons.Rounded.Diamond),
            IconOption("favorite", "Herz", Icons.Rounded.Favorite),
            IconOption("spa", "Blüte", Icons.Rounded.Spa),
            IconOption("sparkle", "Funkeln", Icons.Rounded.AutoAwesome),
            IconOption("celebration", "Feier", Icons.Rounded.Celebration),
            IconOption("psychology", "Kopf", Icons.Rounded.Psychology),
            IconOption("calculate", "Rechnen", Icons.Rounded.Calculate),
            IconOption("menu_book", "Buch", Icons.AutoMirrored.Rounded.MenuBook),
            IconOption("atom", "Atom", AtomIcon),
            IconOption("science", "Labor", Icons.Rounded.Science),
            IconOption("translate", "Sprache", Icons.Rounded.Translate),
            IconOption("palette", "Kunst", Icons.Rounded.Palette),
            IconOption("music", "Musik", Icons.Rounded.MusicNote),
        )
    }

    private val all: Map<String, ImageVector> by lazy {
        (subjectIcons + courseIcons).associate { it.key to it.vector }
    }

    fun forKey(key: String?): ImageVector = all[key] ?: Icons.Rounded.School
}

/** Kuratierte Farbpalette für Kurse und Fächer – harmonisch zur Glas-Optik. */
object AppPalette {
    val colors: List<Color> = listOf(
        Color(0xFF3D7BF0), Color(0xFF4BA3F5), Color(0xFF22A6D6), Color(0xFF1EA5A5),
        Color(0xFF1FA67A), Color(0xFF3FB66B), Color(0xFF8DBE3A), Color(0xFFE2B52B),
        Color(0xFFF28C28), Color(0xFFF2765A), Color(0xFFE5484D), Color(0xFFF0567A),
        Color(0xFFE85A9C), Color(0xFFB455E0), Color(0xFF8E5CF0), Color(0xFF5B5FE8),
        Color(0xFFB07A3B), Color(0xFF64748B),
    )
}

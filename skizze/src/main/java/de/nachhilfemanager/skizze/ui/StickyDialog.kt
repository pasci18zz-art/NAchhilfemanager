package de.nachhilfemanager.skizze.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.nachhilfemanager.skizze.model.StickyItem

/** Notizzettel beschriften und Farbe wählen. Handschrift schreibst du direkt mit dem Stift auf den Zettel. */
@Composable
fun StickyDialog(initialText: String, initialColor: Int, onSave: (String, Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initialText) }
    var color by remember { mutableIntStateOf(initialColor) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Notizzettel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(400) },
                    placeholder = { Text("Text (oder später mit dem Stift auf den Zettel schreiben)") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).testTag("zettelText"),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color(color), unfocusedContainerColor = Color(color)),
                )
                Row { StickyItem.COLORS.forEach { c -> Swatch(Color(c), c == color, size = 30.dp) { color = c } } }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim(), color); onDismiss() }) { Text("Fertig") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

package de.nachhilfemanager.app.ui.screens.importer

import androidx.compose.runtime.Composable
import de.nachhilfemanager.app.data.db.DocumentEntity
import de.nachhilfemanager.app.ui.ImportSession

@Composable
fun ImportSheet(
    session: ImportSession,
    currentCourseId: Long?,
    onAssign: (List<DocumentEntity>, Long?, Long?, Long?) -> Unit,
    onDismiss: () -> Unit,
) {}

package de.nachhilfemanager.app.ui.screens.subjects

import androidx.compose.runtime.Composable
import de.nachhilfemanager.app.data.db.SubjectEntity

@Composable
fun SubjectsScreen() {}

@Composable
fun SubjectDetailScreen(id: Long) {}

@Composable
fun SubjectEditorSheet(subject: SubjectEntity?, onDismiss: () -> Unit) {}

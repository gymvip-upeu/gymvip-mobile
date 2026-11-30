package com.gymvip.mobile.features.journal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal fun journalWordCount(text: String): Int = Regex("\\S+").findAll(text).count()
internal fun acceptJournalText(previous: String, candidate: String): String =
    if (candidate.length <= 10000 && (journalWordCount(candidate) <= 100 ||
            journalWordCount(previous) > 100 && candidate.length < previous.length &&
                journalWordCount(candidate) <= journalWordCount(previous))) candidate else previous

@Composable
internal fun JournalNoteEditor(label: String, value: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    fun editNote() { draft = value; open = true }
    OutlinedCard(onClick = ::editNote, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text(value.ifBlank { "Escribe una nota · opcional" }, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (value.isBlank()) "Hasta 100 palabras" else "${journalWordCount(value)} palabras · Ver o editar", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = ::editNote) {
                Icon(Icons.Outlined.Edit, contentDescription = "Escribir o editar: $label", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false }, title = { Text(label) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(draft, { draft = acceptJournalText(draft, it) }, modifier = Modifier.fillMaxWidth().heightIn(min = 170.dp, max = 240.dp),
                label = { Text("Tu nota") }, supportingText = { Text("${journalWordCount(draft)}/100 palabras") }, minLines = 5, maxLines = 8)
            Text("Se incorporará al registro al pulsar Guardar registro.", style = MaterialTheme.typography.bodySmall)
            if (journalWordCount(draft) > 100) Text("Tu texto anterior se conserva. Para editarlo, redúcelo a 100 palabras.", style = MaterialTheme.typography.bodySmall)
        } },
        confirmButton = { TextButton(onClick = { onChange(draft); open = false }, enabled = journalWordCount(draft) <= 100 || draft == value) { Text("Guardar nota") } },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancelar") } }
    )
}

@Composable
internal fun JournalNotePreview(label: String, value: String) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }, contentPadding = PaddingValues(0.dp)) { Text("Ver $label") }
    if (open) AlertDialog(onDismissRequest = { open = false }, title = { Text(label) },
        text = { Text(value, Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Cerrar") } })
}

@Composable
internal fun JournalSelection(label: String, options: List<Pair<String, String>>, selected: Set<String>, multiple: Boolean,
    onSelect: (Set<String>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(selected) }
    OutlinedCard(onClick = { draft = selected; open = true }, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text(options.filter { it.first in selected }.joinToString { it.second }.ifBlank { if (multiple) "Seleccionar músculos" else "Sin rutina vinculada" },
                    maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Outlined.ExpandMore, contentDescription = null)
        }
    }
    if (open) AlertDialog(onDismissRequest = { open = false }, title = { Text(label) }, text = {
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            if (!multiple) TextButton(onClick = { draft = emptySet() }) { Text("Sin vínculo") }
            options.forEach { (id, title) ->
                Surface(onClick = { draft = if (multiple) { if (id in draft) draft - id else draft + id } else setOf(id) }, color = MaterialTheme.colorScheme.surface) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (multiple) Checkbox(id in draft, onCheckedChange = null) else RadioButton(id in draft, onClick = null)
                        Text(title, modifier = Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (options.isEmpty()) Text("Todavía no hay rutinas disponibles.")
        }
    }, confirmButton = { TextButton(onClick = { onSelect(draft); open = false }) { Text("Aplicar") } },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancelar") } })
}

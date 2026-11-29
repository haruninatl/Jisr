package org.jisr.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.jisr.app.TextsViewModel
import org.jisr.app.data.TextEntity

@Composable
fun EditorScreen(id: Long, vm: TextsViewModel, onClose: () -> Unit, onDeleted: () -> Unit) {
    var loaded by remember(id) { mutableStateOf<TextEntity?>(null) }

    LaunchedEffect(id) {
        val entity = vm.load(id)
        if (entity == null) onClose() else loaded = entity
    }

    val entity = loaded
    if (entity == null) {
        Box(Modifier.fillMaxSize())
    } else {
        EditorBody(entity, vm, onClose, onDeleted)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorBody(entity: TextEntity, vm: TextsViewModel, onClose: () -> Unit, onDeleted: () -> Unit) {
    // rememberSaveable keeps an unsaved draft alive across screen rotation.
    var title by rememberSaveable(entity.id) { mutableStateOf(entity.title) }
    var body by rememberSaveable(entity.id) { mutableStateOf(entity.original) }
    var changed by rememberSaveable(entity.id) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    // Autosave shortly after the user stops typing.
    LaunchedEffect(title, body) {
        if (changed) {
            delay(700)
            vm.save(entity.id, title, body)
        }
    }

    fun leave() {
        vm.saveAndCleanup(entity.id, title, body, changed)
        onClose()
    }

    BackHandler { leave() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (title.isBlank() && body.isBlank()) "New text" else "Edit text") },
                navigationIcon = {
                    IconButton(onClick = { leave() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete text")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 760.dp).fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; changed = true },
                    label = { Text("Title") },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 20.sp, textDirection = TextDirection.Content),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it; changed = true },
                    label = { Text("Text") },
                    textStyle = TextStyle(
                        fontSize = 22.sp,
                        lineHeight = 38.sp,
                        textDirection = TextDirection.Content,
                    ),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
                Text(
                    "Changes save automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this text?") },
            text = {
                Text(
                    "“${title.ifBlank { "Untitled" }}” will be deleted from this tablet. This cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(entity.id)
                    onDeleted()
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
        )
    }
}

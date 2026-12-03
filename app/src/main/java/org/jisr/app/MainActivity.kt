package org.jisr.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.core.content.IntentCompat
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import org.jisr.app.ui.EditorScreen
import org.jisr.app.ui.JisrTheme
import org.jisr.app.ui.ListScreen
import org.jisr.app.ui.ReaderScreen

class MainActivity : ComponentActivity() {

    /** A file or text another app shared to Jisr, waiting to be imported. */
    private val incoming = mutableStateOf<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_SEND) incoming.value = intent
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent?.action == Intent.ACTION_SEND) incoming.value = intent
        // The theme is light only, so keep the system bar icons dark.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            JisrTheme {
                JisrApp(incoming = incoming.value, onIncomingHandled = { incoming.value = null })
            }
        }
    }
}

/**
 * Three screens: the list, the reader (opens when you tap a text), and the editor
 * (opened from the reader's Edit button, or right after "New text").
 */
@Composable
private fun JisrApp(
    incoming: Intent?,
    onIncomingHandled: () -> Unit,
    textsVm: TextsViewModel = viewModel(),
    readerVm: ReaderViewModel = viewModel(),
) {
    // Android 13+ asks once before showing the "Jisr is reading" notification.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val items by textsVm.items.collectAsState(initial = null)
    var importing by remember { mutableStateOf(false) }
    var importMessage by remember { mutableStateOf<String?>(null) }
    var openAfterMessage by remember { mutableStateOf<Long?>(null) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var readingId by rememberSaveable { mutableStateOf<Long?>(null) }

    fun handleUri(uri: Uri) {
        importing = true
        textsVm.importUri(
            uri,
            onDone = { id, warning ->
                importing = false
                editingId = null
                if (warning != null) {
                    openAfterMessage = id
                    importMessage = warning
                } else {
                    readingId = id
                }
            },
            onError = { message ->
                importing = false
                importMessage = message
            },
        )
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) handleUri(uri)
    }

    LaunchedEffect(incoming) {
        val shared = incoming ?: return@LaunchedEffect
        onIncomingHandled()
        val stream = IntentCompat.getParcelableExtra(shared, Intent.EXTRA_STREAM, Uri::class.java)
        val text = shared.getStringExtra(Intent.EXTRA_TEXT)
        when {
            stream != null -> handleUri(stream)
            !text.isNullOrBlank() -> textsVm.importShared(shared.getStringExtra(Intent.EXTRA_SUBJECT), text) { id ->
                editingId = null
                readingId = id
            }
        }
    }

    importMessage?.let { message ->
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {
                TextButton(onClick = {
                    importMessage = null
                    openAfterMessage?.let { readingId = it }
                    openAfterMessage = null
                }) { Text(if (openAfterMessage != null) "Open it" else "OK") }
            },
            title = { Text(if (openAfterMessage != null) "Imported — please check it" else "Could not import") },
            text = { Text(message) },
        )
    }

    val editing = editingId
    val reading = readingId
    when {
        editing != null -> EditorScreen(
            id = editing,
            vm = textsVm,
            onClose = { editingId = null },
            onDeleted = {
                editingId = null
                readingId = null
            },
        )

        reading != null -> ReaderScreen(
            id = reading,
            vm = readerVm,
            onBack = { readingId = null },
            onEdit = { editingId = reading },
        )

        else -> ListScreen(
            items = items,
            onOpen = { readingId = it },
            onNew = { textsVm.createNew { newId -> editingId = newId } },
            importing = importing,
            onImport = { picker.launch(arrayOf("*/*")) },
        )
    }
}

package org.jisr.app

import android.Manifest
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The theme is light only, so keep the system bar icons dark.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            JisrTheme {
                JisrApp()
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
    textsVm: TextsViewModel = viewModel(),
    readerVm: ReaderViewModel = viewModel(),
) {
    // Android 13+ asks once before showing the "Jisr is reading" notification.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val items by textsVm.items.collectAsState(initial = null)
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var readingId by rememberSaveable { mutableStateOf<Long?>(null) }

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
        )
    }
}

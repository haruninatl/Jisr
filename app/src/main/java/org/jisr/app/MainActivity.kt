package org.jisr.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import org.jisr.app.ui.EditorScreen
import org.jisr.app.ui.JisrTheme
import org.jisr.app.ui.ListScreen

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

@Composable
private fun JisrApp(vm: TextsViewModel = viewModel()) {
    val items by vm.items.collectAsState(initial = null)
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }

    val id = editingId
    if (id == null) {
        ListScreen(
            items = items,
            onOpen = { editingId = it },
            onNew = { vm.createNew { newId -> editingId = newId } },
        )
    } else {
        EditorScreen(id = id, vm = vm, onClose = { editingId = null })
    }
}

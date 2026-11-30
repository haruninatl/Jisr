package org.jisr.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import org.jisr.app.translate.TranslateViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationSheet(text: String, onDismiss: () -> Unit, vm: TranslateViewModel = viewModel()) {
    val key = "${text.length}:${text.hashCode()}"
    LaunchedEffect(key) { vm.translate(key, text) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Translation", style = MaterialTheme.typography.titleLarge)
            Text(
                "A rough machine translation, only as a helper for checking meaning. " +
                    "English from Arabic is usually easier to follow than Arabic from English, and " +
                    "Arabic output has no تَشْكِيل. Nothing here is saved or changes your text.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            vm.status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            vm.items.forEach { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            item.source,
                            modifier = Modifier.fillMaxWidth(),
                            style = TextStyle(fontSize = 20.sp, lineHeight = 32.sp, textDirection = TextDirection.Content),
                        )
                        Text(
                            item.target,
                            modifier = Modifier.fillMaxWidth(),
                            style = TextStyle(
                                fontSize = 18.sp,
                                lineHeight = 28.sp,
                                textDirection = TextDirection.Content,
                                color = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
            }
        }
    }
}

package org.jisr.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jisr.app.ReaderViewModel
import org.jisr.app.TextVersion

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TashkeelSheet(vm: ReaderViewModel, onDismiss: () -> Unit) {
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
            Text("Automatic تَشْكِيل (experimental)", style = MaterialTheme.typography.titleLarge)
            Text(
                "This is an unchecked suggestion made by a small model on your tablet. It will make " +
                    "mistakes, above all in the case endings (إِعْرَاب), and no person has reviewed it. " +
                    "Your text as written is never changed, and the suggestion is shown with a warning. " +
                    "Have someone qualified check it before you rely on it. " +
                    "Only Arabic words are changed. Marks you typed yourself are replaced in the suggestion.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = { vm.makeSuggestion() },
                enabled = !vm.tashkeelBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (vm.hasSuggestion) "Make the suggestion again" else "Make a suggestion")
            }
            vm.tashkeelStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

            if (vm.hasSuggestion) {
                Text("Show and read:", style = MaterialTheme.typography.labelLarge)
                if (vm.version == TextVersion.ORIGINAL) {
                    Button(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("My text as written") }
                    OutlinedButton(
                        onClick = { vm.showVersion(TextVersion.SUGGESTED) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Unchecked suggestion") }
                } else {
                    OutlinedButton(
                        onClick = { vm.showVersion(TextVersion.ORIGINAL) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("My text as written") }
                    Button(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("Unchecked suggestion") }
                }
                Text(
                    "Switching stops playback. If you edit the text, the suggestion is discarded because it " +
                        "would no longer match.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

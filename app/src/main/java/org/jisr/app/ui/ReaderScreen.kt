package org.jisr.app.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import org.jisr.app.ReaderViewModel
import org.jisr.app.TextVersion
import org.jisr.app.speech.Chunk
import org.jisr.app.speech.Chunker
import org.jisr.app.speech.Lang
import org.jisr.app.speech.SwitchMode
import org.jisr.app.speech.VoiceOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(id: Long, vm: ReaderViewModel, onBack: () -> Unit, onEdit: () -> Unit) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showTranslation by rememberSaveable { mutableStateOf(false) }
    var showTashkeel by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(id) {
        if (!vm.open(id)) onBack()
    }

    fun goBack() {
        vm.pause()
        onBack()
    }

    BackHandler { goBack() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (vm.loadedId == id) vm.title else "",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontSize = 22.sp, textDirection = TextDirection.Content),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { goBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { showTashkeel = true }) { Text("تَشْكِيل") }
                    TextButton(onClick = { showTranslation = true }) { Text("Translate") }
                    TextButton(onClick = {
                        vm.pause()
                        onEdit()
                    }) { Text("Edit") }
                },
            )
        },
        bottomBar = { Controls(vm, onOpenSettings = { showSettings = true }) },
    ) { padding ->
        if (vm.loadedId == id) {
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (vm.version == TextVersion.SUGGESTED) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Unchecked automatic تَشْكِيل. No person has reviewed it, and it may contain mistakes.",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
                Box(Modifier.weight(1f)) { ReadingArea(vm, PaddingValues(0.dp)) }
            }
        } else {
            Box(Modifier.fillMaxSize().padding(padding))
        }
    }

    if (showSettings) SettingsSheet(vm) { showSettings = false }
    if (showTashkeel) TashkeelSheet(vm) { showTashkeel = false }
    if (showTranslation) TranslationSheet(vm.displayText, onDismiss = { showTranslation = false })
}

// ------------------------------------------------------------------ reading area

@Composable
private fun ReadingArea(vm: ReaderViewModel, padding: PaddingValues) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var viewportH by remember { mutableIntStateOf(0) }

    val sentenceBg = MaterialTheme.colorScheme.primaryContainer
    val chunkBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)

    val annotated = remember(vm.displayText, vm.chunks, vm.currentChunk, sentenceBg, chunkBg) {
        buildHighlighted(vm.displayText, vm.chunks, vm.currentChunk, sentenceBg, chunkBg)
    }

    // Keep the sentence being read in view, but only scroll when it has left the screen.
    LaunchedEffect(vm.currentChunk, vm.chunks, layout, viewportH) {
        val l = layout ?: return@LaunchedEffect
        val all = vm.chunks
        if (vm.currentChunk !in all.indices || viewportH == 0) return@LaunchedEffect
        val (sentenceStart, sentenceEnd) = Chunker.sentenceRange(all, vm.currentChunk)
        val length = l.layoutInput.text.length
        val pad = with(density) { 16.dp.toPx() }
        val top = pad + l.getLineTop(l.getLineForOffset(sentenceStart.coerceIn(0, length)))
        val bottom = pad + l.getLineBottom(l.getLineForOffset((sentenceEnd - 1).coerceIn(0, length)))
        if (top < scroll.value || bottom > scroll.value + viewportH) {
            scroll.animateScrollTo((top - viewportH / 4f).toInt().coerceAtLeast(0))
        }
    }

    Box(
        Modifier.fillMaxSize().padding(padding),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .onSizeChanged { viewportH = it.height }
                .verticalScroll(scroll)
                .padding(16.dp),
        ) {
            if (vm.displayText.isBlank()) {
                Text(
                    "This text is empty. Tap Edit to add some.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    annotated,
                    style = TextStyle(
                        fontSize = 24.sp,
                        lineHeight = 44.sp,
                        textDirection = TextDirection.Content,
                        color = MaterialTheme.colorScheme.onBackground,
                    ),
                    onTextLayout = { layout = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            // Tap a place in the text to start from there.
                            detectTapGestures { position ->
                                layout?.let { vm.seekToOffset(it.getOffsetForPosition(position)) }
                            }
                        },
                )
            }
        }
    }
}

/** Light highlight on the whole sentence, stronger highlight on the chunk being spoken. */
private fun buildHighlighted(
    text: String,
    chunks: List<Chunk>,
    current: Int,
    sentenceBg: Color,
    chunkBg: Color,
): AnnotatedString {
    val chunk = chunks.getOrNull(current) ?: return AnnotatedString(text)
    val (sentenceStart, sentenceEnd) = Chunker.sentenceRange(chunks, current)
    return buildAnnotatedString {
        append(text)
        if (sentenceStart < chunk.start) addStyle(SpanStyle(background = sentenceBg), sentenceStart, chunk.start)
        addStyle(SpanStyle(background = chunkBg), chunk.start, chunk.end)
        if (chunk.end < sentenceEnd) addStyle(SpanStyle(background = sentenceBg), chunk.end, sentenceEnd)
    }
}

// ------------------------------------------------------------------ controls

@Composable
private fun Controls(vm: ReaderViewModel, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, tonalElevation = 2.dp) {
        Column(
            Modifier.navigationBarsPadding().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            vm.notice?.let { message ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(message, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { openVoiceSettings(context) }) { Text("Open voice settings") }
                    }
                }
            }
            if (!vm.engineReady) {
                Text(
                    "Starting the speech engine…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            vm.voiceInUse?.let { name ->
                Text(
                    "Voice: $name",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = { vm.previousSentence() }, modifier = Modifier.height(52.dp)) {
                    Text("Previous")
                }
                OutlinedButton(onClick = { vm.rewind() }, modifier = Modifier.height(52.dp)) {
                    Text("Back ${vm.settings.rewindSeconds} s")
                }
                Button(
                    onClick = { if (vm.isPlaying) vm.pause() else vm.play() },
                    enabled = vm.engineReady,
                    modifier = Modifier.weight(1f).height(52.dp),
                ) { Text(if (vm.isPlaying) "Pause" else "Play", style = MaterialTheme.typography.titleMedium) }
                OutlinedButton(onClick = { vm.nextSentence() }, modifier = Modifier.height(52.dp)) {
                    Text("Next")
                }
                OutlinedButton(onClick = { vm.stop() }, modifier = Modifier.height(52.dp)) {
                    Text("Stop")
                }
                TextButton(onClick = onOpenSettings, modifier = Modifier.height(52.dp)) {
                    Text("Voice & speed")
                }
            }
        }
    }
}

private fun openVoiceSettings(context: Context) {
    val intents = listOf(Intent("com.android.settings.TTS_SETTINGS"), Intent(Settings.ACTION_SETTINGS))
    for (intent in intents) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (e: Exception) {
            // Try the next one.
        }
    }
}

// ------------------------------------------------------------------ settings sheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSheet(vm: ReaderViewModel, onDismiss: () -> Unit) {
    val s = vm.settings
    var showPronunciations by remember { mutableStateOf(false) }
    if (showPronunciations) PronunciationDialog(vm) { showPronunciations = false }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val context = LocalContext.current
            Text("Voice & speed", style = MaterialTheme.typography.titleLarge)

            LaunchedEffect(Unit) { vm.refreshEngines() }
            val defaultName = "Tablet default"
            val engineOptions: List<Pair<String?, String>> =
                listOf<Pair<String?, String>>(null to defaultName) + vm.engines.map { it.name to it.label }
            val engineCurrent = engineOptions.firstOrNull { it.first == s.engine }?.second
                ?: (s.engine ?: defaultName)
            Picker("Speech engine", engineCurrent, engineOptions) { vm.chooseEngine(it) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (vm.engineLabel.isNotBlank()) {
                    Text("In use: ${vm.engineLabel}", style = MaterialTheme.typography.bodyMedium)
                } else if (!vm.engineReady) {
                    Text("Starting the speech engine…", style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    "Arabic voices found: ${vm.arVoices.size}  ·  English voices found: ${vm.enVoices.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "More voices: Android Settings → General management → Text-to-speech → " +
                        "tap the settings icon next to the engine → Install voice data. " +
                        "Then close and reopen Jisr.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { openVoiceSettings(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Open Android voice settings")
                }
            }

            val modes = listOf(
                SwitchMode.AUTO to "Auto — switch voice whenever the language changes",
                SwitchMode.SENTENCE to "By sentence — one voice per sentence (never switches mid-sentence)",
                SwitchMode.ARABIC_ONLY to "Arabic voice for everything",
                SwitchMode.ENGLISH_ONLY to "English voice for everything",
            )
            Picker(
                label = "Voice switching",
                current = modes.first { it.first == s.mode }.second,
                options = modes,
            ) { mode -> vm.updateSettings { it.copy(mode = mode) } }

            VoicePicker("Arabic voice", vm.arVoices, s.arVoice) { name ->
                vm.updateSettings { it.copy(arVoice = name) }
            }
            SpeedRow("Arabic speed", s.arRate) { rate -> vm.updateSettings { it.copy(arRate = rate) } }

            VoicePicker("English voice", vm.enVoices, s.enVoice) { name ->
                vm.updateSettings { it.copy(enVoice = name) }
            }
            SpeedRow("English speed", s.enRate) { rate -> vm.updateSettings { it.copy(enRate = rate) } }

            Column {
                Text(
                    "Pause when the language changes: ${s.switchPauseMs} ms",
                    style = MaterialTheme.typography.labelLarge,
                )
                Slider(
                    value = s.switchPauseMs.toFloat(),
                    onValueChange = { v -> vm.updateSettings { it.copy(switchPauseMs = v.toInt()) } },
                    valueRange = 0f..400f,
                    steps = 7,
                )
            }

            Column {
                Text(
                    "Rewind button: about ${s.rewindSeconds} seconds back",
                    style = MaterialTheme.typography.labelLarge,
                )
                Slider(
                    value = s.rewindSeconds.toFloat(),
                    onValueChange = { v -> vm.updateSettings { it.copy(rewindSeconds = (Math.round(v / 5f) * 5).coerceIn(5, 60)) } },
                    valueRange = 5f..60f,
                    steps = 10,
                )
                Text(
                    "An estimate from your reading speed. It lands at the start of a sentence part.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Remove تَشْكِيل before speaking", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Try this if a voice stumbles on the vowel marks. The text on screen keeps them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = s.stripTashkeel,
                    onCheckedChange = { checked -> vm.updateSettings { it.copy(stripTashkeel = checked) } },
                )
            }

            OutlinedButton(onClick = { showPronunciations = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Pronunciation list (${vm.pronunciations.size})")
            }
        }
    }
}

@Composable
private fun VoicePicker(label: String, voices: List<VoiceOption>, selected: String?, onPick: (String?) -> Unit) {
    val current = voices.firstOrNull { it.name == selected }?.label ?: "Default voice"
    val options: List<Pair<String?, String>> =
        listOf<Pair<String?, String>>(null to "Default voice") + voices.map { it.name to it.label }
    Picker(label, current, options, onPick)
}

@Composable
private fun SpeedRow(label: String, value: Float, onChange: (Float) -> Unit) {
    Column {
        Text(
            "$label: ${String.format(Locale.US, "%.1f", value)}×",
            style = MaterialTheme.typography.labelLarge,
        )
        Slider(
            value = value,
            onValueChange = { onChange(Math.round(it * 10) / 10f) },
            valueRange = 0.5f..2.0f,
            steps = 14,
        )
    }
}

@Composable
private fun <T> Picker(label: String, current: String, options: List<Pair<T, String>>, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Text(current, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (value, text) ->
                    DropdownMenuItem(
                        text = { Text(text) },
                        onClick = {
                            open = false
                            onPick(value)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PronunciationDialog(vm: ReaderViewModel, onDismiss: () -> Unit) {
    var written by remember { mutableStateOf("") }
    var spoken by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        title = { Text("Pronunciation list") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "When the voice reaches the written word, it says the other spelling instead. " +
                        "The text on screen never changes. The language is picked from the letters you type. Arabic entries match with or without تَشْكِيل.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(written, { written = it }, label = { Text("Written as") }, singleLine = true)
                OutlinedTextField(spoken, { spoken = it }, label = { Text("Say it as") }, singleLine = true)
                Button(
                    onClick = {
                        vm.addPronunciation(if (written.any { Chunker.isArabicChar(it) }) Lang.AR else Lang.EN, written, spoken)
                        written = ""
                        spoken = ""
                    },
                    enabled = written.isNotBlank() && spoken.isNotBlank(),
                ) { Text("Add") }
                vm.pronunciations.forEach { e ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${if (e.language == "ar") "AR" else "EN"}  ${e.written} → ${e.spoken}",
                            Modifier.weight(1f),
                        )
                        TextButton(onClick = { vm.deletePronunciation(e.id) }) { Text("Delete") }
                    }
                }
            }
        },
    )
}

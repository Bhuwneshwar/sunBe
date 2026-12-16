package com.sunbe.voice.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sunbe.voice.R
import com.sunbe.voice.data.local.VoicePhraseEntity
import com.sunbe.voice.domain.model.AppLanguage
import com.sunbe.voice.domain.model.CommandAction
import com.sunbe.voice.ui.MainUiState
import com.sunbe.voice.ui.TrainingUiState
import com.sunbe.voice.ui.components.AudioVisualizerBar
import com.sunbe.voice.ui.components.StatusPill
import com.sunbe.voice.ui.theme.EmeraldGuard
import com.sunbe.voice.ui.theme.SolarAmber

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommandsScreen(
    state: MainUiState,
    onAddPhrase: (CommandAction, String) -> Unit,
    onTogglePhrase: (Long, Boolean) -> Unit,
    onDeletePhrase: (VoicePhraseEntity) -> Unit,
    onOpenTrainer: (VoicePhraseEntity) -> Unit,
    onCloseTrainer: () -> Unit,
    onRecordSample: () -> Unit,
    onSaveSamples: () -> Unit,
    onSwitchProfile: (Long) -> Unit,
    onCreateProfile: (String, String) -> Unit
) {
    val isHindi = state.settings.appLanguage == AppLanguage.HINDI
    var selectedFilter by remember { mutableStateOf<CommandAction?>(null) }
    var showAddPhraseDialog by remember { mutableStateOf(false) }
    var showAddProfileDialog by remember { mutableStateOf(false) }

    val visiblePhrases = remember(state.phrases, selectedFilter) {
        if (selectedFilter == null) state.phrases
        else state.phrases.filter { it.action == selectedFilter }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddPhraseDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Add Phrase")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    text = if (isHindi) "वॉइस प्रोफ़ाइल" else "Voice Profiles",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.profiles.forEach { profile ->
                        FilterChip(
                            selected = profile.isActive,
                            onClick = { onSwitchProfile(profile.id) },
                            label = { Text(profile.name) }
                        )
                    }
                    OutlinedButton(onClick = { showAddProfileDialog = true }) {
                        Icon(Icons.Default.Person, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isHindi) "नया प्रोफ़ाइल" else "New Profile")
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { selectedFilter = null },
                        label = { Text(if (isHindi) "सभी" else "All") }
                    )
                    CommandAction.entries.forEach { action ->
                        FilterChip(
                            selected = selectedFilter == action,
                            onClick = { selectedFilter = action },
                            label = { Text(if (isHindi) action.titleHi else action.titleEn) }
                        )
                    }
                }
            }

            items(visiblePhrases, key = { it.id }) { phrase ->
                PhraseCard(
                    phrase = phrase,
                    isHindi = isHindi,
                    onToggle = { onTogglePhrase(phrase.id, it) },
                    onTrain = { onOpenTrainer(phrase) },
                    onDelete = { onDeletePhrase(phrase) }
                )
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showAddPhraseDialog) {
        AddPhraseDialog(
            isHindi = isHindi,
            onDismiss = { showAddPhraseDialog = false },
            onConfirm = { action, text ->
                onAddPhrase(action, text)
                showAddPhraseDialog = false
            }
        )
    }

    if (showAddProfileDialog) {
        AddProfileDialog(
            isHindi = isHindi,
            onDismiss = { showAddProfileDialog = false },
            onConfirm = { name, lang ->
                onCreateProfile(name, lang)
                showAddProfileDialog = false
            }
        )
    }

    state.training.phrase?.let {
        TrainingDialog(
            training = state.training,
            isHindi = isHindi,
            onRecord = onRecordSample,
            onSave = onSaveSamples,
            onDismiss = onCloseTrainer
        )
    }
}

@Composable
private fun PhraseCard(
    phrase: VoicePhraseEntity,
    isHindi: Boolean,
    onToggle: (Boolean) -> Unit,
    onTrain: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "\"${phrase.phraseText}\"",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(
                            label = if (isHindi) phrase.action.titleHi else phrase.action.titleEn,
                            active = true,
                            activeColor = SolarAmber
                        )
                        StatusPill(
                            label = if (phrase.isVoiceTrained) {
                                if (isHindi) "प्रशिक्षित (${phrase.sampleCount})" else "Trained (${phrase.sampleCount}x)"
                            } else {
                                if (isHindi) "ट्रेनिंग बाकी" else "Needs Training"
                            },
                            active = phrase.isVoiceTrained,
                            activeColor = EmeraldGuard
                        )
                    }
                }
                Switch(checked = phrase.isEnabled, onCheckedChange = onToggle)
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onTrain) {
                    Icon(painterResource(R.drawable.ic_graphic_eq), null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (phrase.isVoiceTrained) {
                            if (isHindi) "फिर रिकॉर्ड करें" else "Re-train Voice"
                        } else {
                            if (isHindi) "आवाज़ ट्रेन करें" else "Train Voice"
                        }
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete phrase")
                }
            }
        }
    }
}

@Composable
private fun TrainingDialog(
    training: TrainingUiState,
    isHindi: Boolean,
    onRecord: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val phrase = training.phrase ?: return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isHindi) "वाक्यांश ट्रेन करें" else "Train Voice Phrase")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "\"${phrase.phraseText}\"",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(text = training.statusMessage, style = MaterialTheme.typography.bodySmall)
                AudioVisualizerBar(
                    level = training.liveLevel,
                    isListening = training.isRecording,
                    isSpeechActive = training.isRecording
                )
                LinearProgressIndicator(
                    progress = { (training.recordedSamples.size / 3f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "${training.recordedSamples.size} / 3 ${if (isHindi) "नमूने" else "samples recorded"}",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRecord, enabled = !training.isRecording) {
                    Icon(painterResource(R.drawable.ic_mic), null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (training.isRecording) "Recording..." else if (isHindi) "रिकॉर्ड" else "Record")
                }
                Button(
                    onClick = onSave,
                    enabled = !training.isRecording && training.recordedSamples.isNotEmpty()
                ) {
                    Text(if (isHindi) "सहेजें" else "Save")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isHindi) "रद्द करें" else "Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddPhraseDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (CommandAction, String) -> Unit
) {
    var selectedAction by remember { mutableStateOf(CommandAction.LOCK_SCREEN) }
    var text by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHindi) "नया कस्टम वाक्यांश" else "New Custom Voice Phrase") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CommandAction.entries.forEach { action ->
                        FilterChip(
                            selected = selectedAction == action,
                            onClick = { selectedAction = action },
                            label = { Text(if (isHindi) action.titleHi else action.titleEn) }
                        )
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(if (isHindi) "प्राकृतिक वाक्यांश लिखें" else "Natural phrase (e.g. Goodnight sunBe)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(selectedAction, text) }) {
                Text(if (isHindi) "जोड़ें" else "Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isHindi) "बंद करें" else "Cancel") }
        }
    )
}

@Composable
private fun AddProfileDialog(
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var lang by remember { mutableStateOf("en") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isHindi) "नया वॉइस प्रोफ़ाइल" else "Create Voice Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (isHindi) "नाम (जैसे: घर, ऑफिस)" else "Profile name (e.g. Alex, Hindi Mode)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = lang == "en", onClick = { lang = "en" }, label = { Text("English") })
                    FilterChip(selected = lang == "hi", onClick = { lang = "hi" }, label = { Text("हिन्दी") })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(name, lang) }) {
                Text(if (isHindi) "बनाएं" else "Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isHindi) "रद्द करें" else "Cancel") }
        }
    )
}

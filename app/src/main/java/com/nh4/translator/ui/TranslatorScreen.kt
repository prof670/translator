package com.nh4.translator.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nh4.translator.model.AppSettings
import com.nh4.translator.model.PlayerState
import com.nh4.translator.model.SpeakerSide
import com.nh4.translator.model.TranslationTurn
import com.nh4.translator.model.TranslatorLanguage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslatorScreen(
    state: TranslatorUiState,
    onRequestMic: (SpeakerSide) -> Unit,
    onMyInputChange: (String) -> Unit,
    onSendTyped: () -> Unit,
    onSwapLanguages: () -> Unit,
    onToggleRotation: () -> Unit,
    onSelectMyLang: (String) -> Unit,
    onSelectPartnerLang: (String) -> Unit,
    onPlayOrPause: (TranslationTurn, Boolean) -> Unit,
    onStopAudio: () -> Unit,
    onOpenHistory: () -> Unit,
    onCloseHistory: () -> Unit,
    onClearHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRefreshConfig: () -> Unit,
    onLogout: () -> Unit
) {
    val myLang = state.languages.firstOrNull { it.key == state.settings.myLangKey }
        ?: state.languages.first()
    val partnerLang = state.languages.firstOrNull { it.key == state.settings.partnerLangKey }
        ?: state.languages.last()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // MOITIE SUPERIEURE : INTERLOCUTEUR (pivotée à 180° en mode tête-bêche)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .graphicsLayer {
                        rotationZ = if (state.settings.faceToFaceRotated) 180f else 0f
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                SpeakerZone(
                    title = "Interlocuteur",
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    selectedLang = partnerLang,
                    allLanguages = state.languages,
                    onSelectLang = onSelectPartnerLang,
                    turn = state.partnerCard,
                    emptyHint = "La traduction apparaîtra ici en grand pour votre interlocuteur.",
                    isRecording = state.recordingSide == SpeakerSide.PARTNER,
                    isBusy = state.isTranslating,
                    activePlayerTurnId = state.activePlayerTurnId,
                    playerState = state.playerState,
                    onMicClick = { onRequestMic(SpeakerSide.PARTNER) },
                    onPlayOrPause = onPlayOrPause,
                    onStopAudio = onStopAudio
                )
            }

            // BARRE CENTRALE DE CONTROLE
            CenterControlBar(
                activeModel = state.settings.selectedModel.ifBlank { state.resolvedHaikuModel },
                rotated = state.settings.faceToFaceRotated,
                onSwap = onSwapLanguages,
                onToggleRotation = onToggleRotation,
                onOpenHistory = onOpenHistory,
                onOpenSettings = onOpenSettings
            )

            // MOITIE INFERIEURE : VOUS (à l'endroit)
            Column(
                modifier = Modifier
                    .weight(1.12f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SpeakerZone(
                        title = "Vous",
                        accentColor = MaterialTheme.colorScheme.primary,
                        selectedLang = myLang,
                        allLanguages = state.languages,
                        onSelectLang = onSelectMyLang,
                        turn = state.myCard,
                        emptyHint = "Appuyez sur Parler ou écrivez ci-dessous pour traduire.",
                        isRecording = state.recordingSide == SpeakerSide.ME,
                        isBusy = state.isTranslating,
                        activePlayerTurnId = state.activePlayerTurnId,
                        playerState = state.playerState,
                        onMicClick = { onRequestMic(SpeakerSide.ME) },
                        onPlayOrPause = onPlayOrPause,
                        onStopAudio = onStopAudio
                    )
                }

                // Saisie texte rapide + envoi
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = state.myInputText,
                        onValueChange = onMyInputChange,
                        placeholder = { Text("Ou écrivez en ${myLang.label}...", maxLines = 1) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Button(
                        onClick = onSendTyped,
                        enabled = state.myInputText.isNotBlank() && !state.isTranslating,
                        modifier = Modifier.height(52.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Traduire")
                    }
                }

                Text(
                    text = state.statusMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.isStatusError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (state.showHistorySheet) {
        ModalBottomSheet(onDismissRequest = onCloseHistory) {
            HistorySheetContent(
                history = state.history,
                activePlayerTurnId = state.activePlayerTurnId,
                playerState = state.playerState,
                onPlayOrPause = onPlayOrPause,
                onStopAudio = onStopAudio,
                onClearHistory = onClearHistory
            )
        }
    }

    if (state.showSettingsSheet) {
        SettingsDialog(
            state = state,
            onDismiss = onCloseSettings,
            onUpdateSettings = onUpdateSettings,
            onRefreshConfig = onRefreshConfig,
            onLogout = onLogout
        )
    }
}

@Composable
private fun SpeakerZone(
    title: String,
    accentColor: Color,
    selectedLang: TranslatorLanguage,
    allLanguages: List<TranslatorLanguage>,
    onSelectLang: (String) -> Unit,
    turn: TranslationTurn?,
    emptyHint: String,
    isRecording: Boolean,
    isBusy: Boolean,
    activePlayerTurnId: String?,
    playerState: PlayerState,
    onMicClick: () -> Unit,
    onPlayOrPause: (TranslationTurn, Boolean) -> Unit,
    onStopAudio: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // En-tête langue + bouton micro
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LanguageDropdownChip(
                    prefix = title,
                    selected = selectedLang,
                    languages = allLanguages,
                    onSelect = onSelectLang,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onMicClick,
                    enabled = !isBusy || isRecording,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecording) MaterialTheme.colorScheme.error else accentColor
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isRecording) "Stop" else "Parler",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Zone d'affichage de la traduction reçue
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center
            ) {
                if (turn == null) {
                    Text(
                        text = emptyHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (turn.sourceText.isNotBlank()) {
                        CompositionLocalProvider(
                            LocalLayoutDirection provides if (turn.sourceRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                        ) {
                            Text(
                                text = turn.sourceText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    CompositionLocalProvider(
                        LocalLayoutDirection provides if (turn.targetRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                    ) {
                        Text(
                            text = turn.translatedText,
                            fontSize = 22.sp,
                            lineHeight = 29.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (turn.transliteration.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = turn.transliteration,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            // Lecteur audio de la carte (Écouter / Pause / Répéter / Stop)
            if (turn != null) {
                val isActive = activePlayerTurnId == turn.id
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onPlayOrPause(turn, false) },
                        modifier = Modifier.height(36.dp)
                    ) {
                        val icon = if (isActive && playerState == PlayerState.PLAYING) {
                            Icons.Default.Pause
                        } else {
                            Icons.Default.PlayArrow
                        }
                        val label = when {
                            isActive && playerState == PlayerState.LOADING -> "..."
                            isActive && playerState == PlayerState.PLAYING -> "Pause"
                            isActive && playerState == PlayerState.PAUSED -> "Reprendre"
                            else -> "Écouter"
                        }
                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(label, style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        onClick = { onPlayOrPause(turn, true) },
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.Default.Replay, contentDescription = "Répéter", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Répéter", style = MaterialTheme.typography.labelMedium)
                    }

                    if (isActive && (playerState == PlayerState.PLAYING || playerState == PlayerState.PAUSED)) {
                        IconButton(onClick = onStopAudio, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Stop, contentDescription = "Stop")
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))
                    if (turn.latencyMs > 0) {
                        Text(
                            text = "${String.format("%.1f", turn.latencyMs / 1000.0)}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CenterControlBar(
    activeModel: String,
    rotated: Boolean,
    onSwap: () -> Unit,
    onToggleRotation: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onSwap) {
                Icon(Icons.Default.SwapVert, contentDescription = "Inverser les langues")
            }

            IconButton(onClick = onToggleRotation) {
                Icon(
                    Icons.Default.ScreenRotation,
                    contentDescription = "Mode tête-bêche",
                    tint = if (rotated) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = activeModel.substringAfterLast("/").take(22),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            IconButton(onClick = onOpenHistory) {
                Icon(Icons.Default.History, contentDescription = "Historique")
            }

            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, contentDescription = "Réglages")
            }
        }
    }
}

@Composable
private fun LanguageDropdownChip(
    prefix: String,
    selected: TranslatorLanguage,
    languages: List<TranslatorLanguage>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "$prefix : ${selected.label}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            languages.forEach { lang ->
                DropdownMenuItem(
                    text = { Text(lang.label) },
                    onClick = {
                        expanded = false
                        onSelect(lang.key)
                    }
                )
            }
        }
    }
}

@Composable
private fun HistorySheetContent(
    history: List<TranslationTurn>,
    activePlayerTurnId: String?,
    playerState: PlayerState,
    onPlayOrPause: (TranslationTurn, Boolean) -> Unit,
    onStopAudio: () -> Unit,
    onClearHistory: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Historique (${history.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (history.isNotEmpty()) {
                TextButton(onClick = onClearHistory) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Vider")
                }
            }
        }
        HorizontalDivider()
        Spacer(modifier = Modifier.height(8.dp))

        if (history.isEmpty()) {
            Text(
                text = "Aucune traduction enregistrée.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp)
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.height(380.dp)
            ) {
                items(history, key = { it.id }) { item ->
                    val isActive = activePlayerTurnId == item.id
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${item.sourceLabel} → ${item.targetLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(text = item.sourceText, style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = item.translatedText,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (item.transliteration.isNotBlank()) {
                                Text(
                                    text = item.transliteration,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { onPlayOrPause(item, false) }) {
                                    Text(
                                        if (isActive && playerState == PlayerState.PLAYING) "Pause" else "Écouter"
                                    )
                                }
                                TextButton(onClick = { onPlayOrPause(item, true) }) {
                                    Text("Répéter")
                                }
                                if (isActive && playerState == PlayerState.PLAYING) {
                                    TextButton(onClick = onStopAudio) { Text("Stop") }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsDialog(
    state: TranslatorUiState,
    onDismiss: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRefreshConfig: () -> Unit,
    onLogout: () -> Unit
) {
    val s = state.settings
    var modelExpanded by remember { mutableStateOf(false) }
    var voiceExpanded by remember { mutableStateOf(false) }

    val voiceOptions = listOf(
        "browser" to "Android instantanée (0 ms)",
        "alloy" to "Alloy (Serveur IA)",
        "nova" to "Nova (Serveur IA)",
        "echo" to "Echo (Serveur IA)",
        "fable" to "Fable (Serveur IA)",
        "onyx" to "Onyx (Serveur IA)",
        "shimmer" to "Shimmer (Serveur IA)"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Réglages Traducteur") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Compte : ${s.username}", style = MaterialTheme.typography.labelMedium)
                Text("Serveur : ${s.serverUrl}", style = MaterialTheme.typography.labelSmall)

                // Modèle IA
                Box {
                    OutlinedButton(
                        onClick = { modelExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val label = s.selectedModel.ifBlank { "Auto (${state.resolvedHaikuModel})" }
                        Text("Modèle : $label", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = modelExpanded, onDismissRequest = { modelExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Auto (${state.resolvedHaikuModel})") },
                            onClick = {
                                modelExpanded = false
                                onUpdateSettings { it.copy(selectedModel = "") }
                            }
                        )
                        state.availableModels.forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m) },
                                onClick = {
                                    modelExpanded = false
                                    onUpdateSettings { it.copy(selectedModel = m) }
                                }
                            )
                        }
                    }
                }

                // Voix
                Box {
                    OutlinedButton(
                        onClick = { voiceExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val vLabel = voiceOptions.firstOrNull { it.first == s.voiceMode }?.second ?: s.voiceMode
                        Text("Voix : $vLabel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = voiceExpanded, onDismissRequest = { voiceExpanded = false }) {
                        voiceOptions.forEach { (key, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    voiceExpanded = false
                                    onUpdateSettings { it.copy(voiceMode = key) }
                                }
                            )
                        }
                    }
                }

                // Vitesse orale
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Vitesse voix", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(0.85f to "0.85x", 1.0f to "1x", 1.15f to "1.15x").forEach { (rate, lbl) ->
                            if (s.speechRate == rate) {
                                FilledTonalButton(onClick = {}) { Text(lbl) }
                            } else {
                                OutlinedButton(onClick = { onUpdateSettings { it.copy(speechRate = rate) } }) {
                                    Text(lbl)
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Lecture vocale automatique")
                    Switch(
                        checked = s.autoSpeak,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(autoSpeak = v) } }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Registre poli / formel")
                    Switch(
                        checked = s.registerMode == "polite",
                        onCheckedChange = { v ->
                            onUpdateSettings { it.copy(registerMode = if (v) "polite" else "oral") }
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Affichage tête-bêche (180°)")
                    Switch(
                        checked = s.faceToFaceRotated,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(faceToFaceRotated = v) } }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onRefreshConfig) { Text("Actualiser modèles") }
                    TextButton(onClick = {
                        onDismiss()
                        onLogout()
                    }) {
                        Text("Déconnexion", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Fermer") }
        }
    )
}

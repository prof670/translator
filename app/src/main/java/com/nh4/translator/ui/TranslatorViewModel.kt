package com.nh4.translator.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nh4.translator.data.AuthExpiredException
import com.nh4.translator.data.PreferencesStore
import com.nh4.translator.data.TranslatorApi
import com.nh4.translator.model.AppSettings
import com.nh4.translator.model.DEFAULT_TRANSLATOR_LANGUAGES
import com.nh4.translator.model.PlayerState
import com.nh4.translator.model.SpeakerSide
import com.nh4.translator.model.TranslationTurn
import com.nh4.translator.model.TranslatorLanguage
import com.nh4.translator.voice.VoiceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class TranslatorUiState(
    val isLoggedIn: Boolean = false,
    val isLoggingIn: Boolean = false,
    val loginError: String? = null,
    val settings: AppSettings = AppSettings(),
    val languages: List<TranslatorLanguage> = DEFAULT_TRANSLATOR_LANGUAGES,
    val availableModels: List<String> = emptyList(),
    val resolvedHaikuModel: String = "claude-haiku-4-5",
    val myInputText: String = "",
    val isTranslating: Boolean = false,
    val recordingSide: SpeakerSide? = null,
    val statusMessage: String = "Prêt. Appuyez sur Parler ou écrivez un message.",
    val isStatusError: Boolean = false,
    val partnerCard: TranslationTurn? = null,
    val myCard: TranslationTurn? = null,
    val history: List<TranslationTurn> = emptyList(),
    val activePlayerTurnId: String? = null,
    val playerState: PlayerState = PlayerState.IDLE,
    val showHistorySheet: Boolean = false,
    val showSettingsSheet: Boolean = false
)

class TranslatorViewModel(application: Application) : AndroidViewModel(application) {

    private val store = PreferencesStore(application)
    private val api = TranslatorApi()
    private val voiceManager = VoiceManager(application)
    private val mp3Cache = mutableMapOf<String, ByteArray>()
    private var activeUsesMp3 = false

    private val _uiState = MutableStateFlow(TranslatorUiState())
    val uiState: StateFlow<TranslatorUiState> = _uiState.asStateFlow()

    init {
        val saved = store.loadSettings()
        val hist = store.loadHistory()
        _uiState.update {
            it.copy(
                isLoggedIn = saved.sessionToken.isNotBlank(),
                settings = saved,
                history = hist,
                partnerCard = hist.firstOrNull { turn -> turn.speakerSide == SpeakerSide.ME },
                myCard = hist.firstOrNull { turn -> turn.speakerSide == SpeakerSide.PARTNER }
            )
        }
        if (saved.sessionToken.isNotBlank()) {
            refreshConfig()
        }
    }

    fun updateMyInputText(text: String) {
        _uiState.update { it.copy(myInputText = text) }
    }

    fun setShowHistorySheet(show: Boolean) {
        _uiState.update { it.copy(showHistorySheet = show) }
    }

    fun setShowSettingsSheet(show: Boolean) {
        _uiState.update { it.copy(showSettingsSheet = show) }
    }

    fun login(serverUrl: String, username: String, password: String) {
        val cleanServer = serverUrl.trim().trimEnd('/')
        val cleanUser = username.trim()
        if (cleanServer.isBlank() || cleanUser.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(loginError = "Adresse serveur, identifiant et mot de passe requis.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoggingIn = true, loginError = null) }
            try {
                val token = api.login(cleanServer, cleanUser, password)
                val updated = _uiState.value.settings.copy(
                    serverUrl = cleanServer,
                    username = cleanUser,
                    password = password,
                    sessionToken = token
                )
                store.saveSettings(updated)
                _uiState.update {
                    it.copy(
                        isLoggedIn = true,
                        isLoggingIn = false,
                        settings = updated,
                        loginError = null,
                        statusMessage = "Connecté ($cleanUser)."
                    )
                }
                refreshConfig()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoggingIn = false,
                        loginError = e.message ?: "Connexion impossible"
                    )
                }
            }
        }
    }

    fun logout() {
        stopAudio()
        voiceManager.stopSpeechCapture()
        store.clearSession()
        _uiState.update {
            it.copy(
                isLoggedIn = false,
                settings = it.settings.copy(sessionToken = "", password = ""),
                loginError = null
            )
        }
    }

    fun refreshConfig() {
        viewModelScope.launch {
            try {
                val cfg = withAuthRetry { token ->
                    api.fetchConfig(_uiState.value.settings.serverUrl, token)
                }
                _uiState.update {
                    it.copy(
                        languages = cfg.languages,
                        availableModels = cfg.availableModels,
                        resolvedHaikuModel = cfg.recommendedModel
                    )
                }
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun <T> withAuthRetry(block: suspend (String) -> T): T {
        val s = _uiState.value.settings
        return try {
            block(s.sessionToken)
        } catch (authErr: AuthExpiredException) {
            if (s.username.isBlank() || s.password.isBlank()) {
                _uiState.update { it.copy(isLoggedIn = false, loginError = "Session expirée. Reconnectez-vous.") }
                throw authErr
            }
            val newToken = api.login(s.serverUrl, s.username, s.password)
            val newSettings = s.copy(sessionToken = newToken)
            store.saveSettings(newSettings)
            _uiState.update { it.copy(settings = newSettings) }
            block(newToken)
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_uiState.value.settings)
        store.saveSettings(next)
        _uiState.update { it.copy(settings = next) }
    }

    fun swapLanguages() {
        updateSettings { s ->
            s.copy(myLangKey = s.partnerLangKey, partnerLangKey = s.myLangKey)
        }
    }

    fun toggleFaceToFaceRotation() {
        updateSettings { s -> s.copy(faceToFaceRotated = !s.faceToFaceRotated) }
    }

    fun getLanguage(key: String): TranslatorLanguage {
        return _uiState.value.languages.firstOrNull { it.key == key }
            ?: DEFAULT_TRANSLATOR_LANGUAGES.firstOrNull { it.key == key }
            ?: TranslatorLanguage(key, key, "fr-FR", false)
    }

    fun onMicPressed(side: SpeakerSide) {
        val currentRec = _uiState.value.recordingSide
        if (currentRec != null) {
            voiceManager.stopSpeechCapture()
            if (currentRec == side) {
                _uiState.update { it.copy(recordingSide = null, statusMessage = "Traitement de la voix...") }
                return
            }
        }
        if (_uiState.value.isTranslating) return

        stopAudio()
        val s = _uiState.value.settings
        val listenLang = getLanguage(if (side == SpeakerSide.ME) s.myLangKey else s.partnerLangKey)

        _uiState.update {
            it.copy(
                recordingSide = side,
                statusMessage = "Parlez maintenant (${listenLang.label})...",
                isStatusError = false
            )
        }

        voiceManager.startSpeechCapture(
            speechLocale = listenLang.speechCode,
            onPartial = { partial ->
                if (side == SpeakerSide.ME) {
                    _uiState.update { it.copy(myInputText = partial) }
                } else {
                    _uiState.update { it.copy(statusMessage = "Écoute (${listenLang.label}) : $partial") }
                }
            },
            onFinalText = { finalTxt ->
                _uiState.update { it.copy(recordingSide = null) }
                if (side == SpeakerSide.ME) {
                    _uiState.update { it.copy(myInputText = "") }
                }
                translateText(finalTxt, side)
            },
            onAudioRecorded = { bytes, filename, mimeType ->
                _uiState.update { it.copy(recordingSide = null, statusMessage = "Transcription serveur...") }
                viewModelScope.launch {
                    try {
                        val transcript = withAuthRetry { token ->
                            api.transcribeAudio(
                                serverUrl = _uiState.value.settings.serverUrl,
                                token = token,
                                audioBytes = bytes,
                                filename = filename,
                                mimeType = mimeType,
                                languageKey = listenLang.key
                            )
                        }
                        if (transcript.isNotBlank()) {
                            translateText(transcript, side)
                        } else {
                            _uiState.update { it.copy(statusMessage = "Aucune parole reconnue.", isStatusError = true) }
                        }
                    } catch (e: Exception) {
                        _uiState.update {
                            it.copy(
                                statusMessage = "Erreur transcription : ${e.message}",
                                isStatusError = true
                            )
                        }
                    }
                }
            },
            onFallbackToAudioRecorder = { msg ->
                _uiState.update { it.copy(statusMessage = "$msg (appuyez pour envoyer)") }
            },
            onError = { errMsg ->
                _uiState.update {
                    it.copy(
                        recordingSide = null,
                        statusMessage = errMsg,
                        isStatusError = true
                    )
                }
            }
        )
    }

    fun sendMyTypedMessage() {
        val text = _uiState.value.myInputText.trim()
        if (text.isEmpty() || _uiState.value.isTranslating) return
        _uiState.update { it.copy(myInputText = "") }
        translateText(text, SpeakerSide.ME)
    }

    private fun translateText(text: String, side: SpeakerSide) {
        val s = _uiState.value.settings
        val srcKey = if (side == SpeakerSide.ME) s.myLangKey else s.partnerLangKey
        val tgtKey = if (side == SpeakerSide.ME) s.partnerLangKey else s.myLangKey
        if (srcKey == tgtKey) {
            _uiState.update {
                it.copy(statusMessage = "Choisissez deux langues différentes.", isStatusError = true)
            }
            return
        }

        val srcLang = getLanguage(srcKey)
        val tgtLang = getLanguage(tgtKey)
        val activeModel = s.selectedModel.ifBlank { _uiState.value.resolvedHaikuModel }
        val draftId = "tr-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(5)}"
        val draft = TranslationTurn(
            id = draftId,
            speakerSide = side,
            sourceLangKey = srcLang.key,
            sourceLabel = srcLang.label,
            sourceRtl = srcLang.isRtl,
            sourceText = text,
            targetLangKey = tgtLang.key,
            targetLabel = tgtLang.label,
            targetRtl = tgtLang.isRtl,
            translatedText = "⏳ Traduction en direct...",
            modelUsed = activeModel,
            ttsLang = tgtLang.speechCode
        )

        _uiState.update { state ->
            state.copy(
                isTranslating = true,
                statusMessage = "Traduction ($activeModel)...",
                isStatusError = false,
                partnerCard = if (side == SpeakerSide.ME) draft else state.partnerCard,
                myCard = if (side == SpeakerSide.PARTNER) draft else state.myCard
            )
        }

        viewModelScope.launch {
            try {
                val recentPairs = _uiState.value.history.take(2).reversed().map {
                    it.sourceText to it.translatedText
                }
                val result = withAuthRetry { token ->
                    api.streamTranslate(
                        serverUrl = _uiState.value.settings.serverUrl,
                        token = token,
                        text = text,
                        sourceLang = srcLang.key,
                        targetLang = tgtLang.key,
                        model = activeModel,
                        speedMode = s.speedMode,
                        registerMode = s.registerMode,
                        recentHistory = recentPairs,
                        onMetaModel = { used ->
                            _uiState.update { st ->
                                val updatedDraft = (if (side == SpeakerSide.ME) st.partnerCard else st.myCard)
                                    ?.copy(modelUsed = used)
                                st.copy(
                                    partnerCard = if (side == SpeakerSide.ME) updatedDraft else st.partnerCard,
                                    myCard = if (side == SpeakerSide.PARTNER) updatedDraft else st.myCard
                                )
                            }
                        },
                        onDelta = { liveTxt ->
                            _uiState.update { st ->
                                val updatedDraft = (if (side == SpeakerSide.ME) st.partnerCard else st.myCard)
                                    ?.copy(translatedText = liveTxt)
                                st.copy(
                                    partnerCard = if (side == SpeakerSide.ME) updatedDraft else st.partnerCard,
                                    myCard = if (side == SpeakerSide.PARTNER) updatedDraft else st.myCard
                                )
                            }
                        }
                    )
                }

                val finalTurn = draft.copy(
                    translatedText = result.translatedText.ifBlank { draft.translatedText },
                    transliteration = result.transliteration,
                    modelUsed = result.modelUsed.ifBlank { activeModel },
                    latencyMs = result.latencyMs,
                    ttsLang = result.ttsLang.ifBlank { tgtLang.speechCode }
                )

                val newHistory = (listOf(finalTurn) + _uiState.value.history).take(30)
                store.saveHistory(newHistory)

                val secTxt = if (finalTurn.latencyMs > 0) {
                    " (${String.format("%.1f", finalTurn.latencyMs / 1000.0)}s)"
                } else ""

                _uiState.update { st ->
                    st.copy(
                        isTranslating = false,
                        partnerCard = if (side == SpeakerSide.ME) finalTurn else st.partnerCard,
                        myCard = if (side == SpeakerSide.PARTNER) finalTurn else st.myCard,
                        history = newHistory,
                        statusMessage = "Traduit avec ${finalTurn.modelUsed}$secTxt",
                        isStatusError = false
                    )
                }

                if (_uiState.value.settings.autoSpeak) {
                    playOrTogglePause(finalTurn, forceReplay = true)
                }
            } catch (e: Exception) {
                _uiState.update { st ->
                    st.copy(
                        isTranslating = false,
                        myInputText = if (side == SpeakerSide.ME && st.myInputText.isBlank()) text else st.myInputText,
                        statusMessage = "Erreur : ${e.message}",
                        isStatusError = true
                    )
                }
            }
        }
    }

    fun playOrTogglePause(turn: TranslationTurn, forceReplay: Boolean = false) {
        val st = _uiState.value
        val rate = st.settings.speechRate

        if (st.activePlayerTurnId == turn.id && !forceReplay) {
            if (activeUsesMp3) {
                if (st.playerState == PlayerState.PLAYING && voiceManager.pauseMp3()) {
                    _uiState.update { it.copy(playerState = PlayerState.PAUSED, statusMessage = "Audio en pause.") }
                    return
                }
                if ((st.playerState == PlayerState.PAUSED || st.playerState == PlayerState.ENDED) &&
                    voiceManager.resumeMp3(rate)
                ) {
                    _uiState.update { it.copy(playerState = PlayerState.PLAYING, statusMessage = "Reprise de la lecture...") }
                    return
                }
            } else {
                if (st.playerState == PlayerState.PLAYING) {
                    voiceManager.stopAudioPlayback()
                    _uiState.update { it.copy(playerState = PlayerState.PAUSED, statusMessage = "Lecture mise en pause.") }
                    return
                }
            }
        }

        if (st.activePlayerTurnId == turn.id && forceReplay && activeUsesMp3) {
            if (voiceManager.repeatMp3(rate)) {
                _uiState.update { it.copy(playerState = PlayerState.PLAYING, statusMessage = "Répétition de la traduction...") }
                return
            }
        }

        stopAudio()
        _uiState.update {
            it.copy(
                activePlayerTurnId = turn.id,
                playerState = PlayerState.LOADING
            )
        }

        val voicePref = st.settings.voiceMode
        if (voicePref == "browser") {
            activeUsesMp3 = false
            voiceManager.speakInstantAndroid(
                text = turn.translatedText,
                bcp47Lang = turn.ttsLang,
                speechRate = rate,
                onStart = {
                    _uiState.update { it.copy(playerState = PlayerState.PLAYING, statusMessage = "Lecture orale...") }
                },
                onDone = {
                    _uiState.update { it.copy(playerState = PlayerState.ENDED, statusMessage = "Lecture terminée.") }
                },
                onUnavailable = {
                    // Si la langue locale manque sur le téléphone, bascule automatiquement sur le TTS serveur
                    playViaServerTts(turn)
                }
            )
        } else {
            playViaServerTts(turn)
        }
    }

    private fun playViaServerTts(turn: TranslationTurn) {
        val voice = _uiState.value.settings.voiceMode.let { if (it == "browser") "alloy" else it }
        val rate = _uiState.value.settings.speechRate
        viewModelScope.launch {
            try {
                val bytes = mp3Cache[turn.id] ?: withAuthRetry { token ->
                    api.fetchServerTts(
                        serverUrl = _uiState.value.settings.serverUrl,
                        token = token,
                        text = turn.translatedText,
                        voice = voice
                    )
                }.also { mp3Cache[turn.id] = it }

                activeUsesMp3 = true
                voiceManager.playMp3Bytes(
                    bytes = bytes,
                    speechRate = rate,
                    onPreparedPlay = {
                        _uiState.update { it.copy(playerState = PlayerState.PLAYING, statusMessage = "Lecture audio serveur...") }
                    },
                    onDone = {
                        _uiState.update { it.copy(playerState = PlayerState.ENDED, statusMessage = "Lecture terminée.") }
                    },
                    onError = { err ->
                        _uiState.update { it.copy(playerState = PlayerState.IDLE, statusMessage = err, isStatusError = true) }
                    }
                )
            } catch (e: Exception) {
                activeUsesMp3 = false
                _uiState.update {
                    it.copy(
                        playerState = PlayerState.IDLE,
                        statusMessage = "Voix indisponible (${e.message ?: "erreur"}).",
                        isStatusError = true
                    )
                }
            }
        }
    }

    fun stopAudio() {
        voiceManager.stopAudioPlayback()
        activeUsesMp3 = false
        _uiState.update { it.copy(playerState = PlayerState.IDLE) }
    }

    fun clearHistory() {
        stopAudio()
        mp3Cache.clear()
        store.saveHistory(emptyList())
        _uiState.update {
            it.copy(
                history = emptyList(),
                partnerCard = null,
                myCard = null,
                statusMessage = "Historique effacé.",
                isStatusError = false
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
    }
}

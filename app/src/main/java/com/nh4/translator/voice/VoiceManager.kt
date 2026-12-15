package com.nh4.translator.voice

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale
import java.util.UUID

class VoiceManager(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null
    private var mediaRecorder: MediaRecorder? = null
    private var recordedAudioFile: File? = null
    private var usingMediaRecorder = false

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var cachedMp3File: File? = null

    private var onTtsStart: (() -> Unit)? = null
    private var onTtsDone: (() -> Unit)? = null
    private var onTtsError: ((String) -> Unit)? = null

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
            if (ttsReady) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post { onTtsStart?.invoke() }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post { onTtsDone?.invoke() }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post { onTtsError?.invoke("Synthèse vocale Android indisponible") }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        mainHandler.post { onTtsError?.invoke("Erreur TTS ($errorCode)") }
                    }
                })
            }
        }
    }

    fun startSpeechCapture(
        speechLocale: String,
        onPartial: (String) -> Unit,
        onFinalText: (String) -> Unit,
        onAudioRecorded: (ByteArray, String, String) -> Unit,
        onFallbackToAudioRecorder: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            stopSpeechCaptureInternal(discardAudio = true)

            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                startAudioRecorderInternal(
                    onAudioRecorded = onAudioRecorded,
                    onError = onError
                )
                onFallbackToAudioRecorder("Enregistrement audio serveur...")
                return@post
            }

            try {
                usingMediaRecorder = false
                val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                speechRecognizer = recognizer

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}

                    override fun onPartialResults(partialResults: Bundle?) {
                        val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = list?.firstOrNull()?.trim().orEmpty()
                        if (text.isNotEmpty()) onPartial(text)
                    }

                    override fun onResults(results: Bundle?) {
                        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = list?.firstOrNull()?.trim().orEmpty()
                        destroyRecognizerOnly()
                        if (text.isNotEmpty()) {
                            onFinalText(text)
                        } else {
                            onError("Aucune parole détectée.")
                        }
                    }

                    override fun onError(error: Int) {
                        destroyRecognizerOnly()
                        val shouldFallbackStt = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                            error == SpeechRecognizer.ERROR_NETWORK ||
                            error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                        if (shouldFallbackStt) {
                            startAudioRecorderInternal(
                                onAudioRecorded = onAudioRecorded,
                                onError = onError
                            )
                            onFallbackToAudioRecorder("Reconnaissance vocale serveur activée...")
                        } else if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                            onError("Aucune parole détectée.")
                        } else {
                            onError("Erreur micro Android ($error)")
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLocale)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }
                recognizer.startListening(intent)
            } catch (_: Exception) {
                destroyRecognizerOnly()
                startAudioRecorderInternal(onAudioRecorded = onAudioRecorded, onError = onError)
                onFallbackToAudioRecorder("Enregistrement audio serveur...")
            }
        }
    }

    private var activeAudioCallback: ((ByteArray, String, String) -> Unit)? = null

    private fun startAudioRecorderInternal(
        onAudioRecorded: (ByteArray, String, String) -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val outFile = File(appContext.cacheDir, "nh4_capture_${System.currentTimeMillis()}.m4a")
            recordedAudioFile = outFile
            activeAudioCallback = onAudioRecorded

            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(16000)
            mr.setAudioEncodingBitRate(48000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()
            mediaRecorder = mr
            usingMediaRecorder = true
        } catch (e: Exception) {
            usingMediaRecorder = false
            onError("Impossible de démarrer le micro : ${e.message ?: "erreur"}")
        }
    }

    fun stopSpeechCapture() {
        mainHandler.post {
            if (usingMediaRecorder) {
                stopAudioRecorderAndDeliver()
            } else {
                try {
                    speechRecognizer?.stopListening()
                } catch (_: Exception) {
                    destroyRecognizerOnly()
                }
            }
        }
    }

    private fun stopAudioRecorderAndDeliver() {
        val mr = mediaRecorder
        val file = recordedAudioFile
        val cb = activeAudioCallback
        mediaRecorder = null
        recordedAudioFile = null
        activeAudioCallback = null
        usingMediaRecorder = false
        try {
            mr?.stop()
        } catch (_: Exception) {
        }
        try {
            mr?.release()
        } catch (_: Exception) {
        }
        if (file != null && file.exists() && file.length() > 400 && cb != null) {
            val bytes = file.readBytes()
            file.delete()
            cb(bytes, "speech.m4a", "audio/mp4")
        } else {
            file?.delete()
        }
    }

    private fun stopSpeechCaptureInternal(discardAudio: Boolean) {
        destroyRecognizerOnly()
        if (mediaRecorder != null) {
            try { mediaRecorder?.stop() } catch (_: Exception) {}
            try { mediaRecorder?.release() } catch (_: Exception) {}
            mediaRecorder = null
        }
        if (discardAudio) {
            recordedAudioFile?.delete()
            recordedAudioFile = null
            activeAudioCallback = null
        }
        usingMediaRecorder = false
    }

    private fun destroyRecognizerOnly() {
        try { speechRecognizer?.cancel() } catch (_: Exception) {}
        try { speechRecognizer?.destroy() } catch (_: Exception) {}
        speechRecognizer = null
    }

    fun speakInstantAndroid(
        text: String,
        bcp47Lang: String,
        speechRate: Float,
        onStart: () -> Unit,
        onDone: () -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        stopAudioPlayback()
        val engine = tts
        if (!ttsReady || engine == null) {
            onUnavailable("Moteur vocal Android non prêt")
            return
        }

        val primaryLocale = Locale.forLanguageTag(bcp47Lang)
        var res = engine.setLanguage(primaryLocale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            val langOnly = bcp47Lang.substringBefore("-")
            res = engine.setLanguage(Locale.forLanguageTag(langOnly))
        }
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            onUnavailable("Langue vocale $bcp47Lang absente sur le téléphone")
            return
        }

        engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.6f))
        onTtsStart = onStart
        onTtsDone = onDone
        onTtsError = onUnavailable

        val utteranceId = UUID.randomUUID().toString()
        val code = engine.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (code != TextToSpeech.SUCCESS) {
            onUnavailable("Échec lecture vocale Android")
        }
    }

    fun playMp3Bytes(
        bytes: ByteArray,
        speechRate: Float,
        onPreparedPlay: () -> Unit,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        stopAudioPlayback()
        try {
            val file = File(appContext.cacheDir, "nh4_tts_play.mp3")
            file.writeBytes(bytes)
            cachedMp3File = file

            val mp = MediaPlayer()
            mp.setDataSource(file.absolutePath)
            mp.setOnPreparedListener { player ->
                try {
                    player.playbackParams = PlaybackParams().setSpeed(speechRate.coerceIn(0.6f, 1.6f))
                } catch (_: Exception) {
                }
                player.start()
                onPreparedPlay()
            }
            mp.setOnCompletionListener {
                onDone()
            }
            mp.setOnErrorListener { _, _, _ ->
                onError("Lecture audio MP3 impossible")
                true
            }
            mediaPlayer = mp
            mp.prepareAsync()
        } catch (e: Exception) {
            onError("Erreur audio : ${e.message ?: "inconnue"}")
        }
    }

    fun pauseMp3(): Boolean {
        val mp = mediaPlayer ?: return false
        return try {
            if (mp.isPlaying) {
                mp.pause()
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun resumeMp3(speechRate: Float): Boolean {
        val mp = mediaPlayer ?: return false
        return try {
            try {
                mp.playbackParams = PlaybackParams().setSpeed(speechRate.coerceIn(0.6f, 1.6f))
            } catch (_: Exception) {
            }
            mp.start()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun repeatMp3(speechRate: Float): Boolean {
        val mp = mediaPlayer ?: return false
        return try {
            mp.seekTo(0)
            try {
                mp.playbackParams = PlaybackParams().setSpeed(speechRate.coerceIn(0.6f, 1.6f))
            } catch (_: Exception) {
            }
            mp.start()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun stopAudioPlayback() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    fun release() {
        mainHandler.post {
            stopSpeechCaptureInternal(discardAudio = true)
        }
        stopAudioPlayback()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        cachedMp3File?.delete()
    }
}

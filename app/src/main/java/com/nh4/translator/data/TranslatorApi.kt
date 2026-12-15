package com.nh4.translator.data

import android.util.Base64
import com.nh4.translator.model.DEFAULT_TRANSLATOR_LANGUAGES
import com.nh4.translator.model.TranslatorConfigResult
import com.nh4.translator.model.TranslatorLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class AuthExpiredException(message: String) : IOException(message)

data class StreamTranslationDone(
    val detectedSource: String,
    val translatedText: String,
    val transliteration: String,
    val modelUsed: String,
    val latencyMs: Int,
    val ttsLang: String
)

class TranslatorApi {

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun cleanUrl(baseUrl: String): String {
        val raw = baseUrl.trim().trimEnd('/')
        return if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "http://$raw"
    }

    private fun extractError(bodyText: String, code: Int): String {
        return try {
            val obj = JSONObject(bodyText)
            obj.optString("detail")
                .ifBlank { obj.optString("erreur") }
                .ifBlank { obj.optString("message") }
                .ifBlank { "Erreur serveur ($code)" }
        } catch (_: Exception) {
            bodyText.take(200).ifBlank { "Erreur serveur ($code)" }
        }
    }

    suspend fun login(serverUrl: String, username: String, password: String): String =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().apply {
                put("username", username.trim())
                put("password", password)
            }
            val req = Request.Builder()
                .url("${cleanUrl(serverUrl)}/llm/api/auth/login")
                .addHeader("X-Requested-With", "NH4-Client")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IOException(extractError(raw, resp.code))
                }
                val obj = JSONObject(raw)
                val token = obj.optString("session_token")
                if (token.isBlank()) {
                    throw IOException("Jeton de session absent dans la réponse serveur.")
                }
                token
            }
        }

    suspend fun fetchConfig(serverUrl: String, token: String): TranslatorConfigResult =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${cleanUrl(serverUrl)}/llm/api/translator/config")
                .addHeader("Authorization", "Bearer $token")
                .addHeader("X-Requested-With", "NH4-Client")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.code == 401) throw AuthExpiredException("Session expirée")
                if (!resp.isSuccessful) throw IOException(extractError(raw, resp.code))

                val obj = JSONObject(raw)
                val langsArr = obj.optJSONArray("languages")
                val langs = mutableListOf<TranslatorLanguage>()
                if (langsArr != null && langsArr.length() > 0) {
                    for (i in 0 until langsArr.length()) {
                        val l = langsArr.optJSONObject(i) ?: continue
                        langs.add(
                            TranslatorLanguage(
                                key = l.optString("key"),
                                label = l.optString("label"),
                                speechCode = l.optString("speech_code", "fr-FR"),
                                isRtl = l.optString("dir", "ltr") == "rtl"
                            )
                        )
                    }
                }
                val availArr = obj.optJSONArray("available_models")
                val models = mutableListOf<String>()
                if (availArr != null) {
                    for (i in 0 until availArr.length()) {
                        val m = availArr.optString(i).trim()
                        if (m.isNotEmpty()) models.add(m)
                    }
                }
                val haiku = resolveHaiku45Model(models)
                val rec = haiku.ifBlank { obj.optString("recommended_model", "claude-haiku-4-5") }

                TranslatorConfigResult(
                    languages = langs.ifEmpty { DEFAULT_TRANSLATOR_LANGUAGES },
                    availableModels = models,
                    recommendedModel = rec
                )
            }
        }

    fun resolveHaiku45Model(availableModels: List<String>): String {
        val exact45 = Regex("haiku.*4[._-]?5|4[._-]?5.*haiku", RegexOption.IGNORE_CASE)
        availableModels.firstOrNull { exact45.containsMatchIn(it) }?.let { return it }
        availableModels.firstOrNull { it.contains("haiku", ignoreCase = true) }?.let { return it }
        return "claude-haiku-4-5"
    }

    suspend fun streamTranslate(
        serverUrl: String,
        token: String,
        text: String,
        sourceLang: String,
        targetLang: String,
        model: String,
        speedMode: String,
        registerMode: String,
        recentHistory: List<Pair<String, String>>,
        onMetaModel: (String) -> Unit,
        onDelta: (String) -> Unit
    ): StreamTranslationDone = withContext(Dispatchers.IO) {
        val histArr = JSONArray()
        recentHistory.takeLast(2).forEach { (src, tgt) ->
            histArr.put(JSONObject().apply {
                put("source", src.take(120))
                put("target", tgt.take(120))
            })
        }

        val payload = JSONObject().apply {
            put("text", text)
            put("source_lang", sourceLang)
            put("target_lang", targetLang)
            if (model.isNotBlank()) put("model", model)
            put("speed_mode", speedMode)
            put("register", registerMode)
            put("history", histArr)
        }

        val req = Request.Builder()
            .url("${cleanUrl(serverUrl)}/llm/api/translator/stream")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("X-Requested-With", "NH4-Client")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 401) throw AuthExpiredException("Session expirée")
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                throw IOException(extractError(errBody, resp.code))
            }

            if (!contentType.contains("text/event-stream")) {
                val raw = resp.body?.string().orEmpty()
                return@withContext parseSingleResponse(raw)
            }

            val source = resp.body?.source() ?: throw IOException("Flux streaming vide")
            var eventName = "message"
            val dataLines = StringBuilder()
            val rawAccum = StringBuilder()
            var lastModel = model
            var doneResult: StreamTranslationDone? = null

            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (line.isBlank()) {
                    if (dataLines.isNotEmpty()) {
                        val jsonStr = dataLines.toString().trim()
                        dataLines.clear()
                        try {
                            val obj = JSONObject(jsonStr)
                            when (eventName) {
                                "meta" -> {
                                    val m = obj.optString("model")
                                    if (m.isNotBlank()) {
                                        lastModel = m
                                        onMetaModel(m)
                                    }
                                }
                                "delta" -> {
                                    val chunk = obj.optString("c")
                                    if (chunk.isNotEmpty()) {
                                        rawAccum.append(chunk)
                                        val live = extractStreamDisplay(rawAccum.toString())
                                        if (live.isNotEmpty()) onDelta(live)
                                    }
                                }
                                "error" -> {
                                    throw IOException(obj.optString("detail", "Erreur streaming"))
                                }
                                "done" -> {
                                    doneResult = StreamTranslationDone(
                                        detectedSource = obj.optString("detected_source"),
                                        translatedText = obj.optString("translated_text"),
                                        transliteration = obj.optString("transliteration"),
                                        modelUsed = obj.optString("model_used", lastModel),
                                        latencyMs = obj.optInt("latency_ms", 0),
                                        ttsLang = obj.optString("tts_lang", "fr-FR")
                                    )
                                }
                            }
                        } catch (e: IOException) {
                            throw e
                        } catch (_: Exception) {
                        }
                        eventName = "message"
                    }
                    continue
                }
                if (line.startsWith("event:")) {
                    eventName = line.removePrefix("event:").trim()
                } else if (line.startsWith("data:")) {
                    dataLines.append(line.removePrefix("data:").trim())
                }
            }

            doneResult ?: StreamTranslationDone(
                detectedSource = "",
                translatedText = extractStreamDisplay(rawAccum.toString()),
                transliteration = "",
                modelUsed = lastModel,
                latencyMs = 0,
                ttsLang = "fr-FR"
            )
        }
    }

    suspend fun transcribeAudio(
        serverUrl: String,
        token: String,
        audioBytes: ByteArray,
        filename: String,
        mimeType: String,
        languageKey: String
    ): String = withContext(Dispatchers.IO) {
        val b64 = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
        val payload = JSONObject().apply {
            put("audio_b64", b64)
            put("filename", filename)
            put("mime_type", mimeType)
            put("language", languageKey)
        }
        val req = Request.Builder()
            .url("${cleanUrl(serverUrl)}/llm/api/translator/stt")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("X-Requested-With", "NH4-Client")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (resp.code == 401) throw AuthExpiredException("Session expirée")
            if (!resp.isSuccessful) throw IOException(extractError(raw, resp.code))
            val obj = JSONObject(raw)
            obj.optString("text").trim()
        }
    }

    suspend fun fetchServerTts(
        serverUrl: String,
        token: String,
        text: String,
        voice: String
    ): ByteArray = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("text", text.take(4000))
            put("voice", voice)
            put("timeout", 12)
        }
        val req = Request.Builder()
            .url("${cleanUrl(serverUrl)}/llm/api/tts")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("X-Requested-With", "NH4-Client")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 401) throw AuthExpiredException("Session expirée")
            if (!resp.isSuccessful) {
                val err = resp.body?.string().orEmpty()
                throw IOException(extractError(err, resp.code))
            }
            resp.body?.bytes() ?: throw IOException("Audio TTS vide")
        }
    }

    private fun parseSingleResponse(raw: String): StreamTranslationDone {
        val obj = JSONObject(raw)
        return StreamTranslationDone(
            detectedSource = obj.optString("detected_source"),
            translatedText = obj.optString("translated_text"),
            transliteration = obj.optString("transliteration"),
            modelUsed = obj.optString("model_used"),
            latencyMs = obj.optInt("latency_ms", 0),
            ttsLang = obj.optString("tts_lang", "fr-FR")
        )
    }

    private fun extractStreamDisplay(rawText: String): String {
        var txt = rawText.replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "")
        val openIdx = txt.indexOf("<think>", ignoreCase = true)
        if (openIdx != -1) txt = txt.substring(0, openIdx)
        txt = txt.replace(Regex("^```(?:json|text|txt)?\\s*", RegexOption.IGNORE_CASE), "").trimStart()
        val phonMatch = Regex("\\n\\s*PHON\\s*:", RegexOption.IGNORE_CASE).find(txt)
        if (phonMatch != null) {
            txt = txt.substring(0, phonMatch.range.first)
        }
        return txt.replace(Regex("^\\s*TRAD\\s*:\\s*", RegexOption.IGNORE_CASE), "").trim()
    }
}

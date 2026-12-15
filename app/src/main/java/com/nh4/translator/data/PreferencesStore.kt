package com.nh4.translator.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.nh4.translator.model.AppSettings
import com.nh4.translator.model.SpeakerSide
import com.nh4.translator.model.TranslationTurn
import org.json.JSONArray
import org.json.JSONObject

class PreferencesStore(context: Context) {

    private val prefs: SharedPreferences = createSecurePrefs(context.applicationContext)

    private fun createSecurePrefs(ctx: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(ctx)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                ctx,
                "nh4_translator_secure_prefs",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            ctx.getSharedPreferences("nh4_translator_fallback_prefs", Context.MODE_PRIVATE)
        }
    }

    fun loadSettings(): AppSettings {
        return AppSettings(
            serverUrl = prefs.getString("server_url", "http://89.187.7.4:2045") ?: "http://89.187.7.4:2045",
            username = prefs.getString("username", "") ?: "",
            password = prefs.getString("password", "") ?: "",
            sessionToken = prefs.getString("session_token", "") ?: "",
            myLangKey = prefs.getString("my_lang", "fr") ?: "fr",
            partnerLangKey = prefs.getString("partner_lang", "ar-tn") ?: "ar-tn",
            selectedModel = prefs.getString("selected_model", "") ?: "",
            speedMode = prefs.getString("speed_mode", "fast") ?: "fast",
            registerMode = prefs.getString("register_mode", "oral") ?: "oral",
            voiceMode = prefs.getString("voice_mode", "browser") ?: "browser",
            speechRate = prefs.getFloat("speech_rate", 1.0f),
            autoSpeak = prefs.getBoolean("auto_speak", true),
            faceToFaceRotated = prefs.getBoolean("face_to_face_rotated", true)
        )
    }

    fun saveSettings(s: AppSettings) {
        prefs.edit()
            .putString("server_url", s.serverUrl.trim().trimEnd('/'))
            .putString("username", s.username.trim())
            .putString("password", s.password)
            .putString("session_token", s.sessionToken)
            .putString("my_lang", s.myLangKey)
            .putString("partner_lang", s.partnerLangKey)
            .putString("selected_model", s.selectedModel)
            .putString("speed_mode", s.speedMode)
            .putString("register_mode", s.registerMode)
            .putString("voice_mode", s.voiceMode)
            .putFloat("speech_rate", s.speechRate)
            .putBoolean("auto_speak", s.autoSpeak)
            .putBoolean("face_to_face_rotated", s.faceToFaceRotated)
            .apply()
    }

    fun clearSession() {
        prefs.edit()
            .remove("session_token")
            .remove("password")
            .apply()
    }

    fun loadHistory(): List<TranslationTurn> {
        val raw = prefs.getString("history_json", "[]") ?: "[]"
        val out = mutableListOf<TranslationTurn>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val side = if (obj.optString("side") == "PARTNER") SpeakerSide.PARTNER else SpeakerSide.ME
                out.add(
                    TranslationTurn(
                        id = obj.optString("id"),
                        speakerSide = side,
                        sourceLangKey = obj.optString("sourceLangKey"),
                        sourceLabel = obj.optString("sourceLabel"),
                        sourceRtl = obj.optBoolean("sourceRtl", false),
                        sourceText = obj.optString("sourceText"),
                        targetLangKey = obj.optString("targetLangKey"),
                        targetLabel = obj.optString("targetLabel"),
                        targetRtl = obj.optBoolean("targetRtl", false),
                        translatedText = obj.optString("translatedText"),
                        transliteration = obj.optString("transliteration"),
                        modelUsed = obj.optString("modelUsed"),
                        latencyMs = obj.optInt("latencyMs", 0),
                        ttsLang = obj.optString("ttsLang", "fr-FR"),
                        timestampMs = obj.optLong("timestampMs", 0L)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun saveHistory(items: List<TranslationTurn>) {
        val arr = JSONArray()
        items.take(30).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("side", item.speakerSide.name)
                    put("sourceLangKey", item.sourceLangKey)
                    put("sourceLabel", item.sourceLabel)
                    put("sourceRtl", item.sourceRtl)
                    put("sourceText", item.sourceText)
                    put("targetLangKey", item.targetLangKey)
                    put("targetLabel", item.targetLabel)
                    put("targetRtl", item.targetRtl)
                    put("translatedText", item.translatedText)
                    put("transliteration", item.transliteration)
                    put("modelUsed", item.modelUsed)
                    put("latencyMs", item.latencyMs)
                    put("ttsLang", item.ttsLang)
                    put("timestampMs", item.timestampMs)
                }
            )
        }
        prefs.edit().putString("history_json", arr.toString()).apply()
    }
}

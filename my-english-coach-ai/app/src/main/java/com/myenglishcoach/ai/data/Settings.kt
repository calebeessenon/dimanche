package com.myenglishcoach.ai.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class AiMode { DIRECT, BACKEND }

@Serializable
enum class AudioRoute { AUTO, SPEAKER, BLUETOOTH }

@Serializable
enum class VoiceGender { FEMALE, MALE }

/** Modèles proposés ; prix en dollars par million de jetons (relevé de décembre 2026). */
enum class ClaudeModel(val id: String, val label: String, val inputPrice: Double, val outputPrice: Double, val serverFallback: Boolean) {
    OPUS("claude-opus-5-6", "Opus 5.6, le plus fin", 4.0, 20.0, true),
    SONNET("claude-sonnet-5-6", "Sonnet 5.6, équilibré", 2.0, 10.0, true),
    HAIKU("claude-haiku-5-5", "Haiku 5.5, le moins cher", 0.1, 0.5, false);

    companion object {
        fun byId(id: String) = entries.firstOrNull { it.id == id } ?: OPUS
    }
}

@Serializable
data class Settings(
    val onboarded: Boolean = false,
    val name: String = "",
    val level: String? = null,
    val startDay: Int = 1,
    val minutesPerDay: Int = 60,
    val gender: VoiceGender = VoiceGender.FEMALE,
    val femaleVoice: String? = null,
    val maleVoice: String? = null,
    val speed: Float = 0.9f,
    val handsFree: Boolean = true,
    val speakFrench: Boolean = true,
    val patienceMs: Int = 1800,
    val audioRoute: AudioRoute = AudioRoute.AUTO,
    val aiMode: AiMode = AiMode.DIRECT,
    val backendUrl: String = "",
    val model: String = ClaudeModel.OPUS.id,
    val azureRegion: String = "",
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private val state = MutableStateFlow(load())
    val flow: StateFlow<Settings> = state.asStateFlow()
    val current: Settings get() = state.value

    private fun load(): Settings = prefs.getString(KEY, null)
        ?.let { runCatching { json.decodeFromString<Settings>(it) }.getOrNull() }
        ?: Settings()

    @Synchronized
    fun update(transform: (Settings) -> Settings) {
        val next = transform(state.value)
        prefs.edit().putString(KEY, json.encodeToString(next)).apply()
        state.value = next
    }

    private companion object {
        const val KEY = "json"
    }
}

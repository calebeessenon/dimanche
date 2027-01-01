package com.myenglishcoach.ai.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myenglishcoach.ai.BuildConfig
import com.myenglishcoach.ai.ai.AiException
import com.myenglishcoach.ai.ai.ConversationContext
import com.myenglishcoach.ai.ai.backendEndpoint
import com.myenglishcoach.ai.data.AiMode
import com.myenglishcoach.ai.data.AudioRoute
import com.myenglishcoach.ai.data.ClaudeModel
import com.myenglishcoach.ai.data.Secret
import com.myenglishcoach.ai.data.VoiceGender
import com.myenglishcoach.ai.domain.LEVELS
import com.myenglishcoach.ai.domain.Scenarios
import com.myenglishcoach.ai.ui.BigButton
import com.myenglishcoach.ai.ui.LocalContainer
import com.myenglishcoach.ai.ui.Muted
import com.myenglishcoach.ai.ui.Notice
import com.myenglishcoach.ai.ui.Panel
import com.myenglishcoach.ai.ui.PickChip
import com.myenglishcoach.ai.ui.ScrollScreen
import com.myenglishcoach.ai.ui.SoftButton
import com.myenglishcoach.ai.ui.rememberAudio
import com.myenglishcoach.ai.voice.AzurePronunciation
import com.myenglishcoach.ai.voice.SpeakerStatus
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(back: () -> Unit) {
    val app = LocalContainer.current
    val s by app.settings.flow.collectAsStateWithLifecycle()
    ScrollScreen("Paramètres", back) {
        TeacherSettings()
        Group("Voix et écoute") { VoiceQuickSettings {} ; VoicePicker() }
        PhoneticEngineSettings()
        Group("Mon programme") {
            OutlinedTextField(s.name, { v -> app.settings.update { it.copy(name = v.take(30)) } }, Modifier.fillMaxWidth(), label = { Text("Prénom") }, singleLine = true)
            Text("Niveau")
            Chips(LEVELS, s.level ?: "A1", { it }) { v -> app.settings.update { it.copy(level = v) } }
            Text("Temps par jour")
            Chips(listOf(30, 45, 60, 75, 90), s.minutesPerDay, { "$it min" }) { v -> app.settings.update { it.copy(minutesPerDay = v) } }
            Text("Jour de départ : ${s.startDay}")
            Slider(s.startDay.toFloat(), { v -> app.settings.update { it.copy(startDay = v.roundToInt()) } }, valueRange = 1f..90f)
        }
        Muted("Version ${BuildConfig.VERSION_NAME}. Cours, historique et progression restent sur ce téléphone. Pendant une conversation, la transcription est envoyée à l'IA ; ta voix est traitée par la reconnaissance vocale du téléphone.")
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) = Panel {
    Text(title, style = MaterialTheme.typography.titleLarge)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> PickChip(o == selected, { onPick(o) }, { Text(label(o)) }) }
    }

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }

/** La clé enregistrée n'est jamais réaffichée. */
@Composable
private fun SecretField(secret: Secret, label: String, valid: (String) -> String? = { null }, onSaved: () -> Unit = {}) {
    val store = LocalContainer.current.secrets
    var saved by remember(secret) { mutableStateOf(store.get(secret) != null) }
    var text by remember(secret) { mutableStateOf("") }
    var problem by remember(secret) { mutableStateOf<String?>(null) }
    if (saved) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$label enregistrée et chiffrée", Modifier.weight(1f))
            SoftButton("Remplacer") { store.put(secret, null); saved = false; onSaved() }
        }
    } else {
        OutlinedTextField(
            text, { text = it; problem = null }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            isError = problem != null, supportingText = problem?.let { { Text(it) } },
        )
        SoftButton("Enregistrer", enabled = text.isNotBlank()) {
            problem = valid(text.trim())
            if (problem == null) { store.put(secret, text.trim()); text = ""; saved = true; onSaved() }
        }
    }
}

@Composable
private fun TeacherSettings() {
    val app = LocalContainer.current
    val s by app.settings.flow.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var version by remember { mutableStateOf(0) }
    Group("Professeur IA") {
        Chips(AiMode.entries, s.aiMode, { if (it == AiMode.DIRECT) "Ma clé API" else "Mon backend" }) { v -> app.settings.update { it.copy(aiMode = v) }; result = null }
        if (s.aiMode == AiMode.DIRECT) {
            Muted("Crée une clé sur platform.claude.com, puis colle-la ici. Elle est chiffrée sur ce téléphone et envoyée uniquement à Anthropic. Fixe aussi une limite de dépense sur leur site.")
            SecretField(Secret.CLAUDE_KEY, "Clé API Claude", { if (it.startsWith("sk-ant-")) null else "Une clé Claude commence par sk-ant-." }) { version++; result = null }
        } else {
            var url by rememberSaveable { mutableStateOf(s.backendUrl) }
            OutlinedTextField(
                url, { v -> url = v.trim(); app.settings.update { it.copy(backendUrl = v.trim()) } }, Modifier.fillMaxWidth(), label = { Text("Adresse du backend") }, singleLine = true,
                placeholder = { Text("https://coach.exemple.workers.dev") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                isError = url.isNotBlank() && backendEndpoint(url, "v1") == null, supportingText = { Text("L'adresse doit commencer par https://") },
            )
            SecretField(Secret.BACKEND_TOKEN, "Clé d'accès du backend") { version++; result = null }
        }
        Text("Modèle")
        ClaudeModel.entries.forEach { m ->
            Row(Modifier.fillMaxWidth().clickable { app.settings.update { it.copy(model = m.id) } }.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RadioButton(s.model == m.id, null)
                Column {
                    Text(m.label)
                    Muted("${price(m.inputPrice)} \$ en entrée, ${price(m.outputPrice)} \$ en sortie, par million de jetons")
                }
            }
        }
        version
        BigButton(if (busy) "Test en cours" else "Tester la connexion", enabled = app.aiReady() && !busy) {
            busy = true
            scope.launch {
                result = try {
                    val turn = app.coach.converse(ConversationContext(s.name, s.level ?: "A1", Scenarios.byId(Scenarios.FREE).brief, emptyList(), emptyList()), emptyList())
                    app.speaker.speak(turn.reply)
                    true to "Le professeur a répondu : ${turn.reply}"
                } catch (e: AiException) {
                    false to e.message.orEmpty()
                } catch (e: kotlinx.serialization.SerializationException) {
                    false to "La réponse reçue est illisible. Réessaie."
                } finally { busy = false }
            }
        }
        Muted("Ce test envoie une vraie demande, facturée au tarif du modèle choisi.")
        result?.let { (ok, text) -> Notice(text, error = !ok) }
    }
}

private fun price(v: Double) = String.format(Locale.FRANCE, if (v % 1.0 == 0.0) "%.0f" else "%.2f", v)

/** Aussi affiché pendant une conversation. */
@Composable
fun VoiceQuickSettings(onRouteChanged: () -> Unit) {
    val app = LocalContainer.current
    val s by app.settings.flow.collectAsStateWithLifecycle()
    Text("Voix britannique")
    Chips(VoiceGender.entries, s.gender, { if (it == VoiceGender.FEMALE) "Féminine" else "Masculine" }) { v -> app.settings.update { it.copy(gender = v) } }
    Text("Vitesse : ${String.format(Locale.FRANCE, "%.2f", s.speed)}")
    Slider(s.speed, { v -> app.settings.update { it.copy(speed = (v * 20).roundToInt() / 20f) } }, valueRange = 0.5f..1.3f)
    SwitchRow("Conversation mains libres", s.handsFree) { v -> app.settings.update { it.copy(handsFree = v) } }
    SwitchRow("Lire les explications en français", s.speakFrench) { v -> app.settings.update { it.copy(speakFrench = v) } }
    Text("Silence avant envoi : ${String.format(Locale.FRANCE, "%.1f", s.patienceMs / 1000f)} s")
    Slider(s.patienceMs / 1000f, { v -> app.settings.update { it.copy(patienceMs = (v * 5).roundToInt() * 200) } }, valueRange = 0.8f..4f)
    Text("Sortie audio")
    Chips(AudioRoute.entries, s.audioRoute, { when (it) { AudioRoute.AUTO -> "Automatique"; AudioRoute.SPEAKER -> "Haut-parleur"; AudioRoute.BLUETOOTH -> "Casque Bluetooth" } }) { v ->
        app.settings.update { it.copy(audioRoute = v) }
        onRouteChanged()
    }
    Muted("Automatique garde la meilleure qualité sonore. Casque Bluetooth utilise aussi le micro du casque, avec un son de type appel.")
}

private fun openSettings(context: Context, vararg actions: String) {
    for (a in actions) try {
        context.startActivity(Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return
    } catch (e: ActivityNotFoundException) {
        continue
    }
}

@Composable
private fun VoicePicker() {
    val app = LocalContainer.current
    val context = LocalContext.current
    val s by app.settings.flow.collectAsStateWithLifecycle()
    val status by app.speaker.status.collectAsStateWithLifecycle()
    val audio = rememberAudio()
    if (status == SpeakerStatus.UNAVAILABLE || status == SpeakerStatus.NO_BRITISH_VOICE) {
        Notice("Aucune voix britannique n'est installée. Installe « Services vocaux de Google », puis la voix Anglais (Royaume-Uni).", error = true)
    }
    SoftButton("Installer ou gérer les voix", icon = Icons.Rounded.OpenInNew) { openSettings(context, "com.android.settings.TTS_SETTINGS", android.provider.Settings.ACTION_SETTINGS) }
    val voices = remember(status) { app.speaker.voices() }
    if (voices.isEmpty()) return
    val chosen = if (s.gender == VoiceGender.FEMALE) s.femaleVoice else s.maleVoice
    Text("Voix utilisée pour « ${if (s.gender == VoiceGender.FEMALE) "Féminine" else "Masculine"} »")
    Muted("Touche une voix pour l'écouter et la choisir. Le genre affiché est indicatif.")
    voices.forEachIndexed { i, v ->
        val pick = {
            app.settings.update { if (it.gender == VoiceGender.FEMALE) it.copy(femaleVoice = v.id) else it.copy(maleVoice = v.id) }
            audio.run { app.speaker.preview(v.id) }
        }
        Row(Modifier.fillMaxWidth().clickable(onClick = pick).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RadioButton(chosen == v.id, null)
            val gender = when (v.gender) { VoiceGender.FEMALE -> "féminine"; VoiceGender.MALE -> "masculine"; null -> "genre inconnu" }
            Text("Voix ${i + 1}, $gender${if (v.needsNetwork) ", avec Internet" else ", hors ligne"}")
        }
    }
}

@Composable
private fun PhoneticEngineSettings() {
    val app = LocalContainer.current
    val s by app.settings.flow.collectAsStateWithLifecycle()
    Group("Moteur phonétique (facultatif)") {
        Muted("Azure Pronunciation Assessment compare ta voix au texte, son par son, en anglais britannique. Sans lui, l'application ne donne qu'une estimation.")
        if (s.aiMode == AiMode.BACKEND) SwitchRow("Clé Azure gérée par mon backend", s.azureRegion == AzurePronunciation.BACKEND_REGION) { on ->
            app.settings.update { it.copy(azureRegion = if (on) AzurePronunciation.BACKEND_REGION else "") }
        }
        if (s.azureRegion != AzurePronunciation.BACKEND_REGION || s.aiMode == AiMode.DIRECT) {
            OutlinedTextField(s.azureRegion, { v -> app.settings.update { it.copy(azureRegion = v.trim().lowercase()) } }, Modifier.fillMaxWidth(), label = { Text("Région Azure") }, placeholder = { Text("westeurope") }, singleLine = true)
            SecretField(Secret.AZURE_KEY, "Clé Azure Speech")
        }
        if (app.pronunciation.isConfigured()) Notice("Moteur phonétique configuré. Essaie-le dans Pratiquer, Shadowing.")
    }
}

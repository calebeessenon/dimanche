package com.myenglishcoach.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.myenglishcoach.ai.AppContainer
import com.myenglishcoach.ai.ai.AiException
import com.myenglishcoach.ai.ai.OralAssessment
import com.myenglishcoach.ai.data.Conversation
import com.myenglishcoach.ai.data.Writing
import com.myenglishcoach.ai.ui.BigButton
import com.myenglishcoach.ai.ui.ListRow
import com.myenglishcoach.ai.ui.LocalContainer
import com.myenglishcoach.ai.ui.Meter
import com.myenglishcoach.ai.ui.Muted
import com.myenglishcoach.ai.ui.Notice
import com.myenglishcoach.ai.ui.Panel
import com.myenglishcoach.ai.ui.ScrollScreen
import com.myenglishcoach.ai.ui.SectionTitle
import com.myenglishcoach.ai.ui.SoftButton
import com.myenglishcoach.ai.ui.coachViewModel
import com.myenglishcoach.ai.ui.rememberAudio
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private fun date(at: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.FRANCE).format(Date(at))

@Composable
fun HistoryScreen(back: () -> Unit, go: (String) -> Unit) {
    val learning = LocalContainer.current.learning
    val conversations by remember { learning.dao.conversations() }.collectAsState(emptyList())
    val writings by remember { learning.dao.writings() }.collectAsState(emptyList())
    var open by remember { mutableStateOf<Writing?>(null) }
    val shown = open
    if (shown != null) {
        androidx.activity.compose.BackHandler { open = null }
        ScrollScreen("Texte du jour ${shown.day}", { open = null }) {
            Muted(shown.task)
            val c = learning.correction(shown)
            if (c != null) WritingResult(shown.text, c) else Panel { Text(shown.text); Muted("Enregistré sans correction.") }
        }
        return
    }
    ScrollScreen("Historique", back) {
        SectionTitle("Conversations")
        if (conversations.isEmpty()) Muted("Ta première conversation apparaîtra ici, avec toutes ses corrections.")
        conversations.forEach { c -> ListRow(c.title, date(c.updatedAt) + if (c.seconds >= 60) ", ${c.seconds / 60} min" else "") { go("history/${c.id}") } }
        SectionTitle("Textes")
        if (writings.isEmpty()) Muted("Tes textes corrigés apparaîtront ici.")
        writings.forEach { w -> ListRow(w.text.lineSequence().first().take(60), date(w.at)) { open = w } }
    }
}

class HistoryDetailViewModel(private val app: AppContainer, private val id: Long) : ViewModel() {
    val messages = app.learning.dao.messagesFlow(id)
    val conversation = MutableStateFlow<Conversation?>(null)
    val assessment = MutableStateFlow<OralAssessment?>(null)
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    init { viewModelScope.launch { load() } }

    private suspend fun load() {
        conversation.value = app.learning.dao.conversation(id)
        assessment.value = conversation.value?.let(app.learning::assessment)
    }

    fun assess() {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                val a = app.coach.assess(app.settings.current.level ?: "A1", app.learning.dao.messages(id))
                app.learning.saveAssessment(id, a)
                assessment.value = a
            } catch (e: AiException) {
                error = e.message
            } catch (e: kotlinx.serialization.SerializationException) {
                error = "Le bilan reçu est illisible. Réessaie."
            } finally { busy = false }
        }
    }

    fun delete(then: () -> Unit) = viewModelScope.launch { app.learning.dao.deleteConversation(id); then() }
}

@Composable
fun HistoryDetailScreen(id: Long, back: () -> Unit, go: (String) -> Unit) {
    val vm = coachViewModel { HistoryDetailViewModel(it, id) }
    val messages by vm.messages.collectAsStateWithLifecycle(emptyList())
    val conversation by vm.conversation.collectAsStateWithLifecycle()
    val assessment by vm.assessment.collectAsStateWithLifecycle()
    val audio = rememberAudio()
    var confirm by rememberSaveable { mutableStateOf(false) }
    val c = conversation ?: return
    ScrollScreen(c.title, back, actions = { IconButton({ confirm = true }) { Icon(Icons.Rounded.Delete, "Supprimer la conversation") } }) {
        BigButton("Reprendre cette conversation", icon = Icons.Rounded.Mic) { go("call?resume=$id") }
        val a = assessment
        if (a != null) AssessmentPanel(a)
        else if (vm.busy) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { CircularProgressIndicator(); Text("Le professeur prépare ton bilan") }
        else if (messages.count { it.fromUser } >= 4) SoftButton("Demander un bilan de mon oral", Modifier.fillMaxWidth()) { vm.assess() }
        else Muted("Le bilan oral est proposé à partir de quatre réponses.")
        vm.error?.let { Notice(it, error = true) }
        messages.forEach { m ->
            if (m.fromUser) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Surface(color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, shape = MaterialTheme.shapes.medium, modifier = Modifier.padding(start = 40.dp)) { Text(m.text, Modifier.padding(12.dp)) }
            } else CoachBubble(m, { audio.say(m.text) }, { audio.say(m.corrected.ifBlank { m.text }, speed = 0.65f) })
        }
    }
    if (confirm) AlertDialog(
        { confirm = false },
        confirmButton = { TextButton({ vm.delete(back) }) { Text("Supprimer") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Annuler") } },
        title = { Text("Supprimer cette conversation ?") },
        text = { Text("Les échanges et leurs corrections seront effacés de ce téléphone.") },
    )
}

@Composable
private fun AssessmentPanel(a: OralAssessment) = Panel {
    SectionTitle("Bilan de ton oral")
    Text("Niveau montré : ${a.level}", style = MaterialTheme.typography.headlineSmall)
    listOf("Grammaire" to a.grammar, "Vocabulaire" to a.vocabulary, "Interaction" to a.interaction).forEach { (label, v) ->
        Row { Text(label, Modifier.weight(1f)); Text("$v") }
        Meter(v)
    }
    Text(a.strengthsFr)
    a.prioritiesFr.forEach { Text("- $it") }
    Muted("Estimation de l'IA à partir de la transcription. Elle ne juge ni l'accent ni la fluidité.")
}

package com.myenglishcoach.ai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.myenglishcoach.ai.content.EvalItem
import kotlin.random.Random

/** Enchaîne les questions, corrige tout de suite, puis appelle [onFinished] avec le nombre de bonnes réponses. */
@Composable
fun Quiz(items: List<EvalItem>, onFinished: (correct: Int) -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    var correct by rememberSaveable { mutableIntStateOf(0) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val item = items.getOrNull(index) ?: return
    val options = remember(index) { (item.choice.wrong + item.choice.correct).shuffled(Random(index * 31 + item.choice.question.hashCode())) }
    val audio = rememberAudio()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Muted("Question ${index + 1} sur ${items.size}")
        Meter(index * 100 / items.size)
        if (item.listen.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton("Écouter", icon = Icons.AutoMirrored.Rounded.VolumeUp) { audio.dialogue(item.listen) }
                SoftButton("Plus lentement", icon = Icons.Rounded.SlowMotionVideo) { audio.dialogue(item.listen, 0.65f) }
            }
        }
        Text(item.choice.question.replace("___", "______"), style = MaterialTheme.typography.headlineSmall)
        Choices(options, item.choice.correct, picked) {
            picked = it
            if (it == item.choice.correct) correct++
        }
        if (picked != null) {
            if (item.choice.explanation.isNotBlank()) Notice(item.choice.explanation)
            BigButton(if (index == items.lastIndex) "Voir le résultat" else "Continuer") {
                audio.stop()
                picked = null
                if (index == items.lastIndex) onFinished(correct) else index++
            }
        }
    }
}

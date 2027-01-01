package com.myenglishcoach.ai.domain

import com.myenglishcoach.ai.data.VocabCard
import kotlin.math.max
import kotlin.math.roundToInt

enum class Recall(val label: String) { AGAIN("À revoir"), HARD("Difficile"), GOOD("Bien"), EASY("Facile") }

/** Répétition espacée, variante simplifiée de SM-2. */
object Srs {
    fun review(card: VocabCard, recall: Recall, today: Long): VocabCard {
        if (recall == Recall.AGAIN) {
            return card.copy(
                repetitions = 0, intervalDays = 0, lapses = card.lapses + 1,
                ease = max(1.3, card.ease - 0.2), dueDay = today,
            )
        }
        val ease = max(1.3, card.ease + when (recall) { Recall.HARD -> -0.15; Recall.EASY -> 0.15; else -> 0.0 })
        val interval = when (card.repetitions) {
            0 -> if (recall == Recall.EASY) 3 else 1
            1 -> if (recall == Recall.HARD) 2 else if (recall == Recall.EASY) 6 else 4
            else -> {
                val factor = when (recall) { Recall.HARD -> 1.2; Recall.EASY -> ease * 1.3; else -> ease }
                max(card.intervalDays + 1, (card.intervalDays * factor).roundToInt())
            }
        }
        return card.copy(repetitions = card.repetitions + 1, intervalDays = interval, ease = ease, dueDay = today + interval)
    }

    /** Un mot est considéré comme acquis quand il a survécu à un intervalle d'une semaine. */
    fun isLearned(card: VocabCard) = card.intervalDays >= 7
}

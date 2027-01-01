package com.myenglishcoach.ai.content

import kotlin.random.Random

data class EvalItem(val listen: List<Line>, val choice: Choice)

/** Évaluation de la semaine : mots, grammaire et écoute réellement vus pendant ces sept jours. */
object WeeklyEvaluation {
    const val WEEKS = 13

    fun daysOf(week: Int): IntRange = ((week - 1) * 7 + 1)..minOf(week * 7, 90)

    fun build(content: ContentRepository, week: Int, random: Random = Random(week)): List<EvalItem> {
        return build(content, daysOf(week).map { content.day(it) }, 8, 8, 4, random)
    }

    /** Petite évaluation de fin de journée. */
    fun buildDay(content: ContentRepository, day: Int, random: Random = Random(day)): List<EvalItem> =
        build(content, listOf(content.day(day)), 4, 2, 1, random)

    private fun build(content: ContentRepository, days: List<DayPlan>, words: Int, grammar: Int, listening: Int, random: Random): List<EvalItem> {
        val pool = days.flatMap { it.words }
        val vocabularyItems = pool.shuffled(random).take(words).map { w ->
            val wrong = pool.filter { it.en != w.en && it.fr != w.fr }.shuffled(random).take(2).map { it.en }
            EvalItem(emptyList(), Choice("Comment dit-on « ${w.fr} » ?", w.en, wrong, w.example))
        }
        val grammarItems = days.map { it.grammarId }.distinct().flatMap { content.grammarLesson(it).questions }
            .shuffled(random).take(grammar).map { EvalItem(emptyList(), it) }
        val listeningItems = days.shuffled(random).take(listening).map { EvalItem(it.dialogue, it.questions.random(random)) }
        return vocabularyItems + grammarItems + listeningItems
    }
}

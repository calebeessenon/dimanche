package com.myenglishcoach.ai.domain

import com.myenglishcoach.ai.content.PlacementQuestion

val LEVELS = listOf("A1", "A2", "B1", "B2", "C1", "C2")

data class PlacementResult(val level: String, val correct: Int, val answered: Int, val startDay: Int)

/**
 * Test progressif : on passe au niveau suivant tant que les deux tiers des réponses sont justes.
 * Le niveau obtenu est le dernier réussi. Il porte sur la grammaire, les mots et l'écoute, pas sur l'oral.
 */
class PlacementTest(questions: List<PlacementQuestion>) {
    private val byLevel = LEVELS.map { level -> questions.filter { it.level == level } }
    private var levelIndex = 0
    private var position = 0
    private var correctInLevel = 0
    private var passed = -1
    private var correct = 0
    private var answered = 0
    val total = questions.size
    var finished = false
        private set

    val current: PlacementQuestion? get() = if (finished) null else byLevel[levelIndex][position]
    val answeredCount get() = answered

    fun answer(isCorrect: Boolean) {
        check(!finished)
        answered++
        if (isCorrect) { correct++; correctInLevel++ }
        position++
        if (position < byLevel[levelIndex].size) return
        val ok = correctInLevel * 3 >= byLevel[levelIndex].size * 2
        if (ok) passed = levelIndex
        if (!ok || levelIndex == LEVELS.lastIndex) finished = true
        else { levelIndex++; position = 0; correctInLevel = 0 }
    }

    fun result(): PlacementResult {
        val level = LEVELS[passed.coerceAtLeast(0)]
        return PlacementResult(level, correct, answered, startDayFor(level))
    }

    companion object {
        fun startDayFor(level: String) = when (level) { "A1" -> 1; "A2" -> 11; "B1" -> 31; else -> 61 }
    }
}

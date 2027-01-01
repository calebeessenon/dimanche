package com.myenglishcoach.ai.content

import android.content.Context

data class Word(val en: String, val ipa: String, val fr: String, val example: String, val day: Int)

/** La bonne réponse est toujours [correct] ; l'ordre d'affichage est mélangé par l'écran. */
data class Choice(val question: String, val correct: String, val wrong: List<String>, val explanation: String = "")

data class Line(val text: String, val second: Boolean)

data class DayPlan(
    val day: Int,
    val title: String,
    val objective: String,
    val speaking: String,
    val writing: String,
    val listeningTitle: String,
    val dialogue: List<Line>,
    val questions: List<Choice>,
    val words: List<Word>,
) {
    val phase get() = when { day <= 30 -> 1; day <= 60 -> 2; else -> 3 }
    val grammarId get() = (day + 1) / 2
}

data class Translation(val fr: String, val answers: List<String>)
data class Example(val en: String, val fr: String)

data class GrammarLesson(
    val id: Int,
    val title: String,
    val level: String,
    val explanation: String,
    val examples: List<Example>,
    val questions: List<Choice>,
    val translation: Translation,
)

data class SoundLesson(
    val id: String,
    val group: String,
    val symbol: String,
    val title: String,
    val explanation: String,
    val position: String,
    val words: List<Pair<String, String>>,
    val sentences: List<String>,
    val fix: String,
)

data class AccentPair(val word: String, val british: String, val american: String, val note: String)

data class PlacementQuestion(val level: String, val listen: String?, val choice: Choice)

class ContentException(message: String) : Exception(message)

/** Format texte volontairement simple (voir docs/CONTENU.md), pour pouvoir enrichir les cours sans toucher au code. */
object ContentParser {
    private fun blocks(text: String): List<List<String>> {
        val out = mutableListOf<MutableList<String>>()
        text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("//") }.forEach { line ->
            if (line.startsWith("# ")) out += mutableListOf(line.removePrefix("# "))
            else (out.lastOrNull() ?: throw ContentException("Ligne hors bloc : $line")) += line
        }
        return out
    }

    private fun fields(line: String, count: Int): List<String> {
        val parts = line.split("|").map { it.trim() }
        if (parts.size < count || parts.any { it.isEmpty() }) throw ContentException("Ligne incomplète : $line")
        return parts
    }

    private fun List<String>.one(tag: String) = filter { it.startsWith("$tag: ") }.map { it.removePrefix("$tag: ").trim() }
    private fun List<String>.required(tag: String) = one(tag).firstOrNull() ?: throw ContentException("$tag manquant : ${first()}")

    fun days(text: String): List<DayPlan> = blocks(text).map { b ->
        val (n, title, objective) = fields(b.first(), 3)
        val day = n.toInt()
        DayPlan(
            day, title, objective,
            speaking = b.required("S"), writing = b.required("W"), listeningTitle = b.required("L"),
            dialogue = b.filter { it.startsWith("A: ") || it.startsWith("B: ") }.map { Line(it.drop(3).trim(), it.startsWith("B")) },
            questions = b.one("Q").map { q -> fields(q, 4).let { Choice(it[0], it[1], it.drop(2)) } },
            words = b.one("V").map { v -> fields(v, 4).let { Word(it[0], it[1], it[2], it[3], day) } },
        )
    }

    fun grammar(text: String): List<GrammarLesson> = blocks(text).map { b ->
        val (id, title, level) = fields(b.first(), 3)
        GrammarLesson(
            id.toInt(), title, level,
            explanation = b.one("E").joinToString("\n"),
            examples = b.one("X").map { x -> fields(x, 2).let { Example(it[0], it[1]) } },
            questions = b.one("Q").map { q -> fields(q, 5).let { Choice(it[0], it[1], listOf(it[2], it[3]), it[4]) } },
            translation = fields(b.required("T"), 2).let { Translation(it[0], it.drop(1)) },
        )
    }

    fun sounds(text: String): List<SoundLesson> = blocks(text).map { b ->
        val (id, group, symbol, title) = fields(b.first(), 4)
        SoundLesson(
            id, group, symbol, title,
            explanation = b.required("E"), position = b.required("P"),
            words = b.required("M").split(";").map { m -> fields(m, 2).let { it[0] to it[1] } },
            sentences = b.one("F"), fix = b.required("C"),
        )
    }

    fun accents(text: String): List<AccentPair> = text.lineSequence().filter { it.isNotBlank() }
        .map { line -> fields(line, 4).let { AccentPair(it[0], it[1], it[2], it[3]) } }.toList()

    /** niveau | G ou phrase à écouter | question | bonne réponse | fausses réponses */
    fun placement(text: String): List<PlacementQuestion> = text.lineSequence().filter { it.isNotBlank() }
        .map { line -> fields(line, 5).let { PlacementQuestion(it[0], it[1].takeIf { l -> l != "G" }, Choice(it[2], it[3], it.drop(4))) } }.toList()
}

/** Cours embarqués : tout fonctionne hors connexion. Chargés à la demande pour un démarrage rapide. */
class ContentRepository(private val read: (String) -> String) {
    constructor(context: Context) : this({ name -> context.assets.open(name).bufferedReader().use { it.readText() } })

    val days: List<DayPlan> by lazy { (1..3).flatMap { ContentParser.days(read("days_$it.txt")) } }
    val grammar: List<GrammarLesson> by lazy { ContentParser.grammar(read("grammar.txt")) }
    val sounds: List<SoundLesson> by lazy { ContentParser.sounds(read("sounds.txt")) }
    val accents: List<AccentPair> by lazy { ContentParser.accents(read("accents.txt")) }
    val placement: List<PlacementQuestion> by lazy { ContentParser.placement(read("placement.txt")) }
    private val wordIndex: Map<String, Word> by lazy { days.flatMap { it.words }.associateBy { it.en } }
    private val ipaIndex: Map<String, String> by lazy {
        sounds.flatMap { it.words }.associate { it.first.lowercase() to it.second } + wordIndex.mapValues { it.value.ipa }.mapKeys { it.key.lowercase() }
    }

    fun day(n: Int): DayPlan = days[(n - 1).coerceIn(0, days.lastIndex)]
    fun grammarLesson(id: Int): GrammarLesson = grammar[(id - 1).coerceIn(0, grammar.lastIndex)]
    fun word(en: String): Word? = wordIndex[en]
    fun ipa(word: String): String? = ipaIndex[word.lowercase().trim { !it.isLetter() }]
    fun soundBySymbol(symbol: String): SoundLesson? = sounds.firstOrNull { it.symbol.trim('/') == symbol }
}

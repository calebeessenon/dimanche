package com.myenglishcoach.ai.domain

/** Relie un mot mal prononcé au son qui pose le plus souvent problème à un francophone. */
object SoundAdvisor {
    private val byIpa = listOf("θ", "ð", "h", "ŋ", "tʃ", "dʒ", "r", "w", "ɜː", "əʊ", "ɪ", "æ", "ʌ", "ə")

    fun difficultSound(word: String, ipa: String?): String? {
        val w = word.lowercase().trim { !it.isLetter() }
        if (ipa != null) byIpa.firstOrNull { it in ipa }?.let { return it }
        return when {
            w in VOICED_TH -> "ð"
            "th" in w -> "θ"
            w.startsWith("h") && w !in SILENT_H -> "h"
            w.endsWith("ng") || w.endsWith("nk") -> "ŋ"
            "ch" in w -> "tʃ"
            w.startsWith("j") -> "dʒ"
            w.startsWith("r") || w.startsWith("wr") -> "r"
            w.startsWith("w") -> "w"
            else -> null
        }
    }

    private val VOICED_TH = setOf(
        "the", "this", "that", "these", "those", "they", "them", "their", "there", "then", "than", "though",
        "mother", "father", "brother", "other", "another", "weather", "whether", "together", "with", "without", "rather", "either",
    )
    private val SILENT_H = setOf("hour", "hours", "honest", "honestly", "honour", "heir")
}

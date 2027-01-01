package com.myenglishcoach.ai.domain

data class WordMatch(val word: String, val ok: Boolean)
data class Comparison(val words: List<WordMatch>, val percent: Int)

/** Compare une phrase attendue à ce qui a été écrit ou compris, mot à mot. */
object TextCompare {
    private val contractions = mapOf(
        "i'm" to "i am", "you're" to "you are", "he's" to "he is", "she's" to "she is", "it's" to "it is",
        "we're" to "we are", "they're" to "they are", "isn't" to "is not", "aren't" to "are not",
        "wasn't" to "was not", "weren't" to "were not", "don't" to "do not", "doesn't" to "does not",
        "didn't" to "did not", "can't" to "cannot", "couldn't" to "could not", "won't" to "will not",
        "wouldn't" to "would not", "shouldn't" to "should not", "haven't" to "have not", "hasn't" to "has not",
        "hadn't" to "had not", "i've" to "i have", "you've" to "you have", "we've" to "we have",
        "they've" to "they have", "i'll" to "i will", "you'll" to "you will", "he'll" to "he will",
        "she'll" to "she will", "it'll" to "it will", "we'll" to "we will", "they'll" to "they will",
        "that's" to "that is", "there's" to "there is", "what's" to "what is", "where's" to "where is",
        "who's" to "who is", "how's" to "how is", "let's" to "let us", "mustn't" to "must not", "needn't" to "need not",
    )
    private val numbers = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
    ).withIndex().associate { it.index.toString() to it.value }

    private fun tokens(text: String): List<String> = text.lowercase()
        .replace('’', '\'')
        .replace(Regex("[^a-z0-9' ]"), " ")
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() && it != "'" }
        .flatMap { (contractions[it] ?: numbers[it] ?: it).split(" ") }
        .flatMap { if (it == "cannot") listOf("can", "not") else listOf(it) }

    fun same(a: String, b: String) = tokens(a) == tokens(b)

    fun compare(expected: String, actual: String): Comparison {
        val shown = expected.split(Regex("\\s+")).filter { tokens(it).isNotEmpty() }
        val groups = shown.map { tokens(it) }
        val want = groups.flatten()
        val got = tokens(actual)
        val matched = longestCommon(want, got)
        var index = 0
        val words = shown.zip(groups).map { (word, parts) ->
            WordMatch(word, parts.indices.all { matched[index + it] }).also { index += parts.size }
        }
        // Les mots ajoutés comptent aussi, sinon une réponse trop longue serait parfaite.
        val base = maxOf(want.size, got.size)
        return Comparison(words, if (base == 0) 0 else matched.count { it } * 100 / base)
    }

    private fun longestCommon(a: List<String>, b: List<String>): BooleanArray {
        val table = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
            table[i][j] = if (a[i] == b[j]) table[i + 1][j + 1] + 1 else maxOf(table[i + 1][j], table[i][j + 1])
        }
        val out = BooleanArray(a.size)
        var i = 0
        var j = 0
        while (i < a.size && j < b.size) when {
            a[i] == b[j] -> { out[i] = true; i++; j++ }
            table[i + 1][j] >= table[i][j + 1] -> i++
            else -> j++
        }
        return out
    }
}

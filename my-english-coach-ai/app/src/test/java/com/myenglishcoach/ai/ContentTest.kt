package com.myenglishcoach.ai

import com.myenglishcoach.ai.content.Choice
import com.myenglishcoach.ai.content.ContentRepository
import com.myenglishcoach.ai.content.WeeklyEvaluation
import com.myenglishcoach.ai.domain.LEVELS
import com.myenglishcoach.ai.domain.SoundAdvisor
import com.myenglishcoach.ai.domain.TextCompare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Vérifie les vrais cours livrés dans l'application. */
class ContentTest {
    private val content = ContentRepository { File("src/main/assets/$it").readText() }

    private fun check(where: String, c: Choice) {
        assertTrue("$where : mauvaises réponses", c.wrong.size >= 2)
        assertEquals("$where : réponses en double ($c)", c.wrong.size + 1, (c.wrong + c.correct).map { it.lowercase() }.toSet().size)
    }

    @Test fun `90 jours complets`() {
        assertEquals((1..90).toList(), content.days.map { it.day })
        content.days.forEach { d ->
            assertEquals("jour ${d.day}", 10, d.words.size)
            // Le jour 85 (présentation) est un exposé à une seule voix.
            assertTrue("jour ${d.day} : dialogue", d.dialogue.size >= 3 && (d.day == 85 || d.dialogue.map { it.second }.toSet().size == 2))
            assertTrue("jour ${d.day} : questions", d.questions.size >= 2)
            d.questions.forEach { check("jour ${d.day}", it) }
        }
    }

    @Test fun `900 mots uniques avec phonetique`() {
        val words = content.days.flatMap { it.words }
        assertEquals(900, words.map { it.en.lowercase() }.toSet().size)
        words.forEach { assertTrue(it.en, it.ipa.isNotBlank() && it.fr.isNotBlank() && it.example.length > 8) }
    }

    @Test fun `les trois phases ont des titres differents`() {
        assertEquals(90, content.days.map { it.title }.toSet().size)
        assertEquals(listOf(1, 2, 3), listOf(1, 31, 61).map { content.day(it).phase })
    }

    @Test fun `45 lecons de grammaire avec explications`() {
        assertEquals((1..45).toList(), content.grammar.map { it.id })
        content.grammar.forEach { g ->
            assertTrue(g.title, g.explanation.isNotBlank() && g.examples.size >= 2 && g.questions.size >= 3)
            assertTrue(g.level in LEVELS)
            g.questions.forEach { q -> check(g.title, q); assertTrue(g.title, q.explanation.isNotBlank()) }
            assertTrue(g.translation.answers.isNotEmpty())
        }
    }

    @Test fun `tous les sons demandes sont presents`() {
        val symbols = content.sounds.map { it.symbol.trim('/') }
        val monophthongs = listOf("iː", "ɪ", "e", "æ", "ɑː", "ɒ", "ɔː", "ʊ", "uː", "ʌ", "ɜː", "ə")
        val diphthongs = listOf("eɪ", "aɪ", "ɔɪ", "əʊ", "aʊ", "ɪə", "eə", "ʊə")
        val consonants = listOf("θ", "ð", "h", "ŋ", "tʃ", "dʒ", "r", "w")
        (monophthongs + diphthongs + consonants).forEach { s -> assertTrue("$s absent de $symbols", symbols.any { s in it.split("/", " ").map(String::trim) || it == s }) }
        assertEquals(content.sounds.size, content.sounds.map { it.id }.toSet().size)
        content.sounds.forEach { assertTrue(it.title, it.words.size >= 3 && it.sentences.isNotEmpty() && it.position.isNotBlank() && it.fix.isNotBlank()) }
    }

    @Test fun `comparaison des accents demandee`() {
        val words = content.accents.map { it.word.lowercase() }
        listOf("water", "better", "can't", "dance", "bath", "schedule", "tomato", "hot", "car", "work").forEach { assertTrue(it, it in words) }
        content.accents.forEach { assertTrue(it.word, it.british != it.american) }
    }

    @Test fun `test de niveau equilibre`() {
        LEVELS.forEach { l -> assertEquals(l, 6, content.placement.count { it.level == l }) }
        content.placement.forEach { check(it.choice.question, it.choice) }
        assertTrue(content.placement.any { it.listen != null })
    }

    @Test fun `evaluations de la semaine construites sur les jours vus`() {
        assertEquals(1..7, WeeklyEvaluation.daysOf(1))
        assertEquals(85..90, WeeklyEvaluation.daysOf(13))
        (1..13).forEach { w ->
            val items = WeeklyEvaluation.build(content, w)
            assertEquals("semaine $w", 20, items.size)
            items.forEach { check("semaine $w", it.choice) }
        }
        (1..90).forEach { d -> assertEquals("jour $d", 7, WeeklyEvaluation.buildDay(content, d).size) }
    }

    @Test fun `les traductions de grammaire acceptent leur propre reponse`() {
        content.grammar.forEach { g -> assertTrue(TextCompare.same(g.translation.answers.first(), g.translation.answers.first().uppercase())) }
    }

    @Test fun `chaque conseil de prononciation mene a une lecon`() {
        listOf("think", "this", "house", "singing", "church", "job", "red", "water").forEach { w ->
            val symbol = SoundAdvisor.difficultSound(w, null)
            assertNotNull(w, symbol)
            assertNotNull("$w $symbol", content.soundBySymbol(symbol!!))
        }
        content.days.flatMap { it.words }.mapNotNull { SoundAdvisor.difficultSound(it.en, it.ipa) }.toSet().forEach {
            assertNotNull(it, content.soundBySymbol(it))
        }
    }

    /** L'API vocale et l'affichage n'acceptent pas de symboles exotiques ; les tirets longs sont aussi exclus. */
    @Test fun `pas de tiret long dans les cours`() {
        File("src/main/assets").walk().filter { it.isFile }.forEach { f ->
            f.readLines().forEachIndexed { i, l -> assertTrue("${f.name}:${i + 1}", '—' !in l && '–' !in l) }
        }
    }
}

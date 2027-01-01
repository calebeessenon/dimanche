package com.myenglishcoach.ai

import com.myenglishcoach.ai.content.Choice
import com.myenglishcoach.ai.content.PlacementQuestion
import com.myenglishcoach.ai.data.ActivityLog
import com.myenglishcoach.ai.data.ActivityType
import com.myenglishcoach.ai.data.PhoneticAttempt
import com.myenglishcoach.ai.data.VocabCard
import com.myenglishcoach.ai.domain.LEVELS
import com.myenglishcoach.ai.domain.PlacementTest
import com.myenglishcoach.ai.domain.Progress
import com.myenglishcoach.ai.domain.Recall
import com.myenglishcoach.ai.domain.Srs
import com.myenglishcoach.ai.domain.TextCompare
import com.myenglishcoach.ai.domain.routine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class DomainTest {
    @Test fun `comparaison tolere contractions ponctuation et apostrophes`() {
        assertTrue(TextCompare.same("I'm not sure.", "i am not sure"))
        assertTrue(TextCompare.same("I can’t come!", "I cannot come"))
        assertTrue(TextCompare.same("I have two cats", "I have 2 cats"))
        assertFalse(TextCompare.same("I work here", "I works here"))
    }

    @Test fun `comparaison mot a mot`() {
        val c = TextCompare.compare("I think it's Thursday.", "I sink it is Thursday")
        assertEquals(listOf("think"), c.words.filter { !it.ok }.map { it.word })
        assertEquals(80, c.percent)
        assertEquals(0, TextCompare.compare("Hello there", "").percent)
        assertEquals(50, TextCompare.compare("red car", "red car red car").percent)
    }

    @Test fun `repetition espacee`() {
        var card = VocabCard(word = "meeting", day = 1, dueDay = 100)
        card = Srs.review(card, Recall.GOOD, 100); assertEquals(101, card.dueDay)
        card = Srs.review(card, Recall.GOOD, 101); assertEquals(105, card.dueDay)
        card = Srs.review(card, Recall.GOOD, 105); assertTrue(card.intervalDays >= 8); assertTrue(Srs.isLearned(card))
        val lost = Srs.review(card, Recall.AGAIN, 120)
        assertEquals(120, lost.dueDay); assertEquals(0, lost.repetitions); assertEquals(1, lost.lapses); assertFalse(Srs.isLearned(lost))
        var bad = lost
        repeat(20) { bad = Srs.review(bad, Recall.AGAIN, 120) }
        assertTrue(bad.ease >= 1.3)
    }

    private fun placement() = PlacementTest(LEVELS.flatMap { l -> List(6) { PlacementQuestion(l, null, Choice("q", "a", listOf("b", "c"))) } })

    @Test fun `test de niveau s'arrete au premier palier manque`() {
        val t = placement()
        repeat(12) { t.answer(true) }
        repeat(3) { t.answer(true) }
        repeat(3) { t.answer(false) }
        assertTrue(t.finished)
        assertEquals("A2", t.result().level); assertEquals(11, t.result().startDay); assertEquals(18, t.result().answered)
        val zero = placement(); repeat(6) { zero.answer(false) }
        assertEquals("A1", zero.result().level); assertTrue(zero.finished); assertNull(zero.current)
        val top = placement(); repeat(36) { top.answer(true) }
        assertEquals("C2", top.result().level)
    }

    @Test fun `routine adaptee au temps disponible`() {
        listOf(30, 45, 60, 75, 90).forEach { m ->
            (1..3).forEach { d ->
                val r = routine(d, m)
                assertTrue("$m", kotlin.math.abs(r.sumOf { it.minutes } - m) <= 3)
                assertTrue(r.any { it.type == ActivityType.SPEAKING })
            }
        }
        assertEquals(6, routine(1, 60).size); assertEquals(3, routine(1, 30).size)
    }

    private val today = LocalDate.of(2027, 1, 6)
    private fun at(d: LocalDate) = d.atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test fun `progression calculee sur les activites reelles`() {
        val full = routine(1, 60).map { ActivityLog(day = 1, type = it.type, score = 80, seconds = 600, at = at(today)) }
        val yesterday = ActivityLog(day = 2, type = ActivityType.VOCAB, score = 50, seconds = 300, at = at(today.minusDays(1)))
        val p = Progress.summarize(full + yesterday, listOf(PhoneticAttempt(target = "a", score = 90, measured = true, at = 1), PhoneticAttempt(target = "a", score = 40, measured = false, at = 1)), 2, 1, 60, today, ZoneOffset.UTC)
        assertEquals(setOf(1), p.completedDays); assertEquals(2, p.currentDay); assertEquals(1, p.percent)
        assertEquals(65, p.totalMinutes); assertEquals(2, p.streak); assertEquals(6, p.weeks.size); assertEquals(65, p.weeks.last().minutes)
        // Une mesure et une estimation ne sont jamais mélangées.
        assertEquals(90, p.measuredPhonetics); assertEquals(40, p.estimatedPhonetics)
        assertNull(p.skills[ActivityType.WRITING]!!.previous)
    }

    @Test fun `depart en cours de parcours`() {
        val p = Progress.summarize(emptyList(), emptyList(), 0, 31, 60, today, ZoneOffset.UTC)
        assertEquals(31, p.currentDay); assertEquals(0, p.percent); assertEquals(0, p.streak)
    }
}

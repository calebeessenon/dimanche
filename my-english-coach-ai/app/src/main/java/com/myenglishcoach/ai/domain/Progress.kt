package com.myenglishcoach.ai.domain

import com.myenglishcoach.ai.data.ActivityLog
import com.myenglishcoach.ai.data.ActivityType
import com.myenglishcoach.ai.data.PhoneticAttempt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

const val PROGRAMME_DAYS = 90

data class Block(val type: ActivityType, val minutes: Int)

/** Routine du jour, réduite si l'élève a moins de temps. L'oral n'est jamais supprimé. */
fun routine(day: Int, minutesPerDay: Int): List<Block> {
    val full = listOf(
        Block(ActivityType.VOCAB, 15), Block(ActivityType.GRAMMAR, 15), Block(ActivityType.SPEAKING, 20),
        Block(ActivityType.LISTENING, 15), Block(ActivityType.WRITING, 15), Block(ActivityType.REVIEW, 10),
    )
    val kept = if (minutesPerDay >= 60) full else {
        val rotating = listOf(ActivityType.GRAMMAR, ActivityType.LISTENING, ActivityType.WRITING)[(day - 1) % 3]
        full.filter { it.type == ActivityType.VOCAB || it.type == ActivityType.SPEAKING || it.type == rotating }
    }
    val sum = kept.sumOf { it.minutes }
    return kept.map { it.copy(minutes = (it.minutes * minutesPerDay / sum.toDouble()).roundToInt()) }
}

data class SkillScore(val recent: Int?, val previous: Int?)

data class WeekPoint(val label: String, val minutes: Int)

data class ProgressSummary(
    val currentDay: Int,
    val completedDays: Set<Int>,
    val percent: Int,
    val totalMinutes: Int,
    val sessions: Int,
    val conversations: Int,
    val streak: Int,
    val skills: Map<ActivityType, SkillScore>,
    val weeks: List<WeekPoint>,
    val thisWeekMinutes: Int,
    val thisWeekByType: Map<ActivityType, Int>,
    val measuredPhonetics: Int?,
    val estimatedPhonetics: Int?,
)

object Progress {
    fun doneTypes(day: Int, activities: List<ActivityLog>): Set<ActivityType> =
        activities.filter { it.day == day }.map { it.type }.toSet()

    fun isDayComplete(day: Int, minutesPerDay: Int, activities: List<ActivityLog>): Boolean {
        val done = doneTypes(day, activities)
        return routine(day, minutesPerDay).all { it.type in done }
    }

    fun summarize(
        activities: List<ActivityLog>,
        phonetics: List<PhoneticAttempt>,
        conversations: Int,
        startDay: Int,
        minutesPerDay: Int,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ProgressSummary {
        val byDay = activities.groupBy { it.day }
        val completed = (1..PROGRAMME_DAYS).filter { isDayComplete(it, minutesPerDay, byDay[it].orEmpty()) }.toSet()
        val current = (startDay..PROGRAMME_DAYS).firstOrNull { it !in completed } ?: PROGRAMME_DAYS
        val toDo = PROGRAMME_DAYS - startDay + 1
        fun date(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

        val activeDates = activities.map { date(it.at) }.toSet()
        var streak = 0
        var cursor = if (today in activeDates) today else today.minusDays(1)
        while (cursor in activeDates) { streak++; cursor = cursor.minusDays(1) }

        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        val weeks = (5 downTo 0).map { back ->
            val from = monday.minusWeeks(back.toLong())
            val to = from.plusDays(6)
            val minutes = activities.filter { date(it.at) in from..to }.sumOf { it.seconds } / 60
            WeekPoint("${from.dayOfMonth}/${from.monthValue}", minutes)
        }
        val thisWeek = activities.filter { date(it.at) >= monday }

        return ProgressSummary(
            currentDay = current,
            completedDays = completed,
            percent = completed.count { it >= startDay } * 100 / toDo,
            totalMinutes = activities.sumOf { it.seconds } / 60,
            sessions = activities.size,
            conversations = conversations,
            streak = streak,
            skills = SCORED.associateWith { type -> skill(activities.filter { it.type == type }.mapNotNull { it.score }) },
            weeks = weeks,
            thisWeekMinutes = thisWeek.sumOf { it.seconds } / 60,
            thisWeekByType = thisWeek.groupBy { it.type }.mapValues { it.value.size },
            measuredPhonetics = phonetics.filter { it.measured }.map { it.score }.takeLast(WINDOW_PHONETIC).averageOrNull(),
            estimatedPhonetics = phonetics.filter { !it.measured }.map { it.score }.takeLast(WINDOW_PHONETIC).averageOrNull(),
        )
    }

    /** Moyenne des 5 derniers résultats, comparée aux 5 précédents. */
    private fun skill(scores: List<Int>) = SkillScore(
        scores.takeLast(WINDOW).averageOrNull(),
        scores.dropLast(WINDOW).takeLast(WINDOW).averageOrNull(),
    )

    private fun List<Int>.averageOrNull() = if (isEmpty()) null else average().roundToInt()

    val SCORED = listOf(ActivityType.GRAMMAR, ActivityType.LISTENING, ActivityType.SPEAKING, ActivityType.WRITING, ActivityType.VOCAB)
    private const val WINDOW = 5
    private const val WINDOW_PHONETIC = 20
}

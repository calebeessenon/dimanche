package com.myenglishcoach.ai.data

import com.myenglishcoach.ai.ai.OralAssessment
import com.myenglishcoach.ai.ai.WritingCorrection
import com.myenglishcoach.ai.content.Word
import com.myenglishcoach.ai.domain.ConversationStore
import com.myenglishcoach.ai.domain.Recall
import com.myenglishcoach.ai.domain.Scenario
import com.myenglishcoach.ai.domain.Srs
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

/** Écritures liées à l'apprentissage ; les lectures simples passent par [dao]. */
class LearningRepository(
    val dao: CoachDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val today: () -> LocalDate = LocalDate::now,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun todayDate(): LocalDate = today()
    fun todayEpoch(): Long = today().toEpochDay()

    suspend fun log(day: Int, type: ActivityType, seconds: Int, score: Int? = null, detail: String = "") {
        dao.insert(ActivityLog(day = day, type = type, score = score, seconds = seconds.coerceAtMost(MAX_SESSION_SECONDS), at = clock(), detail = detail))
    }

    suspend fun startConversation(scenario: Scenario, title: String, day: Int): Conversation {
        val now = clock()
        val c = Conversation(scenarioId = scenario.id, title = title, day = day, startedAt = now, updatedAt = now)
        return c.copy(id = dao.insert(c))
    }

    fun conversationStore(conversationId: Long) = object : ConversationStore {
        override suspend fun save(message: Message): Message {
            val m = message.copy(conversationId = conversationId)
            val saved = m.copy(id = dao.insert(m))
            dao.conversation(conversationId)?.let { dao.update(it.copy(updatedAt = clock())) }
            if (!m.fromUser && m.hasErrors) {
                val said = dao.messages(conversationId).lastOrNull { it.fromUser }?.text.orEmpty()
                dao.insert(LearnerError(category = m.category, wrong = said, right = m.corrected, explanationFr = m.explanationFr, at = clock()))
            }
            return saved
        }
    }

    /**
     * Note d'oral : part des réponses sans erreur relevée. C'est un indicateur d'exactitude,
     * calculé seulement à partir de trois réponses.
     */
    suspend fun finishConversation(id: Long, seconds: Int) {
        val c = dao.conversation(id) ?: return
        dao.update(c.copy(seconds = c.seconds + seconds, updatedAt = clock()))
        val answered = dao.messages(id).zipWithNext().filter { (a, b) -> a.fromUser && !b.fromUser }
        if (answered.isEmpty()) return
        val score = if (answered.size < 3) null else answered.count { !it.second.hasErrors } * 100 / answered.size
        log(c.day, ActivityType.SPEAKING, seconds, score, c.title)
    }

    suspend fun saveAssessment(id: Long, assessment: OralAssessment) {
        dao.conversation(id)?.let { dao.update(it.copy(assessmentJson = json.encodeToString(assessment))) }
    }

    fun assessment(c: Conversation): OralAssessment? =
        c.assessmentJson?.let { runCatching { json.decodeFromString<OralAssessment>(it) }.getOrNull() }

    suspend fun recordWord(word: Word, recall: Recall) {
        val card = dao.card(word.en) ?: VocabCard(word = word.en, day = word.day, dueDay = todayEpoch())
        dao.upsert(Srs.review(card, recall, todayEpoch()))
    }

    suspend fun saveWriting(day: Int, task: String, text: String, correction: WritingCorrection?, seconds: Int) {
        dao.insert(Writing(day = day, task = task, text = text, correctionJson = correction?.let { json.encodeToString(it) }, at = clock()))
        correction?.issues?.forEach {
            dao.insert(LearnerError(category = it.category, wrong = it.wrong, right = it.right, explanationFr = it.explanationFr, at = clock()))
        }
        log(day, ActivityType.WRITING, seconds, correction?.score, task.take(80))
    }

    fun correction(w: Writing): WritingCorrection? =
        w.correctionJson?.let { runCatching { json.decodeFromString<WritingCorrection>(it) }.getOrNull() }

    suspend fun recordPronunciation(target: String, score: Int, measured: Boolean) {
        dao.insert(PhoneticAttempt(target = target, score = score, measured = measured, at = clock()))
    }

    private companion object {
        /** Un écran laissé ouvert ne doit pas gonfler le temps d'apprentissage. */
        const val MAX_SESSION_SECONDS = 3600
    }
}

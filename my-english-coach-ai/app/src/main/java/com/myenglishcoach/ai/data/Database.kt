package com.myenglishcoach.ai.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversations")
data class Conversation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scenarioId: String,
    val title: String,
    val day: Int,
    val startedAt: Long,
    val updatedAt: Long,
    val seconds: Int = 0,
    val assessmentJson: String? = null,
)

@Entity(
    tableName = "messages",
    foreignKeys = [ForeignKey(
        entity = Conversation::class,
        parentColumns = ["id"],
        childColumns = ["conversationId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("conversationId")],
)
data class Message(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val fromUser: Boolean,
    /** Transcription de l'élève, ou relance du professeur. */
    val text: String,
    val feedback: String = "",
    val corrected: String = "",
    val explanationFr: String = "",
    val replyFr: String = "",
    val category: String = "none",
    val hasErrors: Boolean = false,
    val createdAt: Long,
)

@Entity(tableName = "vocab_cards")
data class VocabCard(
    @PrimaryKey val word: String,
    val day: Int,
    val ease: Double = 2.5,
    val intervalDays: Int = 0,
    val repetitions: Int = 0,
    val lapses: Int = 0,
    /** Jour calendaire (epoch day) de la prochaine révision. */
    val dueDay: Long,
)

enum class ActivityType { VOCAB, GRAMMAR, SPEAKING, LISTENING, WRITING, REVIEW, PHONETICS, EVALUATION, PLACEMENT }

@Entity(tableName = "activities", indices = [Index("at"), Index("day")])
data class ActivityLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Int,
    val type: ActivityType,
    /** 0 à 100, ou null si l'activité n'est pas notée. */
    val score: Int?,
    val seconds: Int,
    val at: Long,
    val detail: String = "",
)

@Entity(tableName = "errors", indices = [Index("category")])
data class LearnerError(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val wrong: String,
    val right: String,
    val explanationFr: String,
    val at: Long,
)

@Entity(tableName = "phonetic_attempts", indices = [Index("at")])
data class PhoneticAttempt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val target: String,
    val score: Int,
    /** true : moteur phonétique ; false : simple estimation d'intelligibilité. */
    val measured: Boolean,
    val at: Long,
)

@Entity(tableName = "writings")
data class Writing(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Int,
    val task: String,
    val text: String,
    val correctionJson: String?,
    val at: Long,
)

data class CategoryCount(val category: String, val count: Int)

@Dao
interface CoachDao {
    @Insert suspend fun insert(c: Conversation): Long
    @Update suspend fun update(c: Conversation)
    @Insert suspend fun insert(m: Message): Long
    @Query("SELECT * FROM conversations WHERE id = :id") suspend fun conversation(id: Long): Conversation?
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC") fun conversations(): Flow<List<Conversation>>
    @Query("DELETE FROM conversations WHERE id = :id") suspend fun deleteConversation(id: Long)
    @Query("SELECT * FROM messages WHERE conversationId = :id ORDER BY id") suspend fun messages(id: Long): List<Message>
    @Query("SELECT * FROM messages WHERE conversationId = :id ORDER BY id") fun messagesFlow(id: Long): Flow<List<Message>>
    @Query("SELECT COUNT(*) FROM messages WHERE fromUser = 1") fun userTurns(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(card: VocabCard)
    @Query("SELECT * FROM vocab_cards WHERE word = :word") suspend fun card(word: String): VocabCard?
    @Query("SELECT * FROM vocab_cards WHERE dueDay <= :today ORDER BY dueDay, word LIMIT :limit")
    suspend fun dueCards(today: Long, limit: Int): List<VocabCard>
    @Query("SELECT COUNT(*) FROM vocab_cards WHERE dueDay <= :today") fun dueCount(today: Long): Flow<Int>
    @Query("SELECT * FROM vocab_cards") fun cards(): Flow<List<VocabCard>>
    @Query("SELECT word FROM vocab_cards ORDER BY dueDay, day DESC LIMIT :limit") suspend fun wordsToReuse(limit: Int): List<String>

    @Insert suspend fun insert(a: ActivityLog): Long
    @Query("SELECT * FROM activities ORDER BY at") fun activities(): Flow<List<ActivityLog>>

    @Insert suspend fun insert(e: LearnerError): Long
    @Query("SELECT category, COUNT(*) AS count FROM errors GROUP BY category ORDER BY count DESC") fun errorCounts(): Flow<List<CategoryCount>>
    @Query("SELECT * FROM errors ORDER BY at DESC LIMIT :limit") fun recentErrors(limit: Int): Flow<List<LearnerError>>

    @Insert suspend fun insert(p: PhoneticAttempt): Long
    @Query("SELECT * FROM phonetic_attempts ORDER BY at") fun phoneticAttempts(): Flow<List<PhoneticAttempt>>

    @Insert suspend fun insert(w: Writing): Long
    @Query("SELECT * FROM writings ORDER BY at DESC") fun writings(): Flow<List<Writing>>
}

@Database(
    entities = [
        Conversation::class, Message::class, VocabCard::class, ActivityLog::class,
        LearnerError::class, PhoneticAttempt::class, Writing::class,
    ],
    version = 1,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): CoachDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "coach.db").build()
    }
}

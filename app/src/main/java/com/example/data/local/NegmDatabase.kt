package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "blocked_numbers")
data class BlockedNumberEntity(
    @PrimaryKey val normalizedNumber: String,
    val phoneNumber: String,
    val listType: String, // "BLACKLIST" or "WHITELIST"
    val reason: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "caller_cache")
data class CallerCacheEntity(
    @PrimaryKey val normalizedNumber: String,
    val verifiedName: String,
    val category: String, // BUSINESS, PUBLIC_SERVICE, SPAM, SCAM, TELEMARKETER, UNKNOWN
    val trustScore: Int,
    val spamReportCount: Int,
    val verified: Boolean,
    val sourceLabel: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "voip_history")
data class VoipHistoryEntity(
    @PrimaryKey val id: String,
    val peerId: String,
    val callType: String, // AUDIO, VIDEO, GROUP
    val direction: String, // OUTGOING, INCOMING
    val voiceEffect: String,
    val durationSeconds: Long,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_chats")
data class LocalChatEntity(
    @PrimaryKey val id: String,
    val title: String,
    val groupChat: Boolean,
    val pinned: Boolean,
    val memberUidsCsv: String,
    val lastPreview: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_messages")
data class LocalMessageEntity(
    @PrimaryKey val id: String,
    val chatId: String,
    val senderUid: String,
    val messageType: String,
    val ciphertext: String,
    val iv: String,
    val replyPreview: String? = null,
    val attachmentName: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "call_notes_and_recordings")
data class CallNoteOrRecordingEntity(
    @PrimaryKey val id: String,
    val normalizedNumber: String,
    val displayName: String?,
    val entryType: String, // "NOTE", "REMINDER", "RECORDING"
    val contentText: String,
    val filePath: String? = null,
    val reminderAtMillis: Long? = null,
    val completed: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "contact_meta_overrides")
data class ContactMetaOverrideEntity(
    @PrimaryKey val normalizedNumber: String,
    val customPhotoUri: String? = null,
    val extraNotes: String = "",
    val availabilityStatus: String? = null,
    val gmailSynced: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface NegmDao {
    @Query("SELECT * FROM blocked_numbers ORDER BY createdAtMillis DESC")
    fun observeBlockedNumbers(): Flow<List<BlockedNumberEntity>>

    @Query("SELECT * FROM blocked_numbers WHERE normalizedNumber = :normalized LIMIT 1")
    suspend fun findBlockedNumber(normalized: String): BlockedNumberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlockedNumber(entry: BlockedNumberEntity)

    @Query("DELETE FROM blocked_numbers WHERE normalizedNumber = :normalized")
    suspend fun deleteBlockedNumber(normalized: String)

    @Query("SELECT * FROM caller_cache WHERE normalizedNumber = :normalized LIMIT 1")
    suspend fun findCachedCaller(normalized: String): CallerCacheEntity?

    @Query("SELECT * FROM caller_cache ORDER BY updatedAtMillis DESC")
    fun observeCachedCallers(): Flow<List<CallerCacheEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCallerCache(entry: CallerCacheEntity)

    @Query("SELECT * FROM voip_history ORDER BY timestampMillis DESC")
    fun observeVoipHistory(): Flow<List<VoipHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVoipHistory(entry: VoipHistoryEntity)

    @Query("SELECT * FROM local_chats ORDER BY pinned DESC, updatedAtMillis DESC")
    fun observeLocalChats(): Flow<List<LocalChatEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalChat(chat: LocalChatEntity)

    @Query("SELECT * FROM local_messages WHERE chatId = :chatId ORDER BY createdAtMillis ASC")
    fun observeLocalMessages(chatId: String): Flow<List<LocalMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalMessage(msg: LocalMessageEntity)

    @Query("SELECT * FROM call_notes_and_recordings ORDER BY createdAtMillis DESC")
    fun observeAllCallNotesAndRecordings(): Flow<List<CallNoteOrRecordingEntity>>

    @Query("SELECT * FROM call_notes_and_recordings WHERE normalizedNumber = :normalized ORDER BY createdAtMillis DESC")
    fun observeCallNotesForNumber(normalized: String): Flow<List<CallNoteOrRecordingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCallNoteOrRecording(entry: CallNoteOrRecordingEntity)

    @Query("DELETE FROM call_notes_and_recordings WHERE id = :id")
    suspend fun deleteCallNoteOrRecording(id: String)

    @Query("SELECT * FROM contact_meta_overrides")
    fun observeContactOverrides(): Flow<List<ContactMetaOverrideEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContactOverride(entry: ContactMetaOverrideEntity)

    @Query("DELETE FROM blocked_numbers")
    suspend fun clearBlockedNumbers()

    @Query("DELETE FROM local_chats")
    suspend fun clearLocalChats()

    @Query("DELETE FROM local_messages")
    suspend fun clearLocalMessages()

    @Query("DELETE FROM voip_history")
    suspend fun clearVoipHistory()
}

@Database(
    entities = [
        BlockedNumberEntity::class,
        CallerCacheEntity::class,
        VoipHistoryEntity::class,
        LocalChatEntity::class,
        LocalMessageEntity::class,
        CallNoteOrRecordingEntity::class,
        ContactMetaOverrideEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class NegmDatabase : RoomDatabase() {
    abstract fun negmDao(): NegmDao

    companion object {
        @Volatile
        private var INSTANCE: NegmDatabase? = null

        fun getInstance(context: Context): NegmDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NegmDatabase::class.java,
                    "negm_connect_db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also { INSTANCE = it }
            }
        }
    }
}

package com.example.data.repository

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import com.example.core.FirebaseSafe
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.local.BlockedNumberEntity
import com.example.data.local.CallerCacheEntity
import com.example.data.local.LocalChatEntity
import com.example.data.local.LocalMessageEntity
import com.example.data.local.NegmDao
import com.example.data.local.VoipHistoryEntity
import com.example.data.model.BlockedNumberDoc
import com.example.data.model.CallerDirectoryEntry
import com.example.data.model.ChatMessageDoc
import com.example.data.model.ChatRoomDoc
import com.example.data.model.UserDevice
import com.example.data.model.VoipCallSessionDoc
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudRepository(
    private val context: Context,
    private val dao: NegmDao
) {
    private val db: FirebaseFirestore?
        get() = FirebaseSafe.getFirestoreOrNull(context)

    private val auth: FirebaseAuth?
        get() = FirebaseSafe.getAuthOrNull(context)

    val isCloudAvailable: Boolean
        get() = db != null && auth?.currentUser != null

    private fun requireUserId(): String {
        return auth?.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before cloud access.")
    }

    suspend fun ensureUserProfileAndDevice(
        displayName: String,
        email: String?,
        languageCode: String,
        darkMode: Boolean,
        aiConsent: Boolean,
        contactConsent: Boolean
    ): Result<Unit> {
        val firestore = db ?: return Result.success(Unit)
        val uid = auth?.currentUser?.uid ?: return Result.success(Unit)
        val userPath = "users/$uid"
        return try {
            val docRef = firestore.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.take(80).ifBlank { "NEGM User" },
                    "email" to email?.take(160),
                    "languageCode" to if (languageCode == "ar") "ar" else "en",
                    "darkMode" to darkMode,
                    "aiSummaryConsent" to aiConsent,
                    "contactSyncConsent" to contactConsent,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "languageCode" to if (languageCode == "ar") "ar" else "en",
                        "darkMode" to darkMode,
                        "aiSummaryConsent" to aiConsent,
                        "contactSyncConsent" to contactConsent,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Register/refresh current device session
            val deviceId = ("android_" + Build.MODEL.replace(Regex("[^a-zA-Z0-9_-]"), "_")).take(64)
            val deviceRef = docRef.collection("devices").document(deviceId)
            val deviceSnap = deviceRef.get().await()
            if (!deviceSnap.exists()) {
                deviceRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceName" to "${Build.MANUFACTURER} ${Build.MODEL}".take(100),
                        "platform" to "Android ${Build.VERSION.RELEASE}",
                        "appVersion" to BuildConfig.VERSION_NAME,
                        "revoked" to false,
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                deviceRef.update(
                    mapOf(
                        "revoked" to false,
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    fun observeDevices(userId: String): Flow<List<UserDevice>> {
        val firestore = db ?: return flowOf(emptyList())
        if (userId.isBlank()) return flowOf(emptyList())
        val path = "users/$userId/devices"
        return firestore.collection("users").document(userId).collection("devices")
            .snapshots()
            .map { snap -> snap.toObjects(UserDevice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth?.currentUser?.uid == userId) {
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                }
                emit(emptyList())
            }
    }

    suspend fun revokeAllOtherDevices(userId: String): Result<Unit> {
        val firestore = db ?: return Result.success(Unit)
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docs = firestore.collection("users").document(uid).collection("devices").get().await()
            for (doc in docs.documents) {
                doc.reference.update(
                    mapOf(
                        "revoked" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$userId/devices")
            Result.failure(e)
        }
    }

    suspend fun deleteAccountAndData(userId: String): Result<Unit> {
        dao.clearBlockedNumbers()
        dao.clearLocalChats()
        dao.clearLocalMessages()
        dao.clearVoipHistory()
        val firestore = db ?: return Result.success(Unit)
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val userDoc = firestore.collection("users").document(uid)
            for (sub in listOf("devices", "blocked_numbers")) {
                val snap = userDoc.collection(sub).get().await()
                snap.documents.forEach { it.reference.delete().await() }
            }
            userDoc.delete().await()
            auth?.currentUser?.delete()?.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$userId")
            Result.failure(e)
        }
    }

    // --- Blocked Numbers (Room + Firestore Sync) ---
    fun observeBlockedNumbers(): Flow<List<BlockedNumberEntity>> = dao.observeBlockedNumbers()

    suspend fun setNumberListRule(
        phoneNumber: String,
        normalizedNumber: String,
        listType: String,
        reason: String
    ): Result<Unit> {
        dao.upsertBlockedNumber(
            BlockedNumberEntity(
                normalizedNumber = normalizedNumber,
                phoneNumber = phoneNumber,
                listType = listType,
                reason = reason
            )
        )
        val firestore = db ?: return Result.success(Unit)
        val uid = auth?.currentUser?.uid ?: return Result.success(Unit)
        val docId = normalizedNumber.replace(Regex("[^a-zA-Z0-9_\\-\\+]"), "_")
        val path = "users/$uid/blocked_numbers/$docId"
        return try {
            val docRef = firestore.collection("users").document(uid)
                .collection("blocked_numbers").document(docId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "phoneNumber" to phoneNumber.take(32),
                        "normalizedNumber" to normalizedNumber.take(32),
                        "listType" to listType,
                        "reason" to reason.take(200).ifBlank { null },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "listType" to listType,
                        "reason" to reason.take(200).ifBlank { null },
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeBlockedNumber(normalizedNumber: String): Result<Unit> {
        dao.deleteBlockedNumber(normalizedNumber)
        val firestore = db ?: return Result.success(Unit)
        val uid = auth?.currentUser?.uid ?: return Result.success(Unit)
        val docId = normalizedNumber.replace(Regex("[^a-zA-Z0-9_\\-\\+]"), "_")
        return try {
            firestore.collection("users").document(uid)
                .collection("blocked_numbers").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/blocked_numbers/$docId")
            Result.failure(e)
        }
    }

    // --- Caller ID Directory & Spam Reports ---
    suspend fun lookupDirectory(normalizedNumber: String): CallerDirectoryEntry? {
        val firestore = db
        if (firestore != null && auth?.currentUser != null) {
            val docId = normalizedNumber.replace(Regex("[^a-zA-Z0-9_\\-\\+]"), "_")
            try {
                val snap = firestore.collection("caller_directory").document(docId).get().await()
                val entry = snap.toObject(CallerDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (entry != null) {
                    dao.upsertCallerCache(
                        CallerCacheEntity(
                            normalizedNumber = entry.normalizedNumber,
                            verifiedName = entry.verifiedName,
                            category = entry.category,
                            trustScore = entry.trustScore.toInt(),
                            spamReportCount = entry.spamReportCount.toInt(),
                            verified = entry.verified,
                            sourceLabel = entry.sourceLabel
                        )
                    )
                    return entry
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, "caller_directory/$docId")
            }
        }
        val cached = dao.findCachedCaller(normalizedNumber) ?: return null
        return CallerDirectoryEntry(
            id = cached.normalizedNumber,
            normalizedNumber = cached.normalizedNumber,
            verifiedName = cached.verifiedName,
            category = cached.category,
            trustScore = cached.trustScore.toLong(),
            spamReportCount = cached.spamReportCount.toLong(),
            verified = cached.verified,
            sourceLabel = cached.sourceLabel
        )
    }

    fun observeDirectoryEntries(): Flow<List<CallerDirectoryEntry>> {
        val firestore = db
        if (firestore == null || auth?.currentUser == null) {
            return dao.observeCachedCallers().map { list ->
                list.map {
                    CallerDirectoryEntry(
                        id = it.normalizedNumber,
                        normalizedNumber = it.normalizedNumber,
                        verifiedName = it.verifiedName,
                        category = it.category,
                        trustScore = it.trustScore.toLong(),
                        spamReportCount = it.spamReportCount.toLong(),
                        verified = it.verified,
                        sourceLabel = it.sourceLabel
                    )
                }
            }
        }
        return firestore.collection("caller_directory")
            .limit(50)
            .snapshots()
            .map { snap -> snap.toObjects(CallerDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(fsErr ?: error, OperationType.LIST, "caller_directory")
                emit(emptyList())
            }
    }

    suspend fun submitSpamReport(
        phoneNumber: String,
        normalizedNumber: String,
        category: String,
        notes: String
    ): Result<Unit> {
        val existingCache = dao.findCachedCaller(normalizedNumber)
        val nextReports = (existingCache?.spamReportCount ?: 0) + 1
        val nextScore = if (category == "SAFE") 75 else (existingCache?.trustScore ?: 40).coerceAtMost(25)
        dao.upsertCallerCache(
            CallerCacheEntity(
                normalizedNumber = normalizedNumber,
                verifiedName = existingCache?.verifiedName ?: "",
                category = category,
                trustScore = nextScore,
                spamReportCount = nextReports,
                verified = existingCache?.verified ?: false,
                sourceLabel = "User Report"
            )
        )

        val firestore = db ?: return Result.success(Unit)
        val uid = auth?.currentUser?.uid ?: return Result.success(Unit)
        val reportRef = firestore.collection("spam_reports").document()
        return try {
            reportRef.set(
                mapOf(
                    "reporterUid" to uid,
                    "phoneNumber" to phoneNumber.take(32),
                    "normalizedNumber" to normalizedNumber.take(32),
                    "category" to category,
                    "notes" to notes.take(400).ifBlank { null },
                    "confidenceWeight" to 5L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, reportRef.path)
            Result.failure(e)
        }
    }

    // --- Encrypted Chats & Messages ---
    fun observeChats(userId: String): Flow<List<ChatRoomDoc>> {
        val firestore = db
        if (firestore == null || userId.isBlank() || auth?.currentUser == null) {
            return dao.observeLocalChats().map { list ->
                list.map {
                    ChatRoomDoc(
                        id = it.id,
                        title = it.title,
                        groupChat = it.groupChat,
                        ownerUid = "local",
                        memberUids = it.memberUidsCsv.split(",").filter { m -> m.isNotBlank() },
                        pinnedBy = if (it.pinned) listOf("local") else emptyList(),
                        lastMessageCiphertext = it.lastPreview
                    )
                }
            }
        }
        return firestore.collection("chats")
            .whereArrayContains("memberUids", userId)
            .snapshots()
            .map { snap -> snap.toObjects(ChatRoomDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth?.currentUser?.uid == userId) {
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "chats")
                }
                emit(emptyList())
            }
    }

    suspend fun createChatRoom(title: String, groupChat: Boolean, extraMemberUids: List<String>): Result<String> {
        val uid = auth?.currentUser?.uid ?: "local"
        val members = (listOf(uid) + extraMemberUids).distinct().filter { it.isNotBlank() }.take(50)
        val firestore = db
        if (firestore == null || auth?.currentUser == null) {
            val id = "local_chat_${System.currentTimeMillis()}"
            dao.upsertLocalChat(
                LocalChatEntity(
                    id = id,
                    title = title.take(120),
                    groupChat = groupChat,
                    pinned = false,
                    memberUidsCsv = members.joinToString(","),
                    lastPreview = ""
                )
            )
            return Result.success(id)
        }
        val chatRef = firestore.collection("chats").document()
        return try {
            chatRef.set(
                mapOf(
                    "title" to title.take(120),
                    "groupChat" to groupChat,
                    "ownerUid" to uid,
                    "memberUids" to members,
                    "pinnedBy" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(chatRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, chatRef.path)
            Result.failure(e)
        }
    }

    fun observeChatMessages(chatId: String, userId: String): Flow<List<ChatMessageDoc>> {
        val firestore = db
        if (firestore == null || userId.isBlank() || auth?.currentUser == null) {
            return dao.observeLocalMessages(chatId).map { list ->
                list.map {
                    ChatMessageDoc(
                        id = it.id,
                        senderUid = it.senderUid,
                        memberUids = listOf("local"),
                        messageType = it.messageType,
                        ciphertext = it.ciphertext,
                        iv = it.iv,
                        replyPreview = it.replyPreview,
                        attachmentName = it.attachmentName,
                        readBy = listOf(it.senderUid)
                    )
                }
            }
        }
        return firestore.collection("chats").document(chatId).collection("messages")
            .whereArrayContains("memberUids", userId)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snap -> snap.toObjects(ChatMessageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth?.currentUser?.uid == userId) {
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "chats/$chatId/messages")
                }
                emit(emptyList())
            }
    }

    suspend fun sendEncryptedMessage(
        chatId: String,
        memberUids: List<String>,
        messageType: String,
        ciphertext: String,
        iv: String,
        replyToId: String? = null,
        replyPreview: String? = null,
        attachmentName: String? = null
    ): Result<Unit> {
        val uid = auth?.currentUser?.uid ?: "local"
        val firestore = db
        if (firestore == null || auth?.currentUser == null) {
            val id = "msg_${System.currentTimeMillis()}"
            dao.upsertLocalMessage(
                LocalMessageEntity(
                    id = id,
                    chatId = chatId,
                    senderUid = uid,
                    messageType = messageType,
                    ciphertext = ciphertext,
                    iv = iv,
                    replyPreview = replyPreview,
                    attachmentName = attachmentName
                )
            )
            return Result.success(Unit)
        }
        val chatRef = firestore.collection("chats").document(chatId)
        val msgRef = chatRef.collection("messages").document()
        return try {
            msgRef.set(
                mapOf(
                    "senderUid" to uid,
                    "memberUids" to memberUids.distinct().take(50),
                    "messageType" to messageType,
                    "ciphertext" to ciphertext.take(16384),
                    "iv" to iv.take(128),
                    "replyToId" to replyToId?.take(128),
                    "replyPreview" to replyPreview?.take(200),
                    "attachmentName" to attachmentName?.take(160),
                    "readBy" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            ).await()
            chatRef.update(
                mapOf(
                    "lastMessageCiphertext" to ciphertext.take(4096),
                    "lastMessageIv" to iv.take(128),
                    "lastSenderUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun togglePinChat(chatId: String, currentPinnedBy: List<String>, userId: String): Result<Unit> {
        val firestore = db ?: return Result.success(Unit)
        return try {
            val next = if (userId in currentPinnedBy) currentPinnedBy - userId else (currentPinnedBy + userId).take(50)
            firestore.collection("chats").document(chatId).update(
                mapOf("pinnedBy" to next, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
            Result.failure(e)
        }
    }

    // --- VoIP Signaling & History ---
    fun observeVoipHistory(): Flow<List<VoipHistoryEntity>> = dao.observeVoipHistory()

    suspend fun recordVoipHistory(entry: VoipHistoryEntity) {
        dao.insertVoipHistory(entry)
    }

    fun observeIncomingVoipCalls(userId: String): Flow<List<VoipCallSessionDoc>> {
        val firestore = db ?: return flowOf(emptyList())
        if (userId.isBlank() || auth?.currentUser == null) return flowOf(emptyList())
        return firestore.collection("voip_calls")
            .whereArrayContains("participantUids", userId)
            .snapshots()
            .map { snap -> snap.toObjects(VoipCallSessionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth?.currentUser?.uid == userId) {
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, "voip_calls")
                }
                emit(emptyList())
            }
    }

    suspend fun createVoipSession(
        calleeUid: String,
        callType: String,
        sdpOffer: String,
        voiceEffect: String,
        videoQuality: String
    ): Result<String> {
        val firestore = db ?: return Result.success("local_voip_${System.currentTimeMillis()}")
        val uid = auth?.currentUser?.uid ?: return Result.success("local_voip_${System.currentTimeMillis()}")
        val callRef = firestore.collection("voip_calls").document()
        return try {
            val participants = listOf(uid, calleeUid.ifBlank { uid }).distinct()
            callRef.set(
                mapOf(
                    "callerUid" to uid,
                    "calleeUid" to calleeUid.ifBlank { uid },
                    "participantUids" to participants,
                    "callType" to callType,
                    "status" to "RINGING",
                    "sdpOffer" to sdpOffer.take(16384),
                    "voiceEffect" to voiceEffect,
                    "videoQuality" to videoQuality,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(callRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, callRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateVoipSession(
        callId: String,
        status: String,
        voiceEffect: String,
        videoQuality: String,
        sdpAnswer: String? = null
    ): Result<Unit> {
        val firestore = db ?: return Result.success(Unit)
        if (callId.startsWith("local_")) return Result.success(Unit)
        return try {
            firestore.collection("voip_calls").document(callId).update(
                mapOf(
                    "status" to status,
                    "voiceEffect" to voiceEffect,
                    "videoQuality" to videoQuality,
                    "sdpAnswer" to sdpAnswer?.take(16384),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "voip_calls/$callId")
            Result.failure(e)
        }
    }
}

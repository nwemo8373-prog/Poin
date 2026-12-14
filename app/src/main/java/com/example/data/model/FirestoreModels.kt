package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val phoneNumber: String? = null,
    val languageCode: String = "en",
    val darkMode: Boolean = true,
    val aiSummaryConsent: Boolean = true,
    val contactSyncConsent: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserDevice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val platform: String = "Android",
    val appVersion: String = "1.0",
    val revoked: Boolean = false,
    @ServerTimestamp val lastActiveAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedNumberDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val phoneNumber: String = "",
    val normalizedNumber: String = "",
    val listType: String = "BLACKLIST",
    val reason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallerDirectoryEntry(
    @DocumentId val id: String = "",
    val normalizedNumber: String = "",
    val verifiedName: String = "",
    val category: String = "UNKNOWN",
    val trustScore: Long = 50L,
    val spamReportCount: Long = 0L,
    val verified: Boolean = false,
    val sourceLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SpamReportDoc(
    @DocumentId val id: String = "",
    val reporterUid: String = "",
    val phoneNumber: String = "",
    val normalizedNumber: String = "",
    val category: String = "SPAM",
    val notes: String? = null,
    val confidenceWeight: Long = 5L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatRoomDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    val groupChat: Boolean = false,
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val pinnedBy: List<String> = emptyList(),
    val lastMessageCiphertext: String? = null,
    val lastMessageIv: String? = null,
    val lastSenderUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessageDoc(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = "TEXT",
    val ciphertext: String = "",
    val iv: String = "",
    val replyToId: String? = null,
    val replyPreview: String? = null,
    val attachmentName: String? = null,
    val readBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VoipCallSessionDoc(
    @DocumentId val id: String = "",
    val callerUid: String = "",
    val calleeUid: String = "",
    val participantUids: List<String> = emptyList(),
    val callType: String = "AUDIO",
    val status: String = "RINGING",
    val sdpOffer: String? = null,
    val sdpAnswer: String? = null,
    val voiceEffect: String = "NONE",
    val videoQuality: String = "720P",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

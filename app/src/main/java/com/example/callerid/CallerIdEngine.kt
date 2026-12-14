package com.example.callerid

import com.example.data.local.NegmDao
import com.example.data.repository.CloudRepository

enum class TrustBadge {
    CONTACTS,
    WHITELISTED,
    VERIFIED_BUSINESS,
    COMMUNITY_REPORTED,
    SUSPECTED_SPAM,
    BLOCKED,
    UNVERIFIED
}

enum class RiskLevel {
    SAFE,
    LOW,
    MEDIUM,
    HIGH
}

data class CallerLookupResult(
    val rawNumber: String,
    val normalizedNumber: String,
    val displayName: String?, // Null when unverified; never fabricate personal names
    val trustBadge: TrustBadge,
    val trustScore: Int, // 0..100
    val riskLevel: RiskLevel,
    val category: String,
    val sourceLabel: String,
    val reportCount: Int,
    val patternNotes: List<String>
)

object PhoneNumberNormalizer {
    fun normalize(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ""
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return if (hasPlus) "+$digits" else digits
    }

    fun tailMatchKey(input: String): String {
        val digits = input.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }
}

class CallerIdEngine(
    private val dao: NegmDao,
    private val cloudRepository: CloudRepository
) {
    /**
     * Resolves caller identity using strictly verified local and cloud sources.
     * Never fabricates unconfirmed names.
     */
    suspend fun lookup(
        rawNumber: String,
        localContactName: String? = null
    ): CallerLookupResult {
        val normalized = PhoneNumberNormalizer.normalize(rawNumber)
        if (normalized.isEmpty()) {
            return CallerLookupResult(
                rawNumber = rawNumber,
                normalizedNumber = "",
                displayName = null,
                trustBadge = TrustBadge.UNVERIFIED,
                trustScore = 0,
                riskLevel = RiskLevel.MEDIUM,
                category = "UNKNOWN",
                sourceLabel = "Invalid Number",
                reportCount = 0,
                patternNotes = listOf("Empty or invalid phone format")
            )
        }

        val patternNotes = analyzeNumberPatterns(normalized)
        val blocked = dao.findBlockedNumber(normalized)
        if (blocked?.listType == "BLACKLIST") {
            return CallerLookupResult(
                rawNumber = rawNumber,
                normalizedNumber = normalized,
                displayName = null,
                trustBadge = TrustBadge.BLOCKED,
                trustScore = 5,
                riskLevel = RiskLevel.HIGH,
                category = "BLACKLISTED",
                sourceLabel = "Your Blacklist",
                reportCount = 1,
                patternNotes = patternNotes + listOf("Blocked rule: ${blocked.reason.ifBlank { "Manual block" }}")
            )
        }

        if (blocked?.listType == "WHITELIST") {
            return CallerLookupResult(
                rawNumber = rawNumber,
                normalizedNumber = normalized,
                displayName = localContactName,
                trustBadge = TrustBadge.WHITELISTED,
                trustScore = 98,
                riskLevel = RiskLevel.SAFE,
                category = "TRUSTED",
                sourceLabel = "Your Whitelist",
                reportCount = 0,
                patternNotes = patternNotes
            )
        }

        if (!localContactName.isNullOrBlank()) {
            return CallerLookupResult(
                rawNumber = rawNumber,
                normalizedNumber = normalized,
                displayName = localContactName,
                trustBadge = TrustBadge.CONTACTS,
                trustScore = 95,
                riskLevel = RiskLevel.SAFE,
                category = "CONTACT",
                sourceLabel = "Device Contacts",
                reportCount = 0,
                patternNotes = patternNotes
            )
        }

        val directoryEntry = cloudRepository.lookupDirectory(normalized)
        if (directoryEntry != null) {
            val isSpamCat = directoryEntry.category in setOf("SPAM", "SCAM", "TELEMARKETER")
            val score = directoryEntry.trustScore.toInt().coerceIn(0, 100)
            val badge = when {
                isSpamCat || score < 35 -> TrustBadge.SUSPECTED_SPAM
                directoryEntry.verified -> TrustBadge.VERIFIED_BUSINESS
                else -> TrustBadge.COMMUNITY_REPORTED
            }
            val risk = when {
                score < 30 || directoryEntry.category == "SCAM" -> RiskLevel.HIGH
                isSpamCat || score < 60 -> RiskLevel.MEDIUM
                else -> RiskLevel.SAFE
            }
            return CallerLookupResult(
                rawNumber = rawNumber,
                normalizedNumber = normalized,
                displayName = directoryEntry.verifiedName.takeIf { it.isNotBlank() },
                trustBadge = badge,
                trustScore = score,
                riskLevel = risk,
                category = directoryEntry.category,
                sourceLabel = directoryEntry.sourceLabel.ifBlank { "Verified Registry" },
                reportCount = directoryEntry.spamReportCount.toInt(),
                patternNotes = patternNotes
            )
        }

        // No verified record found — return transparent unverified status with pattern score only
        val baseScore = if (patternNotes.isEmpty()) 50 else (50 - patternNotes.size * 12).coerceAtLeast(15)
        val risk = if (baseScore < 35) RiskLevel.MEDIUM else RiskLevel.LOW
        return CallerLookupResult(
            rawNumber = rawNumber,
            normalizedNumber = normalized,
            displayName = null,
            trustBadge = TrustBadge.UNVERIFIED,
            trustScore = baseScore,
            riskLevel = risk,
            category = "UNKNOWN",
            sourceLabel = "No verified identity record",
            reportCount = 0,
            patternNotes = patternNotes
        )
    }

    fun analyzeNumberPatterns(normalized: String): List<String> {
        val notes = mutableListOf<String>()
        val digits = normalized.filter { it.isDigit() }
        if (digits.length in 3..6) {
            notes += "Shortcode / automated service length (${digits.length} digits)"
        } else if (digits.length < 7 || digits.length > 15) {
            notes += "Non-standard E.164 digit length (${digits.length})"
        }
        val uniqueDigits = digits.toSet().size
        if (digits.length >= 7 && uniqueDigits <= 2) {
            notes += "Low-entropy repeating digit pattern"
        }
        if (digits.contains("00000") || digits.contains("123456")) {
            notes += "Sequential or masked VoIP trunk pattern"
        }
        return notes
    }
}

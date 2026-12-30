package com.example.data.security

import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedDeque

data class FraudCheckResult(
    val allowed: Boolean,
    val riskScore: Int = 0,
    val eventType: String = "",
    val reasonEn: String = "",
    val reasonBn: String = ""
)

class FraudProtectionEngine {
    private val recentAttempts = ConcurrentLinkedDeque<Long>()
    private val random = SecureRandom()

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun generateReferenceId(prefix: String): String {
        val bytes = ByteArray(5)
        random.nextBytes(bytes)
        val hex = bytes.joinToString("") { "%02X".format(it) }
        return "$prefix-$hex"
    }

    fun generateReferralCode(handleSeed: String): String {
        val cleaned = handleSeed.filter { it.isLetterOrDigit() }.uppercase().take(4).ifEmpty { "VEBD" }
        val suffix = (1000..9999).random()
        return "$cleaned$suffix"
    }

    fun validateBangladeshiWalletNumber(method: String, rawNumber: String): Boolean {
        val digits = rawNumber.filter { it.isDigit() }
        return when (method.uppercase()) {
            "BKASH", "NAGAD" -> digits.matches(Regex("^01[3-9]\\d{8}$"))
            "ROCKET" -> digits.matches(Regex("^01[3-9]\\d{8,9}$"))
            else -> false
        }
    }

    fun validateTrxId(rawTrxId: String): Boolean {
        val clean = rawTrxId.trim().uppercase()
        return clean.matches(Regex("^[A-Z0-9_-]{6,24}$"))
    }

    fun checkRewardVelocity(nowMillis: Long = System.currentTimeMillis()): FraudCheckResult {
        while (recentAttempts.peekFirst()?.let { nowMillis - it > 30_000L } == true) {
            recentAttempts.pollFirst()
        }
        recentAttempts.addLast(nowMillis)
        val count = recentAttempts.size
        return when {
            count >= 7 -> FraudCheckResult(
                allowed = false,
                riskScore = 85,
                eventType = "VELOCITY_BOT_SPIKE",
                reasonEn = "Too many reward requests in a short time. Please pause briefly.",
                reasonBn = "খুব অল্প সময়ে অনেকবার রিওয়ার্ড অনুরোধ করা হয়েছে। কিছুক্ষণ অপেক্ষা করুন।"
            )
            count >= 4 -> FraudCheckResult(
                allowed = true,
                riskScore = 35,
                eventType = "ELEVATED_ACTIVITY"
            )
            else -> FraudCheckResult(allowed = true, riskScore = 0)
        }
    }

    fun validateWatchDuration(actualWatchedSec: Int, requiredSec: Int): FraudCheckResult {
        return if (actualWatchedSec < requiredSec) {
            FraudCheckResult(
                allowed = false,
                riskScore = 60,
                eventType = "EARLY_WATCH_CLAIM",
                reasonEn = "Watch at least $requiredSec seconds to unlock coins.",
                reasonBn = "কয়েন পেতে কমপক্ষে $requiredSec সেকেন্ড ভিডিও দেখুন।"
            )
        } else {
            FraudCheckResult(allowed = true, riskScore = 0)
        }
    }

    fun validateCooldown(lastRewardMillis: Long?, cooldownSec: Int, nowMillis: Long = System.currentTimeMillis()): FraudCheckResult {
        if (lastRewardMillis == null) return FraudCheckResult(allowed = true)
        val elapsedSec = ((nowMillis - lastRewardMillis) / 1000L).toInt()
        return if (elapsedSec < cooldownSec) {
            val remaining = (cooldownSec - elapsedSec).coerceAtLeast(1)
            FraudCheckResult(
                allowed = false,
                riskScore = 40,
                eventType = "COOLDOWN_VIOLATION",
                reasonEn = "Reward cooldown active. Try again in ${remaining}s.",
                reasonBn = "কুলডাউন চলছে। ${remaining} সেকেন্ড পর আবার চেষ্টা করুন।"
            )
        } else {
            FraudCheckResult(allowed = true)
        }
    }

    fun validateReferralCode(inputCode: String, ownCode: String): FraudCheckResult {
        val code = inputCode.trim().uppercase()
        if (code.length < 5 || code.length > 16 || !code.matches(Regex("^[A-Z0-9]+$"))) {
            return FraudCheckResult(
                allowed = false,
                riskScore = 15,
                eventType = "INVALID_REFERRAL_FORMAT",
                reasonEn = "Enter a valid alphanumeric referral code.",
                reasonBn = "একটি সঠিক রেফারেল কোড লিখুন।"
            )
        }
        if (code == ownCode.uppercase()) {
            return FraudCheckResult(
                allowed = false,
                riskScore = 70,
                eventType = "SELF_REFERRAL_ATTEMPT",
                reasonEn = "You cannot use your own referral code.",
                reasonBn = "নিজের রেফারেল কোড নিজে ব্যবহার করা যাবে না।"
            )
        }
        return FraudCheckResult(allowed = true)
    }
}

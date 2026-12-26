package com.example.data.moderation

import com.example.data.model.ModerationStatus

data class ModerationResult(
    val status: ModerationStatus,
    val category: String = "",
    val reasonEn: String = "",
    val reasonBn: String = "",
    val matchedRule: String = ""
)

/**
 * Real deterministic on-device safety screener for captions, filenames, and media extensions.
 *
 * Honesty note: This engine catches prohibited/suspicious text, obfuscated keywords, and unsafe
 * disguised files locally with zero cost. Automated pixel-level detection of nudity, CSAM, or
 * graphic violence inside raw photos/videos requires a live server-side vision moderation API.
 */
class ContentModerationEngine {

    private val dangerousExtensions = setOf(
        "apk", "dex", "exe", "bat", "sh", "jar", "js", "vbs", "msi", "cmd", "scr", "php"
    )

    // Severe violations -> immediately BLOCKED + strike + temporary suspension pending review
    private val severeSexualTerms = listOf(
        "porn", "porno", "xxx", "xnxx", "xvideos", "nsfw", "nude", "naked", "sexvideo",
        "blowjob", "hentai", "erotic", "childporn", "cpvideo", "onlyfansleak", "sextape",
        "পর্ন", "নগ্ন", "উলঙ্গ", "চটি", "সেক্সভিডিও", "অশ্লীল", "যৌনভিডিও", "নীলছবি"
    )

    private val severeViolenceTerms = listOf(
        "behead", "beheading", "gore", "snuff", "murdervideo", "killingvideo", "terrorist",
        "bombrecipe", "makebomb", "massshoot", "isis", "decapitat", "slaughter",
        "খুনেরভিডিও", "গলাকাটা", "জবাই", "বোমাতৈরি", "সন্ত্রাসী", "রক্তপাত"
    )

    private val severeSelfHarmTerms = listOf(
        "suicide", "killmyself", "killyourself", "cutmywrist", "hangmyself", "selfharm",
        "আত্মহত্যা", "মরতেচাই", "নিজেকেশেষ"
    )

    private val severeIllegalTerms = listOf(
        "buyyaba", "sellyaba", "heroin", "meth", "cocaine", "buygun", "illegalweapon",
        "carding", "stolencc", "fakepassport", "fakenid",
        "ইয়াবাসেল", "মাদকবিক্রি", "হেরোইন", "অবৈধঅস্ত্র", "জালটাকা"
    )

    // Suspicious / borderline violations -> held for ADMIN REVIEW (not shown on public Feed)
    private val reviewTerms = listOf(
        "hotgirl", "18plus", "adultonly", "sexy", "bikini", "kissing", "romance18",
        "fight", "blood", "beatup", "weapon", "gun", "knife", "drug", "yaba", "weed", "alcohol",
        "gambling", "betting", "1xbet", "casino", "freebdt", "hackpassword", "otpscam",
        "phishing", "leak", "viralmms", "scam", "fraud",
        "১৮+", "হটভিডিও", "মারামারি", "রক্ত", "মাদক", "ইয়াবা", "জুয়া", "বেটিং",
        "ক্যাসিনো", "হ্যাক", "প্রতারণা", "ভাইরাললিঙ্ক", "ফাঁস"
    )

    fun evaluate(caption: String, fileName: String?, mimeType: String?): ModerationResult {
        // 1. Validate file extension & MIME safety
        val cleanName = fileName?.trim()?.lowercase().orEmpty()
        val ext = cleanName.substringAfterLast('.', missingDelimiterValue = "")
        if (ext.isNotEmpty() && ext in dangerousExtensions) {
            return ModerationResult(
                status = ModerationStatus.BLOCKED,
                category = "UNSAFE_FILE",
                reasonEn = "Executable or unsafe file type (.$ext) is not allowed.",
                reasonBn = "ক্ষতিকর বা অগ্রহণযোগ্য ফাইল ধরন (.$ext) আপলোড করা যাবে না।",
                matchedRule = "ext:$ext"
            )
        }
        if (!mimeType.isNullOrBlank() && !mimeType.startsWith("image/") && !mimeType.startsWith("video/")) {
            return ModerationResult(
                status = ModerationStatus.BLOCKED,
                category = "UNSUPPORTED_MEDIA",
                reasonEn = "Only photo and video files are allowed.",
                reasonBn = "শুধু ছবি এবং ভিডিও ফাইল আপলোড করা যাবে।",
                matchedRule = "mime:$mimeType"
            )
        }

        val combinedNormalized = normalizeForCheck("$caption $cleanName")
        val combinedCompact = combinedNormalized.replace(" ", "")

        // 2. Check severe violations first
        findMatch(combinedNormalized, combinedCompact, severeSexualTerms)?.let { term ->
            return ModerationResult(
                status = ModerationStatus.BLOCKED,
                category = "SEXUAL_CONTENT",
                reasonEn = "Blocked due to explicit or sexual content policy violation.",
                reasonBn = "অশ্লীল বা যৌন কনটেন্ট শনাক্ত হওয়ায় এটি আটকে দেওয়া হয়েছে।",
                matchedRule = term
            )
        }
        findMatch(combinedNormalized, combinedCompact, severeViolenceTerms)?.let { term ->
            return ModerationResult(
                status = ModerationStatus.BLOCKED,
                category = "VIOLENCE",
                reasonEn = "Blocked due to severe violence or harmful content policy violation.",
                reasonBn = "ভয়াবহ সহিংস বা ক্ষতিকর কনটেন্ট শনাক্ত হওয়ায় এটি আটকে দেওয়া হয়েছে।",
                matchedRule = term
            )
        }
        findMatch(combinedNormalized, combinedCompact, severeSelfHarmTerms)?.let { term ->
            return ModerationResult(
                status = ModerationStatus.BLOCKED,
                category = "SELF_HARM",
                reasonEn = "Blocked due to self-harm safety policy violation.",
                reasonBn = "আত্মক্ষতি সম্পর্কিত ঝুঁকিপূর্ণ কনটেন্ট হওয়ায় এটি আটকে দেওয়া হয়েছে।",
                matchedRule = term
            )
        }
        findMatch(combinedNormalized, combinedCompact, severeIllegalTerms)?.let { term ->
            return ModerationResult(
                status = ModerationStatus.BLOCKED,
                category = "ILLEGAL_CONTENT",
                reasonEn = "Blocked due to illegal goods or dangerous activity violation.",
                reasonBn = "বেআইনি পণ্য বা অবৈধ কার্যক্রমের সন্দেহে এটি আটকে দেওয়া হয়েছে।",
                matchedRule = term
            )
        }

        // 3. Check suspicious / borderline terms -> Admin Review queue
        findMatch(combinedNormalized, combinedCompact, reviewTerms)?.let { term ->
            return ModerationResult(
                status = ModerationStatus.PENDING_REVIEW,
                category = "SUSPICIOUS_REVIEW",
                reasonEn = "Sent to Admin Review for safety verification before appearing on the public feed.",
                reasonBn = "সন্দেহজনক মনে হওয়ায় এটি প্রকাশের আগে Admin Review-তে পাঠানো হয়েছে।",
                matchedRule = term
            )
        }

        return ModerationResult(status = ModerationStatus.APPROVED)
    }

    private fun normalizeForCheck(input: String): String {
        val sb = StringBuilder(input.length)
        for (raw in input.lowercase()) {
            when (raw) {
                '\u200B', '\u200C', '\u200D', '\uFEFF' -> Unit // strip zero-width chars
                '0' -> sb.append('o')
                '1' -> sb.append('i')
                '3' -> sb.append('e')
                '4', '@' -> sb.append('a')
                '5', '$' -> sb.append('s')
                '7' -> sb.append('t')
                '.', '_', '-', '*', '/', '\\', ',', '!', '?' -> sb.append(' ')
                else -> sb.append(raw)
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun findMatch(spaced: String, compact: String, terms: List<String>): String? {
        for (term in terms) {
            val cleanTerm = normalizeForCheck(term).replace(" ", "")
            if (cleanTerm.isEmpty()) continue
            val isAscii = cleanTerm.all { it.code < 128 }
            if (isAscii && cleanTerm.length <= 4) {
                val regex = Regex("(^|\\s)${Regex.escape(cleanTerm)}($|\\s)")
                if (regex.containsMatchIn(spaced)) return term
            } else {
                if (compact.contains(cleanTerm) || spaced.contains(term.lowercase())) return term
            }
        }
        return null
    }
}

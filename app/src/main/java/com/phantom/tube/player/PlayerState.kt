package com.phantom.tube.player

import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
data class AudioTrackOption(
    val id: String = "",
    val label: String = "",
    val languageCode: String = "",
    val isDefault: Boolean = false
)

/**
 * Turns any track/language code YouTube sends (Hindi / English / hi / en / "hi-IN" /
 * raw track ids) into a short friendly name users can recognise, e.g. "Hindi".
 * Falls back to the raw label only when nothing matches.
 */
/**
 * Reads the language tag out of a YouTube audio track id/xtags value.
 * Newer ids look like "251;Cg8KBWFjb250..." (itag + base64url protobuf with
 * lang=hi and acont=dubbed); older ones are plain codes like "hi.3".
 */
fun audioTrackLanguageCode(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    var s = trimmed
    val semi = s.indexOf(';')
    if (semi > 0 && s.substring(0, semi).all { it.isLetterOrDigit() }) s = s.substring(semi + 1)
    if (s.isEmpty()) return ""
    if (s.contains('=')) {
        s.replace(Regex("^[?]+"), "").split(':', '&', ',', ';').forEach { part ->
            val kv = part.split('=', limit = 2)
            if (kv.size == 2 && kv[0].trim().equals("lang", ignoreCase = true)) {
                return kv[1].trim()
            }
        }
    }
    val bytes: ByteArray? = try {
        val pad = "=".repeat((4 - s.length % 4) % 4)
        java.util.Base64.getUrlDecoder().decode(s + pad)
    } catch (_: Exception) {
        try {
            val pad = "=".repeat((4 - s.length % 4) % 4)
            java.util.Base64.getDecoder().decode(s + pad)
        } catch (_: Exception) { null }
    }
    if (bytes == null) {
        // Old-style ids like "hi.3" / "en-US.4".
        if (semi <= 0) {
            val pre = s.substringBefore('.')
            if (pre.length in 2..8 && pre.all { it.isLetter() || it == '-' || it == '_' }) return pre
        }
        return ""
    }
    if (bytes.isEmpty()) return ""
    val text = String(bytes, Charsets.ISO_8859_1)
    var from = 0
    while (true) {
        val idx = text.indexOf("lang", from)
        if (idx < 0) break
        val p = idx + 4
        if (p + 1 < text.length && text[p].code == 0x12) {
            val len = text[p + 1].code
            if (len in 2..32 && p + 2 + len <= text.length) {
                val v = text.substring(p + 2, p + 2 + len)
                if (v.all { it.isLetterOrDigit() || it == '-' || it == '_' }) return v
            }
        }
        from = idx + 4
    }
    // Fallback: old-style "hi.3" / "en-US.4".
    if (semi <= 0) {
        val pre = s.substringBefore('.')
        if (pre.length in 2..8 && pre.all { it.isLetter() || it == '-' || it == '_' }) return pre
    }
    return ""
}

private fun audioLocaleDisplayName(code: String): String? {
    val base = code.trim().substringBefore('-').substringBefore('_').substringBefore('(').trim()
    if (base.length !in 2..3) return null
    return try {
        val name = Locale.forLanguageTag(base).getDisplayLanguage(Locale.ENGLISH)
        if (name.isBlank() || name.equals(base, ignoreCase = true)) null
        else name.replaceFirstChar { it.titlecase(Locale.ROOT) }
    } catch (_: Exception) { null }
}

fun audioTrackDisplayName(label: String, languageCode: String): String {
    val names = mapOf(
        "orig" to "Original", "original" to "Original", "und" to "Original", "unknown" to "Original",
        "hi" to "Hindi", "hin" to "Hindi", "hindi" to "Hindi",
        "en" to "English", "eng" to "English", "english" to "English",
        "id" to "Bahasa Indonesia", "in" to "Bahasa Indonesia", "ind" to "Bahasa Indonesia", "indonesian" to "Bahasa Indonesia",
        "bn" to "Bengali", "ben" to "Bengali", "bengali" to "Bengali",
        "ta" to "Tamil", "tam" to "Tamil", "tamil" to "Tamil",
        "te" to "Telugu", "tel" to "Telugu", "telugu" to "Telugu",
        "mr" to "Marathi", "mar" to "Marathi", "marathi" to "Marathi",
        "pa" to "Punjabi", "pan" to "Punjabi", "punjabi" to "Punjabi",
        "gu" to "Gujarati", "guj" to "Gujarati", "gujarati" to "Gujarati",
        "kn" to "Kannada", "kan" to "Kannada", "kannada" to "Kannada",
        "ml" to "Malayalam", "mal" to "Malayalam", "malayalam" to "Malayalam",
        "ur" to "Urdu", "urd" to "Urdu", "urdu" to "Urdu",
        "es" to "Spanish", "spa" to "Spanish", "spanish" to "Spanish", "espanol" to "Spanish", "espanol latam" to "Spanish (LatAm)",
        "pt" to "Portuguese", "por" to "Portuguese", "portuguese" to "Portuguese",
        "ja" to "Japanese", "jpn" to "Japanese", "japanese" to "Japanese",
        "ko" to "Korean", "kor" to "Korean", "korean" to "Korean",
        "fr" to "French", "fra" to "French", "french" to "French",
        "de" to "German", "deu" to "German", "german" to "German",
        "it" to "Italian", "ita" to "Italian", "italian" to "Italian",
        "ru" to "Russian", "rus" to "Russian", "russian" to "Russian",
        "ar" to "Arabic", "ara" to "Arabic", "arabic" to "Arabic",
        "tr" to "Turkish", "tur" to "Turkish", "turkish" to "Turkish",
        "vi" to "Vietnamese", "vie" to "Vietnamese", "vietnamese" to "Vietnamese",
        "th" to "Thai", "tha" to "Thai", "thai" to "Thai",
        "ms" to "Malay", "may" to "Malay", "malay" to "Malay",
        "tl" to "Tagalog", "fil" to "Filipino", "tagalog" to "Tagalog", "filipino" to "Filipino",
        "pl" to "Polish", "pol" to "Polish", "polish" to "Polish",
        "nl" to "Dutch", "nld" to "Dutch", "dutch" to "Dutch",
        "uk" to "Ukrainian", "ukr" to "Ukrainian", "ukrainian" to "Ukrainian",
        "sv" to "Swedish", "swe" to "Swedish", "swedish" to "Swedish",
        "no" to "Norwegian", "nor" to "Norwegian", "norwegian" to "Norwegian",
        "da" to "Danish", "dan" to "Danish", "danish" to "Danish",
        "fi" to "Finnish", "fin" to "Finnish", "finnish" to "Finnish",
        "el" to "Greek", "ell" to "Greek", "greek" to "Greek",
        "he" to "Hebrew", "iw" to "Hebrew", "heb" to "Hebrew", "hebrew" to "Hebrew",
        "fa" to "Persian", "per" to "Persian", "persian" to "Persian",
        "cs" to "Czech", "ces" to "Czech", "czech" to "Czech",
        "hu" to "Hungarian", "hun" to "Hungarian", "hungarian" to "Hungarian",
        "ro" to "Romanian", "ron" to "Romanian", "romanian" to "Romanian"
    )
    fun lookup(raw: String): String? {
        val key = raw.trim().lowercase()
        if (key.isEmpty()) return null
        names[key]?.let { return it }
        val base = key.substringBefore('-').substringBefore('_').substringBefore('(').trim()
        names[base]?.let { return it }
        return null
    }
    val cleanLabel = label.trim()
    val xtLang = audioTrackLanguageCode(languageCode).ifBlank { audioTrackLanguageCode(cleanLabel) }
    val effectiveCode = languageCode.trim().ifBlank { xtLang }.ifBlank { audioTrackLanguageCode(label) }
    val codeName = lookup(effectiveCode) ?: audioLocaleDisplayName(effectiveCode)
    val labelName = if (cleanLabel.isNotEmpty() && cleanLabel.length <= 40) lookup(cleanLabel) else null
    val codeLower = effectiveCode.lowercase()
    val codeBase = codeLower.substringBefore('-').substringBefore('_')
    val labelLower = cleanLabel.lowercase()
    val looksLikeId = cleanLabel.contains(';') ||
        (cleanLabel.length > 24 && cleanLabel.none { it.isWhitespace() }) ||
        cleanLabel.contains('.') || cleanLabel.all { it.isDigit() }
    val rawLabel = cleanLabel.isEmpty() || looksLikeId ||
        labelLower == codeLower ||
        (codeBase.isNotEmpty() && labelLower == codeBase) ||
        (xtLang.isNotEmpty() && labelLower == xtLang.lowercase())
    if (!rawLabel) {
        // A readable name from YouTube ("Hindi", "English (US)", "Hindi (auto-dubbed)").
        return labelName ?: cleanLabel
    }
    return codeName ?: labelName ?: cleanLabel.ifBlank { effectiveCode.ifBlank { languageCode.trim() } }
}

@Immutable
data class PlayerState(
    val videoId: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val currentTimeSec: Float = 0f,
    val durationSec: Float = 0f,
    val bufferedFraction: Float = 0f,
    val playbackSpeed: Float = 1.0f,
    val currentQuality: String = "auto",
    val availableQualities: List<String> = emptyList(),
    val availableAudioTracks: List<AudioTrackOption> = emptyList(),
    val currentAudioTrackId: String = "",
    val errorCode: String? = null
) {
    val progressFraction: Float
        get() = if (durationSec > 0f) (currentTimeSec / durationSec).coerceIn(0f, 1f) else 0f

    val formattedCurrentTime: String
        get() = formatSeconds(currentTimeSec.toLong())

    val formattedDuration: String
        get() = formatSeconds(durationSec.toLong())

    private fun formatSeconds(totalSec: Long): String {
        val hours = totalSec / 3600
        val minutes = (totalSec % 3600) / 60
        val seconds = totalSec % 60
        return if (hours > 0) {
            String.format("%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%02d:%02d", minutes, seconds)
        }
    }
}

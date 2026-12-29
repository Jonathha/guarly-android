package com.example.cloud.features

import java.util.Locale

/** Resolves only an explicitly requested presentation key. Unknown keys cannot
 * map to Views, commands or resource IDs. The old meaning and behavior remain
 * in the original UI; an unfit value leaves its existing localized text. */
internal object LiveLabelPolicy {
    fun resolve(labels: Map<String, Map<String, String>>, key: String,
                language: String, fallback: CharSequence, maxLength: Int): CharSequence {
        val translations = labels[key] ?: return fallback
        val candidate = translations[language.lowercase(Locale.ROOT)] ?: translations["default"] ?: return fallback
        return candidate.takeIf { it.isNotBlank() && it.length <= maxLength &&
            it.none { ch -> ch.code < 0x20 || ch.code in 0x7f..0x9f } } ?: fallback
    }
}

package com.example.ui

import androidx.compose.ui.text.style.TextDirection

/**
 * Lightweight Urdu / Arabic RTL detection helper so Urdu replies render naturally
 * right-to-left while English and Roman Urdu keep left-to-right flow.
 */
object UrduRtlUtils {
    private val urduArabicRange = '\u0600'..'\u06FF'
    private val urduPresentationRange = '\uFB50'..'\uFDFF'
    private val urduFormsBRange = '\uFE70'..'\uFEFF'

    fun containsUrduScript(text: String): Boolean {
        return text.any { ch ->
            ch in urduArabicRange || ch in urduPresentationRange || ch in urduFormsBRange
        }
    }

    fun resolveTextDirection(text: String): TextDirection {
        return if (containsUrduScript(text)) TextDirection.ContentOrRtl else TextDirection.Content
    }

    fun isRtlLanguageName(languageLabel: String): Boolean {
        val norm = languageLabel.trim().lowercase()
        return norm == "urdu" || norm == "ur" || norm.startsWith("ur-") || norm == "arabic"
    }
}

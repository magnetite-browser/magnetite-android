package org.magnetitebrowser.android.model

import android.content.SharedPreferences
import uniffi.magnetite_mobile_core.cleanLink
import uniffi.magnetite_mobile_core.cleanOpenedLink

/**
 * Links without their tracking parameters (`utm_source`, `fbclid` and the
 * like), as the desktop takes them out: when a link is copied or shared, and
 * when one comes in from another app. Each can be turned off in Settings →
 * Links. The rules are the core's, the desktop's own.
 */
class Links(private val prefs: SharedPreferences) {
    /** `url` as it is copied or shared. */
    fun shared(url: String): String = if (prefs.getBoolean(COPIED, true)) cleanLink(url) else url

    /** `url` as it is opened when another app hands it over: one with a signature stays whole. */
    fun opened(url: String): String = if (prefs.getBoolean(OPENED, true)) cleanOpenedLink(url) else url

    companion object {
        const val COPIED = "links.cleanCopied"
        const val OPENED = "links.cleanOpened"
    }
}

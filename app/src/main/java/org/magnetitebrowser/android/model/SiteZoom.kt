package org.magnetitebrowser.android.model

import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.core.net.toUri
import org.json.JSONObject

/**
 * The text size chosen for a site, kept for its pages in every tab and for
 * the next start, as the desktop keeps a site's zoom.
 */
class SiteZoom(private val prefs: SharedPreferences) {
    private val sizes = runCatching { JSONObject(prefs.getString(KEY, null) ?: "{}") }.getOrDefault(JSONObject())

    /** The size for the pages of `url`'s site, in percent of the site's own; none: the site's own. */
    fun of(url: String?): Int? = host(url)?.let { sizes.optInt(it, 0) }?.takeIf { it > 0 }

    /** Keep `percent` for the site of `url`; none: the site's own size, which is not kept. */
    fun keep(percent: Int?, url: String?) {
        val host = host(url) ?: return
        if (percent == null) sizes.remove(host) else sizes.put(host, percent)
        prefs.edit { putString(KEY, sizes.toString()) }
    }

    private fun host(url: String?) = url?.toUri()?.host?.lowercase()

    private companion object {
        const val KEY = "zoom.sites"
    }
}

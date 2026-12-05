package org.magnetitebrowser.android.model

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.magnetite_mobile_core.FilterList
import uniffi.magnetite_mobile_core.RequestBlocker
import uniffi.magnetite_mobile_core.filterLists
import uniffi.magnetite_mobile_core.recommendedFilterLists
import uniffi.magnetite_mobile_core.requestBlocker
import uniffi.magnetite_mobile_core.updateFilterLists
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Content blocking with the desktop's filter lists (the core's `blocking`
 * module): on unless turned off, with the lists Settings chooses, and off
 * for the sites the reader allows.
 *
 * The lists are downloaded from their publishers once a web page opens, and
 * again when older than four days. They are kept in the app's cache: the
 * system may clear them, and they are downloaded again. The web view has no
 * rules of its own to give them to, so each page asks about every request
 * it makes (`blocks`), and the core's engine answers as the desktop's does.
 * The engine is made from the lists kept at start; a page restored then
 * waits for it and is blocked from its first request.
 */
class ContentBlocker(context: Context, private val prefs: SharedPreferences, private val scope: CoroutineScope) {
    /** Blocking is on. */
    var enabled by mutableStateOf(prefs.getBoolean(ENABLED, true))
        private set
    /** The lists chosen, by id. */
    var lists by mutableStateOf(
        prefs.getString(LISTS, null)?.split(",")?.filter { it.isNotEmpty() }
            ?: recommendedFilterLists(Locale.getDefault().toLanguageTag()),
    )
        private set
    /** Sites that load everything (`Address.site`). */
    var allowed by mutableStateOf(prefs.getStringSet(ALLOWED, null)?.toSet().orEmpty())
        private set
    /** The lists offered, with when each was downloaded. */
    var offered by mutableStateOf(listOf<FilterList>())
        private set
    /** Downloading, or making the engine. */
    var busy by mutableStateOf(false)
        private set
    /** Why the last download failed. */
    var lastError by mutableStateOf<String?>(null)
        private set

    private val dir = File(context.cacheDir, "filters").apply { mkdirs() }.path
    /** What the pages ask, read from their threads: the engine and where it is not used. */
    private class Rules(val engine: RequestBlocker, val allowed: Set<String>)

    @Volatile private var rules: Rules? = null
    private var engine: RequestBlocker? = null
    /** Open until the engine of the lists kept from the last start is made, or there is none. */
    private val ready = CountDownLatch(1)
    private var checkedAt: Long? = null
    /** A web page was opened: lists may be downloaded. */
    private var served = false

    init {
        offered = filterLists(dir)
        val ids = lists
        scope.launch {
            val made = withContext(Dispatchers.IO) { runCatching { requestBlocker(dir, ids) }.getOrNull() }
            if (engine == null) engine = made
            publish()
            ready.countDown()
        }
    }

    /**
     * Whether the page at `page` may not make its `method` request for `url`
     * of type `kind` (the engine's names: "script", "image"…). Asked from
     * the web engine's threads, never for the page's own address.
     */
    fun blocks(url: String, page: String, kind: String, method: String): Boolean {
        // At start only: the pages restored ask before the engine is made.
        if (ready.count > 0) ready.await(3, TimeUnit.SECONDS)
        val rules = rules ?: return false
        if (Address.site(page) in rules.allowed) return false
        return runCatching { rules.engine.blocks(url, page, kind, method) }.getOrDefault(false)
    }

    /** A web page is open: look for lists to download. */
    fun serve() {
        served = true
        refreshIfDue()
    }

    fun isAllowed(url: String) = Address.site(url) in allowed

    // Settings

    fun enable(on: Boolean) {
        enabled = on
        prefs.edit { putBoolean(ENABLED, on) }
        publish()
        if (on) refresh(remake = engine == null)
    }

    fun choose(id: String, on: Boolean) {
        lists = lists.filter { it != id } + if (on) listOf(id) else emptyList()
        prefs.edit { putString(LISTS, lists.joinToString(",")) }
        refresh(remake = true)
    }

    /** Let `site` load everything (`allow`), or block there again. */
    fun allow(site: String, allow: Boolean) {
        allowed = if (allow) allowed + site else allowed - site
        prefs.edit { putStringSet(ALLOWED, allowed) }
        publish()
    }

    // Lists

    /**
     * Look for lists to download, at most once an hour (the core downloads
     * only those older than four days), once a web page was opened: as on
     * the desktop, a first start downloads nothing before that.
     */
    fun refreshIfDue() {
        if (served && (checkedAt?.let { System.currentTimeMillis() - it > 3_600_000 } ?: true)) refresh(remake = false)
    }

    /** Download what is due, then make the engine again when a list came or went (`remake`: in any case). */
    fun refresh(remake: Boolean) {
        if (!enabled || busy) return
        busy = true
        checkedAt = System.currentTimeMillis()
        val ids = lists
        scope.launch {
            val update = withContext(Dispatchers.IO) { updateFilterLists(dir, ids) }
            lastError = update.error
            if (update.changed || remake || engine == null) {
                engine = withContext(Dispatchers.IO) { runCatching { requestBlocker(dir, ids) }.getOrNull() }
                publish()
            }
            offered = filterLists(dir)
            busy = false
            // The lists changed again meanwhile.
            if (ids != lists) refresh(remake = true)
        }
    }

    /** What the pages ask from now on. */
    private fun publish() {
        rules = engine?.takeIf { enabled }?.let { Rules(it, allowed) }
    }

    private companion object {
        const val ENABLED = "blocking.enabled"
        const val LISTS = "blocking.lists"
        const val ALLOWED = "blocking.allowed"
    }
}

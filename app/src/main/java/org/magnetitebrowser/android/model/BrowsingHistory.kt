package org.magnetitebrowser.android.model

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uniffi.magnetite_mobile_core.History
import uniffi.magnetite_mobile_core.Visit
import java.util.concurrent.Executors

/**
 * The pages visited on this device (the core's `History`): address, title
 * and time, kept for the period Settings chooses and never synced. Pages of
 * private spaces are not recorded (`Browser.page`).
 *
 * The core runs on a thread of its own, so its writes stay off the main
 * thread and in order; a read waits for the changes before it.
 */
class BrowsingHistory(context: Context) {
    private val core = History(context.filesDir.path)
    private val queue = Executors.newSingleThreadExecutor()

    /** How many days visits stay; 0: none are recorded. */
    var keepDays by mutableIntStateOf(core.keepDays().toInt())
        private set
    /** Goes up with every change, so what lists visits reads them again. */
    private var changes by mutableIntStateOf(0)

    /** A page went to `url` (`title`: the one it has then, if any). */
    fun visit(url: String, title: String) {
        if (keepDays > 0) run { it.visit(url, title) }
    }

    /** The page at `url` named itself. */
    fun name(url: String, title: String) {
        if (keepDays > 0 && title.isNotEmpty()) run { it.name(url, title) }
    }

    /** The visits whose title or address holds `query`, newest first. */
    fun visits(query: String = "", limit: Int = 500): List<Visit> {
        changes
        return queue.submit<List<Visit>> { core.visits(query, limit.toUInt()) }.get()
    }

    /** Visited pages for the address field, best match first. */
    fun suggestions(query: String, limit: Int = 4): List<Visit> {
        changes
        return queue.submit<List<Visit>> { core.suggest(query, limit.toUInt()) }.get()
    }

    fun remove(visit: Visit) = run { it.remove(visit.id) }

    /** Remove the visits from `since` on (milliseconds since 1970), or all of them. */
    fun clear(since: Long?) = run { it.clear(since?.div(1000)) }

    fun keep(days: Int) {
        keepDays = days
        run { it.setKeepDays(days.toUInt()) }
    }

    /** Write what is not written yet (the app goes to the background). */
    fun save() {
        queue.execute { core.save() }
    }

    private fun run(change: (History) -> Unit) {
        queue.execute { change(core) }
        changes++
    }

    companion object {
        /** The periods Settings offers, in days. */
        val periods = listOf(7, 30, 90, 365, 0)
    }
}

/** What a row shows: the page's title, or its site while it has none. */
val Visit.label get() = title.ifEmpty { Address.site(url) }

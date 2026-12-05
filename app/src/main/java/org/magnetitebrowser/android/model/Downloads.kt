package org.magnetitebrowser.android.model

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.webkit.URLUtil
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * The files pages download. The system's download manager fetches them into
 * the device's Downloads folder (the app's own files on Android 9 and
 * older, which may not write there without asking), and shows each while it
 * runs. The list of them is kept in `downloads.json`, without the addresses
 * they came from (as on the desktop), and without those of private spaces,
 * which the list shows only while the app runs. A running download shows in
 * a card over the page (`recent`).
 */
class Downloads(private val context: Context, private val scope: CoroutineScope) {
    enum class State { Running, Finished, Failed, Canceled }

    data class Item(
        val id: String = UUID.randomUUID().toString(),
        /** The file's name. */
        val name: String,
        /** When it started, in milliseconds since 1970. */
        val date: Long = System.currentTimeMillis(),
        val state: State = State.Running,
        /** In bytes, once known. */
        val size: Long? = null,
        /** The download manager's number for it. */
        val number: Long,
    )

    /** What a download needs to be tried again; only while the app runs. */
    class Source(
        val url: String,
        val agent: String,
        val disposition: String?,
        val type: String?,
        val cookies: String?,
        val referer: String?,
        /** Kept in the list for the next start: not a private space's. */
        val listed: Boolean,
    )

    /** Newest first. */
    var items by mutableStateOf(listOf<Item>())
        private set
    /** How far each running download is, 0 to 1; missing while unknown. */
    var progress by mutableStateOf(mapOf<String, Float>())
        private set
    /** The download to show in the card over the page, while it runs and for a few seconds after. */
    var recent by mutableStateOf<String?>(null)
        private set

    private val manager = context.getSystemService(DownloadManager::class.java)
    private val sources = HashMap<String, Source>()
    /** Downloads of private spaces: not written to `downloads.json`. */
    private val unlisted = HashSet<String>()
    private val file = File(context.filesDir, "downloads.json")
    private var watching: Job? = null
    private var hiding: Job? = null

    init {
        runCatching {
            val kept = JSONArray(file.readText())
            items = (0 until kept.length()).map { kept.getJSONObject(it) }.map {
                Item(
                    it.getString("id"), it.getString("name"), it.getLong("date"), State.valueOf(it.getString("state")),
                    it.optLong("size", -1).takeIf { size -> size >= 0 }, it.getLong("number"),
                )
            }
        }
        // The download manager goes on while the app is gone.
        if (items.any { it.state == State.Running }) watch()
    }

    /** Whether `item` can be tried again: it was started since the app did. */
    fun canRetry(item: Item) = item.id in sources

    /** Where the file of `item` is, for another app to open; none: it is gone (deleted since). */
    fun file(item: Item): Uri? =
        if (item.state == State.Finished) runCatching { manager.getUriForDownloadedFile(item.number) }.getOrNull() else null

    /** The type of the file of `item`, as the server named it. */
    fun type(item: Item): String? = runCatching { manager.getMimeTypeForDownloadedFile(item.number) }.getOrNull()

    /** A page asks to download what `source` names. Only the web's files: a page's own data is not fetched. */
    fun start(source: Source) {
        if (!Address.isWeb(source.url)) return
        val name = URLUtil.guessFileName(source.url, source.disposition, source.type)
        val request = DownloadManager.Request(source.url.toUri())
            .setTitle(name)
            .setMimeType(source.type)
            .addRequestHeader("User-Agent", source.agent)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        source.cookies?.let { request.addRequestHeader("Cookie", it) }
        source.referer?.let { request.addRequestHeader("Referer", it) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
        } else {
            request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, name)
        }
        val number = runCatching { manager.enqueue(request) }.getOrNull() ?: return
        val item = Item(name = name, number = number)
        sources[item.id] = source
        if (!source.listed) unlisted += item.id
        items = listOf(item) + items
        recent = item.id
        hiding?.cancel()
        save()
        watch()
    }

    fun cancel(item: Item) {
        runCatching { manager.remove(item.number) }
        update(item.id) { it.copy(state = State.Canceled) }
        ended(item.id)
    }

    /** Start a failed or canceled download again, from the beginning. */
    fun retry(item: Item) {
        val source = sources[item.id] ?: return
        remove(item, deleting = true)
        start(source)
    }

    /** Take `item` off the list; with `deleting`, its file goes too. A running one is stopped. */
    fun remove(item: Item, deleting: Boolean = false) {
        if (deleting || item.state == State.Running) runCatching { manager.remove(item.number) }
        forget(item.id)
        items = items.filter { it.id != item.id }
        save()
    }

    /** Take finished, failed and canceled downloads off the list; the files stay. */
    fun clear() {
        items.filter { it.state != State.Running }.forEach { forget(it.id) }
        items = items.filter { it.state == State.Running }
        save()
    }

    private fun forget(id: String) {
        sources.remove(id)
        unlisted.remove(id)
        progress = progress - id
        if (recent == id) recent = null
    }

    private fun update(id: String, change: (Item) -> Item) {
        items = items.map { if (it.id == id) change(it) else it }
        save()
    }

    /** The card stays six seconds after the download ended, as on the desktop. */
    private fun ended(id: String) {
        progress = progress - id
        hiding?.cancel()
        hiding = scope.launch {
            delay(6000)
            if (recent == id) recent = null
        }
    }

    /** Ask the download manager how the running downloads do, twice a second, until none runs. */
    private fun watch() {
        if (watching?.isActive == true) return
        watching = scope.launch {
            while (true) {
                val running = items.filter { it.state == State.Running }
                if (running.isEmpty()) break
                val now = withContext(Dispatchers.IO) { running.associate { it.id to look(it.number) } }
                for (item in running) {
                    // Taken off the list meanwhile.
                    if (items.none { it.id == item.id && it.state == State.Running }) continue
                    when (val seen = now[item.id]) {
                        // The download manager does not know it any more: removed in its own list.
                        null -> {
                            update(item.id) { it.copy(state = State.Canceled) }
                            ended(item.id)
                        }
                        else -> {
                            if (seen.state == State.Running) {
                                if (seen.size != null && seen.size > 0) progress = progress + (item.id to seen.done.toFloat() / seen.size)
                                if (seen.size != item.size || seen.name != null && seen.name != item.name) {
                                    update(item.id) { it.copy(size = seen.size ?: it.size, name = seen.name ?: it.name) }
                                }
                            } else {
                                update(item.id) { it.copy(state = seen.state, size = seen.size ?: it.size, name = seen.name ?: it.name) }
                                ended(item.id)
                            }
                        }
                    }
                }
                delay(500)
            }
        }
    }

    private class Seen(val state: State, val done: Long, val size: Long?, val name: String?)

    private fun look(number: Long): Seen? = runCatching {
        manager.query(DownloadManager.Query().setFilterById(number)).use { rows ->
            if (!rows.moveToFirst()) return@use null
            fun long(column: String) = rows.getLong(rows.getColumnIndexOrThrow(column))
            val state = when (rows.getInt(rows.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_SUCCESSFUL -> State.Finished
                DownloadManager.STATUS_FAILED -> State.Failed
                else -> State.Running
            }
            // Where the file went: the download manager gives it another name when that one is taken.
            val name = rows.getString(rows.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))?.toUri()?.lastPathSegment
            Seen(state, long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR), long(DownloadManager.COLUMN_TOTAL_SIZE_BYTES).takeIf { it > 0 }, name)
        }
    }.getOrNull()

    private fun save() {
        val kept = JSONArray(
            items.filter { it.id !in unlisted }.map {
                JSONObject().put("id", it.id).put("name", it.name).put("date", it.date).put("state", it.state.name)
                    .putOpt("size", it.size).put("number", it.number)
            },
        )
        runCatching {
            val temp = File(file.path + ".part")
            temp.writeText(kept.toString())
            temp.renameTo(file)
        }
    }
}

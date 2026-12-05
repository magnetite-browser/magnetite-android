package org.magnetitebrowser.android.model

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.magnetite_mobile_core.Accent
import uniffi.magnetite_mobile_core.Archived
import uniffi.magnetite_mobile_core.Device
import uniffi.magnetite_mobile_core.DeviceTab
import uniffi.magnetite_mobile_core.Sidebar
import uniffi.magnetite_mobile_core.Space
import uniffi.magnetite_mobile_core.SyncException
import uniffi.magnetite_mobile_core.cached
import uniffi.magnetite_mobile_core.cachedArchive
import uniffi.magnetite_mobile_core.addBookmark
import uniffi.magnetite_mobile_core.addFavorite
import uniffi.magnetite_mobile_core.exchange
import uniffi.magnetite_mobile_core.forget
import uniffi.magnetite_mobile_core.archiveClosed
import uniffi.magnetite_mobile_core.forgetArchived
import uniffi.magnetite_mobile_core.join as joinChain
import uniffi.magnetite_mobile_core.moveFavorite
import uniffi.magnetite_mobile_core.movePinned
import uniffi.magnetite_mobile_core.moveSpace
import uniffi.magnetite_mobile_core.newFolder
import uniffi.magnetite_mobile_core.newSpace
import uniffi.magnetite_mobile_core.pin
import uniffi.magnetite_mobile_core.refresh
import uniffi.magnetite_mobile_core.refreshArchive
import uniffi.magnetite_mobile_core.remove
import uniffi.magnetite_mobile_core.removeBookmark
import uniffi.magnetite_mobile_core.removeFolder
import uniffi.magnetite_mobile_core.removeSpace
import uniffi.magnetite_mobile_core.rename
import uniffi.magnetite_mobile_core.restore
import uniffi.magnetite_mobile_core.setSpaceColor
import uniffi.magnetite_mobile_core.setSpaceIcon
import java.io.File
import java.util.UUID

/**
 * This device's place in a sync chain. It reads the chain's sidebar and
 * archive. Its changes to them show at once, marked `pending`, and the core
 * writes them into the chain with the next `exchange` (see the core's notes
 * on how, and on when a desktop is asked to make them).
 */
class Sync(context: Context) {
    var sidebar by mutableStateOf<Sidebar?>(null)
        private set
    /** The chain's closed tabs, newest first. */
    var archive by mutableStateOf<List<Archived>>(emptyList())
        private set
    var server by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var lastError by mutableStateOf<String?>(null)
        private set
    /** When the chain was last read, in milliseconds since 1970. */
    var lastSync by mutableStateOf<Long?>(null)
        private set

    val joined get() = server != null

    val prefs = context.getSharedPreferences("magnetite", Context.MODE_PRIVATE)
    private val secret = SecretStore(prefs, "sync.secret")
    /** Where the core keeps the sidebar it last read. */
    private val dir = File(context.filesDir, "sync").path
    private val deviceName = Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
        ?: Build.MODEL

    init {
        val known = prefs.getString(SERVER, null)
        if (known != null && secret.read() != null) {
            server = known
            sidebar = runCatching { cached(dir) }.getOrNull()
            archive = runCatching { cachedArchive(dir) }.getOrDefault(emptyList())
        }
    }

    /** Join the chain of the 24 `words` on `server`. The caller reads it next. */
    suspend fun join(server: String, words: String) {
        busy = true
        lastError = null
        try {
            val code = withContext(Dispatchers.IO) { joinChain(server, words) }
            if (!secret.write(code)) throw IllegalStateException("the sync code could not be stored on this device")
            prefs.edit { putString(SERVER, server) }
            this.server = server
        } catch (e: Exception) {
            lastError = text(e)
        }
        busy = false
    }

    /**
     * Forget the code and the sidebar here. The chain and the other devices
     * stay as they are.
     */
    fun leave() {
        secret.remove()
        prefs.edit { remove(SERVER) }
        runCatching { forget(dir) }
        server = null
        sidebar = null
        archive = emptyList()
        lastError = null
        lastSync = null
    }

    suspend fun refresh() {
        val server = server ?: return
        val code = secret.read() ?: return
        if (busy) return
        busy = true
        try {
            withContext(Dispatchers.IO) { refresh(server, code, dir) }?.let { sidebar = it }
            archive = withContext(Dispatchers.IO) { refreshArchive(server, code, dir) }
            lastError = null
            lastSync = System.currentTimeMillis()
        } catch (e: Exception) {
            lastError = text(e)
        }
        busy = false
    }

    /** Joined, and the last sync is a while ago. */
    val due get() = joined && (lastSync?.let { System.currentTimeMillis() - it > INTERVAL } ?: true)

    /** Whether the chain's other devices see the tabs open here. */
    var sharesTabs by mutableStateOf(prefs.getBoolean(SHARES_TABS, true))
        private set

    fun shareTabs(on: Boolean) {
        prefs.edit { putBoolean(SHARES_TABS, on) }
        sharesTabs = on
    }

    /** This install, as the chain's other devices see it. */
    private fun device(): Device {
        val id = prefs.getString(DEVICE, null)
            ?: UUID.randomUUID().toString().also { prefs.edit { putString(DEVICE, it) } }
        return Device(id, deviceName)
    }

    /**
     * Write the changes made here into the chain, and tell it which `tabs`
     * are open here. Returns the ids of the tabs another device took over;
     * none when it could not be asked.
     */
    suspend fun exchange(tabs: List<DeviceTab>): List<String> {
        val server = server ?: return emptyList()
        val code = secret.read() ?: return emptyList()
        val device = device()
        return try {
            val taken = withContext(Dispatchers.IO) { exchange(server, code, device, tabs, dir) }
            // What was written is no longer waiting.
            show()
            taken
        } catch (e: Exception) {
            lastError = text(e)
            emptyList()
        }
    }

    // Changes to the sidebar

    /** Pin `url` last in `space`'s pinned tree. */
    suspend fun pin(url: String, title: String, space: Space) = change { pin(it, space.id, url, title) }

    /** Make `url` a favorite of `space`'s profile. */
    suspend fun addFavorite(url: String, title: String, space: Space) = change { addFavorite(it, space.id, url, title) }

    /**
     * A new space after the others, with the desktop's default icon and
     * colour unless others are given.
     */
    suspend fun newSpace(title: String, icon: String? = null, accent: Accent? = null) {
        val before = sidebar?.spaces.orEmpty().map { it.id }.toSet()
        change { newSpace(it, title, icon) }
        // The space this made, to give it its colour: the change after it.
        val made = sidebar?.spaces?.firstOrNull { it.id !in before }
        if (accent != null && made != null) setColor(accent, made.id)
    }

    /** Name the space, folder, pinned page or favorite `item` `title`. */
    suspend fun rename(item: String, title: String) = change { rename(it, item, title) }

    /** Give space `space` the icon `icon`, one of the desktop's (`SpaceIcon`); none: no icon of its own. */
    suspend fun setIcon(icon: String?, space: String) = change { setSpaceIcon(it, space, icon) }

    /** Give space `space` the colour `accent`; none: no colour of its own. */
    suspend fun setColor(accent: Accent?, space: String) = change { setSpaceColor(it, space, accent) }

    /** Put space `space` before space `before`; last without one. */
    suspend fun moveSpace(space: String, before: String?) = change { moveSpace(it, space, before) }

    /**
     * Delete space `space`: its pinned and Today tabs go to the archive, its
     * bookmarks go with it. The chain's last space stays.
     */
    suspend fun removeSpace(space: String) = change { removeSpace(it, space) }

    /** Put favorite `item` before favorite `before` among the favorites of all profiles; last without one. */
    suspend fun moveFavorite(item: String, before: String?) = change { moveFavorite(it, item, before) }

    /** A new folder named `title`, last in the pinned tree of `space`, or last in its folder `parent`. */
    suspend fun newFolder(title: String, space: String, parent: String?) = change { newFolder(it, space, title, parent) }

    /**
     * Put pinned tab or folder `item` into folder `folder` of its space
     * (none: the top of the pinned tree), before `before` there; last
     * without one.
     */
    suspend fun movePinned(item: String, folder: String?, before: String?) = change { movePinned(it, item, folder, before) }

    /** Remove folder `folder` of a pinned tree; what is in it stays where the folder was. */
    suspend fun removeFolder(folder: String) = change { removeFolder(it, folder) }

    /** Save `url` as a bookmark of `space`, first of its bookmarks. */
    suspend fun addBookmark(url: String, title: String, space: Space) = change { addBookmark(it, space.id, url, title) }

    /** Remove bookmark `item`, for good. */
    suspend fun removeBookmark(item: String) = change { removeBookmark(it, item) }

    /** Unpin pinned page `item`, or remove favorite `item`. It goes to the archive. */
    suspend fun remove(item: String) = change { remove(it, item) }

    /** Bring archived tab `item` back as a Today tab of its space. */
    suspend fun restore(item: String) = change { restore(it, item) }

    /** Remove archived tab `item` from the archive for good. */
    suspend fun forgetArchived(item: String) = change {
        forgetArchived(it, item)
        cached(it)
    }

    /** A tab closed here goes to the chain's archive. */
    suspend fun archiveClosed(id: String, space: String, url: String, title: String) = change {
        archiveClosed(it, space, id, url, title)
        cached(it)
    }

    /**
     * Show the sidebar and archive as the core keeps them now. Not after
     * leaving the chain while they were read: that chain's would show again.
     */
    private suspend fun show() {
        val (kept, closed) = withContext(Dispatchers.IO) {
            runCatching { cached(dir) }.getOrNull() to runCatching { cachedArchive(dir) }.getOrNull()
        }
        if (!joined) return
        kept?.let { sidebar = it }
        closed?.let { archive = it }
    }

    /**
     * Keep a change until it is written (`make` gets the core's folder) and
     * show the sidebar and archive with it; as `show`, not after leaving.
     */
    private suspend fun change(make: (String) -> Sidebar?) {
        try {
            val (shown, closed) = withContext(Dispatchers.IO) { make(dir) to cachedArchive(dir) }
            if (!joined) return
            shown?.let { sidebar = it }
            archive = closed
        } catch (e: Exception) {
            lastError = text(e)
        }
    }

    private fun text(error: Exception): String {
        val message = (error as? SyncException)?.message ?: error.message ?: error.toString()
        return message.replaceFirstChar { it.uppercase() } + "."
    }

    private companion object {
        const val SERVER = "sync.server"
        const val SHARES_TABS = "sync.sharesTabs"
        const val DEVICE = "device.id"
        /** Asked again when the app comes to the front after this long. */
        const val INTERVAL = 5 * 60 * 1000L
    }
}

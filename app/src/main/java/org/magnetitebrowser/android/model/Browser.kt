package org.magnetitebrowser.android.model

import android.annotation.SuppressLint
import android.app.Activity
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import org.json.JSONArray
import org.json.JSONObject
import org.magnetitebrowser.android.web.WebPage
import uniffi.magnetite_mobile_core.Accent
import uniffi.magnetite_mobile_core.Archived
import uniffi.magnetite_mobile_core.DeviceTab
import uniffi.magnetite_mobile_core.Page
import uniffi.magnetite_mobile_core.Space
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/**
 * A tab open on this device. Tabs are not synced: the chain's sidebar is
 * what the desktop wrote, and a tab opened from it lives here only.
 */
data class Tab(
    val id: String = UUID.randomUUID().toString(),
    /** The space it was opened in; its pages use that space's profile. */
    val space: String,
    val url: String,
    val title: String = "",
    /** The sidebar item it was opened from, so that item shows it again. */
    val origin: String? = null,
    /** When it was last on screen, in milliseconds since 1970. */
    val used: Long = System.currentTimeMillis(),
) {
    /** What a row shows: the page's title, or its site while it has none. */
    val label get() = title.ifEmpty { Address.site(url) }

    fun json(): JSONObject = JSONObject().put("id", id).put("space", space).put("url", url)
        .put("title", title).putOpt("origin", origin).put("used", used)

    companion object {
        fun of(json: JSONObject) = Tab(
            json.getString("id"), json.getString("space"), json.getString("url"),
            json.optString("title"), json.optString("origin").ifEmpty { null },
            // A tab kept before its last use was: unused from now on.
            json.optLong("used", System.currentTimeMillis()),
        )
    }
}

/** The tabs of this device, the space in front, and the pages behind them. */
// Profiles are only touched where `profiles` says the web engine has them.
@SuppressLint("RequiresFeature")
class Browser(
    private val activity: Activity,
    private val host: WebPage.Host,
    private val scope: CoroutineScope,
) {
    val sync = Sync(activity)
    val history = BrowsingHistory(activity)
    val blocker = ContentBlocker(activity, sync.prefs, scope)
    val downloads = Downloads(activity, scope)
    val links = Links(sync.prefs)
    val snapshots = Snapshots(activity)
    private val zoom = SiteZoom(sync.prefs)
    var tabs by mutableStateOf(listOf<Tab>())
        private set
    /** Tabs sent to the desktop that no desktop has opened yet. */
    var sent by mutableStateOf(listOf<Tab>())
        private set
    /** The id of the tab on screen; none: the sidebar is the start page. */
    var front by mutableStateOf<String?>(null)
        private set
    /**
     * How the tab in front came there: +1 from the tab opened after it, -1
     * from the one before (a swipe along the bar), 0 otherwise. The page
     * comes in from that side.
     */
    var arrival by mutableIntStateOf(0)
        private set
    var spaceId by mutableStateOf(HOME.id)
        private set
    /** Goes up when the address field should take the keyboard (a key of a hardware keyboard). */
    var addressAsked by mutableIntStateOf(0)
        private set

    /** The pages loaded right now, by tab. A tab without one loads when shown. */
    private val pages = HashMap<String, WebPage>()
    /** Goes up when a loaded page was dropped, so what shows it asks for a new one. */
    private var dropped by mutableIntStateOf(0)
    private val file = File(activity.filesDir, "tabs.json")
    /** Whether spaces can have cookies and logins of their own on this device. */
    private val profiles = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    init {
        Favicons.start(activity)
        // Profiles of private spaces are not meant to outlive the app.
        if (profiles) {
            val store = ProfileStore.getInstance()
            store.allProfileNames.filter { it.startsWith(PRIVATE) }.forEach { store.deleteProfile(it) }
        }
        runCatching {
            val saved = JSONObject(file.readText())
            tabs = saved.getJSONArray("tabs").tabs()
            sent = saved.optJSONArray("sent")?.tabs().orEmpty()
            front = saved.optString("front").ifEmpty { null }
            spaceId = saved.getString("space")
        }
        snapshots.keepOnly(tabs.map { it.id }.toSet())
        settle()
    }

    // Spaces

    val spaces: List<Space> get() = (sync.sidebar?.spaces?.takeIf { it.isNotEmpty() } ?: listOf(HOME)) + PRIVATE_SPACE

    /** The chain's spaces: those that can be changed, and that pages can be kept in. */
    val chainSpaces: List<Space> get() = sync.sidebar?.spaces.orEmpty()

    /** Whether `tab` is in this phone's private space. */
    fun isPrivate(tab: Tab) = tab.space == PRIVATE_SPACE.id
    val space: Space get() = spaces.firstOrNull { it.id == spaceId } ?: spaces[0]
    val frontTab: Tab? get() = tabs.firstOrNull { it.id == front }

    fun tabs(space: Space) = tabs.filter { it.space == space.id }

    fun show(space: Space) {
        spaceId = space.id
        save()
    }

    /**
     * After the sidebar changed: tabs of a space that is gone, open or sent,
     * move to the first one, and the space in front is one that exists.
     */
    fun settle() {
        val known = spaces.map { it.id }.toSet()
        val first = spaces[0].id
        tabs = tabs.map { tab ->
            if (tab.space in known) tab else tab.copy(space = first).also { drop(it.id) }
        }
        sent = sent.map { if (it.space in known) it else it.copy(space = first) }
        if (spaceId !in known) spaceId = first
        if (frontTab == null) front = null
        save()
    }

    // Tabs

    /**
     * Open `url` in a new tab of the space in front and show it; with
     * `inBackground`, behind the tab in front.
     */
    fun open(url: String, origin: String? = null, inBackground: Boolean = false, space: String = this.space.id) {
        val tab = Tab(space = space, url = url, origin = origin)
        tabs = listOf(tab) + tabs
        if (!inBackground) {
            snapshot()
            arrival = 0
            front = tab.id
            spaceId = tab.space
        }
        save()
    }

    /** A link another app handed over: a new tab, without the link's tracking parameters. */
    fun openLink(url: String) = open(links.opened(url))

    /** Show the tab of sidebar item `page` in `space`, opening one if there is none. */
    fun open(page: Page, space: String = this.space.id) {
        val tab = tabs.firstOrNull { it.origin == page.id && it.space == space }
        if (tab != null) show(tab) else open(page.url, page.id, space = space)
    }

    /** The search engine Settings chose, as a template (`Address.engines`). */
    val searchTemplate: String get() = sync.prefs.getString(SEARCH, null) ?: Address.engines[0].second

    /** Go to what the address field holds: in the tab in front, else a new one. */
    fun go(text: String) {
        Address.url(text, searchTemplate)?.let(::load)
    }

    /** Load `url` in the tab in front, else in a new one. */
    fun load(url: String) {
        val tab = frontTab
        if (tab != null) page(tab).view.loadUrl(url) else open(url)
    }

    fun show(tab: Tab) = show(tab, 0)

    private fun show(tab: Tab, from: Int) {
        if (front != tab.id) snapshot()
        arrival = from
        spaceId = tab.space
        front = tab.id
        tabs = tabs.map { if (it.id == tab.id) it.copy(used = System.currentTimeMillis()) else it }
        save()
    }

    /**
     * The tab beside the one in front, among those of its space: the one
     * opened after it (`newer`) or before it. None at that end of the row.
     */
    fun neighbour(newer: Boolean): Tab? {
        val tab = frontTab ?: return null
        // Newest first, as the sidebar lists them.
        val row = tabs.filter { it.space == tab.space }
        return row.getOrNull(row.indexOf(tab) + if (newer) -1 else 1)
    }

    /** Show the tab beside the one in front (`neighbour`), if there is one. */
    fun showNeighbour(newer: Boolean): Boolean {
        val tab = neighbour(newer) ?: return false
        show(tab, if (newer) 1 else -1)
        return true
    }

    /**
     * Move `tab` to `space`. Its page loads again there, with that space's
     * cookies and logins; the sidebar item it was opened from stays behind.
     */
    fun move(tab: Tab, space: Space) {
        if (tab.space == space.id || tabs.none { it.id == tab.id }) return
        tabs = tabs.map { if (it.id == tab.id) it.copy(space = space.id, origin = null) else it }
        drop(tab.id)
        // Its page loads again there: no picture of it as it was, which a
        // private space must not leave in the cache either.
        snapshots.forget(tab.id)
        // The tab on screen stays on screen, in its new space.
        if (front == tab.id) spaceId = space.id
        save()
        shareTabsSoon()
    }

    /** Put `tab` at the place of `target` in the row of their space; the tabs between them make room. */
    fun move(tab: Tab, target: Tab) {
        val from = tabs.indexOfFirst { it.id == tab.id }
        val to = tabs.indexOfFirst { it.id == target.id }
        if (from < 0 || to < 0 || from == to || tabs[from].space != tabs[to].space) return
        tabs = tabs.toMutableList().apply { add(to, removeAt(from)) }
        save()
    }

    /** Open the page of `tab` once more, in a tab beside it, and show that. */
    fun duplicate(tab: Tab) {
        val at = tabs.indexOfFirst { it.id == tab.id }
        if (at < 0) return
        val copy = Tab(space = tab.space, url = tabs[at].url, title = tabs[at].title)
        tabs = tabs.toMutableList().apply { add(at, copy) }
        show(copy)
    }

    /** Back to the sidebar; the tab stays open. */
    fun showSidebar() {
        snapshot()
        front = null
        save()
    }

    /**
     * A new tab: the start page of `space` (the one in front), typing an
     * address. The tab itself opens with the address.
     */
    fun newTab(space: Space? = null) {
        if (space != null) spaceId = space.id
        showSidebar()
        addressAsked++
    }

    fun askAddress() {
        addressAsked++
    }

    /**
     * Close `tab`. With `archived` it goes to the chain's archive, where
     * every device can bring it back; not when it only moves elsewhere.
     */
    fun close(tab: Tab, archived: Boolean = true) {
        if (archived) archive(tab)
        tabs = tabs.filter { it.id != tab.id }
        drop(tab.id)
        snapshots.forget(tab.id)
        if (front == tab.id) front = null
        save()
    }

    /**
     * A record of `tab` in the chain's archive. None for a private tab or
     * one of a space that keeps nothing, none while Settings keeps the open
     * tabs from the other devices, and none for a tab that shows a sidebar
     * item: the item stays. None either for a page that is no web page: the
     * tab keeps the last web address it had, so its loaded page says.
     */
    private fun archive(tab: Tab) {
        if (leavesRecord(tab)) change { it.archiveClosed(tab.id, tab.space, tab.url, tab.title) }
    }

    /** Whether closing `tab` leaves a record in the chain's archive (`archive`). */
    private fun leavesRecord(tab: Tab): Boolean {
        if (!sync.joined || !sync.sharesTabs || tab.origin != null || isPrivate(tab)) return false
        val space = sync.sidebar?.spaces?.firstOrNull { it.id == tab.space } ?: return false
        return !space.ephemeral && Address.isWeb(pages[tab.id]?.url ?: tab.url)
    }

    /**
     * Delete `space` from the chain, as a desktop does: its pinned and Today
     * tabs go to the chain's archive, and so do the tabs open in it here,
     * before it goes; its bookmarks go with it. Another space shows.
     */
    fun delete(space: Space) {
        val open = tabs(space)
        val recorded = open.filter(::leavesRecord)
        change { sync ->
            // In this order: a closed tab is archived for a space the chain has.
            for (tab in recorded) sync.archiveClosed(tab.id, tab.space, tab.url, tab.title)
            sync.removeSpace(space.id)
            settle()
        }
        open.forEach { close(it, archived = false) }
        if (spaceId == space.id) spaces.firstOrNull { it.id != space.id }?.let { spaceId = it.id }
        save()
    }

    fun closeAll(space: Space) = tabs(space).forEach { close(it) }

    // Tidying

    /** After how long unused a tab is archived, in hours; 0: never. */
    var archiveAfterHours: Int
        get() = sync.prefs.getInt(ARCHIVE_AFTER, ARCHIVE_TIMES[0])
        set(hours) = sync.prefs.edit { putInt(ARCHIVE_AFTER, hours) }

    /**
     * Close the tabs that were not on screen for the time set in Settings,
     * as the desktop archives its Today tabs. Only those that go to the
     * chain's archive (`leavesRecord`), where they can be brought back: a
     * tab that would be gone for good stays, and so does the one in front
     * and one that shows a sidebar item.
     */
    fun archiveUnused() {
        val hours = archiveAfterHours
        if (hours <= 0) return
        val limit = System.currentTimeMillis() - hours * 3_600_000L
        tabs.filter { it.id != front && it.used < limit && leavesRecord(it) }.forEach { close(it) }
    }

    /**
     * The pinned page or favorite `tab` was opened from, if the page in the
     * tab (at `url`) is another by now: where "Back to …" goes.
     */
    fun origin(tab: Tab, url: String): Page? {
        val id = tab.origin ?: return null
        val space = spaces.firstOrNull { it.id == tab.space } ?: return null
        val item = space.pinned.firstNotNullOfOrNull { row -> row.item.page?.takeIf { it.id == id } }
            ?: space.favorites.firstOrNull { it.id == id } ?: return null
        return item.takeIf { url.removeSuffix("/") != it.url.removeSuffix("/") }
    }

    // Other devices

    /** Hand `url` to the desktop without opening it here. */
    fun sendToDesktop(url: String, space: String = this.space.id) {
        sent = listOf(Tab(space = space, url = url)) + sent
        save()
        scope.launch { shareTabs() }
    }

    /**
     * Hand `tab` to the desktop: it closes here and waits in `sent` until a
     * desktop opened it.
     */
    fun sendToDesktop(tab: Tab) {
        close(tab, archived = false)
        sent = listOf(tab) + sent
        save()
        scope.launch { shareTabs() }
    }

    /** Open a sent tab here again. */
    fun takeBack(tab: Tab) {
        forgetSent(tab)
        tabs = listOf(tab) + tabs
        show(tab)
    }

    fun forgetSent(tab: Tab) {
        sent = sent.filter { it.id != tab.id }
        save()
    }

    /**
     * Make a change to the chain's sidebar (`Sync`), then tell the chain at
     * once.
     */
    fun change(make: suspend (Sync) -> Unit) {
        scope.launch {
            make(sync)
            shareTabs()
        }
    }

    /**
     * Bring archived tab `tab` back as a Today tab of its space, for the
     * whole chain, and open its address here in that space, with that
     * space's profile. The core knows the space (the first one when its own
     * is gone), so it opens once the core has made the change; in the space
     * in front when the change failed. Always a new tab: one still open from
     * the item may show another page by now.
     */
    fun restore(tab: Archived) {
        scope.launch {
            sync.restore(tab.id)
            val space = sync.sidebar?.spaces?.firstOrNull { space -> space.today.any { it.id == tab.id } }
            if (space != null) open(tab.url, origin = tab.id, space = space.id) else open(tab.url)
            shareTabs()
        }
    }

    /** Read the chain's sidebar, then tell the chain about the tabs here. */
    suspend fun syncNow() {
        sync.refresh()
        settle()
        shareTabs()
    }

    fun syncSoon() {
        scope.launch { syncNow() }
    }

    fun syncIfDue() {
        if (sync.due) syncSoon()
    }

    fun shareTabsSoon() {
        scope.launch { shareTabs() }
    }

    /**
     * List the tabs open here in the chain, and close those another device
     * took over. Tabs of private spaces are never listed.
     */
    suspend fun shareTabs() {
        if (!sync.joined) return
        // Twice at most: after closing what was taken, the list is sent
        // again without it, so the other device can forget the handover.
        repeat(2) {
            val taken = sync.exchange(listed()).toSet()
            if (taken.isEmpty()) return
            tabs.filter { it.id in taken }.forEach { close(it, archived = false) }
            sent = sent.filter { it.id !in taken }
            save()
        }
    }

    /** What the chain is told: the sent tabs, and the open ones unless Settings says no. */
    private fun listed(): List<DeviceTab> {
        val known = sync.sidebar?.spaces.orEmpty().associateBy { it.id }
        fun entry(tab: Tab, later: Boolean): DeviceTab? {
            if (isPrivate(tab) || known[tab.space]?.ephemeral == true) return null
            return DeviceTab(tab.id, tab.url, tab.title, known[tab.space]?.id, later)
        }
        val open = if (sync.sharesTabs) tabs.mapNotNull { entry(it, false) } else emptyList()
        return sent.mapNotNull { entry(it, true) } + open
    }

    // Pages

    /** The page of `tab`, loaded now if it was not. */
    fun page(tab: Tab): WebPage {
        dropped // Read, so what shows the page asks again after it was dropped.
        return pages.getOrPut(tab.id) {
            val space = spaces.firstOrNull { it.id == tab.space } ?: spaces[0]
            WebPage(activity, tab.url, profile(space), space.ephemeral, host, blocker, downloads, zoom).also { page ->
                page.changed = { url, title -> note(tab.id, url, title) }
                // In the page's own space, whatever space is in front: a
                // private page's links stay private.
                page.opensTab = { url, behind -> open(url, inBackground = behind, space = space.id) }
                page.closes = { tabs.firstOrNull { it.id == tab.id }?.let(::close) }
                // Loaded, and a moment later drawn: its picture for the tab's card.
                page.finished = {
                    scope.launch {
                        delay(600)
                        if (front == tab.id) snapshot()
                    }
                }
                // Private spaces leave no history, as on the desktop.
                if (!space.ephemeral) {
                    page.visited = history::visit
                    page.named = history::name
                }
                page.died = {
                    drop(tab.id)
                    dropped++
                }
            }
        }
    }

    private fun drop(id: String) {
        pages.remove(id)?.view?.destroy()
    }

    private fun note(id: String, url: String, title: String) {
        val before = tabs.firstOrNull { it.id == id } ?: return
        val now = before.copy(url = if (Address.isWeb(url)) url else before.url, title = title)
        if (now == before) return
        tabs = tabs.map { if (it.id == id) now else it }
        save()
    }

    /**
     * Cookies and logins of a space: one profile of the web engine per
     * profile of the chain, so spaces with the same profile share them, as
     * on the desktop. Null (the engine's one profile for all) where the
     * device's web engine is too old for profiles.
     */
    private fun profile(space: Space): String? {
        if (!profiles) return null
        val hash = MessageDigest.getInstance("SHA-256").digest(space.profileId.toByteArray())
        val name = (if (space.ephemeral) PRIVATE else "space-") + hash.take(16).joinToString("") { "%02x".format(it) }
        ProfileStore.getInstance().getOrCreateProfile(name)
        return name
    }

    /** The cookies and the site storage of every profile here; the engine's one of each where it has no profiles. */
    private fun stores(): List<Pair<CookieManager, WebStorage>> {
        if (!profiles) return listOf(CookieManager.getInstance() to WebStorage.getInstance())
        val store = ProfileStore.getInstance()
        return store.allProfileNames.mapNotNull(store::getProfile).map { it.cookieManager to it.webStorage }
    }

    /** Erase cookies, logins and site storage of every space. */
    fun clearWebsiteData() {
        for ((cookies, storage) in stores()) {
            cookies.removeAllCookies(null)
            storage.deleteAllData()
        }
        pages.values.forEach {
            it.view.clearCache(true)
            it.reload()
        }
    }

    /** The addresses that keep something in `storage`. */
    private suspend fun origins(storage: WebStorage): List<String> = suspendCoroutine { done ->
        storage.getOrigins { kept -> done.resume(kept?.keys.orEmpty().map { it.toString() }) }
    }

    /**
     * The sites that keep something here, in any space, by name. Those with
     * site storage: the web engine does not tell which sites only set
     * cookies.
     */
    suspend fun websiteData(): List<String> =
        stores().flatMap { origins(it.second) }.map(Address::site).distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)

    /** Erase what `site` keeps here, in every space: its storage and its cookies; its pages load again. */
    suspend fun clearWebsiteData(site: String) {
        for ((cookies, storage) in stores()) {
            for (origin in origins(storage).filter { Address.site(it) == site }) {
                storage.deleteOrigin(origin)
                expireCookies(cookies, origin)
            }
            cookies.flush()
        }
        pages.values.filter { it.url.toUri().host.orEmpty().endsWith(site) }.forEach { it.reload() }
    }

    /** Let every cookie the engine sends to `origin` run out, as set for its host and for its domain. */
    private fun expireCookies(cookies: CookieManager, origin: String) {
        val host = origin.toUri().host ?: return
        val names = cookies.getCookie(origin)?.split(";").orEmpty().map { it.substringBefore("=").trim() }.filter { it.isNotEmpty() }
        for (name in names) {
            cookies.setCookie(origin, "$name=; Max-Age=0; Path=/")
            cookies.setCookie(origin, "$name=; Max-Age=0; Path=/; Domain=.${host.removePrefix("www.")}")
        }
    }

    /** When the system wants memory back, only the page in front stays loaded. */
    fun unloadHidden() {
        pages.keys.filter { it != front }.forEach(::drop)
        snapshots.unload()
    }

    /** A picture of the page on screen, for its tab's card in the sidebar. */
    fun snapshot() {
        val tab = frontTab ?: return
        val page = pages[tab.id] ?: return
        if (page.failure == null && page.painted) snapshots.take(page.view, tab.id, kept = !isPrivate(tab))
    }

    private fun save() {
        // Private tabs are not kept for the next start.
        val kept = tabs.filter { !isPrivate(it) }
        val saved = JSONObject()
            .put("tabs", JSONArray(kept.map(Tab::json)))
            .put("sent", JSONArray(sent.map(Tab::json)))
            .putOpt("front", front?.takeIf { id -> kept.any { it.id == id } })
            .put("space", if (spaceId == PRIVATE_SPACE.id) spaces[0].id else spaceId)
        runCatching {
            val temp = File(file.path + ".part")
            temp.writeText(saved.toString())
            temp.renameTo(file)
        }
    }

    companion object {
        /** The key of the search engine's template in the app's settings. */
        const val SEARCH = "search.template"
        /** How profiles of private spaces are named. */
        private const val PRIVATE = "private-"
        private const val ARCHIVE_AFTER = "tabs.archiveAfterHours"
        /** After how long unused a tab is archived, in hours, as the desktop offers it; 0: never. */
        val ARCHIVE_TIMES = listOf(12, 24, 168, 720, 0)

        /** The space of a device that is in no chain. */
        val HOME = Space(
            id = "home", title = "Home", icon = "home", accent = null, profileId = "home", ephemeral = false,
            favorites = emptyList(), pinned = emptyList(), today = emptyList(), bookmarks = emptyList(), pending = false,
        )

        /**
         * This phone's private space, after the others, as the desktop has
         * one: its pages keep no history, their cookies and logins go when
         * the app ends, its tabs are neither listed for other devices nor
         * kept for the next start. It is not the chain's: nothing in it
         * syncs.
         */
        val PRIVATE_SPACE = Space(
            id = "phone-private", title = "Private", icon = "mask", accent = Accent(0.62f, 0.62f, 0.68f),
            profileId = "phone-private", ephemeral = true,
            favorites = emptyList(), pinned = emptyList(), today = emptyList(), bookmarks = emptyList(), pending = false,
        )

        private fun JSONArray.tabs() = (0 until length()).map { Tab.of(getJSONObject(it)) }
    }
}

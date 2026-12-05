package org.magnetitebrowser.android.ui

import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch
import org.magnetitebrowser.android.BuildConfig
import org.magnetitebrowser.android.R
import org.magnetitebrowser.android.model.Address
import org.magnetitebrowser.android.model.Browser
import org.magnetitebrowser.android.model.BrowsingHistory
import org.magnetitebrowser.android.model.Links
import uniffi.magnetite_mobile_core.Space

/** A place in the settings: one of their pages. */
sealed interface SettingsPlace {
    data object General : SettingsPlace
    data object Tabs : SettingsPlace
    data object LinkCleaning : SettingsPlace
    data object Search : SettingsPlace
    data object Blocking : SettingsPlace
    data object FilterLists : SettingsPlace
    data object AllowedSites : SettingsPlace
    data object Spaces : SettingsPlace
    data class OneSpace(val id: String) : SettingsPlace
    data class Pinned(val id: String) : SettingsPlace
    data object Favorites : SettingsPlace
    data object Bookmarks : SettingsPlace
    data object Sync : SettingsPlace
    data object Privacy : SettingsPlace
    data object WebsiteData : SettingsPlace
    data object About : SettingsPlace

    /** The name of the section the place is in, as the desktop has it. */
    val title: String
        get() = when (this) {
            General -> "General"
            Tabs -> "Tabs"
            LinkCleaning -> "Links"
            Search -> "Search"
            Blocking, FilterLists, AllowedSites -> "Content Blocking"
            Spaces, is OneSpace -> "Spaces"
            is Pinned -> "Pinned Tabs"
            Favorites -> "Favorites"
            Bookmarks -> "Bookmarks"
            Sync -> "Sync"
            Privacy -> "Data and Privacy"
            WebsiteData -> "Website Data"
            About -> "About"
        }
}

/**
 * The settings, as the system's own are laid out: a field to search them,
 * the space in front, and the sections in the groups and by the names the
 * desktop has them under, each a page of its own. "Done" is on the first
 * page only; a page below has the way back, and its own corner is for what
 * the page adds ("+").
 */
@Composable
fun SettingsView(browser: Browser, onJoin: () -> Unit, onDone: () -> Unit) {
    /** The pages gone into, the one shown last; none: the first page. */
    val path = remember { mutableStateListOf<SettingsPlace>() }
    var historyShown by remember { mutableStateOf(false) }
    val go: (SettingsPlace) -> Unit = { path.add(it) }
    val back: () -> Unit = { path.removeLastOrNull() }

    when (val place = path.lastOrNull()) {
        null -> FirstPage(browser, go, onDone)
        SettingsPlace.General -> GeneralSettings(back)
        SettingsPlace.Tabs -> TabSettings(browser, back)
        SettingsPlace.LinkCleaning -> LinkSettings(browser, back)
        SettingsPlace.Search -> SearchSettings(browser, back)
        SettingsPlace.Blocking -> BlockingSettings(
            browser, onLists = { go(SettingsPlace.FilterLists) }, onAllowed = { go(SettingsPlace.AllowedSites) }, onBack = back,
        )
        SettingsPlace.FilterLists -> FilterListsSettings(browser, back)
        SettingsPlace.AllowedSites -> AllowedSitesSettings(browser, back)
        SettingsPlace.Spaces -> SpacesSettings(browser, go, back)
        is SettingsPlace.OneSpace -> SpaceSettings(browser, place.id, onPinned = { go(SettingsPlace.Pinned(place.id)) }, onBack = back)
        is SettingsPlace.Pinned -> PinnedSettings(browser, place.id, back)
        SettingsPlace.Favorites -> FavoritesSettings(browser, back)
        SettingsPlace.Bookmarks -> BookmarksSettings(browser, back)
        SettingsPlace.Sync -> SyncSettings(browser, onJoin, back)
        SettingsPlace.Privacy -> PrivacySettings(browser, go, onHistory = { historyShown = true }, onBack = back)
        SettingsPlace.WebsiteData -> WebsiteDataSettings(browser, back)
        SettingsPlace.About -> AboutSettings(back)
    }
    if (historyShown) {
        Box(Modifier.fillMaxSize()) {
            // A page opened from the history shows in place of the settings.
            LibraryView(browser, Library.History) {
                historyShown = false
                if (browser.front != null) onDone()
            }
        }
    }
}

/** The chain's spaces can be changed: there is a chain, and its sidebar is read. */
private val Browser.editable get() = sync.joined && sync.sidebar != null

@Composable
private fun SettingsPlace.icon(): Painter = when (this) {
    SettingsPlace.General -> rememberVectorPainter(Icons.Outlined.Settings)
    SettingsPlace.Tabs -> painterResource(R.drawable.ic_settings_tabs)
    SettingsPlace.LinkCleaning -> painterResource(R.drawable.ic_link)
    SettingsPlace.Search -> rememberVectorPainter(Icons.Default.Search)
    SettingsPlace.Blocking, SettingsPlace.FilterLists, SettingsPlace.AllowedSites -> painterResource(R.drawable.ic_space_shield)
    SettingsPlace.Spaces, is SettingsPlace.OneSpace -> painterResource(R.drawable.ic_settings_spaces)
    is SettingsPlace.Pinned -> painterResource(R.drawable.ic_pin)
    SettingsPlace.Favorites -> painterResource(R.drawable.ic_space_star)
    SettingsPlace.Bookmarks -> painterResource(R.drawable.ic_settings_bookmark)
    SettingsPlace.Sync -> painterResource(R.drawable.ic_settings_sync)
    SettingsPlace.Privacy -> painterResource(R.drawable.ic_settings_privacy)
    SettingsPlace.WebsiteData -> painterResource(R.drawable.ic_settings_data)
    SettingsPlace.About -> rememberVectorPainter(Icons.Outlined.Info)
}

/** A setting the search finds, and the page it is on. */
private class Entry(val title: String, val place: SettingsPlace)

/** Every setting by its name, and every space of the chain by its own. */
private fun entries(browser: Browser): List<Entry> {
    val organizing = setOf(SettingsPlace.Spaces, SettingsPlace.Favorites, SettingsPlace.Bookmarks)
    val fixed = listOf(
        "Default Browser" to SettingsPlace.General,
        "Archive Tabs After" to SettingsPlace.Tabs,
        "Remove Trackers From Links" to SettingsPlace.LinkCleaning, "Copied and Shared Links" to SettingsPlace.LinkCleaning,
        "Links From Other Apps" to SettingsPlace.LinkCleaning,
        "Search Engine" to SettingsPlace.Search,
        "Block Ads and Trackers" to SettingsPlace.Blocking, "Filter Lists" to SettingsPlace.FilterLists,
        "Sites Without Blocking" to SettingsPlace.AllowedSites,
        "Spaces" to SettingsPlace.Spaces, "New Space" to SettingsPlace.Spaces, "Order of the Spaces" to SettingsPlace.Spaces,
        "Favorites" to SettingsPlace.Favorites, "New Favorite" to SettingsPlace.Favorites,
        "Order of the Favorites" to SettingsPlace.Favorites,
        "Bookmarks" to SettingsPlace.Bookmarks, "New Bookmark" to SettingsPlace.Bookmarks,
        "Sync Now" to SettingsPlace.Sync, "Sync Server" to SettingsPlace.Sync, "Show Tabs on Other Devices" to SettingsPlace.Sync,
        "Join a Sync Chain" to SettingsPlace.Sync, "Leave the Sync Chain" to SettingsPlace.Sync,
        "History" to SettingsPlace.Privacy, "Keep History" to SettingsPlace.Privacy, "Clear Website Data" to SettingsPlace.Privacy,
        "Cookies and Logins" to SettingsPlace.WebsiteData, "Website Data" to SettingsPlace.WebsiteData,
        "Version" to SettingsPlace.About, "About Magnetite" to SettingsPlace.About,
    )
    val all = fixed.filter { browser.editable || it.second !in organizing }.map { Entry(it.first, it.second) }.toMutableList()
    if (browser.editable) {
        all += browser.chainSpaces.map { Entry(it.title, SettingsPlace.OneSpace(it.id)) }
        // Of the space in front.
        if (browser.chainSpaces.any { it.id == browser.space.id }) {
            all += Entry("Pinned Tabs", SettingsPlace.Pinned(browser.space.id))
            all += Entry("New Folder", SettingsPlace.Pinned(browser.space.id))
        }
    }
    return all
}

/** The settings' first page: the search, the space in front, and the sections. */
@Composable
private fun FirstPage(browser: Browser, go: (SettingsPlace) -> Unit, onDone: () -> Unit) {
    val sync = browser.sync
    var query by remember { mutableStateOf("") }
    val words = query.trim()

    @Composable
    fun row(place: SettingsPlace, value: String? = null) = ListLine(
        place.title,
        leading = { Icon(place.icon(), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary) },
        trailing = {
            if (value != null) LineValue(value)
            LineChevron()
        },
        onClick = { go(place) },
    )

    PageScaffold("Settings", onDone = onDone) {
        SearchField(query, { query = it }, "Search Settings")
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            if (words.isNotEmpty()) {
                val found = entries(browser).filter { it.title.contains(words, ignoreCase = true) }
                if (found.isEmpty()) {
                    Text(
                        "No Results for “$words”", Modifier.fillMaxWidth().padding(32.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                } else {
                    SectionCard {
                        found.forEachIndexed { index, entry ->
                            if (index > 0) LineDivider()
                            ListLine(entry.title, detail = entry.place.title, trailing = { LineChevron() }, onClick = { go(entry.place) })
                        }
                    }
                }
                return@Column
            }
            // The space in front: what is changed most often.
            val front = browser.chainSpaces.firstOrNull { it.id == browser.space.id }?.takeIf { browser.editable }
            if (front != null) {
                SectionCard {
                    ListLine(
                        front.title, detail = "Name, icon and color of this space",
                        leading = { SpaceIcon(front, 26.dp) }, trailing = { LineChevron() },
                        onClick = { go(SettingsPlace.OneSpace(front.id)) },
                    )
                }
            }
            SectionCard { row(SettingsPlace.General) }
            SectionCard(header = "Browsing") {
                row(SettingsPlace.Tabs)
                LineDivider(inset = true)
                row(SettingsPlace.LinkCleaning)
                LineDivider(inset = true)
                row(SettingsPlace.Search, Address.engine(browser.searchTemplate))
                LineDivider(inset = true)
                row(SettingsPlace.Blocking, if (browser.blocker.enabled) "On" else "Off")
            }
            if (browser.editable) {
                SectionCard(header = "Organization") {
                    row(SettingsPlace.Spaces, "${browser.chainSpaces.size}")
                    LineDivider(inset = true)
                    row(SettingsPlace.Favorites, "${sync.sidebar?.favorites?.size ?: 0}")
                    LineDivider(inset = true)
                    row(SettingsPlace.Bookmarks)
                }
            }
            SectionCard(header = "Services") {
                row(SettingsPlace.Sync, sync.server?.let { it.toUri().host ?: it } ?: "Off")
            }
            SectionCard(header = "Advanced") {
                row(SettingsPlace.Privacy)
                LineDivider(inset = true)
                row(SettingsPlace.About)
            }
        }
    }
}

/** A page of the settings whose sections scroll as one. */
@Composable
private fun SettingsPage(place: SettingsPlace, onBack: () -> Unit, content: @Composable () -> Unit) {
    PageScaffold(place.title, onBack = onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) { content() }
    }
}

/** Lines to choose one of: each `option` by its `label`, the `chosen` one marked. */
@Composable
private fun <T> Choices(options: List<T>, chosen: T, label: (T) -> String, pick: (T) -> Unit) {
    options.forEachIndexed { index, option ->
        if (index > 0) LineDivider()
        ListLine(label(option), trailing = { if (option == chosen) Checked() }, onClick = { pick(option) })
    }
}

/**
 * Settings → General: whether links of other apps open here. The system
 * keeps that choice: the line asks it (Android 10 and later), or leads to
 * its default apps. Read again whenever the screen comes back, as from the
 * system's settings.
 */
@Composable
private fun GeneralSettings(onBack: () -> Unit) {
    val context = LocalContext.current
    val roles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) context.getSystemService(RoleManager::class.java) else null
    fun held(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roles != null) return roles.isRoleHeld(RoleManager.ROLE_BROWSER)
        // Before roles: whose app the system opens a web link with.
        val link = Intent(Intent.ACTION_VIEW, "https://example.org/".toUri())
        val handler = context.packageManager.resolveActivity(link, PackageManager.MATCH_DEFAULT_ONLY)
        return handler?.activityInfo?.packageName == context.packageName
    }
    var isDefault by remember { mutableStateOf(held()) }
    LifecycleResumeEffect(Unit) {
        isDefault = held()
        onPauseOrDispose {}
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { isDefault = held() }

    SettingsPage(SettingsPlace.General, onBack) {
        if (isDefault) {
            SectionCard(footer = "Links from other apps open here, as new tabs.") {
                ListLine("Default Browser", trailing = { LineValue("Magnetite") })
            }
        } else {
            SectionCard(footer = "Links from other apps then open here, as new tabs.") {
                ListLine(
                    "Make Default Browser…",
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roles?.isRoleAvailable(RoleManager.ROLE_BROWSER) == true) {
                            ask.launch(roles.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
                        } else {
                            // A device without that screen gets the settings' start.
                            val apps = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                            runCatching { context.startActivity(apps) }
                                .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } }
                        }
                    },
                )
            }
        }
    }
}

/** Settings → Tabs: when a tab that is not used is tidied away. */
@Composable
private fun TabSettings(browser: Browser, onBack: () -> Unit) {
    var hours by remember { mutableIntStateOf(browser.archiveAfterHours) }
    fun time(hours: Int) = when (hours) {
        0 -> "Never"
        12 -> "12 Hours"
        24 -> "A Day"
        168 -> "A Week"
        720 -> "A Month"
        else -> "$hours Hours"
    }
    SettingsPage(SettingsPlace.Tabs, onBack) {
        SectionCard(
            header = "Archive Tabs After",
            footer = if (browser.sync.joined) {
                "A tab that was not on screen for this long is closed and goes to the archive, where each of your devices can bring it back. Pinned tabs, favorites and private tabs are left where they are."
            } else {
                "A tab that was not on screen for this long is closed and goes to the archive of your sync chain. This device is in no chain: its tabs stay open."
            },
        ) {
            Choices(Browser.ARCHIVE_TIMES, hours, ::time) {
                hours = it
                browser.archiveAfterHours = it
            }
        }
    }
}

/** Settings → Links: tracking parameters taken out of links. */
@Composable
private fun LinkSettings(browser: Browser, onBack: () -> Unit) {
    val prefs = browser.sync.prefs
    var copied by remember { mutableStateOf(prefs.getBoolean(Links.COPIED, true)) }
    var opened by remember { mutableStateOf(prefs.getBoolean(Links.OPENED, true)) }
    SettingsPage(SettingsPlace.LinkCleaning, onBack) {
        SectionCard(
            header = "Remove Trackers From Links",
            footer = "Takes out the parts of an address that only say where you came from, such as utm_source and fbclid, as Magnetite does on your computer. A link from another app that is signed stays whole.",
        ) {
            SwitchLine("Copied and Shared Links", copied) {
                copied = it
                prefs.edit { putBoolean(Links.COPIED, it) }
            }
            LineDivider()
            SwitchLine("Links From Other Apps", opened) {
                opened = it
                prefs.edit { putBoolean(Links.OPENED, it) }
            }
        }
    }
}

/** Settings → Search. */
@Composable
private fun SearchSettings(browser: Browser, onBack: () -> Unit) {
    var search by remember { mutableStateOf(browser.searchTemplate) }
    SettingsPage(SettingsPlace.Search, onBack) {
        SectionCard(header = "Search Engine", footer = "Used when what you type in the address field is no address.") {
            Choices(Address.engines, Address.engines.firstOrNull { it.second == search } ?: Address.engines[0], { it.first }) {
                search = it.second
                browser.sync.prefs.edit { putString(Browser.SEARCH, it.second) }
            }
        }
    }
}

/**
 * Settings → Spaces: the chain's spaces, to sort, to add to, and each to
 * open for its own settings.
 */
@Composable
private fun SpacesSettings(browser: Browser, go: (SettingsPlace) -> Unit, onBack: () -> Unit) {
    val spaces = browser.chainSpaces
    var adding by remember { mutableStateOf(false) }
    /** The space asked to be deleted, until that is confirmed. */
    var deleting by remember { mutableStateOf<Space?>(null) }
    val scroll = rememberScrollState()

    PageScaffold(
        SettingsPlace.Spaces.title, onBack = onBack,
        actions = { IconButton(onClick = { adding = true }) { Icon(Icons.Default.Add, "New Space") } },
    ) {
        Column(Modifier.verticalScroll(scroll).padding(bottom = 24.dp)) {
            SectionCard(
                footer = "Drag a space by its handle to sort the spaces. Hold one to delete it. Your other devices show the change when they sync.",
            ) {
                ReorderColumn(
                    spaces, key = { it.id }, scroll = scroll,
                    // It goes before the one that follows it now.
                    onMove = { from, to ->
                        val ids = spaces.map { it.id }.toMutableList()
                        val moved = ids.removeAt(from)
                        browser.change { it.moveSpace(moved, ids.getOrNull(to)) }
                    },
                ) { space, handle ->
                    HeldRow(
                        // The chain's last space stays.
                        if (spaces.size > 1) listOf(RowAction("Delete Space…", danger = true) { deleting = space }) else emptyList(),
                        onClick = { go(SettingsPlace.OneSpace(space.id)) },
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SpaceIcon(space, 22.dp)
                            Text(space.title, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (space.pending) {
                                Icon(
                                    painterResource(R.drawable.ic_waiting), "Waiting to sync", Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            handle()
                        }
                    }
                }
            }
        }
    }
    if (adding) NewSpaceSheet(browser) { adding = false }
    deleting?.let { space -> DeleteSpace(browser, space) { deleting = null } }
}

/** Settings → Sync. */
@Composable
private fun SyncSettings(browser: Browser, onJoin: () -> Unit, onBack: () -> Unit) {
    val sync = browser.sync
    var leaving by remember { mutableStateOf(false) }
    val server = sync.server

    SettingsPage(SettingsPlace.Sync, onBack) {
        if (server == null) {
            SectionCard(footer = "Brings the spaces, favorites, pinned tabs and bookmarks of Magnetite on your computer to this device.") {
                ListLine("Join a Sync Chain…", onClick = onJoin)
            }
            return@SettingsPage
        }
        SectionCard(footer = sync.lastError, error = true) {
            ListLine("Server", trailing = { LineValue(server.toUri().host ?: server) })
            LineDivider()
            ListLine(
                "Last sync",
                trailing = {
                    if (sync.busy) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        LineValue(sync.lastSync?.let { DateUtils.getRelativeTimeSpanString(it).toString() } ?: "Not yet")
                    }
                },
            )
            LineDivider()
            ListLine("Sync Now", enabled = !sync.busy, onClick = browser::syncSoon)
        }
        SectionCard(footer = "Your other devices can list the tabs open here and take one over. Tabs of private spaces are never listed.") {
            SwitchLine("Show Tabs on Other Devices", sync.sharesTabs) {
                sync.shareTabs(it)
                browser.shareTabsSoon()
            }
        }
        SectionCard { ListLine("Leave on This Device…", danger = true, onClick = { leaving = true }) }
    }
    if (leaving) {
        Confirm(
            "Leave the sync chain on this device?",
            "The chain and your other devices stay as they are. The tabs open here stay too.",
            "Leave",
            onConfirm = {
                sync.leave()
                browser.settle()
            },
            onClose = { leaving = false },
        )
    }
}

/** Settings → Data and Privacy: the history and what websites keep here. */
@Composable
private fun PrivacySettings(browser: Browser, go: (SettingsPlace) -> Unit, onHistory: () -> Unit, onBack: () -> Unit) {
    var clearing by remember { mutableStateOf(false) }
    fun period(days: Int) = when (days) {
        0 -> "Don’t Keep"
        7 -> "A Week"
        30 -> "A Month"
        90 -> "Three Months"
        365 -> "A Year"
        else -> "$days Days"
    }
    SettingsPage(SettingsPlace.Privacy, onBack) {
        SectionCard(header = "Keep History") {
            Choices(BrowsingHistory.periods, browser.history.keepDays, ::period, browser.history::keep)
        }
        SectionCard(footer = "The pages you visit stay on this device and are never synced. Pages of private spaces are not kept.") {
            ListLine("Show History", trailing = { LineChevron() }, onClick = onHistory)
        }
        SectionCard(
            footer = "Cookies, logins and site storage of every space on this device. “Website Data” lists the sites that keep some, to clear one of them.",
        ) {
            ListLine("Website Data", trailing = { LineChevron() }, onClick = { go(SettingsPlace.WebsiteData) })
            LineDivider()
            ListLine("Clear Website Data…", danger = true, onClick = { clearing = true })
        }
    }
    if (clearing) {
        Confirm(
            "Clear website data of every space?", "You are signed out of the sites you use here.",
            "Clear", onConfirm = browser::clearWebsiteData, onClose = { clearing = false },
        )
    }
}

/**
 * Settings → Data and Privacy → Website Data: the sites that keep something
 * on this device, to search and to clear one by one.
 */
@Composable
private fun WebsiteDataSettings(browser: Browser, onBack: () -> Unit) {
    /** None: still being read. */
    var sites by remember { mutableStateOf<List<String>?>(null) }
    var query by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { sites = browser.websiteData() }
    val words = query.trim()
    val shown = sites.orEmpty().filter { words.isEmpty() || it.contains(words, ignoreCase = true) }

    fun clear(site: String) {
        sites = sites?.filter { it != site }
        scope.launch {
            browser.clearWebsiteData(site)
            sites = browser.websiteData()
        }
    }

    PageScaffold(SettingsPlace.WebsiteData.title, onBack = onBack) {
        SearchField(query, { query = it }, "Search Sites")
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            when {
                sites == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                shown.isEmpty() -> SectionCard {
                    ListLine(if (words.isEmpty()) "No site keeps anything here." else "No site of that name.", enabled = false)
                }
                else -> SectionCard(
                    footer = "“Clear” erases a site's cookies, logins and site storage, in every space. You are signed out of it then.",
                ) {
                    shown.forEachIndexed { index, site ->
                        if (index > 0) LineDivider(inset = true)
                        ListLine(
                            site, Modifier.testTag("site.$site"),
                            leading = { SiteMark(site, "https://$site/", 28.dp) },
                            trailing = {
                                TextButton(onClick = { clear(site) }) { Text("Clear", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium) }
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Settings → About. */
@Composable
private fun AboutSettings(onBack: () -> Unit) {
    SettingsPage(SettingsPlace.About, onBack) {
        SectionCard(footer = "A free, open-source web browser. No account, no telemetry.") {
            ListLine("Version", trailing = { LineValue(BuildConfig.VERSION_NAME) })
        }
    }
}

package org.magnetitebrowser.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.magnetitebrowser.android.R
import org.magnetitebrowser.android.model.Address
import org.magnetitebrowser.android.model.Browser
import org.magnetitebrowser.android.model.Favicons
import org.magnetitebrowser.android.model.Snapshots
import org.magnetitebrowser.android.model.Tab
import org.magnetitebrowser.android.model.folders
import org.magnetitebrowser.android.model.id
import org.magnetitebrowser.android.model.page
import org.magnetitebrowser.android.model.parent
import org.magnetitebrowser.android.model.subtree
import uniffi.magnetite_mobile_core.Page
import uniffi.magnetite_mobile_core.RowItem
import uniffi.magnetite_mobile_core.Space
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The sidebar: a page per space, swiped through as on the desktop, with the
 * spaces' icons below to pick one. A space's page holds its favorites in a
 * row that stays, the pinned tiles, the tabs of the other devices and, last,
 * the tabs open here as cards. The start page (its pages keep clear of
 * `insets`), a sheet over a page (`onClose` closes it), and on a wide screen
 * the column beside it.
 *
 * Holding a pinned tile or a card and moving it sorts it; onto a folder, a
 * tile goes into it. Held and not moved, it shows what else can be done
 * with it (`SidebarDrag.kt`). A tap on the space's name lists the spaces by
 * name; in a chain, "+" beside the spaces adds one. A change is written
 * into the chain (`Sync`); until then it shows with a mark that it waits.
 */
@Composable
fun SidebarView(
    browser: Browser,
    onSettings: () -> Unit,
    onJoin: () -> Unit,
    onLibrary: (Library) -> Unit,
    onClose: (() -> Unit)? = null,
    insets: WindowInsets = WindowInsets(0),
) {
    val spaces = browser.spaces
    val front = spaces.indexOfFirst { it.id == browser.space.id }.coerceAtLeast(0)
    val pager = rememberPagerState(front) { spaces.size }
    /** What is being renamed. */
    var naming by remember { mutableStateOf<Naming?>(null) }
    var newSpaceShown by remember { mutableStateOf(false) }
    var spacesShown by remember { mutableStateOf(false) }

    // A page swiped to is the space in front; a space picked otherwise is swiped to.
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { page ->
            browser.spaces.getOrNull(page)?.takeIf { it.id != browser.space.id }?.let(browser::show)
        }
    }
    LaunchedEffect(front) {
        if (front != pager.currentPage) pager.animateScrollToPage(front)
    }

    Column(Modifier.fillMaxSize().spaceWash(browser.space).windowInsetsPadding(insets)) {
        HorizontalPager(pager, Modifier.weight(1f), key = { spaces[it].id }) { index ->
            val space = spaces[index]
            MagnetiteTheme(space.tint) {
                SpacePage(
                    browser, space,
                    rename = { id, title -> naming = Naming(id, title) },
                    onSpaces = { spacesShown = true },
                    onSettings, onJoin, onLibrary, onClose,
                )
            }
        }
        SpaceSwitcher(browser, add = { newSpaceShown = true }, Modifier.align(Alignment.CenterHorizontally).padding(6.dp))
    }
    naming?.let { item -> NameDialog(browser, item) { naming = null } }
    if (newSpaceShown) NewSpaceSheet(browser, shows = true) { newSpaceShown = false }
    if (spacesShown) SpacesSheet(browser, onAdd = { newSpaceShown = true }) { spacesShown = false }
}

/** An item being renamed, with its name so far. */
private data class Naming(val id: String, val title: String)

/** A new name for `item`; the change is written into the chain. */
@Composable
private fun NameDialog(browser: Browser, item: Naming, close: () -> Unit) {
    var name by remember { mutableStateOf(TextFieldValue(item.title, TextRange(0, item.title.length))) }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { field.requestFocus() }
    val title = name.text.trim()
    fun save() {
        close()
        browser.change { it.rename(item.id, title) }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Rename") },
        text = {
            // A dialog is a window of its own: its tags need saying again for UI tests.
            Column(Modifier.semantics { testTagsAsResourceId = true }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Your other devices show the change when they sync.")
                OutlinedTextField(
                    name, { name = it }, Modifier.focusRequester(field).testTag("name"),
                    label = { Text("Name") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (title.isNotEmpty()) save() }),
                )
            }
        },
        confirmButton = { TextButton(onClick = ::save, enabled = title.isNotEmpty()) { Text("Rename") } },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
}

/** A soft wash of the space's colour from the top, as the desktop tints its sidebar. */
@Composable
private fun Modifier.spaceWash(space: Space): Modifier {
    val ground = MaterialTheme.colorScheme.background
    val tint = space.tint ?: MaterialTheme.colorScheme.primary
    val wash by animateColorAsState(tint.copy(alpha = if (ground.isDark) 0.22f else 0.12f), label = "wash")
    return background(ground).background(Brush.verticalGradient(0f to wash, 0.45f to Color.Transparent))
}

/**
 * The spaces' icons, the one in front marked and with its name; a tap shows
 * that space. The phone's private space is the last. In a chain, "+" adds a
 * space (`add`).
 */
@Composable
private fun SpaceSwitcher(browser: Browser, add: () -> Unit, modifier: Modifier) {
    Floating(modifier) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (space in browser.spaces) {
                val front = space.id == browser.space.id
                val tint = space.tint ?: MaterialTheme.colorScheme.primary
                Row(
                    Modifier
                        .height(36.dp)
                        .widthIn(min = 40.dp)
                        .clip(CircleShape)
                        .background(if (front) tint.copy(alpha = 0.18f) else Color.Transparent)
                        .selectable(selected = front, role = Role.Tab) { browser.show(space) }
                        .semantics { contentDescription = space.title }
                        .testTag("space." + space.id)
                        .padding(horizontal = if (front) 12.dp else 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SpaceIcon(space, 20.dp)
                    // The one in front says its name.
                    if (front) {
                        Text(
                            space.title, Modifier.clearAndSetSemantics {}, maxLines = 1,
                            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            if (browser.sync.joined && browser.sync.sidebar != null) {
                IconButton(onClick = add, Modifier.size(40.dp, 36.dp)) {
                    Icon(Icons.Default.Add, "New Space", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * One space's page of the sidebar: its header and its favorites, which
 * stay, and its list below: the pinned tiles, the tabs of the other devices
 * in a line, and the tabs open here as cards. The open tabs come last: only
 * they grow without end, and what stood below them would be out of reach.
 * Their heading stays in view while they scroll. In a sheet (`onClose`,
 * from the bar's Tabs button) the list starts at the cards, with the tab on
 * screen in view, and pulling it down closes the sheet rather than syncing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpacePage(
    browser: Browser,
    space: Space,
    rename: (id: String, title: String) -> Unit,
    onSpaces: () -> Unit,
    onSettings: () -> Unit,
    onJoin: () -> Unit,
    onLibrary: (Library) -> Unit,
    onClose: (() -> Unit)?,
) {
    val sync = browser.sync
    // Items can be changed: the space is a chain's, and its sidebar is here
    // to change (not before the first is read).
    val editable = sync.joined && sync.sidebar != null && browser.chainSpaces.any { it.id == space.id }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val carry = remember { Carry(browser, scope, scroll, haptics, density) }
    carry.space = space
    carry.editable = editable
    // The chain has the change: its tiles are the ones to show.
    LaunchedEffect(space.pinned) { carry.shownPinned = null }
    BackHandler(carry.menu != null) { carry.closeMenu() }
    var newFolderShown by remember { mutableStateOf(false) }
    /** The folder whose pages are shown, in a sheet. */
    var folderShown by remember { mutableStateOf<String?>(null) }
    /** The tabs of the other devices are listed, not only counted. */
    var othersShown by rememberSaveable { mutableStateOf(false) }
    /** A tap on an item, unless the finger that let one go made it. */
    fun tap(action: () -> Unit): () -> Unit = { if (carry.idle) action() }
    fun dim(id: String, gone: Boolean = false) = Modifier.alpha(if (carry.lift?.held?.id == id) (if (gone) 0f else 0.3f) else 1f)

    val rows = carry.shownPinned ?: space.pinned
    val open = browser.tabs(space)
    val sent = browser.sent.filter { it.space == space.id }
    /** The pinned pages that have a tab here. */
    val shown = open.mapNotNull { it.origin }.toSet()

    /** Where the open tabs' heading stands in the list, in pixels; below 0: not known yet. */
    var tabsTop by remember { mutableIntStateOf(-1) }
    // The heading has that much more room above it in the list than once it is held at the top.
    val slack = with(density) { 18.dp.roundToPx() }
    val columnTop = with(density) { 4.dp.roundToPx() }
    val among by remember { derivedStateOf { tabsTop >= 0 && scroll.value >= tabsTop + slack } }
    // Over a page: at the open tabs, the one on screen in view. Once, as
    // the sheet comes up, when the list stands as it will.
    LaunchedEffect(Unit) {
        if (onClose == null || space.id != browser.space.id) return@LaunchedEffect
        snapshotFlow { tabsTop }.first { it >= 0 }
        repeat(3) { withFrameNanos {} }
        val tabs = browser.tabs(space)
        if (tabs.isEmpty()) return@LaunchedEffect
        val front = tabs.indexOfFirst { it.id == browser.front }
        val card = tabs.getOrNull(front)?.takeIf { front >= 4 }?.let { carry.frame(it.id) }
        scroll.scrollTo(if (card != null) (card.center.y - carry.viewport / 2).toInt() else tabsTop + slack)
    }

    val tabsHeading: @Composable (Modifier) -> Unit = { modifier ->
        Heading("Open here", modifier, count = open.size.takeIf { it > 0 }) {
            if (open.size > 1) {
                TextButton(onClick = { browser.closeAll(space) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("Close All", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
                }
            }
            IconButton(onClick = { browser.newTab(space) }, Modifier.size(36.dp)) {
                Icon(Icons.Default.Add, "New Tab", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }

    val list = @Composable {
        BoxWithConstraints(Modifier.fillMaxSize().onSizeChanged { carry.viewport = it.height }) {
            val least = maxHeight
            // Among the tabs the list ends below their heading, which is held
            // at the top: it is cut there, so the heading needs no ground of
            // its own over the space's colour.
            val held = with(density) { 41.dp.toPx() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .drawWithContent {
                        if (among) clipRect(top = held) { this@drawWithContent.drawContent() } else drawContent()
                    }
                    .verticalScroll(scroll),
            ) {
                Box(Modifier.fillMaxWidth().heightIn(min = least).carries(carry)) {
                    Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp)) {
                        sync.lastError?.takeIf { sync.joined }?.let { Failure(it, onSettings) }
                        // Pages open in this page's space: while the pager
                        // moves, the space in front may still be the one before.
                        when {
                            space.id == Browser.PRIVATE_SPACE.id -> PrivateNote()
                            !sync.joined -> Invitation(onJoin)
                        }
                        if (space.pinned.isNotEmpty()) {
                            Heading("Pinned") {
                                if (editable) {
                                    IconButton(onClick = { newFolderShown = true }, Modifier.size(36.dp)) {
                                        Icon(painterResource(R.drawable.ic_settings_new_folder), "New Folder", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                            // What is pinned at the top of the tree; a folder's
                            // pages show in its sheet.
                            TileGrid(gap = 8.dp, between = 8.dp) {
                                for (row in rows.filter { it.depth == 0u }) key(row.item.id) {
                                    val id = row.item.id
                                    val place = Modifier.tracked(carry, id).animatePlacement().then(dim(id))
                                    when (val item = row.item) {
                                        is RowItem.Folder -> PinTile(
                                            item.title, null, place, smart = item.smart, pending = item.pending,
                                            holds = rows.subtree(id).mapNotNull { it.item.page },
                                            taking = carry.takes == id, onClick = tap { folderShown = id },
                                        )
                                        is RowItem.Page -> PinTile(
                                            item.page.title, item.page.url, place, open = id in shown, pending = item.page.pending,
                                            onClick = tap { browser.open(item.page, space.id) },
                                        )
                                    }
                                }
                            }
                            // Below the last tile: to the end of the tree, out of any folder.
                            Spacer(Modifier.fillMaxWidth().height(10.dp).tracked(carry, Carry.PINNED_END))
                        }
                        if (space.today.isNotEmpty()) {
                            Others(space.today, othersShown, toggle = { othersShown = !othersShown }) { browser.open(it, space.id) }
                        }
                        if (sent.isNotEmpty()) {
                            Heading("Sent to your desktop")
                            for (tab in sent) key("sent-" + tab.id) {
                                PageRow(tab.label, tab.url, onOpen = { browser.takeBack(tab) }, onClose = { browser.forgetSent(tab) })
                            }
                            Note("These wait for Magnetite on a computer to open them. Tap one to open it here again.")
                        }
                        // In the list its heading scrolls with the cards; held
                        // at the top, the one drawn over the list shows instead.
                        // Where it stands in the list: in the column, which
                        // begins 4 dp below the list's top.
                        Box(Modifier.onPlaced { tabsTop = it.positionInParent().y.toInt() + columnTop }) {
                            tabsHeading(Modifier.topRoom(22.dp).alpha(if (among) 0f else 1f))
                        }
                        if (open.isEmpty()) {
                            Note("No tabs open in this space. Type an address below, or pick a page above.")
                        } else {
                            TileGrid(gap = 12.dp, between = 16.dp) {
                                for (tab in open) key(tab.id) {
                                    TabCard(
                                        tab, browser.snapshots.image(tab.id),
                                        // The carried card is this one, a little larger: nothing of it stays behind.
                                        Modifier.tracked(carry, tab.id).animatePlacement().then(dim(tab.id, gone = true)),
                                        front = tab.id == browser.front, pinned = tab.origin?.let { o -> space.pinned.any { it.item.id == o } } == true,
                                        onOpen = tap { browser.show(tab) }, onClose = { browser.close(tab) },
                                    )
                                }
                            }
                        }
                    }
                    HeldLayer(carry) { item -> acts(browser, space, editable, item, rename) }
                }
            }
            // Among the tabs: their heading held at the top, and the way
            // back up to what is pinned.
            if (among) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    tabsHeading(Modifier.padding(horizontal = 18.dp).topRoom(4.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    if (carry.lift == null && (space.pinned.isNotEmpty() || space.today.isNotEmpty())) {
                        Floating(Modifier.padding(top = 8.dp)) {
                            Row(
                                Modifier.clickable { scope.launch { scroll.animateScrollTo(0) } }.height(32.dp).padding(start = 8.dp, end = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    if (space.pinned.isEmpty()) "Other Devices" else "Pinned",
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Header(space, onSpaces, onSettings, onLibrary, onClose)
        if (space.favorites.isNotEmpty()) FavoriteRow(browser, space, editable, rename)
        if (onClose != null) {
            list()
        } else {
            PullToRefreshBox(isRefreshing = sync.busy, onRefresh = browser::syncSoon) { list() }
        }
    }
    if (newFolderShown) {
        NewFolderSheet(space.pinned.folders, onClose = { newFolderShown = false }) { title, parent ->
            browser.change { it.newFolder(title, space.id, parent) }
        }
    }
    folderShown?.let { id -> FolderSheet(browser, space, id, rename) { folderShown = null } }
}

/** What can be done with `item` of `space`, for its menu. */
@Composable
private fun acts(browser: Browser, space: Space, editable: Boolean, item: Held, rename: (id: String, title: String) -> Unit): List<Act> {
    val context = LocalContext.current
    val sync = browser.sync
    val pencil = rememberVectorPainter(Icons.Outlined.Edit)
    val trash = rememberVectorPainter(Icons.Outlined.Delete)
    val folder = painterResource(R.drawable.ic_folder)
    val moveTo = painterResource(R.drawable.ic_move_to)
    val unpin = painterResource(R.drawable.ic_unpin)
    val pin = painterResource(R.drawable.ic_pin)
    val link = painterResource(R.drawable.ic_link)
    val desktop = painterResource(R.drawable.ic_desktop)
    val newTab = painterResource(R.drawable.ic_open_new_tab)
    val shareIcon = rememberVectorPainter(Icons.Default.Share)
    val close = rememberVectorPainter(Icons.Default.Close)

    fun renaming(id: String, title: String) = Act("Rename…", pencil) { rename(id, title) }

    /** The folders pinned row `id` can move to, last in each. */
    fun moves(id: String): List<Act> {
        val rows = space.pinned
        val inside = rows.subtree(id).map { it.item.id }.toSet()
        val from = rows.parent(id)
        val top = if (from != null) {
            listOf(Act("Move to Top Level", moveTo) { browser.change { it.movePinned(id, null, null) } })
        } else {
            emptyList()
        }
        return top + rows.folders.map { it.first }.filter { it.id !in inside && it.id != from }.map { to ->
            Act("Move to “${to.title}”", folder) { browser.change { it.movePinned(id, to.id, null) } }
        }
    }
    return when (item) {
        is Held.Pinned -> listOf(renaming(item.id, item.title)) + moves(item.id) +
            Act("Unpin", unpin, danger = true) { browser.change { it.remove(item.id) } }
        // What a deleted folder holds stays pinned, where the folder was.
        is Held.Folder -> listOf(renaming(item.id, item.title)) + moves(item.id) + if (item.smart) {
            emptyList()
        } else {
            listOf(Act("Delete Folder", trash, danger = true) { browser.change { it.removeFolder(item.id) } })
        }
        is Held.Open -> buildList {
            val tab = item.tab
            add(Act("Duplicate Tab", newTab) { browser.duplicate(tab) })
            for (other in browser.spaces.filter { it.id != tab.space }) {
                add(Act("Move to “${other.title}”", moveTo) { browser.move(tab, other) })
            }
            add(Act("Share", shareIcon) { share(context, browser.links.shared(tab.url)) })
            add(Act("Copy Link", link) { copy(context, browser.links.shared(tab.url)) })
            if (sync.joined && !browser.isPrivate(tab)) {
                if (editable && Address.isWeb(tab.url) && space.pinned.none { it.item.page?.url == tab.url }) {
                    add(Act("Pin in “${space.title}”", pin) { browser.change { it.pin(tab.url, tab.title, space) } })
                }
                add(Act("Send to Desktop", desktop) { browser.sendToDesktop(tab) })
            }
            add(Act("Close Tab", close, danger = true) { browser.close(tab) })
        }
    }
}

/**
 * The space's icon and name (a tap lists the spaces by name: `onSpaces`),
 * the library (bookmarks, history, archive and downloads, as the desktop's
 * library button has them), the way to Settings and, in a sheet, out of it.
 */
@Composable
private fun Header(space: Space, onSpaces: () -> Unit, onSettings: () -> Unit, onLibrary: (Library) -> Unit, onClose: (() -> Unit)?) {
    var libraryShown by remember { mutableStateOf(false) }
    Row(
        Modifier.padding(start = 10.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Show all spaces", onClick = onSpaces).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpaceIcon(space, 26.dp)
                Text(
                    space.title, Modifier.weight(1f, fill = false).padding(start = 10.dp).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Default.KeyboardArrowDown, null, Modifier.padding(start = 4.dp).size(20.dp), tint = MaterialTheme.colorScheme.outline)
                if (space.pending) Waiting(Modifier.padding(start = 8.dp))
            }
        }
        Box {
            Floating {
                IconButton(onClick = { libraryShown = true }, Modifier.size(40.dp)) {
                    Icon(painterResource(R.drawable.ic_bookmarks), "Library", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            DropdownMenu(expanded = libraryShown, onDismissRequest = { libraryShown = false }) {
                for (place in Library.entries) {
                    DropdownMenuItem(
                        text = { Text(place.title) },
                        leadingIcon = { Icon(place.icon(), null) },
                        onClick = {
                            libraryShown = false
                            onLibrary(place)
                        },
                    )
                }
            }
        }
        Floating {
            IconButton(onClick = onSettings, Modifier.size(40.dp)) {
                Icon(Icons.Outlined.Settings, "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (onClose != null) {
            Floating { IconButton(onClick = onClose, Modifier.size(40.dp)) { Icon(Icons.Default.Close, "Done") } }
        }
    }
}

/**
 * A part's small heading, maybe with how many it holds and with actions at
 * its end. TalkBack reads the words as written, not the capitals.
 */
@Composable
private fun Heading(title: String, modifier: Modifier = Modifier.topRoom(22.dp), count: Int? = null, actions: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(bottom = 4.dp).height(32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title.uppercase(),
            Modifier.semantics {
                heading()
                contentDescription = title
            },
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (count != null) {
            Text(
                "$count", Modifier.padding(start = 6.dp),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline,
            )
        }
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/** The room above a heading: more in the list, less where it is held at the top. */
private fun Modifier.topRoom(room: Dp) = padding(top = room)

@Composable
private fun Note(text: String) {
    Text(
        text, Modifier.padding(vertical = 4.dp),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The ground of a tile or a card on a space's page: white on the light page, a lighter grey on the dark one. */
internal val tileColor: Color
    @Composable get() = MaterialTheme.colorScheme.run { if (background.isDark) surfaceContainer else surface }

/**
 * Tiles two beside each other, each as wide as the other, `gap` between
 * them and `between` the lines. Its tiles are its own, so one can glide to
 * another line.
 */
@Composable
internal fun TileGrid(gap: Dp, between: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier.fillMaxWidth()) { tiles, constraints ->
        val across = gap.roundToPx()
        val down = between.roundToPx()
        val width = ((constraints.maxWidth - across) / 2).coerceAtLeast(0)
        val lines = tiles.map { it.measure(Constraints.fixedWidth(width)) }.chunked(2)
        val heights = lines.map { line -> line.maxOf { it.height } }
        layout(constraints.maxWidth, heights.sum() + down * (heights.size - 1).coerceAtLeast(0)) {
            var y = 0
            lines.forEachIndexed { i, line ->
                line.forEachIndexed { column, tile -> tile.place(column * (width + across), y) }
                y += heights[i] + down
            }
        }
    }
}

/**
 * The favorites, in one row that stays above the list: their marks, more of
 * them a swipe along the row away. Held, one says its name and what can be
 * done with it. Their order is set in Settings → Favorites.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteRow(browser: Browser, space: Space, editable: Boolean, rename: (id: String, title: String) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        for (page in space.favorites) key(page.id) {
            var shown by remember { mutableStateOf(false) }
            val name = page.title.ifEmpty { Address.site(page.url) }
            Box {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(48.dp * 0.28f))
                        .combinedClickable(
                            role = Role.Button,
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                shown = true
                            },
                            onClick = { browser.open(page, space.id) },
                        )
                        .semantics { contentDescription = name }
                        .testTag("favorite." + page.id),
                ) { SiteMark(page.title, page.url, 48.dp) }
                if (page.pending) Waiting(Modifier.align(Alignment.TopEnd).offset(5.dp, (-5).dp))
                DropdownMenu(expanded = shown, onDismissRequest = { shown = false }) {
                    Text(
                        name, Modifier.widthIn(max = 240.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (editable) {
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Rename…") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                            onClick = {
                                shown = false
                                rename(page.id, page.title)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Remove from Favorites", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                shown = false
                                browser.change { it.remove(page.id) }
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The tabs of the other devices: how many, and listed at a tap (`toggle`).
 * They stand above the open tabs, which may be many.
 */
@Composable
private fun Others(pages: List<Page>, shown: Boolean, toggle: () -> Unit, open: (Page) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .padding(top = 16.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(tileColor)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = toggle).height(46.dp).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_desktop), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("On Your Other Devices", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            Text("${pages.size}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(
                if (shown) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                if (shown) "Listed" else "Not listed", tint = MaterialTheme.colorScheme.outline,
            )
        }
        if (shown) {
            for (page in pages) key("today-" + page.id) {
                HorizontalDivider(Modifier.padding(start = 52.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                PageRow(page.title, page.url, Modifier.padding(horizontal = 8.dp), onOpen = { open(page) })
            }
        }
    }
}

/**
 * A pinned page or a folder as a tile: its mark and its name. A page that
 * is `open` has a tab here. A folder shows the marks of the first pages it
 * `holds` and how many there are; `taking`: what is carried over it would
 * go into it. `pending`: a change no desktop made yet. `onHold`: held, for
 * a tile outside the list that carries its items itself.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PinTile(
    title: String,
    /** None: a folder. */
    url: String?,
    modifier: Modifier = Modifier,
    smart: Boolean = false,
    open: Boolean = false,
    pending: Boolean = false,
    holds: List<Page> = emptyList(),
    taking: Boolean = false,
    onHold: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(14.dp)
    val tint = MaterialTheme.colorScheme.primary
    // A page that is open here, and a folder about to take what is carried: in the space's colour.
    val marked = (url != null && open) || taking
    val scale by animateFloatAsState(if (taking) 1.04f else 1f, label = "taking")
    Row(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(tileColor)
            .background(if (taking) tint.copy(alpha = 0.16f) else Color.Transparent)
            .border(if (marked) 1.5.dp else 1.dp, if (marked) tint else MaterialTheme.colorScheme.outlineVariant, shape)
            .then(
                when {
                    onClick != null && onHold != null -> Modifier.combinedClickable(role = Role.Button, onLongClick = onHold, onClick = onClick)
                    onClick != null -> Modifier.clickable(role = Role.Button, onClick = onClick)
                    else -> Modifier
                },
            )
            .height(46.dp)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            url != null -> SiteMark(title, url, 28.dp)
            smart || holds.isEmpty() -> Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                Icon(painterResource(if (smart) R.drawable.ic_settings_smart_folder else R.drawable.ic_folder), null, tint = tint)
            }
            // The first four pages inside, two by two.
            else -> Column(
                Modifier.size(28.dp).background(tint.copy(alpha = 0.14f), RoundedCornerShape(8.dp)),
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                for (line in 0 until 2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (column in 0 until 2) {
                            val page = holds.getOrNull(line * 2 + column)
                            if (page != null) SiteMark(page.title, page.url, 11.dp) else Spacer(Modifier.size(11.dp))
                        }
                    }
                }
            }
        }
        Text(
            title.ifEmpty { url?.let(Address::site).orEmpty() }, Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (pending) Waiting()
        if (url == null && holds.isNotEmpty()) {
            Text("${holds.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * A tab open here as a card: the picture of its page (`Snapshots`), or its
 * site's mark while there is none, with its name below. `front`: the tab on
 * screen; `pinned`: it shows a pinned page of its space. With `onClose`, a
 * button to close it.
 */
@Composable
internal fun TabCard(
    tab: Tab,
    image: ImageBitmap?,
    modifier: Modifier = Modifier,
    front: Boolean = false,
    pinned: Boolean = false,
    onOpen: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    val tint = MaterialTheme.colorScheme.primary
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f / Snapshots.SHAPE)
                .clip(shape)
                .background(tileColor)
                .border(if (front) 2.5.dp else 1.dp, if (front) tint else MaterialTheme.colorScheme.outlineVariant, shape)
                .then(if (onOpen != null) Modifier.clickable(role = Role.Button, onClickLabel = "Show", onClick = onOpen) else Modifier),
        ) {
            if (image != null) {
                Image(image, null, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SiteMark(tab.label, tab.url, 48.dp) }
            }
            if (pinned) {
                Box(Modifier.padding(7.dp).size(24.dp).background(tint, CircleShape).testTag("card.pinned"), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_pin), "Pinned", Modifier.size(14.dp), tint = Color.White)
                }
            }
            if (onClose != null) {
                // Room around it to touch.
                Box(
                    Modifier.align(Alignment.TopEnd).size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        // On a dark page too.
                        Modifier.size(24.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape).border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Default.Close, "Close", Modifier.size(14.dp), tint = Color.White) }
                }
            }
        }
        Row(
            Modifier.padding(top = 7.dp, start = 4.dp, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            SiteMark(tab.label, tab.url, 16.dp)
            Text(tab.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The last sync failed: what went wrong; a tap shows the settings, where it can be tried again. */
@Composable
private fun Failure(error: String, onSettings: () -> Unit) {
    Row(
        Modifier
            .padding(top = 14.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.1f))
            .clickable(onClick = onSettings)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
        Column {
            Text("Could Not Sync", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A card at the top of a space's page: a `title` with `text` below, and maybe a button. */
@Composable
private fun Card(title: String, text: String, action: @Composable () -> Unit = {}) {
    Column(
        Modifier
            .padding(top = 14.dp)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(22.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        action()
    }
}

/** What the private space is, at its top. */
@Composable
private fun PrivateNote() = Card(
    "Private tabs",
    "Pages opened here leave no history, and their cookies and logins are gone when Magnetite quits. " +
        "Private tabs are not shown on your other devices, and not kept when the app ends.",
)

@Composable
private fun Invitation(onJoin: () -> Unit) = Card(
    "Your spaces from the desktop",
    "Join the sync chain of Magnetite on your computer to see its spaces, favorites and pinned tabs here.",
) { Button(onClick = onJoin) { Text("Join a Sync Chain") } }

/**
 * A page in a list: its mark, title and site; with `onClose`, a button to
 * close it. `marked`: the tab on screen, on a wash of the space's colour
 * that reaches past the rows' edge; `pending`: a change no desktop made
 * yet.
 */
@Composable
private fun PageRow(
    title: String,
    url: String,
    modifier: Modifier = Modifier,
    marked: Boolean = false,
    pending: Boolean = false,
    onOpen: () -> Unit,
    onClose: (() -> Unit)? = null,
) {
    val wash = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind {
                if (marked) {
                    val reach = 8.dp.toPx()
                    drawRoundRect(wash, Offset(-reach, 0f), Size(size.width + 2 * reach, size.height), CornerRadius(12.dp.toPx()))
                }
            }
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpen)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SiteMark(title, url, 32.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title.ifEmpty { Address.site(url) }, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (marked) FontWeight.SemiBold else FontWeight.Normal,
                )
                if (pending) Waiting(Modifier.padding(start = 6.dp))
            }
            Text(
                Address.site(url), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onClose != null) {
            IconButton(onClick = onClose, Modifier.size(36.dp)) {
                Icon(Icons.Default.Close, "Close", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The mark of a change made here that no desktop of the chain made yet. */
@Composable
internal fun Waiting(modifier: Modifier = Modifier) {
    Icon(
        painterResource(R.drawable.ic_waiting), "Waiting to sync",
        modifier
            .size(18.dp)
            .background(MaterialTheme.colorScheme.background, CircleShape)
            .padding(2.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * A site's mark: its icon if one is kept (`Favicons`), else the first
 * letter of its name in a colour of its own, on a light wash of it.
 */
@Composable
fun SiteMark(title: String, url: String, size: Dp) {
    val shape = RoundedCornerShape(size * 0.28f)
    val icon = Favicons.image(url)
    if (icon != null) {
        Image(
            icon, null,
            // Icons are drawn for a light ground.
            Modifier
                .size(size)
                .background(Color.White, shape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .padding(size * 0.16f),
        )
    } else {
        val name = Address.site(url)
        val letter = (title.firstOrNull() ?: name.firstOrNull())?.uppercase() ?: "?"
        // The same site gets the same colour at every start, and the one
        // the iOS app gives it.
        val hue = abs(name.codePoints().asLongStream().reduce(5381L) { sum, char -> sum * 33 + char } % 360).toFloat()
        val dark = MaterialTheme.colorScheme.background.isDark
        Box(
            Modifier
                .size(size)
                .background(Color.hsv(hue, if (dark) 0.3f else 0.12f, if (dark) 0.28f else 0.97f), shape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                letter, color = Color.hsv(hue, if (dark) 0.35f else 0.55f, if (dark) 0.9f else 0.5f),
                fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

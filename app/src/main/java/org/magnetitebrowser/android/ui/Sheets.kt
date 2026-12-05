package org.magnetitebrowser.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.magnetitebrowser.android.R
import org.magnetitebrowser.android.model.Address
import org.magnetitebrowser.android.model.Browser
import org.magnetitebrowser.android.model.folders
import org.magnetitebrowser.android.model.id
import org.magnetitebrowser.android.model.page
import org.magnetitebrowser.android.model.parent
import org.magnetitebrowser.android.model.subtree
import org.magnetitebrowser.android.web.WebPage
import uniffi.magnetite_mobile_core.RowItem
import uniffi.magnetite_mobile_core.Space
import uniffi.magnetite_mobile_core.Row as PinnedRow

// The sheets that come up from below: what can be done with the tab in
// front (`TabSheet`, from the bar's "more") and with its site (`SiteSheet`,
// from the start of the address), the spaces by name (`SpacesSheet`), and
// what a pinned folder holds (`FolderSheet`). Sheets, not menus: a menu as
// long as the tab's would not show whole on a phone, and a sheet's text
// size and switch work without it closing.

/** A sheet as high as what it holds, which scrolls where the screen is lower. `onClose`: gone, by a swipe, the back key or a tap beside it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            // A sheet is a window of its own: its tags need saying again for UI tests.
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 20.dp)
                .semantics { testTagsAsResourceId = true }
                .testTag("sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** Rows of a sheet that belong together, on one ground, a line between them. */
@Composable
private fun SheetGroup(vararg rows: (@Composable () -> Unit)?) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(tileColor).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)) {
        rows.filterNotNull().forEachIndexed { i, row ->
            if (i > 0) HorizontalDivider(Modifier.padding(start = 52.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            row()
        }
    }
}

/** One row of a sheet: what it does after its `icon`, and maybe something at its end. `danger`: in the error colour. */
@Composable
private fun SheetRow(
    label: String,
    icon: Painter,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .height(52.dp)
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(52.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = color) }
        Text(label, Modifier.weight(1f), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

/** One of a sheet's tiles: a symbol over a word. `on`: the page is that already, and the tile takes it back. */
@Composable
private fun RowScope.SheetTile(label: String, icon: Painter, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val tint = MaterialTheme.colorScheme.primary
    Column(
        Modifier
            .weight(1f)
            .height(66.dp)
            .clip(shape)
            .background(tileColor)
            .background(if (on) tint.copy(alpha = 0.14f) else Color.Transparent)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { selected = on },
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A sheet's first line: a mark, a title and a line below it. */
@Composable
private fun SheetHeader(mark: @Composable () -> Unit, title: String, detail: String) {
    Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        mark()
        Column {
            Text(
                title, Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * What can be done with the tab in front: the page's name, what is done
 * most as tiles (share it, keep it in the chain), then the tab, new tabs,
 * and closing. What belongs to the site is in `SiteSheet`, at the address.
 */
@Composable
fun TabSheet(browser: Browser, page: WebPage, onClose: () -> Unit) {
    val context = LocalContext.current
    val tab = browser.frontTab
    val web = Address.isWeb(page.url)
    fun closing(action: () -> Unit): () -> Unit = {
        onClose()
        action()
    }
    // A pinned page or favorite that went elsewhere: its own page again.
    val home = tab?.let { browser.origin(it, page.url) }
    // In a chain, for a tab that is not private: keeping the page in the tab's space (`Sync`).
    val chained = tab != null && browser.sync.joined && !browser.isPrivate(tab)
    val space = browser.chainSpaces.firstOrNull { it.id == tab?.space }?.takeIf { chained && web }
    val among = browser.spaces.firstOrNull { it.id == tab?.space }
    var moving by remember { mutableStateOf(false) }

    Sheet(onClose) {
        SheetHeader(
            { SiteMark(page.title, page.url, 38.dp) },
            page.title.ifEmpty { Address.site(page.url) },
            listOfNotNull(Address.site(page.url), among?.title).joinToString(" · "),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetTile("Share", rememberVectorPainter(Icons.Default.Share), onClick = closing { share(context, browser.links.shared(page.url)) })
            if (space != null) {
                // A page that is pinned or a favorite already can stop being one here.
                val pin = space.pinned.firstNotNullOfOrNull { row -> row.item.page?.takeIf { it.url == page.url } }
                if (pin != null) {
                    SheetTile("Unpin", painterResource(R.drawable.ic_unpin), on = true, onClick = closing { browser.change { it.remove(pin.id) } })
                } else {
                    SheetTile("Pin", painterResource(R.drawable.ic_pin), onClick = closing { browser.change { it.pin(page.url, page.title, space) } })
                }
                val favorite = space.favorites.firstOrNull { it.url == page.url }
                SheetTile(
                    "Favorite", painterResource(R.drawable.ic_space_star), on = favorite != null,
                    onClick = closing {
                        browser.change { if (favorite != null) it.remove(favorite.id) else it.addFavorite(page.url, page.title, space) }
                    },
                )
                // A bookmark is saved once per space; taken out again in the library or in Settings.
                if (space.bookmarks.any { it.item.page?.url == page.url }) {
                    SheetTile("Bookmarked", painterResource(R.drawable.ic_bookmark), on = true, enabled = false) {}
                } else {
                    SheetTile("Bookmark", painterResource(R.drawable.ic_bookmark), onClick = closing { browser.change { it.addBookmark(page.url, page.title, space) } })
                }
            } else {
                SheetTile("Copy Link", painterResource(R.drawable.ic_link), onClick = closing { copy(context, browser.links.shared(page.url)) })
            }
        }
        if (space != null) {
            SheetGroup({ SheetRow("Copy Link", painterResource(R.drawable.ic_link), onClick = closing { copy(context, browser.links.shared(page.url)) }) })
        }
        if (tab != null) {
            SheetGroup(
                home?.let {
                    {
                        SheetRow(
                            "Back to “${it.title.ifEmpty { Address.site(it.url) }}”", painterResource(R.drawable.ic_back_to),
                            onClick = closing { browser.load(it.url) },
                        )
                    }
                },
                if (chained) {
                    { SheetRow("Send to Desktop", painterResource(R.drawable.ic_desktop), onClick = closing { browser.sendToDesktop(tab) }) }
                } else {
                    null
                },
                if (browser.spaces.size > 1) {
                    {
                        Box {
                            SheetRow("Move to Another Space", painterResource(R.drawable.ic_move_to), onClick = { moving = true }) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
                            }
                            DropdownMenu(expanded = moving, onDismissRequest = { moving = false }) {
                                for (other in browser.spaces.filter { it.id != tab.space }) {
                                    DropdownMenuItem(
                                        text = { Text(other.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        leadingIcon = { SpaceIcon(other, 22.dp) },
                                        onClick = {
                                            moving = false
                                            onClose()
                                            browser.move(tab, other)
                                        },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    null
                },
                { SheetRow("Duplicate Tab", painterResource(R.drawable.ic_open_new_tab), onClick = closing { browser.duplicate(tab) }) },
            )
        }
        SheetGroup(
            { SheetRow("New Tab", rememberVectorPainter(Icons.Default.Add), onClick = closing { browser.newTab() }) },
            { SheetRow("New Private Tab", painterResource(R.drawable.ic_space_mask), onClick = closing { browser.newTab(Browser.PRIVATE_SPACE) }) },
        )
        if (tab != null) {
            SheetGroup({ SheetRow("Close Tab", rememberVectorPainter(Icons.Default.Close), danger = true, onClick = closing { browser.close(tab) }) })
        }
    }
}

/**
 * What belongs to the site in front: how its pages are shown (text size,
 * with or without ads), asking it for its desktop pages, and finding in the
 * page. The size and the switch work without the sheet closing.
 */
@Composable
fun SiteSheet(browser: Browser, page: WebPage, onClose: () -> Unit) {
    // Whether the site's ads are blocked; null: blocking is off, or the page is no web page.
    val blocked = if (browser.blocker.enabled && Address.isWeb(page.url)) !browser.blocker.isAllowed(page.url) else null
    Sheet(onClose) {
        SheetHeader({ SiteMark(page.title, page.url, 38.dp) }, Address.site(page.url), "For every page of this site")
        SheetGroup(
            {
                // One control: smaller, the size (a tap: the site's own), larger.
                SheetRow("Text Size", painterResource(R.drawable.ic_text_larger)) {
                    Row(
                        Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).height(36.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { page.sizeText(-1) }, Modifier.size(44.dp, 36.dp), enabled = page.textSize > 50) {
                            Icon(painterResource(R.drawable.ic_text_smaller), "Smaller Text", Modifier.size(18.dp))
                        }
                        Box(
                            Modifier.width(60.dp).height(36.dp).clickable(onClickLabel = "Actual Size", onClick = page::resetTextSize),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${page.textSize} %", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                        IconButton(onClick = { page.sizeText(1) }, Modifier.size(44.dp, 36.dp), enabled = page.textSize < 300) {
                            Icon(painterResource(R.drawable.ic_text_larger), "Larger Text", Modifier.size(18.dp))
                        }
                    }
                }
            },
            blocked?.let { on ->
                {
                    // For the whole site, in every tab; the page loads again.
                    val turn = {
                        browser.blocker.allow(Address.site(page.url), on)
                        page.reload()
                    }
                    SheetRow("Block Ads", painterResource(R.drawable.ic_space_shield), onClick = turn) {
                        Switch(checked = on, onCheckedChange = null)
                    }
                }
            },
        )
        SheetGroup({
            // A request: the site decides what it sends, and many send the same page either way.
            SheetRow(
                if (page.desktopSite) "Request Mobile Site" else "Request Desktop Site", painterResource(R.drawable.ic_desktop_site),
                onClick = {
                    onClose()
                    page.askDesktopSite(!page.desktopSite)
                },
            )
        })
        SheetGroup({
            SheetRow("Find on Page", painterResource(R.drawable.ic_find), onClick = {
                onClose()
                page.startFinding()
            })
        })
    }
}

/**
 * The spaces by name, from a tap on the space's title in the sidebar: each
 * with its icon and what is open and pinned in it; the private one apart. A
 * tap shows the space. `onAdd`: a new space was asked for.
 */
@Composable
fun SpacesSheet(browser: Browser, onAdd: () -> Unit, onClose: () -> Unit) {
    @Composable
    fun row(space: Space) {
        val front = space.id == browser.space.id
        val tint = space.tint ?: MaterialTheme.colorScheme.primary
        val open = browser.tabs(space).size
        val pinned = space.pinned.count { it.item.page != null }
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) {
                    onClose()
                    browser.show(space)
                }
                .semantics { selected = front }
                .testTag("spaces." + space.id)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(38.dp).background(tint.copy(alpha = 0.16f), RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
                SpaceIcon(space, 20.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(space.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(if (open == 0) "No open tabs" else "$open open", "$pinned pinned".takeIf { pinned > 0 }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
            }
            if (front) Icon(Icons.Default.Check, "In front", tint = tint)
        }
    }
    Sheet(onClose) {
        Text(
            "Spaces", Modifier.padding(horizontal = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
        )
        val own = browser.spaces.filter { it.id != Browser.PRIVATE_SPACE.id }
        SheetGroup(*own.map<Space, @Composable () -> Unit> { space -> { row(space) } }.toTypedArray())
        SheetGroup({ row(Browser.PRIVATE_SPACE) })
        if (browser.sync.joined && browser.sync.sidebar != null) {
            SheetGroup({
                SheetRow("New Space", rememberVectorPainter(Icons.Default.Add), onClick = {
                    onClose()
                    onAdd()
                })
            })
        }
    }
}

/**
 * What the pinned folder `start` of `space` holds: its pages and folders as
 * tiles. A folder inside shows in the same sheet, with the way back above
 * its name. Held, a tile offers what can be done with it; "more" beside the
 * name does for the folder shown.
 */
@Composable
fun FolderSheet(browser: Browser, space: Space, start: String, rename: (id: String, title: String) -> Unit, onClose: () -> Unit) {
    /** The folders gone into, by id: the last one is shown. */
    var path by remember { mutableStateOf(listOf(start)) }
    val editable = browser.sync.joined && browser.sync.sidebar != null
    val rows = space.pinned
    val row = rows.firstOrNull { it.item.id == path.last() }
    val folder = row?.item as? RowItem.Folder
    // The folder is gone (deleted here, or on another device).
    LaunchedEffect(folder == null) {
        if (folder == null) {
            if (path.size > 1) path = path.dropLast(1) else onClose()
        }
    }
    if (row == null || folder == null) return
    val inside = rows.subtree(folder.id).drop(1).filter { it.depth == row.depth + 1u }
    val above = path.getOrNull(path.size - 2)?.let { id -> rows.firstOrNull { it.item.id == id }?.item as? RowItem.Folder }

    Sheet(onClose) {
        if (above != null) {
            Row(
                Modifier.clip(CircleShape).clickable(role = Role.Button) { path = path.dropLast(1) }.padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Text(above.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
            }
        }
        Row(Modifier.padding(start = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(if (folder.smart) R.drawable.ic_settings_smart_folder else R.drawable.ic_folder), null,
                tint = MaterialTheme.colorScheme.primary,
            )
            // The name and the count take the room up to the button, which
            // stands at the row's end. (A spacer with a weight beside the
            // name's own would get only half of the room, and the button
            // would stand in the middle of what the name left free.)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    folder.title, Modifier.weight(1f, fill = false).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text("${inside.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (editable) {
                HeldMenu(browser, rows, row, rename) { show ->
                    Floating { IconButton(onClick = show, Modifier.size(40.dp).testTag("folder.more")) { Icon(Icons.Default.MoreVert, "More") } }
                }
            }
        }
        if (inside.isEmpty()) {
            Text(
                if (folder.smart) "This folder fills itself on the desktop." else "Nothing in this folder yet. Hold a pinned page and move it onto the folder.",
                Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            TileGrid(gap = 8.dp, between = 8.dp) {
                for (child in inside) {
                    HeldMenu(browser, rows, child, rename, on = editable) { show ->
                        when (val item = child.item) {
                            is RowItem.Folder -> PinTile(
                                item.title, null, smart = item.smart, pending = item.pending,
                                holds = rows.subtree(item.id).mapNotNull { it.item.page },
                                onHold = show, onClick = { path = path + item.id },
                            )
                            is RowItem.Page -> PinTile(
                                item.page.title, item.page.url, open = browser.tabs.any { it.origin == item.page.id }, pending = item.page.pending,
                                onHold = show,
                                onClick = {
                                    onClose()
                                    browser.open(item.page, space.id)
                                },
                            )
                        }
                    }
                }
            }
        }
        // Room below a few tiles: the sheet is not a strip at the screen's edge.
        Spacer(Modifier.height(if (inside.size <= 4) 120.dp else 24.dp))
    }
}

/**
 * `content`, with the menu of pinned row `row` at it, which `show` opens:
 * rename it, move it to the top of the tree or into another folder, unpin
 * a page or delete a folder (what it holds stays pinned, where it was).
 * Not `on`: `show` does nothing.
 */
@Composable
private fun HeldMenu(
    browser: Browser,
    rows: List<PinnedRow>,
    row: PinnedRow,
    rename: (id: String, title: String) -> Unit,
    on: Boolean = true,
    content: @Composable (show: () -> Unit) -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    val id = row.item.id
    Box {
        content { if (on) shown = true }
        DropdownMenu(expanded = shown, onDismissRequest = { shown = false }) {
            @Composable
            fun entry(label: String, icon: Painter, danger: Boolean = false, action: () -> Unit) {
                val color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                DropdownMenuItem(
                    text = { Text(label, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(icon, null, Modifier.size(24.dp), tint = color) },
                    onClick = {
                        shown = false
                        action()
                    },
                )
            }
            val item = row.item
            val title = when (item) {
                is RowItem.Folder -> item.title
                is RowItem.Page -> item.page.title
            }
            entry("Rename…", rememberVectorPainter(Icons.Outlined.Edit)) { rename(id, title) }
            val within = rows.subtree(id).map { it.item.id }.toSet()
            val from = rows.parent(id)
            if (from != null) {
                entry("Move to Top Level", painterResource(R.drawable.ic_move_to)) { browser.change { it.movePinned(id, null, null) } }
            }
            for (to in rows.folders.map { it.first }.filter { it.id !in within && it.id != from }) {
                entry("Move to “${to.title}”", painterResource(R.drawable.ic_folder)) { browser.change { it.movePinned(id, to.id, null) } }
            }
            when (item) {
                is RowItem.Page -> entry("Unpin", painterResource(R.drawable.ic_unpin), danger = true) { browser.change { it.remove(id) } }
                is RowItem.Folder -> if (!item.smart) {
                    entry("Delete Folder", rememberVectorPainter(Icons.Outlined.Delete), danger = true) { browser.change { it.removeFolder(id) } }
                }
            }
        }
    }
}

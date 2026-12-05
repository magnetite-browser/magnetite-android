package org.magnetitebrowser.android.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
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
import uniffi.magnetite_mobile_core.ListedFavorite
import uniffi.magnetite_mobile_core.Page
import uniffi.magnetite_mobile_core.RowItem
import uniffi.magnetite_mobile_core.Space
import uniffi.magnetite_mobile_core.Row as PinnedRow

/**
 * A new favorite or bookmark, asked for in a sheet of its own: its address,
 * a name if wanted, and for a bookmark the space it goes to (`spaces`: those
 * to choose from; none: the page goes to `space` as it is). `note` is said
 * under the fields. "Add" is there once the address is one; `add` gets the
 * address, the name and the space's id.
 */
@Composable
fun NewPageSheet(
    title: String,
    space: String,
    onClose: () -> Unit,
    spaces: List<Space> = emptyList(),
    note: String? = null,
    add: (url: String, title: String, space: String) -> Unit,
) {
    var address by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var into by remember { mutableStateOf(space) }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { field.requestFocus() }
    val url = Address.address(address)

    fun save() {
        add(url ?: return, name.trim(), into)
        onClose()
    }

    FormSheet(title, "Add", enabled = url != null, onAction = ::save, onClose = onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionCard(footer = note) {
                FormField(
                    address, { address = it }, "example.com",
                    Modifier.padding(horizontal = 16.dp).focusRequester(field), tag = "address", web = true, onDone = ::save,
                )
                LineDivider()
                FormField(name, { name = it }, "Name (optional)", Modifier.padding(horizontal = 16.dp), tag = "name", onDone = ::save)
            }
            if (spaces.size > 1) {
                SectionCard(header = "Space") {
                    spaces.forEachIndexed { index, choice ->
                        if (index > 0) LineDivider(inset = true)
                        ListLine(
                            choice.title,
                            leading = { SpaceIcon(choice, 20.dp) },
                            trailing = { if (choice.id == into) Checked() },
                            onClick = { into = choice.id },
                        )
                    }
                }
            }
        }
    }
}

/** The mark of the line chosen among several. */
@Composable
fun Checked() {
    Icon(Icons.Default.Check, "Selected", tint = MaterialTheme.colorScheme.primary)
}

/** The mark of a change made here that is not written into the chain yet. */
@Composable
private fun WaitingMark() {
    Icon(
        painterResource(R.drawable.ic_waiting), "Waiting to sync", Modifier.size(16.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Something a row that is held offers. */
class RowAction(val label: String, val danger: Boolean = false, val run: () -> Unit)

/**
 * A row of a list of the settings that can be held: `content`, and the menu
 * of its `actions` where it is. A tap does `onClick`, if there is one.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HeldRow(actions: List<RowAction>, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    Box(
        modifier.then(
            if (actions.isEmpty() && onClick == null) {
                Modifier
            } else {
                Modifier.combinedClickable(onLongClick = { if (actions.isNotEmpty()) shown = true }, onClick = { onClick?.invoke() })
            },
        ),
    ) {
        content()
        DropdownMenu(expanded = shown, onDismissRequest = { shown = false }) {
            for (action in actions) {
                DropdownMenuItem(
                    text = { Text(action.label, color = if (action.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) },
                    onClick = {
                        shown = false
                        action.run()
                    },
                )
            }
        }
    }
}

/** A page in a list of the settings: its icon, its name and its site; `trailing` at its end. */
@Composable
private fun PageLine(page: Page, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    val site = Address.site(page.url)
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        SiteMark(page.title, page.url, 30.dp)
        Column(Modifier.weight(1f)) {
            Text(page.title.ifEmpty { site }, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                site, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (page.pending) WaitingMark()
        trailing()
    }
}

/** Something being renamed: item `id`, with its name so far. */
private data class Renaming(val id: String, val title: String)

/** A new name for `item`; the change is written into the chain. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun RenameDialog(browser: Browser, item: Renaming, onClose: () -> Unit) {
    var name by remember { mutableStateOf(TextFieldValue(item.title, TextRange(0, item.title.length))) }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { field.requestFocus() }
    val title = name.text.trim()
    fun save() {
        onClose()
        browser.change { it.rename(item.id, title) }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Rename") },
        text = {
            // A dialog is a window of its own: its tags need saying again for UI tests.
            OutlinedTextField(
                name, { name = it }, Modifier.semantics { testTagsAsResourceId = true }.focusRequester(field).testTag("name"),
                label = { Text("Name") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (title.isNotEmpty()) save() }),
            )
        },
        confirmButton = { TextButton(onClick = ::save, enabled = title.isNotEmpty()) { Text("Rename") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

/** The id of the item that follows place `to` once the item at `from` went there; none: it is last. */
private fun before(ids: List<String>, from: Int, to: Int): String? =
    ids.toMutableList().apply { add(to, removeAt(from)) }.getOrNull(to + 1)

/**
 * Settings → Favorites: the favorites of all profiles in the one order they
 * have, to sort, rename, remove and add to. A space shows those of its own
 * profile.
 */
@Composable
fun FavoritesSettings(browser: Browser, onBack: () -> Unit) {
    val favorites = browser.sync.sidebar?.favorites.orEmpty()
    // The space a new favorite is made in: the one in front, if it is the chain's.
    val space = browser.chainSpaces.firstOrNull { it.id == browser.space.id } ?: browser.chainSpaces.firstOrNull()
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Renaming?>(null) }
    // Each names its profile once there is more than one to tell apart.
    val named = favorites.map { it.profile }.distinct().size > 1
    val scroll = rememberScrollState()

    PageScaffold(
        "Favorites", onBack = onBack,
        actions = { IconButton(onClick = { adding = true }, enabled = space != null) { Icon(Icons.Default.Add, "New Favorite") } },
    ) {
        Column(Modifier.verticalScroll(scroll).padding(bottom = 24.dp)) {
            SectionCard(
                footer = if (favorites.isEmpty()) {
                    "No favorites yet. Add one here, or from a page's menu."
                } else {
                    "Drag a favorite by its handle to sort the favorites. Hold one to rename or remove it. A removed favorite goes to the archive. A space shows the favorites of its profile."
                },
            ) {
                ReorderColumn(
                    favorites, key = { it.page.id }, scroll = scroll,
                    onMove = { from, to ->
                        val ids = favorites.map { it.page.id }
                        val next = before(ids, from, to)
                        browser.change { it.moveFavorite(ids[from], next) }
                    },
                ) { favorite, handle ->
                    HeldRow(
                        listOf(
                            RowAction("Rename…") { renaming = Renaming(favorite.page.id, favorite.page.title) },
                            RowAction("Remove", danger = true) { browser.change { it.remove(favorite.page.id) } },
                        ),
                    ) {
                        PageLine(favorite.page) {
                            if (named) ProfileTag(favorite)
                            handle()
                        }
                    }
                }
            }
        }
    }
    if (adding && space != null) {
        NewPageSheet(
            "New Favorite", space.id, onClose = { adding = false },
            note = "It runs in the profile of “${space.title}”, and stands last among the favorites.",
        ) { url, title, _ ->
            browser.change { it.addFavorite(url, title.ifEmpty { Address.site(url) }, space) }
        }
    }
    renaming?.let { RenameDialog(browser, it) { renaming = null } }
}

/** The profile a favorite runs in, in the profile's colour. */
@Composable
private fun ProfileTag(favorite: ListedFavorite) {
    val color = favorite.accent?.color ?: MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        favorite.profile, Modifier.background(color.copy(alpha = 0.18f), CircleShape).padding(horizontal = 8.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1,
    )
}

/**
 * Settings → Bookmarks: the bookmarks of each space of the chain, to add to
 * and to take out of. A bookmark opens from the library.
 */
@Composable
fun BookmarksSettings(browser: Browser, onBack: () -> Unit) {
    val spaces = browser.chainSpaces
    var adding by remember { mutableStateOf(false) }

    PageScaffold(
        "Bookmarks", onBack = onBack,
        actions = { IconButton(onClick = { adding = true }, enabled = spaces.isNotEmpty()) { Icon(Icons.Default.Add, "New Bookmark") } },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            for (space in spaces) {
                SectionCard(header = space.title) {
                    space.bookmarks.forEachIndexed { index, row ->
                        if (index > 0) LineDivider(inset = true)
                        val indent = Modifier.padding(start = 16.dp * minOf(row.depth.toInt(), 6))
                        when (val item = row.item) {
                            is RowItem.Folder -> ListLine(
                                item.title, indent, enabled = false,
                                leading = { Icon(painterResource(R.drawable.ic_folder), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            )
                            is RowItem.Page -> HeldRow(
                                listOf(RowAction("Remove", danger = true) { browser.change { it.removeBookmark(item.page.id) } }), indent,
                            ) { PageLine(item.page) }
                        }
                    }
                    if (space.bookmarks.isEmpty()) ListLine("No bookmarks", enabled = false)
                }
            }
            Text(
                "Hold a bookmark to remove it; it is gone for good then, on all your devices. “+” adds one by its address, and a page's menu the page in front.",
                Modifier.padding(horizontal = 32.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    // Into the space in front, unless another is picked.
    val front = spaces.firstOrNull { it.id == browser.space.id } ?: spaces.firstOrNull()
    if (adding && front != null) {
        NewPageSheet("New Bookmark", front.id, onClose = { adding = false }, spaces = spaces) { url, title, to ->
            val space = spaces.firstOrNull { it.id == to } ?: return@NewPageSheet
            browser.change { it.addBookmark(url, title.ifEmpty { Address.site(url) }, space) }
        }
    }
}

/**
 * Settings → a space → Pinned Tabs: the pinned tree of space `id`, to sort,
 * to put into folders, and to add folders to. A pinned tab opens from the
 * sidebar.
 */
@Composable
fun PinnedSettings(browser: Browser, id: String, onBack: () -> Unit) {
    val space = browser.chainSpaces.firstOrNull { it.id == id }
    val rows = space?.pinned.orEmpty()
    val folders = rows.folders
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Renaming?>(null) }
    val scroll = rememberScrollState()

    /** Unpin a tab, or delete a folder: what it held stays where it was. */
    fun remove(item: RowItem) {
        when (item) {
            is RowItem.Page -> browser.change { it.remove(item.page.id) }
            // A folder that fills itself goes on a desktop only.
            is RowItem.Folder -> if (!item.smart) browser.change { it.removeFolder(item.id) }
        }
    }

    /**
     * One row was dragged from place `from` to place `to`: it goes before
     * the row that follows it now, into the folder that row is in. A folder
     * takes what is inside it along.
     */
    fun move(from: Int, to: Int) {
        val moved = rows[from].item.id
        val taken = rows.subtree(moved).map { it.item.id }.toSet()
        // The rows that stay, and how many of them stand before the place.
        val after = rows.toMutableList().apply { add(to, removeAt(from)) }
        val rest = rows.filter { it.item.id !in taken }
        val place = after.take(to).count { it.item.id !in taken }
        val next = rest.getOrNull(place)?.item?.id
        if (next != null) {
            browser.change { it.movePinned(moved, rest.parent(next), next) }
        } else {
            browser.change { it.movePinned(moved, null, null) }
        }
    }

    /** Held: renaming, the folders the row can move to (last in each), and unpinning or deleting. */
    fun actions(row: PinnedRow): List<RowAction> {
        val item = row.item
        val inside = rows.subtree(item.id).map { it.item.id }.toSet()
        val from = rows.parent(item.id)
        val title = (item as? RowItem.Folder)?.title ?: item.page?.title.orEmpty()
        val smart = item is RowItem.Folder && item.smart
        return buildList {
            add(RowAction("Rename…") { renaming = Renaming(item.id, title) })
            // Nothing goes out of a folder that fills itself, and such a folder stays where it is.
            if (from != null) add(RowAction("Move to Top Level") { browser.change { it.movePinned(item.id, null, null) } })
            for ((folder, _) in folders.filter { it.first.id !in inside && it.first.id != from }) {
                add(RowAction("Move to “${folder.title}”") { browser.change { it.movePinned(item.id, folder.id, null) } })
            }
            if (item is RowItem.Page) add(RowAction("Unpin", danger = true) { remove(item) })
            if (item is RowItem.Folder && !smart) add(RowAction("Delete Folder", danger = true) { remove(item) })
        }
    }

    PageScaffold(
        space?.let { "Pinned in “${it.title}”" } ?: "Pinned Tabs", onBack = onBack,
        actions = {
            IconButton(onClick = { adding = true }, enabled = space != null) {
                Icon(painterResource(R.drawable.ic_settings_new_folder), "New Folder")
            }
        },
    ) {
        Column(Modifier.verticalScroll(scroll).padding(bottom = 24.dp)) {
            SectionCard(
                footer = "Drag a row by its handle to sort the rows. Dropped below a folder's name, a row goes into the folder. Hold a row to rename it, to move it to a folder, to unpin a tab or to delete a folder. What a deleted folder held stays pinned. “+” adds a folder; a page's menu pins the page in front.",
            ) {
                ReorderColumn(rows, key = { it.item.id }, onMove = ::move, scroll = scroll) { row, handle ->
                    HeldRow(actions(row), Modifier.padding(start = 18.dp * minOf(row.depth.toInt(), 6))) {
                        when (val item = row.item) {
                            is RowItem.Folder -> Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) {
                                    Icon(
                                        painterResource(if (item.smart) R.drawable.ic_settings_smart_folder else R.drawable.ic_folder), null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Text(item.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (item.pending) WaitingMark()
                                handle()
                            }
                            is RowItem.Page -> PageLine(item.page) { handle() }
                        }
                    }
                }
                if (rows.isEmpty()) ListLine("Nothing pinned", enabled = false)
            }
        }
    }
    if (adding) {
        NewFolderSheet(folders, onClose = { adding = false }) { title, parent ->
            browser.change { it.newFolder(title, id, parent) }
        }
    }
    renaming?.let { RenameDialog(browser, it) { renaming = null } }
}

/**
 * A sheet that asks for a new folder: its name, and the folder it goes into
 * (`folders`: those of the tree, each with how deep it stands). `add` gets
 * the name and that folder's id; none: the top of the tree.
 */
@Composable
fun NewFolderSheet(folders: List<Pair<RowItem.Folder, Int>>, onClose: () -> Unit, add: (title: String, parent: String?) -> Unit) {
    var name by remember { mutableStateOf("") }
    var parent by remember { mutableStateOf<String?>(null) }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { field.requestFocus() }
    val title = name.trim()

    fun save() {
        if (title.isEmpty()) return
        add(title, parent)
        onClose()
    }

    FormSheet("New Folder", "Add", enabled = title.isNotEmpty(), onAction = ::save, onClose = onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionCard(footer = "It stands after what is pinned already. Your other devices show it when they sync.") {
                Row(
                    Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_folder), null, tint = MaterialTheme.colorScheme.primary)
                    FormField(name, { name = it }, "Name", Modifier.weight(1f).focusRequester(field), tag = "name", onDone = ::save)
                }
            }
            if (folders.isNotEmpty()) {
                SectionCard(header = "In") {
                    ListLine(
                        "Top Level",
                        leading = { Icon(painterResource(R.drawable.ic_pin), null, tint = MaterialTheme.colorScheme.primary) },
                        trailing = { if (parent == null) Checked() },
                        onClick = { parent = null },
                    )
                    for ((folder, depth) in folders) {
                        HorizontalDivider(Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ListLine(
                            folder.title, Modifier.padding(start = 14.dp * minOf(depth, 6)),
                            leading = { Icon(painterResource(R.drawable.ic_folder), null, tint = MaterialTheme.colorScheme.primary) },
                            trailing = { if (parent == folder.id) Checked() },
                            onClick = { parent = folder.id },
                        )
                    }
                }
            }
        }
    }
}

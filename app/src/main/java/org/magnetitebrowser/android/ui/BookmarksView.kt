package org.magnetitebrowser.android.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.magnetitebrowser.android.R
import org.magnetitebrowser.android.model.Address
import org.magnetitebrowser.android.model.Browser
import org.magnetitebrowser.android.model.id
import uniffi.magnetite_mobile_core.Page
import uniffi.magnetite_mobile_core.Row
import uniffi.magnetite_mobile_core.RowItem
import uniffi.magnetite_mobile_core.Space

/**
 * A bookmark row as shown: indented as deep as it is, or, found by the
 * search, with the folders it is in (`path`). `count`: a folder's
 * bookmarks, all levels down.
 */
private class Shown(val row: Row, val depth: Int, val path: String = "", val count: Int = 0)

/**
 * The bookmarks of every space, a part per space in their order, as on the
 * desktop. Folders start closed; the search finds bookmarks by name or
 * address in all spaces, each with the folders it is in. A tap opens one as
 * a new tab of its space, which comes to the front; the bookmark stays.
 */
@Composable
fun BookmarksView(browser: Browser, onDone: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    /** Folders opened, by id. */
    var opened by rememberSaveable { mutableStateOf(setOf<String>()) }
    val context = LocalContext.current
    val spaces = browser.spaces.filter { it.bookmarks.isNotEmpty() }
    val words = query.trim().lowercase()
    val parts = spaces.map { it to if (words.isEmpty()) visible(it.bookmarks, opened) else found(it.bookmarks, words) }
        .filter { it.second.isNotEmpty() }

    fun open(page: Page, space: Space) {
        browser.show(space)
        browser.open(page.url, space = space.id)
        onDone()
    }

    PageScaffold("Bookmarks", onDone = onDone) {
        if (spaces.isNotEmpty()) SearchField(query, { query = it }, "Search Bookmarks")
        when {
            spaces.isEmpty() -> Empty(
                painterResource(R.drawable.ic_bookmarks), "No Bookmarks", "The bookmarks of your spaces on the desktop show here.",
            )
            parts.isEmpty() -> NothingFound(query)
            else -> LazyColumn(Modifier.fillMaxSize()) {
                for ((space, rows) in parts) {
                    item(key = "space " + space.id) { ListHeading(space.title) { SpaceIcon(space, 16.dp) } }
                    items(rows, key = { space.id + " " + it.row.item.id }) { shown ->
                        val indent = Modifier.padding(start = 18.dp * minOf(shown.depth, 6))
                        when (val item = shown.row.item) {
                            is RowItem.Folder -> {
                                val open = item.id in opened
                                val turn by animateFloatAsState(if (open) 90f else 0f, label = "folder")
                                LibraryRow(
                                    item.title, null, indent.semantics { selected = open },
                                    leading = { Icon(painterResource(R.drawable.ic_folder), null, tint = MaterialTheme.colorScheme.primary) },
                                    trailing = {
                                        if (!open) RowNote("${shown.count}")
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp).rotate(turn),
                                            tint = MaterialTheme.colorScheme.outline,
                                        )
                                    },
                                ) { opened = if (open) opened - item.id else opened + item.id }
                            }
                            is RowItem.Page -> {
                                val page = item.page
                                val site = Address.site(page.url)
                                val acts = listOf(
                                    Act("Open in New Tab", painterResource(R.drawable.ic_open_new_tab)) { open(page, space) },
                                    Act("Open in Background", painterResource(R.drawable.ic_open_background)) {
                                        browser.open(page.url, inBackground = true, space = space.id)
                                    },
                                    Act("Copy Link", painterResource(R.drawable.ic_link)) { copy(context, browser.links.shared(page.url)) },
                                    Act("Share", rememberVectorPainter(Icons.Default.Share)) { share(context, browser.links.shared(page.url)) },
                                ) + if (browser.chainSpaces.any { it.id == space.id }) {
                                    listOf(
                                        Act("Remove Bookmark", rememberVectorPainter(Icons.Outlined.Delete), danger = true) {
                                            browser.change { it.removeBookmark(page.id) }
                                        },
                                    )
                                } else {
                                    emptyList()
                                }
                                LibraryRow(
                                    page.title.ifEmpty { site }, if (shown.path.isEmpty()) site else "${shown.path} · $site", indent, acts,
                                    leading = { SiteMark(page.title, page.url, 28.dp) },
                                ) { open(page, space) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The rows outside closed folders, folders with how many bookmarks they hold. */
private fun visible(rows: List<Row>, opened: Set<String>): List<Shown> {
    val shown = mutableListOf<Shown>()
    var closed: UInt? = null
    rows.forEachIndexed { i, row ->
        closed?.let { depth ->
            if (row.depth > depth) return@forEachIndexed
            closed = null
        }
        val item = row.item
        if (item is RowItem.Folder) {
            val count = rows.drop(i + 1).takeWhile { it.depth > row.depth }.count { it.item is RowItem.Page }
            if (item.id !in opened) closed = row.depth
            shown += Shown(row, row.depth.toInt(), count = count)
        } else {
            shown += Shown(row, row.depth.toInt())
        }
    }
    return shown
}

/** The bookmarks whose name or address holds `query` (lowercased), each with the folders it is in. */
private fun found(rows: List<Row>, query: String): List<Shown> {
    var folders = listOf<String>()
    val shown = mutableListOf<Shown>()
    for (row in rows) {
        folders = folders.take(row.depth.toInt())
        when (val item = row.item) {
            is RowItem.Folder -> folders = folders + item.title
            is RowItem.Page -> if (query in item.page.title.lowercase() || query in item.page.url.lowercase()) {
                shown += Shown(row, 0, folders.joinToString(" / "))
            }
        }
    }
    return shown
}

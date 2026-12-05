package org.magnetitebrowser.android.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import org.magnetitebrowser.android.R
import org.magnetitebrowser.android.model.Address
import org.magnetitebrowser.android.model.Browser

/** The most closed tabs listed, the newest: as many as the desktop's archive view lists. */
private const val LISTED = 300

/**
 * The tabs closed on the devices of the sync chain, newest first and by
 * day, with a search over title and address. A tap brings a tab back: it is
 * a Today tab of its space again, on every device, and opens here. Holding
 * one offers to remove it from the archive for good.
 */
@Composable
fun ArchiveView(browser: Browser, onDone: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val words = query.trim()
    val closed = browser.sync.archive
        .filter { words.isEmpty() || it.title.contains(words, ignoreCase = true) || it.url.contains(words, ignoreCase = true) }
        .take(LISTED)
    val icon = painterResource(R.drawable.ic_archive)

    PageScaffold("Archive", onDone = onDone) {
        if (browser.sync.archive.isNotEmpty()) SearchField(query, { query = it }, "Search Archive")
        when {
            closed.isNotEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                for ((day, tabs) in byDay(closed) { it.archivedAt * 1000 }) {
                    item(key = "day $day") { ListHeading(dayTitle(day)) }
                    items(tabs, key = { it.id }) { tab ->
                        val site = Address.site(tab.url)
                        val bringBack = {
                            browser.restore(tab)
                            onDone()
                        }
                        val acts = listOfNotNull(
                            Act("Reopen Tab", rememberVectorPainter(Icons.AutoMirrored.Filled.ArrowBack), run = bringBack),
                            Act("Copy Link", painterResource(R.drawable.ic_link)) { copy(context, browser.links.shared(tab.url)) }
                                .takeIf { Address.isWeb(tab.url) },
                            Act("Remove", rememberVectorPainter(Icons.Outlined.Delete), danger = true) {
                                browser.change { it.forgetArchived(tab.id) }
                            },
                        )
                        LibraryRow(
                            tab.title.ifEmpty { site }, listOfNotNull(site, tab.space).joinToString(" · "), acts = acts,
                            leading = { SiteMark(tab.title, tab.url, 30.dp) },
                            trailing = { RowNote(timeOfDay(tab.archivedAt * 1000)) },
                            onClick = bringBack,
                        )
                    }
                }
            }
            words.isNotEmpty() -> NothingFound(query)
            !browser.sync.joined -> Empty(icon, "No Archive", "With sync on, the tabs you close on your devices show here.")
            else -> Empty(icon, "No Archived Tabs", "Tabs closed on your devices, and pinned tabs and favorites you remove, show here.")
        }
    }
}

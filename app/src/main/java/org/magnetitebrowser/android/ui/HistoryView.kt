package org.magnetitebrowser.android.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import org.magnetitebrowser.android.model.label

/**
 * The pages visited on this device, newest first and by day, with a search
 * over title and address. A tap opens the page in a new tab of the space in
 * front; holding a visit offers to remove it; "Clear" removes the last
 * hour, today, today and yesterday, or all.
 */
@Composable
fun HistoryView(browser: Browser, onDone: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var clearing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val visits = browser.history.visits(query.trim())
    val any = query.isBlank() && visits.isNotEmpty() || browser.history.visits(limit = 1).isNotEmpty()
    val icon = painterResource(R.drawable.ic_history)

    PageScaffold(
        "History", onDone = onDone,
        actions = { TextButton(onClick = { clearing = true }, enabled = any) { Text("Clear") } },
    ) {
        if (any) SearchField(query, { query = it }, "Search History")
        when {
            visits.isNotEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                for ((day, made) in byDay(visits) { it.at * 1000 }) {
                    item(key = "day $day") { ListHeading(dayTitle(day)) }
                    items(made, key = { it.id }) { visit ->
                        val remove = Act("Remove", rememberVectorPainter(Icons.Outlined.Delete), danger = true) { browser.history.remove(visit) }
                        val acts = if (Address.isWeb(visit.url)) {
                            listOf(
                                Act("Open in New Tab", painterResource(R.drawable.ic_open_new_tab)) {
                                    browser.open(visit.url)
                                    onDone()
                                },
                                Act("Open in Background", painterResource(R.drawable.ic_open_background)) {
                                    browser.open(visit.url, inBackground = true)
                                },
                                Act("Copy Link", painterResource(R.drawable.ic_link)) { copy(context, browser.links.shared(visit.url)) },
                                remove,
                            )
                        } else {
                            listOf(remove)
                        }
                        LibraryRow(
                            visit.label, Address.site(visit.url), acts = acts,
                            leading = { SiteMark(visit.title, visit.url, 30.dp) },
                            trailing = { RowNote(timeOfDay(visit.at * 1000)) },
                        ) {
                            if (Address.isWeb(visit.url)) {
                                browser.open(visit.url)
                                onDone()
                            }
                        }
                    }
                }
            }
            query.isNotBlank() -> NothingFound(query)
            browser.history.keepDays == 0 -> Empty(icon, "History Is Off", "Settings can keep the pages you visit.")
            else -> Empty(icon, "No History", "Pages you visit show here. They stay on this device and are never synced.")
        }
    }

    if (clearing) {
        val now = System.currentTimeMillis()
        val today = dayOf(now)
        val periods = listOf(
            "The Last Hour" to now - 3_600_000, "Today" to today, "Today and Yesterday" to dayOf(today - 1), "All History" to null,
        )
        AlertDialog(
            onDismissRequest = { clearing = false },
            title = { Text("Clear History") },
            text = {
                Column {
                    Text("Open tabs, website data and the sidebar stay as they are.")
                    for ((label, since) in periods) {
                        TextButton(onClick = {
                            browser.history.clear(since)
                            clearing = false
                        }) { Text(label, color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { clearing = false }) { Text("Cancel") } },
        )
    }
}

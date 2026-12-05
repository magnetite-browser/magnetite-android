package org.magnetitebrowser.android.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import org.magnetitebrowser.android.model.Browser
import uniffi.magnetite_mobile_core.FilterList

/**
 * Settings → Content Blocking: on or off, the lists (`onLists`), the sites
 * without blocking (`onAllowed`).
 */
@Composable
fun BlockingSettings(browser: Browser, onLists: () -> Unit, onAllowed: () -> Unit, onBack: () -> Unit) {
    val blocker = browser.blocker
    val error = blocker.lastError?.takeIf { blocker.enabled && !blocker.busy }
    PageScaffold("Content Blocking", onBack = onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionCard(
                error = error != null,
                footer = when {
                    blocker.enabled && blocker.busy -> "Downloading the lists…"
                    error != null -> error
                    else -> "Stops ads and trackers before they load, with the filter lists the desktop uses. A site's menu can turn it off for that site."
                },
            ) {
                SwitchLine("Block Ads and Trackers", blocker.enabled, onChange = blocker::enable)
                if (blocker.enabled) {
                    LineDivider()
                    ListLine(
                        "Filter Lists",
                        trailing = {
                            LineValue("${blocker.lists.size}")
                            LineChevron()
                        },
                        onClick = onLists,
                    )
                    if (blocker.allowed.isNotEmpty()) {
                        LineDivider()
                        ListLine(
                            "Sites Without Blocking",
                            trailing = {
                                LineValue("${blocker.allowed.size}")
                                LineChevron()
                            },
                            onClick = onAllowed,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The lists offered, each to turn on or off, with what it blocks and when it
 * was downloaded.
 */
@Composable
fun FilterListsSettings(browser: Browser, onBack: () -> Unit) {
    val blocker = browser.blocker
    PageScaffold("Filter Lists", onBack = onBack) {
        if (blocker.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionCard(
                footer = "Each list is downloaded from its publisher and again every four days. The publisher sees your IP address, as any website would. Which pages you open, and what is blocked, is never sent anywhere.",
            ) {
                blocker.offered.forEachIndexed { index, list ->
                    if (index > 0) LineDivider()
                    val on = list.id in blocker.lists
                    ListLine(
                        list.name,
                        detail = listOf(about(list.id), fetched(list, on)).filter { it.isNotEmpty() }.joinToString("\n"),
                        trailing = { Switch(checked = on, onCheckedChange = null) },
                        onClick = { blocker.choose(list.id, !on) },
                    )
                }
            }
        }
    }
}

/** When `list` was downloaded; for one chosen (`on`) that was not yet, when it will be. */
private fun fetched(list: FilterList, on: Boolean): String {
    val at = list.fetchedAt
    return when {
        at != null -> "Downloaded " + DateUtils.getRelativeTimeSpanString(at * 1000, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
        on -> "Downloaded with the next website"
        else -> ""
    }
}

/** What a list blocks, as the desktop says it. */
private fun about(id: String) = when (id) {
    "easylist" -> "Ads on most international websites."
    "easyprivacy" -> "Trackers and analytics."
    "easylist-germany" -> "Ads on German-language websites. Use with EasyList."
    "peter-lowe" -> "Servers of ad and tracking companies."
    "ublock" -> "Ads, trackers and “turn off your ad blocker” walls, with fixes for sites the other lists break."
    else -> ""
}

/** The sites that load everything, each to block again. */
@Composable
fun AllowedSitesSettings(browser: Browser, onBack: () -> Unit) {
    val blocker = browser.blocker
    val sites = blocker.allowed.sorted()
    PageScaffold("Sites Without Blocking", onBack = onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionCard {
                sites.forEachIndexed { index, site ->
                    if (index > 0) LineDivider()
                    ListLine(site, trailing = { TextButton(onClick = { blocker.allow(site, false) }) { Text("Block Again") } })
                }
                if (sites.isEmpty()) ListLine("Blocking is on for every site.", enabled = false)
            }
        }
    }
}

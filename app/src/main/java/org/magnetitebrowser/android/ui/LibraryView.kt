package org.magnetitebrowser.android.ui

import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.magnetitebrowser.android.R
import org.magnetitebrowser.android.model.Browser
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** What the start page, the page's menu and the keys open as a page over the app. */
enum class Library(val title: String) { Bookmarks("Bookmarks"), History("History"), Archive("Archive"), Downloads("Downloads") }

/** The symbol of a part of the library, for a menu or a row that leads to it. */
@Composable
fun Library.icon(): Painter = painterResource(
    when (this) {
        Library.Bookmarks -> R.drawable.ic_bookmarks
        Library.History -> R.drawable.ic_history
        Library.Archive -> R.drawable.ic_archive
        Library.Downloads -> R.drawable.ic_download
    },
)

/**
 * One part of the library as a page over the app: its title, what it can do
 * at the bar's end, and "Done" (`onDone`). A page opened from it leaves it.
 */
@Composable
fun LibraryView(browser: Browser, place: Library, onDone: () -> Unit) {
    when (place) {
        Library.Bookmarks -> BookmarksView(browser, onDone)
        Library.History -> HistoryView(browser, onDone)
        Library.Archive -> ArchiveView(browser, onDone)
        Library.Downloads -> DownloadsView(browser, onDone)
    }
}

// What the library's lists share

/** Something holding a row offers. */
internal class Act(val label: String, val icon: Painter, val danger: Boolean = false, val run: () -> Unit)

/** The menu of `acts` of a row that is held, below it. */
@Composable
internal fun ActMenu(acts: List<Act>, shown: Boolean, close: () -> Unit) {
    DropdownMenu(expanded = shown, onDismissRequest = close) {
        for (act in acts) {
            val color = if (act.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            DropdownMenuItem(
                text = { Text(act.label, color = color) },
                leadingIcon = { Icon(act.icon, null, tint = color) },
                onClick = {
                    close()
                    act.run()
                },
            )
        }
    }
}

/**
 * A row of a library list: `leading` (a site's mark, a file's symbol), a
 * title with `detail` below, and `trailing` at its end (a time, a count). A
 * tap does `onClick`; holding it offers its `acts`.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryRow(
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
    acts: List<Act> = emptyList(),
    detailIsError: Boolean = false,
    middleCut: Boolean = false,
    leading: @Composable () -> Unit,
    below: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    var held by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier
                .fillMaxWidth()
                .combinedClickable(onLongClick = if (acts.isEmpty()) null else ({ held = true }), onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { leading() }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, maxLines = 1, overflow = if (middleCut) TextOverflow.MiddleEllipsis else TextOverflow.Ellipsis)
                below?.invoke()
                if (!detail.isNullOrEmpty()) {
                    Text(
                        detail, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                        color = if (detailIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            trailing?.invoke()
        }
        ActMenu(acts, held) { held = false }
    }
}

/** A small text at a row's end: a time, a count. */
@Composable
internal fun RowNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The heading of a part of a list: a day, a space. */
@Composable
internal fun ListHeading(title: String, leading: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Text(
            title, Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** What a list says while it holds nothing: a symbol, a title and a line. */
@Composable
internal fun Empty(icon: Painter, title: String, text: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(
            text, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** What a search says when nothing matches `query`. */
@Composable
internal fun NothingFound(query: String) {
    Empty(painterResource(R.drawable.ic_find), "No Results for “${query.trim()}”", "Check the spelling or try a new search.")
}

/** The start of the day of `time` (milliseconds since 1970), here. */
internal fun dayOf(time: Long): Long = Calendar.getInstance().apply {
    timeInMillis = time
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** `items` by the day each was made (`at`: milliseconds since 1970), in their order. */
internal fun <T> byDay(items: List<T>, at: (T) -> Long): List<Pair<Long, List<T>>> {
    val days = mutableListOf<Pair<Long, MutableList<T>>>()
    for (item in items) {
        val day = dayOf(at(item))
        if (days.lastOrNull()?.first == day) days.last().second += item else days += day to mutableListOf(item)
    }
    return days
}

/** How a day's heading names it: "Today", "Yesterday", else the weekday and date. */
internal fun dayTitle(day: Long): String {
    val today = dayOf(System.currentTimeMillis())
    val yesterday = Calendar.getInstance().apply {
        timeInMillis = today
        add(Calendar.DAY_OF_YEAR, -1)
    }.timeInMillis
    return when (day) {
        today -> "Today"
        yesterday -> "Yesterday"
        else -> SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), Locale.getDefault()).format(Date(day))
    }
}

/** The time of day of `time`, as the system writes it (12 or 24 hours). */
@Composable
internal fun timeOfDay(time: Long): String = DateFormat.getTimeFormat(LocalContext.current).format(Date(time))

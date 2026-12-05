package org.magnetitebrowser.android.ui

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.magnetitebrowser.android.R
import org.magnetitebrowser.android.model.Browser
import org.magnetitebrowser.android.model.Downloads

/**
 * The files pages downloaded, newest first. A tap opens a finished one in
 * the app the system has for it, and starts a failed or canceled one again;
 * holding one offers what fits it as it is.
 */
@Composable
fun DownloadsView(browser: Browser, onDone: () -> Unit) {
    val downloads = browser.downloads
    val context = LocalContext.current
    var deleting by remember { mutableStateOf<Downloads.Item?>(null) }

    fun open(item: Downloads.Item) {
        when {
            item.state == Downloads.State.Finished -> view(context, downloads, item)
            item.state != Downloads.State.Running && downloads.canRetry(item) -> downloads.retry(item)
        }
    }

    PageScaffold(
        "Downloads", onDone = onDone,
        actions = {
            TextButton(onClick = downloads::clear, enabled = downloads.items.any { it.state != Downloads.State.Running }) { Text("Clear") }
        },
    ) {
        if (downloads.items.isEmpty()) {
            Empty(painterResource(R.drawable.ic_download), "No Downloads", "Files you download show here and in the Files app.")
            return@PageScaffold
        }
        LazyColumn(Modifier.weight(1f)) {
            items(downloads.items, key = { it.id }) { item ->
                val there = item.state == Downloads.State.Finished && downloads.file(item) != null
                val removing = Act("Remove from List", rememberVectorPainter(Icons.Default.Close)) { downloads.remove(item) }
                val folder = Act("Show in Files", painterResource(R.drawable.ic_folder)) { showInFiles(context) }
                val acts = when {
                    item.state == Downloads.State.Running ->
                        listOf(Act("Cancel", rememberVectorPainter(Icons.Default.Close)) { downloads.cancel(item) })
                    there -> listOf(
                        Act("Open", painterResource(R.drawable.ic_file)) { view(context, downloads, item) },
                        Act("Share", rememberVectorPainter(Icons.Default.Share)) { send(context, downloads, item) },
                        folder, removing,
                        Act("Delete", rememberVectorPainter(Icons.Outlined.Delete), danger = true) { deleting = item },
                    )
                    downloads.canRetry(item) && item.state != Downloads.State.Finished ->
                        listOf(Act("Try Again", rememberVectorPainter(Icons.Default.Refresh)) { downloads.retry(item) }, removing)
                    else -> listOf(removing)
                }
                DownloadRow(browser, item, there, acts) { open(item) }
            }
        }
        TextButton(onClick = { showInFiles(context) }, Modifier.align(Alignment.CenterHorizontally).padding(8.dp)) {
            Icon(painterResource(R.drawable.ic_folder), null, Modifier.padding(end = 8.dp).size(20.dp))
            Text("Show in Files")
        }
    }

    deleting?.let { item ->
        Confirm(
            "Delete “${item.name}”?", "The file is deleted from this device.", "Delete",
            onConfirm = { downloads.remove(item, deleting = true) }, onClose = { deleting = null },
        )
    }
}

/**
 * A download: a file's symbol, its name (cut in the middle, so the ending
 * stays) and how far it is, or its size. `there`: finished, and its file
 * was not deleted since.
 */
@Composable
private fun DownloadRow(browser: Browser, item: Downloads.Item, there: Boolean, acts: List<Act>, onClick: () -> Unit) {
    val context = LocalContext.current
    val share = browser.downloads.progress[item.id]
    val size = item.size?.let { Formatter.formatShortFileSize(context, it) }
    val detail = when (item.state) {
        Downloads.State.Running -> listOfNotNull(share?.let { "${(it * 100).toInt()} %" }, size).joinToString(" · ")
        Downloads.State.Finished -> if (!there) {
            "Deleted"
        } else {
            val date = DateUtils.formatDateTime(context, item.date, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH)
            listOfNotNull(size, date).joinToString(" · ")
        }
        Downloads.State.Failed -> "Failed"
        Downloads.State.Canceled -> "Canceled"
    }
    LibraryRow(
        item.name, detail, acts = acts, detailIsError = item.state == Downloads.State.Failed, middleCut = true,
        leading = { Icon(painterResource(R.drawable.ic_file), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        below = if (item.state == Downloads.State.Running) {
            { Progress(share) }
        } else {
            null
        },
        onClick = onClick,
    )
}

/** How far a download is (`share`: 0 to 1); moving on its own while that is not known. */
@Composable
private fun Progress(share: Float?) {
    val modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).height(3.dp)
    if (share == null) {
        LinearProgressIndicator(modifier)
    } else {
        LinearProgressIndicator(progress = { share }, modifier = modifier, gapSize = 0.dp, drawStopIndicator = {})
    }
}

/**
 * The download that runs, or just ended, floating over the page: a tap
 * opens the downloads (`onOpen`). Nothing while there is none to show.
 */
@Composable
fun DownloadCard(browser: Browser, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val downloads = browser.downloads
    val item = downloads.recent?.let { id -> downloads.items.firstOrNull { it.id == id } }
    // The card goes out with the download it showed last.
    var last by remember { mutableStateOf(item) }
    if (item != null) last = item
    AnimatedVisibility(
        item != null, modifier,
        enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
    ) {
        val shown = last ?: return@AnimatedVisibility
        Floating(Modifier.fillMaxWidth().padding(bottom = 8.dp), RoundedCornerShape(22.dp)) {
            Row(
                Modifier.clickable(onClick = onOpen).semantics { contentDescription = shown.name }.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                val failed = shown.state == Downloads.State.Failed
                Icon(
                    when (shown.state) {
                        Downloads.State.Running -> painterResource(R.drawable.ic_download)
                        Downloads.State.Finished -> rememberVectorPainter(Icons.Default.Check)
                        Downloads.State.Failed -> rememberVectorPainter(Icons.Default.Warning)
                        Downloads.State.Canceled -> rememberVectorPainter(Icons.Default.Close)
                    },
                    null, tint = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        shown.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
                    )
                    if (shown.state == Downloads.State.Running) {
                        Progress(downloads.progress[shown.id])
                    } else {
                        Text(
                            when (shown.state) {
                                Downloads.State.Finished -> "Downloaded"
                                Downloads.State.Failed -> "Failed"
                                else -> "Canceled"
                            },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Open the file of `item` in the app the system has for it; nothing when it is gone or no app takes it. */
private fun view(context: Context, downloads: Downloads, item: Downloads.Item) {
    val file = downloads.file(item) ?: return
    val open = Intent(Intent.ACTION_VIEW).setDataAndType(file, downloads.type(item) ?: "*/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(open) }
}

/** Hand the file of `item` to an app the reader picks. */
private fun send(context: Context, downloads: Downloads, item: Downloads.Item) {
    val file = downloads.file(item) ?: return
    val send = Intent(Intent.ACTION_SEND).setType(downloads.type(item) ?: "*/*").putExtra(Intent.EXTRA_STREAM, file)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(send, null)) }
}

/** The system's list of downloads, where the files are. */
private fun showInFiles(context: Context) {
    runCatching { context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) }
}

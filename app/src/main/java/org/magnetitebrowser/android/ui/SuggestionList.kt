package org.magnetitebrowser.android.ui

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.view.textclassifier.TextClassifier
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.magnetitebrowser.android.R
import org.magnetitebrowser.android.model.Address
import org.magnetitebrowser.android.model.Browser
import org.magnetitebrowser.android.model.Suggestion
import org.magnetitebrowser.android.model.label
import org.magnetitebrowser.android.model.suggestions

/**
 * What the address field offers while typing `text` (`Browser.suggestions`),
 * on a floating surface; nothing while nothing matches. `chosen` runs once a
 * row was picked. As tall as its rows, at most as `modifier` allows. With
 * `copied` (a link is there to paste, `linkCopied`), a new tab's empty field
 * offers to go to it.
 */
@Composable
fun SuggestionList(browser: Browser, text: String, chosen: () -> Unit, modifier: Modifier = Modifier, copied: Boolean = false) {
    val rows = browser.suggestions(text)
    val context = LocalContext.current
    // For a new tab, before anything is typed.
    val offer = copied && text.isEmpty()
    if (rows.isEmpty() && !offer) return

    fun pick(row: Suggestion) {
        when (row) {
            is Suggestion.Go -> browser.load(row.url)
            is Suggestion.Search -> browser.load(row.url)
            is Suggestion.Open -> browser.show(row.tab)
            is Suggestion.Chain -> {
                browser.show(row.space)
                browser.open(row.page)
            }
            is Suggestion.Visited -> browser.load(row.visit.url)
        }
        chosen()
    }

    Floating(modifier, RoundedCornerShape(26.dp)) {
        LazyColumn(contentPadding = PaddingValues(vertical = 6.dp)) {
            if (offer) {
                item(key = "copied") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .clickable {
                                // Nothing to go to after all: typing goes on.
                                copiedLink(context)?.let {
                                    browser.load(it)
                                    chosen()
                                }
                            }
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Symbol(painterResource(R.drawable.ic_paste))
                        Lines("Copied Link", "Paste and Go")
                    }
                }
            }
            items(rows, key = Suggestion::key) { row ->
                Row(
                    Modifier.fillMaxWidth().height(58.dp).clickable { pick(row) }.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (row) {
                        is Suggestion.Go -> {
                            Symbol(painterResource(R.drawable.ic_space_globe))
                            Lines(text.trim(), "Open ${Address.site(row.url)}")
                        }
                        is Suggestion.Search -> {
                            Symbol(rememberVectorPainter(Icons.Default.Search))
                            Lines("“${text.trim()}”", "Search with ${Address.engine(browser.searchTemplate)}")
                        }
                        is Suggestion.Open -> {
                            SiteMark(row.tab.title, row.tab.url, 30.dp)
                            Lines(row.tab.label, "${Address.site(row.tab.url)} · Open here")
                        }
                        is Suggestion.Chain -> {
                            SiteMark(row.page.title, row.page.url, 30.dp)
                            val site = Address.site(row.page.url)
                            Lines(row.page.title.ifEmpty { site }, "$site · ${row.space.title}")
                        }
                        is Suggestion.Visited -> {
                            SiteMark(row.visit.title, row.visit.url, 30.dp)
                            Lines(row.visit.label, "${Address.site(row.visit.url)} · History")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Whether a web link is there to paste, alone or inside copied text. On
 * Android 12 and later the system says so without the app reading what was
 * copied (which it would tell the reader); before, the text is looked at.
 */
fun linkCopied(context: Context): Boolean {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
    val description = runCatching { clipboard.primaryClipDescription }.getOrNull() ?: return false
    if (!description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) && !description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)) {
        return false
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return description.classificationStatus == ClipDescription.CLASSIFICATION_COMPLETE &&
            description.getConfidenceScore(TextClassifier.TYPE_URL) > 0.5f
    }
    return copiedLink(context) != null
}

/** The web link copied: the text itself when it is an address, else the first link in it. */
fun copiedLink(context: Context): String? {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    val text = runCatching { clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() }.getOrNull() ?: return null
    return Address.address(text) ?: Regex("https?://[^\\s<>\"]+", RegexOption.IGNORE_CASE).find(text)?.value?.takeIf(Address::isWeb)
}

@Composable
private fun Symbol(icon: Painter) {
    Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Lines(title: String, detail: String) {
    Column {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            detail, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

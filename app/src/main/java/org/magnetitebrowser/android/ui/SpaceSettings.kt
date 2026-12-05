package org.magnetitebrowser.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.magnetitebrowser.android.R
import org.magnetitebrowser.android.model.Browser
import org.magnetitebrowser.android.model.page
import uniffi.magnetite_mobile_core.Accent
import uniffi.magnetite_mobile_core.Space
import kotlin.math.abs

/**
 * Settings → Spaces → a space (`id`: the space itself changes while this
 * shows): its name, its icon and colour, its pinned tabs (`onPinned`), and
 * deleting it. Each change is made as it is chosen and written into the
 * chain (`Sync`); the name when the keyboard is done with it, or the page
 * goes.
 */
@Composable
fun SpaceSettings(browser: Browser, id: String, onPinned: () -> Unit, onBack: () -> Unit) {
    val spaces = browser.chainSpaces
    val space = spaces.firstOrNull { it.id == id }
    var name by remember(id) { mutableStateOf(space?.title.orEmpty()) }
    var deleting by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    /** The name typed, if it is one and another than the space has. */
    fun rename() {
        val title = name.trim()
        if (space != null && title.isNotEmpty() && title != space.title) browser.change { it.rename(id, title) }
    }
    val leaving by rememberUpdatedState(::rename)
    DisposableEffect(id) { onDispose { leaving() } }

    PageScaffold(space?.title.orEmpty(), onBack = onBack) {
        if (space == null) {
            Empty("This Space Is Gone", "It was deleted on another device.")
            return@PageScaffold
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionCard(footer = "Your other devices show a change when they sync.") {
                Row(
                    Modifier.heightIn(min = 52.dp).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    SpaceIcon(space, 24.dp)
                    FormField(
                        name, { name = it }, "Name", Modifier.weight(1f), tag = "name",
                        onDone = {
                            rename()
                            focus.clearFocus()
                        },
                    )
                }
            }
            SectionCard(footer = "The space's pinned tabs and their folders, to sort.") {
                ListLine(
                    "Pinned Tabs",
                    leading = { Icon(painterResource(R.drawable.ic_pin), null, tint = MaterialTheme.colorScheme.primary) },
                    trailing = {
                        LineValue("${space.pinned.count { it.item.page != null }}")
                        LineChevron()
                    },
                    onClick = onPinned,
                )
            }
            SectionCard(header = "Icon") {
                SpaceIconGrid(space.icon, space.tint ?: MaterialTheme.colorScheme.primary) { icon ->
                    browser.change { it.setIcon(icon, id) }
                }
            }
            SectionCard(header = "Color") {
                SpaceColorGrid(space.accent) { accent -> browser.change { it.setColor(accent, id) } }
            }
            // The chain's last space stays.
            if (spaces.size > 1) {
                SectionCard { ListLine("Delete Space…", danger = true, onClick = { deleting = true }) }
            }
        }
        if (deleting) {
            DeleteSpace(browser, space, onDeleted = onBack) { deleting = false }
        }
    }
}

/** The question before a space is deleted; `onDeleted` once it was. */
@Composable
fun DeleteSpace(browser: Browser, space: Space, onDeleted: () -> Unit = {}, onClose: () -> Unit) {
    Confirm(
        "Delete “${space.title}”?",
        "Its pinned and open tabs go to the archive. Its bookmarks are deleted. This is so on all your devices.",
        "Delete Space",
        onConfirm = {
            browser.delete(space)
            onDeleted()
        },
        onClose = onClose,
    )
}

/** The icons a space can be given here, by the desktop's names for them. */
private val iconChoices = listOf(
    "star", "home", "briefcase", "book", "code", "globe", "heart", "music", "cart", "camera", "flask", "leaf",
    "flame", "chat", "wrench", "compass", "folder", "plane", "gamepad", "shield", "medical", "bolt",
    "diamond", "circle", "square", "triangle",
)

/** A space that only shows `icon` in `tint`, for `SpaceIcon` to draw. */
private fun sample(icon: String?, tint: Color) =
    Browser.HOME.copy(title = "", icon = icon, accent = Accent(tint.red, tint.green, tint.blue))

/** The icons a space can have, to pick one: the desktop's (`SpaceIcon`). `chosen` is marked in `tint`. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpaceIconGrid(chosen: String?, tint: Color, pick: (String) -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (icon in iconChoices) {
            val on = chosen == icon || chosen != null && sameIcon(chosen, icon)
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (on) tint.copy(alpha = 0.18f) else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton) { pick(icon) }
                    .semantics { contentDescription = icon.replaceFirstChar { it.uppercase() } },
                contentAlignment = Alignment.Center,
            ) {
                SpaceIcon(sample(icon, if (on) tint else quiet), 22.dp)
            }
        }
    }
}

/** The colours a space can have, to pick one: those the desktop offers. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpaceColorGrid(chosen: Accent?, pick: (Accent) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((name, accent) in spaceColors) {
            val on = chosen != null && same(chosen, accent)
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .selectable(selected = on, role = Role.RadioButton) { pick(accent) }
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(30.dp).background(accent.color, CircleShape), contentAlignment = Alignment.Center) {
                    if (on) Icon(Icons.Default.Check, null, Modifier.size(18.dp), tint = Color.White)
                }
            }
        }
    }
}

val Accent.color get() = Color(red, green, blue)

private fun same(a: Accent, b: Accent) = abs(a.red - b.red) < 0.01f && abs(a.green - b.green) < 0.01f && abs(a.blue - b.blue) < 0.01f

/** Whether the icon a space has (`chosen`: a name, an alias or an emoji of the desktop's) is drawn as `icon` is. */
private fun sameIcon(chosen: String, icon: String) = glyph(chosen) != null && glyph(chosen) == glyph(icon)

private fun rgb(red: Int, green: Int, blue: Int) = Accent(red / 255f, green / 255f, blue / 255f)

/** The colour a new space gets on the desktop. */
private val violet = Accent(0.55f, 0.5f, 1.0f)

/**
 * The colours the desktop offers for a space: the one a new space gets, and
 * the ten of `PROFILE_COLORS` in magnetite's core.
 */
private val spaceColors = listOf(
    "Violet" to violet, "Blue" to rgb(77, 148, 255), "Orange" to rgb(245, 150, 70), "Green" to rgb(95, 196, 120),
    "Pink" to rgb(235, 110, 170), "Yellow" to rgb(235, 195, 70), "Purple" to rgb(170, 120, 240),
    "Teal" to rgb(45, 190, 170), "Red" to rgb(240, 95, 95), "Lime" to rgb(170, 205, 80), "Gray" to rgb(150, 150, 165),
)

/**
 * A new space, asked for in a sheet: its name, and the icon and colour it
 * starts with (the desktop's star and violet, unless others are picked).
 * `shows`: the new space comes to the front (asked for from the sidebar).
 */
@Composable
fun NewSpaceSheet(browser: Browser, shows: Boolean = false, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("star") }
    var accent by remember { mutableStateOf(violet) }
    val field = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    LaunchedEffect(Unit) { field.requestFocus() }
    val title = name.trim()

    fun add() {
        if (title.isEmpty()) return
        browser.change { sync ->
            sync.newSpace(title, icon, accent)
            // The chain's last one (the phone's private space comes after it).
            if (shows) browser.chainSpaces.lastOrNull()?.let(browser::show)
        }
        onClose()
    }

    FormSheet("New Space", "Add", enabled = title.isNotEmpty(), onAction = ::add, onClose = onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionCard(footer = "It stands after the others. Your other devices show it when they sync.") {
                Row(
                    Modifier.heightIn(min = 52.dp).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    SpaceIcon(sample(icon, accent.color), 24.dp)
                    FormField(name, { name = it }, "Name", Modifier.weight(1f).focusRequester(field), tag = "name", onDone = { focus.clearFocus() })
                }
            }
            SectionCard(header = "Icon") { SpaceIconGrid(icon, accent.color) { icon = it } }
            SectionCard(header = "Color") { SpaceColorGrid(accent) { accent = it } }
        }
    }
}

/**
 * A text field in a line of a card, without a frame of its own: what is
 * typed, or `hint` while it is empty. `web`: an address is typed; `tag`:
 * its test tag.
 */
@Composable
fun FormField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    web: Boolean = false,
    tag: String? = null,
    onDone: () -> Unit = {},
) {
    Box(modifier.heightIn(min = 52.dp), contentAlignment = Alignment.CenterStart) {
        BasicTextField(
            // The tag on the field itself: a UI test types into what it names.
            value, onChange, Modifier.fillMaxWidth().then(if (tag != null) Modifier.testTag(tag) else Modifier), singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.merge(TextStyle(color = MaterialTheme.colorScheme.onSurface)),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = if (web) {
                KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done)
            } else {
                KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done)
            },
            keyboardActions = KeyboardActions(onDone = { onDone() }),
        )
        if (value.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** The mark at the end of a line that leads to a page of its own. */
@Composable
fun LineChevron() {
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
}

/** A title and a line in the middle of a page that has nothing to show. */
@Composable
fun Empty(title: String, text: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

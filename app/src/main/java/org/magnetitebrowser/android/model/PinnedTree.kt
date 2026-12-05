package org.magnetitebrowser.android.model

import uniffi.magnetite_mobile_core.Page
import uniffi.magnetite_mobile_core.Row
import uniffi.magnetite_mobile_core.RowItem

// A pinned tree as the core lists it: its rows depth first, each with how
// deep it stands. What the sidebar and the settings ask of it to move a row.

val RowItem.id: String
    get() = when (this) {
        is RowItem.Folder -> id
        is RowItem.Page -> page.id
    }

val RowItem.page: Page? get() = (this as? RowItem.Page)?.page

/** A folder something can go into: not one that fills itself. */
val RowItem.isPlainFolder get() = this is RowItem.Folder && !smart

/** The folder that holds `id`; none: it is at the top. */
fun List<Row>.parent(id: String): String? {
    val at = indexOfFirst { it.item.id == id }
    if (at < 0 || this[at].depth == 0u) return null
    return subList(0, at).lastOrNull { it.depth < this[at].depth }?.item?.id
}

/** The row of `id` and, for a folder, the rows inside it. */
fun List<Row>.subtree(id: String): List<Row> {
    val at = indexOfFirst { it.item.id == id }
    if (at < 0) return emptyList()
    return listOf(this[at]) + drop(at + 1).takeWhile { it.depth > this[at].depth }
}

/** What `folder` holds itself, in order; none: the top of the tree. */
fun List<Row>.children(folder: String?): List<String> = map { it.item.id }.filter { parent(it) == folder }

/** The folders something can go into, with how deep each stands. */
val List<Row>.folders: List<Pair<RowItem.Folder, Int>>
    get() = mapNotNull { row -> (row.item as? RowItem.Folder)?.takeIf { !it.smart }?.let { it to row.depth.toInt() } }

/**
 * The tree with `item`, and what it holds, moved into `folder` (none: the
 * top), before `before` there; last without one. As the core moves it.
 */
fun List<Row>.moving(item: String, folder: String?, before: String?): List<Row> {
    val taken = subtree(item)
    val top = taken.firstOrNull() ?: return this
    val ids = taken.map { it.item.id }.toSet()
    val rest = filter { it.item.id !in ids }.toMutableList()
    val depth = folder?.let { id -> rest.firstOrNull { it.item.id == id }?.depth }?.plus(1u) ?: 0u
    val moved = taken.map { Row(it.depth - top.depth + depth, it.item) }
    val place = before?.let { id -> rest.indexOfFirst { it.item.id == id } }?.takeIf { it >= 0 }
    val at = place
        ?: folder?.let { id -> rest.indexOfFirst { it.item.id == id }.takeIf { it >= 0 }?.let { it + rest.subtree(id).size } }
        ?: rest.size
    rest.addAll(at, moved)
    return rest
}

/** Where a row goes: into `folder` (none: the top), before `before` there (none: last). */
data class Place(val folder: String?, val before: String?)

/**
 * Where `item` goes when it is dropped on the row of `target`: into a
 * folder, last; else to the place of `target`, which makes room (it moves
 * down, or up if `item` came from above it in the same folder). None: it
 * cannot go there (onto itself, or a folder into itself).
 */
fun List<Row>.place(item: String, target: String): Place? {
    if (item == target || subtree(item).any { it.item.id == target }) return null
    val row = firstOrNull { it.item.id == target } ?: return null
    if (row.item.isPlainFolder) {
        // Onto the folder it is in: out of it, before it. Else into it.
        return if (parent(item) == target) Place(parent(target), target) else Place(target, null)
    }
    val folder = parent(target)
    val beside = children(folder)
    val from = beside.indexOf(item)
    val to = beside.indexOf(target)
    if (from in 0 until to) return Place(folder, beside.getOrNull(to + 1))
    return Place(folder, target)
}

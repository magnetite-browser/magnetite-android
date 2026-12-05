package org.magnetitebrowser.android.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import org.magnetitebrowser.android.R

/**
 * A list to sort: `items` one below the other, each drawn by `row`, which
 * places the `handle` it is given at its end. Dragging a row by its handle
 * carries it at full size, and the rows it passes make room; let go, it
 * stays there and `onMove` hears from which place to which it went (the
 * place it has once it is taken out of the list). Until `items` come back
 * in their new order, the list shows them as they were left.
 *
 * `scroll` is what scrolls the page the list is on: carried to the page's
 * upper or lower edge, a row makes it scroll on.
 */
@Composable
fun <T> ReorderColumn(
    items: List<T>,
    key: (T) -> String,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    scroll: ScrollState? = null,
    row: @Composable (item: T, handle: @Composable () -> Unit) -> Unit,
) {
    /** The order after a drop, until the list itself has it. */
    var left by remember { mutableStateOf<List<T>?>(null) }
    LaunchedEffect(items) { left = null }
    val shown = left ?: items
    /** The row carried, by key, and how far from its place, in pixels. */
    var carried by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    /** Where the finger is, in the window's pixels. */
    var finger by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<String, Int>() }

    val from = shown.indexOfFirst { key(it) == carried }
    // The place the carried row has now: past each row it covers by half.
    var to = from
    if (from >= 0) {
        var rest = offset
        while (rest > 0 && to < shown.lastIndex) {
            val height = heights[key(shown[to + 1])] ?: break
            if (rest <= height / 2f) break
            rest -= height
            to++
        }
        while (rest < 0 && to > 0) {
            val height = heights[key(shown[to - 1])] ?: break
            if (-rest <= height / 2f) break
            rest += height
            to--
        }
    }
    val current = rememberUpdatedState(Triple(shown, from, to))

    fun drop() {
        val (list, start, end) = current.value
        if (start >= 0 && end != start) {
            left = list.toMutableList().apply { add(end, removeAt(start)) }
            onMove(start, end)
        }
        carried = null
        offset = 0f
    }

    // At the page's edges the page scrolls on, and the row stays under the finger.
    val view = LocalView.current
    val edge = with(LocalDensity.current) { 96.dp.toPx() }
    val step = with(LocalDensity.current) { 10.dp.toPx() }
    if (scroll != null) {
        LaunchedEffect(carried) {
            while (carried != null) {
                val move = when {
                    finger > view.height - edge -> step
                    finger in 1f..(edge * 1.6f) -> -step
                    else -> 0f
                }
                if (move != 0f) offset += scroll.scrollBy(move)
                delay(16)
            }
        }
    }

    Column(modifier) {
        val carriedHeight = heights[carried] ?: 0
        shown.forEachIndexed { index, item ->
            val id = key(item)
            key(id) {
                val isCarried = id == carried
                // The rows between where it came from and where it is step aside.
                val aside = when {
                    from < 0 || isCarried -> 0f
                    index in (from + 1)..to -> -carriedHeight.toFloat()
                    index in to until from -> carriedHeight.toFloat()
                    else -> 0f
                }
                val shift by animateFloatAsState(aside, if (carried != null) spring(dampingRatio = 0.82f, stiffness = 500f) else snap(), label = "aside")
                var top by remember { mutableFloatStateOf(0f) }
                Box(
                    Modifier
                        .zIndex(if (isCarried) 1f else 0f)
                        .onSizeChanged { heights[id] = it.height }
                        .graphicsLayer {
                            translationY = if (isCarried) offset else shift
                            shadowElevation = if (isCarried) 12.dp.toPx() else 0f
                        }
                        // Carried over the others, it needs a ground of its own.
                        .then(if (isCarried) Modifier.background(MaterialTheme.colorScheme.surface) else Modifier),
                ) {
                    row(item) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .onGloballyPositioned { top = it.positionInWindow().y }
                                .semantics { contentDescription = "Reorder" }
                                .pointerInput(id) {
                                    detectDragGestures(
                                        onDragStart = {
                                            carried = id
                                            offset = 0f
                                            finger = top + it.y
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            offset += amount.y
                                            finger = top + change.position.y
                                        },
                                        onDragEnd = ::drop,
                                        onDragCancel = ::drop,
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painterResource(R.drawable.ic_drag_handle), null, tint = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        }
    }
}

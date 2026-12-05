package org.magnetitebrowser.android.model

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.util.concurrent.Executors

/**
 * Pictures of the pages open here, for the tabs' cards in the sidebar. One
 * is taken of the page on screen: when it has loaded, when the sidebar comes
 * up over it, and when another tab takes its place. It is kept in the cache
 * until its tab closes, so a tab shows its page again after the next start;
 * a private tab's is held in memory only.
 */
class Snapshots(context: Context) {
    /** Goes up when a picture was taken, so cards look again. */
    var taken by mutableIntStateOf(0)
        private set
    private val loaded = HashMap<String, ImageBitmap?>()
    /** Of private tabs: never written anywhere. */
    private val unkept = HashMap<String, ImageBitmap>()
    private val dir = File(context.cacheDir, "snapshots")
    private val disk = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** The picture of the page of tab `id`, if one was taken. */
    fun image(id: String): ImageBitmap? {
        taken // Read, so the caller draws again when a picture was taken.
        unkept[id]?.let { return it }
        return loaded.getOrPut(id) { BitmapFactory.decodeFile(file(id).path)?.asImageBitmap() }
    }

    /**
     * Take a picture of `view` as it is on screen now, for tab `id`: the
     * top of the page, `SHAPE` times as high as wide. `kept`: also for the
     * next start (not a private tab's).
     */
    fun take(view: WebView, id: String, kept: Boolean) {
        // Only what is on screen and laid out can be drawn.
        if (!view.isAttachedToWindow || view.width <= 0 || view.height <= 0) return
        val scale = WIDTH.toFloat() / view.width
        val height = minOf((WIDTH * SHAPE).toInt(), (view.height * scale).toInt()).coerceAtLeast(1)
        val bitmap = runCatching {
            Bitmap.createBitmap(WIDTH, height, Bitmap.Config.RGB_565).also { picture ->
                val canvas = Canvas(picture)
                canvas.drawColor(android.graphics.Color.WHITE)
                canvas.scale(scale, scale)
                // The view draws what it shows, from where it is scrolled to.
                canvas.translate(-view.scrollX.toFloat(), -view.scrollY.toFloat())
                view.draw(canvas)
            }
        }.getOrNull() ?: return
        val image = bitmap.asImageBitmap()
        if (!kept) {
            unkept[id] = image
            taken++
            return
        }
        loaded[id] = image
        taken++
        disk.execute {
            dir.mkdirs()
            val temp = File(dir, "$id.part")
            val written = runCatching {
                temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 70, it) }
            }.getOrDefault(false)
            if (written) temp.renameTo(file(id)) else temp.delete()
        }
    }

    /** Tab `id` closed: its picture goes. */
    fun forget(id: String) {
        unkept.remove(id)
        loaded.remove(id)
        disk.execute { file(id).delete() }
        main.post { taken++ }
    }

    /** At the start: the pictures of tabs that are no longer open go. */
    fun keepOnly(ids: Set<String>) {
        disk.execute {
            dir.listFiles()?.filter { it.nameWithoutExtension !in ids }?.forEach { it.delete() }
        }
    }

    /** Memory runs short: the pictures read from the cache are read again when a card shows. */
    fun unload() {
        loaded.clear()
    }

    private fun file(id: String) = File(dir, "$id.jpg")

    companion object {
        /** How high a picture is for its width. */
        const val SHAPE = 1.2f
        /** How wide a picture is, in pixels: a card's width on a dense screen. */
        private const val WIDTH = 480
    }
}

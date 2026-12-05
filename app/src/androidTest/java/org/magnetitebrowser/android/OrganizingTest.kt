package org.magnetitebrowser.android

import android.content.Intent
import android.graphics.Point
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Sorting and tidying from the phone: a pinned tile and a card held and
 * moved, their menu, the folders of the pinned tabs and their sheet, and
 * the settings' pages for tabs, pinned tabs and website data. Needs the demo sync server of
 * magnetite-mobile-core and an app without data (`scripts/test.sh` sees to
 * that). It changes the demo chain; start the server again before the next
 * run.
 */
@RunWith(AndroidJUnit4::class)
class OrganizingTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context = instrumentation.targetContext

    /** The demo chain's sync code (32 zero bytes). */
    private val words = List(23) { "abandon" }.joinToString(" ") + " art"
    private val server = "http://localhost:8787"
    private val wide get() = device.displayWidth / context.resources.displayMetrics.density >= 720

    @Before
    fun launch() {
        // The steps are those of the narrow layout: the sidebar is a sheet.
        assumeTrue(!wide)
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        device.wait(Until.hasObject(By.pkg(context.packageName).depth(0)), 10_000)
        // Joined by the test before this one, in the same run.
        if (device.wait(Until.hasObject(By.text("Join a Sync Chain")), 3_000)) {
            tap(By.text("Join a Sync Chain"))
            tap(By.text("Your own server"))
            find(By.res("join.server")).text = server
            find(By.res("join.words")).text = words
            find(By.res("join.go").enabled(true)).click()
        } else if (device.hasObject(By.desc("Tabs"))) {
            // A page is in front: its sidebar.
            tap(By.desc("Tabs"))
        }
        // Not a favorite `JoinAndBrowseTest` removes, when it ran before this one.
        find(By.desc("OpenStreetMap"), 15_000)
    }

    @Test
    fun aTileHeldAndMovedIsSortedAndAFolderTakesIt() {
        // A pinned tile, moved, takes the place of the one it is let go over.
        assertTrue(middle("Magnetite").x < middle("Reading").x)
        carry("Magnetite", "Reading", edge = true, keep = "organizing-1-carried")
        // At the folder's left edge it stays out of it. Carried from before
        // the folder, it is before it still.
        assertTrue(has(By.text("Magnetite")))

        // Let go over a folder, it goes into it: its tile leaves the grid,
        // and the folder counts one more.
        carry("Magnetite", "Reading")
        assertTrue(device.wait(Until.gone(By.text("Magnetite")), 5_000))
        assertTrue("written into the chain", device.wait(Until.gone(By.desc("Waiting to sync")), 10_000))

        // The folder's sheet shows it. Held there, it offers the way out.
        tap(By.text("Reading"))
        find(By.text("Rust"))
        find(By.text("Magnetite")).longClick()
        find(By.text("Move to Top Level"))
        keep("organizing-2-menu")
        tap(By.text("Move to Top Level"))
        assertTrue(device.wait(Until.gone(By.text("Move to Top Level")), 3_000))
        assertTrue(device.wait(Until.gone(By.text("Magnetite").hasAncestor(By.res("sheet"))), 5_000))

        // A folder that is deleted leaves what it held pinned, where it was.
        tap(By.text("Later"))
        find(By.text("MDN Web Docs"))
        tap(By.res("folder.more"))
        tap(By.text("Delete Folder"))
        // The sheet shows the folder above, which holds the page now.
        find(By.text("Rust"))
        find(By.text("MDN Web Docs"))
        keep("organizing-2-folder")
        device.pressBack()
        assertTrue(device.wait(Until.gone(By.text("Rust")), 5_000))
        find(By.text("Magnetite"))
        assertTrue(device.wait(Until.gone(By.desc("Waiting to sync")), 10_000))

        // Held and not moved in the grid: its menu.
        hold("Magnetite")
        find(By.text("Unpin"))
        find(By.text("Move to “Reading”"))
        device.pressBack()
        assertTrue(device.wait(Until.gone(By.text("Unpin")), 3_000))
        // The phone wrote all of it itself.
        assertEquals("nothing left for a desktop", 0, demo("apply"))
    }

    @Test
    fun theSettingsSortPinnedTabsAndTidyTabsAndWebsiteData() {
        // A pinned page that went elsewhere offers the way back.
        tap(By.text("Reading"))
        tap(By.text("Rust"))
        find(By.text("rust-lang.org"), 30_000).click()
        find(By.res("address").focused(true)).text = "$server/demo/ads"
        device.pressEnter()
        find(By.textStartsWith("The ad"), 30_000)
        tap(By.desc("More"))
        keep("organizing-3-back-to")
        tap(By.text("Back to “Rust”"))
        assertTrue(device.wait(Until.gone(By.textStartsWith("The ad")), 30_000))
        // The sidebar over a page shows the open tabs: the pinned page's
        // card has the mark of one, and "Pinned" leads up to the tiles.
        tap(By.desc("Tabs"))
        find(By.text("OPEN HERE"))
        find(By.res("card.pinned"))
        keep("organizing-3-cards")
        // The page was visited: the history lists it.
        tap(By.desc("Library"))
        tap(By.text("History"))
        find(By.text("Search History"))
        find(By.text("localhost"))
        keep("organizing-4-history")
        tap(By.text("Done"))

        // The space's pinned tabs in the settings: a new folder.
        tap(By.desc("Tabs"))
        tap(By.desc("Settings"))
        keep("organizing-5-settings")
        tap(By.text("Name, icon and color of this space"))
        keep("organizing-6-space")
        tap(By.text("Pinned Tabs"))
        tap(By.desc("New Folder"))
        find(By.res("name")).text = "Tools"
        keep("organizing-7-new-folder")
        tap(By.text("Add"))
        find(By.text("Tools"))
        keep("organizing-8-pinned")
        tap(By.desc("Back"))
        tap(By.desc("Back"))

        // When tabs are archived, as the desktop offers it.
        tap(By.text("Tabs"))
        find(By.text("ARCHIVE TABS AFTER"))
        keep("organizing-9-tabs")
        tap(By.desc("Back"))

        // The sites that keep something here.
        device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 20)
        tap(By.text("Data and Privacy"))
        tap(By.text("Website Data"))
        find(By.text("Search Sites"))
        tap(By.desc("Back"))
        tap(By.desc("Back"))
        tap(By.text("Done"))
        // The folder made in the settings is in the sidebar. Over a page it
        // shows the open tabs first: "Pinned" leads up to the tiles.
        tap(By.desc("Tabs"))
        find(By.text("OPEN HERE"))
        if (has(By.text("Pinned"))) tap(By.text("Pinned"))
        find(By.text("Tools"))
    }

    /** The middle of the first text `text` on screen. */
    private fun middle(text: String): Point = find(By.text(text)).visibleCenter

    /**
     * Hold the tile of `text`, move it over the tile of `target` (`edge`:
     * to its left edge), let go; `keep`: a picture on the way.
     */
    private fun carry(text: String, target: String, edge: Boolean = false, keep: String? = null) {
        val from = middle(text)
        val tile = find(By.text(target)).parent.visibleBounds
        val to = if (edge) Point(tile.left + tile.width() / 10, tile.centerY()) else Point(tile.centerX(), tile.centerY())
        if (keep != null) {
            Thread {
                Thread.sleep(1_800)
                device.takeScreenshot(File(File(context.filesDir, "shots").apply { mkdirs() }, "$keep.png"))
            }.start()
        }
        // Held first, then moved slowly: 5 ms a step.
        device.drag(from.x, from.y, to.x, to.y, 500)
        Thread.sleep(1_500)
    }

    /** Hold the tile of `text` without moving. */
    private fun hold(text: String) {
        val at = middle(text)
        device.swipe(at.x, at.y, at.x, at.y, 240)
    }

    private fun has(what: BySelector) = device.hasObject(what)

    private fun find(what: BySelector, timeout: Long = 5_000): UiObject2 {
        val found = device.wait(Until.findObject(what), timeout)
        if (found == null) keep("failure")
        assertNotNull("not on screen: $what", found)
        return found
    }

    /** Tap `what`; once more when it went while it was looked for (one page giving way to the next). */
    private fun tap(what: BySelector) {
        try {
            find(what).click()
        } catch (_: StaleObjectException) {
            find(what).click()
        }
        device.waitForIdle()
    }

    /** The demo server plays a desktop: `apply` makes the changes the phones asked for. Returns how many. */
    private fun demo(action: String): Int {
        val request = URL("$server/demo/$action").openConnection() as HttpURLConnection
        request.requestMethod = "POST"
        val answer = request.inputStream.bufferedReader().readText().trim()
        return checkNotNull(answer.toIntOrNull()) { "the demo server answered “$answer” to $action" }
    }

    /** A picture of the screen, kept in the app's files (`scripts/test.sh` fetches them). */
    private fun keep(name: String) {
        val dir = File(context.filesDir, "shots").apply { mkdirs() }
        device.waitForIdle()
        device.takeScreenshot(File(dir, "$name.png"))
    }
}

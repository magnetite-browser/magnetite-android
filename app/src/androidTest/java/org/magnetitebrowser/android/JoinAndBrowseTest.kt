package org.magnetitebrowser.android

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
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
 * Joins the demo chain and opens a page from it. Needs the demo sync server
 * of magnetite-mobile-core on the machine the emulator runs on
 * (`cargo run --example demo_server`) and an app without data
 * (`scripts/test.sh` sees to that). The phone test changes the chain's
 * sidebar: start the demo server again before the next run.
 */
@RunWith(AndroidJUnit4::class)
class JoinAndBrowseTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context = instrumentation.targetContext

    /** The demo chain's sync code (32 zero bytes). */
    private val words = List(23) { "abandon" }.joinToString(" ") + " art"
    /** The demo server; `scripts/test.sh` makes the device's port lead to this machine's. */
    private val server = "http://localhost:8787"
    /** As wide as the app's layout with the sidebar beside the page needs. */
    private val wide get() = device.displayWidth / context.resources.displayMetrics.density >= 720

    @Before
    fun launch() {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        device.wait(Until.hasObject(By.pkg(context.packageName).depth(0)), 10_000)
    }

    @Test
    fun joinShowsTheChainsSpacesAndOpensAPage() {
        // The steps are those of the narrow layout: the sidebar is a sheet.
        assumeTrue(!wide)
        join()
        // The chain's first space: its favorites in a row, its pinned
        // pages and folders as tiles, the other devices' tabs in a line.
        assertTrue(has(By.text("Magnetite")))
        assertTrue(has(By.text("Reading")))
        assertTrue(has(By.text("On Your Other Devices")))
        keep("1-home-space")

        // A folder's tile opens a sheet with what it holds; a folder
        // inside shows in the same sheet, with the way back above its name.
        tap(By.text("Reading"))
        find(By.text("Rust"))
        keep("1-folder")
        tap(By.text("Later"))
        find(By.text("MDN Web Docs"))
        assertTrue(device.wait(Until.gone(By.text("Rust")), 5_000))
        tap(By.text("Reading"))
        find(By.text("Rust"))
        device.pressBack()
        assertTrue(device.wait(Until.gone(By.text("Rust")), 5_000))

        // The other devices' tabs are listed at a tap.
        tap(By.text("On Your Other Devices"))
        find(By.text("Example Domain"))
        tap(By.text("On Your Other Devices"))

        // The space's name lists the spaces by name, with what each holds.
        tap(By.text("Home"))
        find(By.text("Spaces"))
        find(By.text("New Space"))
        keep("2-spaces")
        tap(By.res("spaces.space-work"))
        find(By.text("magnetite"))
        // Once the pages have stopped moving, the first space's is gone.
        assertTrue(device.wait(Until.gone(By.desc("Wikipedia")), 5_000))
        keep("2-work-space")
        // A space's icon below shows its page too; swiping goes back to the one before.
        tap(By.res("space.space-home"))
        find(By.desc("Wikipedia"))
        tap(By.res("space.space-work"))
        find(By.text("magnetite"))
        device.swipe(device.displayWidth / 5, device.displayHeight / 2, device.displayWidth * 4 / 5, device.displayHeight / 2, 10)
        find(By.desc("Wikipedia"))

        tapShown(By.desc("Example"))
        find(By.textStartsWith("This domain"), 30_000)
        assertTrue(has(By.text("example.org")))
        keep("3-page")

        // Holding a link offers to open it behind the page in front. The
        // page's only link is below what a phone shows at first.
        swipePage(up = true)
        find(By.textContains("Learn more")).longClick()
        find(By.text("Open in Background"))
        keep("3-link-menu")
        tap(By.text("Open in Background"))
        assertTrue(device.wait(Until.gone(By.text("Open in Background")), 5_000))
        // Back at the top, the bar shows its buttons again.
        swipePage(up = false)
        assertTrue(has(By.text("example.org")))

        // The site's sheet, at the address: the text size changes step by
        // step while the sheet stays, and a tap on the size takes it back.
        tap(By.desc("Site Settings"))
        find(By.text("Request Desktop Site"))
        tap(By.desc("Larger Text"))
        find(By.text("110 %"))
        keep("3-site-sheet")
        tap(By.text("110 %"))
        find(By.text("100 %"))
        // Find on Page takes the bar's place and counts the matches.
        tap(By.text("Find on Page"))
        find(By.res("find")).text = "Example"
        find(By.textStartsWith("1 of"))
        tap(By.desc("Done"))

        // New Tab: the start page, typing an address. A word offers the
        // chain's page that matches; picking it opens it and ends the typing.
        tap(By.desc("More"))
        tap(By.text("New Tab"))
        find(By.res("address").focused(true)).text = "rust"
        find(By.text("rust-lang.org · Home"))
        keep("4-suggestions")
        tap(By.text("rust-lang.org · Home"))
        assertTrue(device.wait(Until.gone(By.text("PINNED")), 5_000))
        find(By.text("rust-lang.org"), 30_000)

        // The tabs are open here as cards, in the space they were opened
        // from, the one opened behind too.
        tap(By.desc("Tabs"))
        find(By.text("OPEN HERE"))
        assertTrue(has(By.text("iana.org")))
        keep("5-sidebar-over-page")

        // The chain learns of the tab, a desktop takes it over, and at the
        // next sync it is closed here: the app is back on its start page.
        tap(By.desc("Settings"))
        tap(By.text("Sync"))
        tap(By.text("Sync Now"))
        Thread.sleep(2_000)
        assertTrue("the phone listed its tab", demo("take") >= 1)
        tap(By.text("Sync Now"))
        Thread.sleep(2_000)
        leaveSettings()
        find(By.textStartsWith("No tabs open in this space."))
        keep("6-taken-over")

        // A site whose page was loaded here shows its icon from then on.
        tap(By.desc("Wikipedia"))
        find(By.textContains("wikipedia.org"), 30_000)
        Thread.sleep(6_000)
        tap(By.desc("Tabs"))
        find(By.text("OPEN HERE"))
        keep("7-site-icon")

        // From the phone: pin the page from its menu, and rename a favorite
        // by holding it. Both show at once, and the mark that they wait
        // goes as soon as the phone wrote them into the chain.
        tap(By.desc("Done"))
        tap(By.desc("More"))
        find(By.text("Pin"))
        find(By.text("Close Tab"))
        keep("8-tab-sheet")
        tap(By.text("Pin"))
        tap(By.desc("Tabs"))
        assertTrue(device.wait(Until.gone(By.desc("Waiting to sync")), 10_000))
        find(By.desc("Wikipedia")).longClick()
        find(By.text("Rename…"))
        keep("9-holding")
        tap(By.text("Rename…"))
        find(By.res("name")).text = "Wiki"
        keep("10-renaming")
        // The button, not the dialog's title.
        tap(By.clickable(true).hasDescendant(By.text("Rename")))
        assertTrue(device.wait(Until.gone(By.res("name")), 5_000))
        find(By.desc("Wiki"))
        assertTrue(device.wait(Until.gone(By.desc("Waiting to sync")), 10_000))
        keep("11-written")

        // The phone wrote both itself: no desktop is asked to make them,
        // and they are still there after a sync.
        tap(By.desc("Settings"))
        tap(By.text("Sync"))
        tap(By.text("Sync Now"))
        Thread.sleep(2_000)
        assertEquals("nothing left for a desktop", 0, demo("apply"))
        tap(By.text("Sync Now"))
        Thread.sleep(2_000)
        leaveSettings()
        tap(By.desc("Tabs"))
        find(By.desc("Wiki"))
        assertTrue(device.wait(Until.gone(By.desc("Waiting to sync")), 10_000))
        assertTrue(has(By.text("Wikipedia, the free encyclopedia")))
        keep("12-made")

        // A favorite removed here goes to the chain's archive, and a tap
        // there brings it back as a tab and takes it out of the archive.
        // It comes back in its own space (Home, the first of its profile's),
        // also when another space is in front.
        find(By.desc("Wiki")).longClick()
        tap(By.text("Remove from Favorites"))
        assertTrue(device.wait(Until.gone(By.desc("Wiki")), 5_000))
        assertTrue(device.wait(Until.gone(By.desc("Waiting to sync")), 10_000))
        // The sheet over a page is a window of its own, without test tags.
        tap(By.desc("Work"))
        find(By.desc("GitHub"))
        tapShown(By.desc("Library"))
        tap(By.text("Archive"))
        find(By.text("Search Archive"))
        find(By.text("Wiki"))
        keep("13-archive")
        tap(By.text("Wiki"))
        find(By.textContains("wikipedia.org"), 30_000)
        keep("14-brought-back")
        tap(By.desc("Tabs"))
        find(By.desc("OpenStreetMap"))
        assertTrue(device.wait(Until.gone(By.desc("Waiting to sync")), 10_000))
        tap(By.desc("Library"))
        tap(By.text("Archive"))
        // It was the only one: the archive is empty again.
        find(By.text("No Archived Tabs"))
        assertTrue("still in the archive", !has(By.text("Wiki")))
        keep("15-archive-after")

        // A tab closed here goes to the archive too, for the other devices
        // to bring back.
        tap(By.text("Done"))
        val link = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("$server/demo/ads"))
            .setPackage(context.packageName)
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(link)
        find(By.textStartsWith("The ad"), 30_000)
        tap(By.desc("Tabs"))
        find(By.text("OPEN HERE"))
        // The newest tab is the first of those open here.
        tap(By.desc("Close"))
        tap(By.desc("Library"))
        tap(By.text("Archive"))
        find(By.text("Search Archive"))
        find(By.text("Content blocking"))
        keep("16-closed-here")
    }

    /** On a tablet the sidebar stays beside the page. */
    @Test
    fun onATabletTheSidebarStaysBesideThePage() {
        assumeTrue(wide)
        join()
        keep("tablet-1-no-tab")

        // What a word typed could mean shows below the field.
        find(By.res("address")).click()
        find(By.res("address").focused(true)).text = "rust"
        find(By.text("rust-lang.org · Home"))
        keep("tablet-2-suggestions")

        // Picking a page from the sidebar ends the typing.
        tap(By.desc("Example"))
        find(By.textStartsWith("This domain"), 30_000)
        assertTrue(device.wait(Until.gone(By.text("rust-lang.org · Home")), 5_000))
        // The page is open and the sidebar still there, with its card.
        assertTrue(has(By.desc("Wikipedia")))
        assertTrue(has(By.text("OPEN HERE")))
        Thread.sleep(1_500)
        keep("tablet-3-page")

        // The tab's sheet and the site's, as on a phone.
        tap(By.desc("More"))
        find(By.text("Duplicate Tab"))
        keep("tablet-5-tab-sheet")
        device.pressBack()
        tap(By.desc("Site Settings"))
        find(By.text("Request Desktop Site"))
        keep("tablet-6-site-sheet")
        device.pressBack()
        assertTrue(device.wait(Until.gone(By.text("Request Desktop Site")), 5_000))

        tap(By.desc("Sidebar"))
        assertTrue(device.wait(Until.gone(By.desc("Wikipedia")), 5_000))
        keep("tablet-4-sidebar-hidden")
    }

    private fun join() {
        tap(By.text("Join a Sync Chain"))
        tap(By.text("Your own server"))
        find(By.res("join.server")).text = server
        find(By.res("join.words")).text = words
        // The button takes a moment to see that the words are complete.
        find(By.res("join.go").enabled(true)).click()
        find(By.desc("Wikipedia"), 15_000)
    }

    /** Out of a page of the settings: back to their first page, and "Done" there. */
    private fun leaveSettings() {
        tap(By.desc("Back"))
        tap(By.text("Done"))
    }

    /**
     * Tap the `what` that is on screen: the sidebar's page of the space
     * beside the one in front has one too, off screen.
     */
    private fun tapShown(what: BySelector) {
        find(what)
        // Once the pages have stopped moving.
        device.waitForIdle()
        Thread.sleep(1_000)
        device.findObjects(what).first { it.visibleBounds.centerX() in 1 until device.displayWidth - 1 }.click()
    }

    /** Scroll the page in front with a finger that moves `up` or down over it. */
    private fun swipePage(up: Boolean) {
        val (low, high) = device.displayHeight * 7 / 10 to device.displayHeight * 3 / 10
        val x = device.displayWidth / 2
        device.swipe(x, if (up) low else high, x, if (up) high else low, 10)
        // The page rolls on for a moment, and the bar changes with it.
        Thread.sleep(1_500)
    }

    private fun has(what: BySelector) = device.hasObject(what)

    private fun find(what: BySelector, timeout: Long = 5_000): UiObject2 {
        val found = device.wait(Until.findObject(what), timeout)
        if (found == null) keep("failure")
        assertNotNull("not on screen: $what", found)
        return found
    }

    private fun tap(what: BySelector) = find(what).click()

    /**
     * The demo server plays a desktop: `take` takes over every listed tab,
     * `apply` makes the changes the phones asked for. Returns how many; an
     * answer that is no number fails the test.
     */
    private fun demo(action: String): Int {
        val request = URL("$server/demo/$action").openConnection() as HttpURLConnection
        request.requestMethod = "POST"
        // A demo server that stopped answering fails the test instead of holding up the run.
        request.connectTimeout = 10_000
        request.readTimeout = 30_000
        val answer = request.inputStream.bufferedReader().readText().trim()
        // More than this phone's when the server still holds an earlier run's phone.
        return checkNotNull(answer.toIntOrNull()) { "the demo server answered “$answer” to $action" }
    }

    /** A picture of the screen, kept in the app's files (`scripts/test.sh` fetches them). */
    private fun keep(name: String) {
        val dir = File(context.filesDir, "shots").apply { mkdirs() }
        device.waitForIdle()
        device.takeScreenshot(File(dir, "$name.png"))
    }
}

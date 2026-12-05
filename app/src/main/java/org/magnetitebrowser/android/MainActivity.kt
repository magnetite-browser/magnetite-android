package org.magnetitebrowser.android

import android.content.ComponentCallbacks2
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.webkit.WebChromeClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import org.magnetitebrowser.android.model.Address
import org.magnetitebrowser.android.model.Browser
import org.magnetitebrowser.android.ui.Library
import org.magnetitebrowser.android.ui.MagnetiteTheme
import org.magnetitebrowser.android.ui.RootView
import org.magnetitebrowser.android.ui.tint
import org.magnetitebrowser.android.web.WebPage

class MainActivity : ComponentActivity(), WebPage.Host {
    private lateinit var browser: Browser
    /** A place of the library a key asked for, until it shows. */
    private var libraryAsked by mutableStateOf<Library?>(null)
    /** Gets the files of the picker that is open, if one is. */
    private var filesChosen: ((Array<Uri>?) -> Unit)? = null
    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        filesChosen?.invoke(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
        filesChosen = null
    }
    /** Gets the permissions of the system's question that is open, if one is. */
    private var permissionsGranted: ((Set<String>) -> Unit)? = null
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permissionsGranted?.invoke(result.filterValues { it }.keys)
        permissionsGranted = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        browser = Browser(this, this, lifecycleScope)
        if (savedInstanceState == null) openLink(intent)
        setContent {
            MagnetiteTheme(browser.space.tint) { RootView(browser, libraryAsked) { libraryAsked = null } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openLink(intent)
    }

    /** A link another app handed over opens as a new tab. */
    private fun openLink(intent: Intent) {
        val url = intent.takeIf { it.action == Intent.ACTION_VIEW }?.dataString ?: return
        if (Address.isWeb(url)) browser.openLink(url)
    }

    override fun onStart() {
        super.onStart()
        browser.archiveUnused()
        browser.syncIfDue()
        browser.blocker.refreshIfDue()
    }

    override fun onPause() {
        super.onPause()
        // Before the app leaves the screen: the page as it was left.
        browser.snapshot()
    }

    override fun onStop() {
        super.onStop()
        browser.shareTabsSoon()
        browser.history.save()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // The app is out of sight and the system wants memory back.
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) browser.unloadHidden()
    }

    override fun chooseFiles(picker: Intent, done: (Array<Uri>?) -> Unit) {
        // A page that asks again while a picker is open gets no files for the first.
        filesChosen?.invoke(null)
        filesChosen = done
        this.picker.launch(picker)
    }

    override fun askPermissions(permissions: List<String>, done: (Set<String>) -> Unit) {
        // A page that asks again while the system asks gets nothing for the first.
        permissionsGranted?.invoke(emptySet())
        permissionsGranted = done
        this.permissions.launch(permissions.toTypedArray())
    }

    /** Keys of a hardware keyboard, as on the desktop. */
    override fun onKeyShortcut(keyCode: Int, event: KeyEvent): Boolean {
        if (!event.isCtrlPressed) return super.onKeyShortcut(keyCode, event)
        val tab = browser.frontTab
        val page = tab?.let(browser::page)
        when (keyCode) {
            KeyEvent.KEYCODE_L -> if (event.isAltPressed) libraryAsked = Library.Downloads else browser.askAddress()
            KeyEvent.KEYCODE_T -> browser.newTab()
            KeyEvent.KEYCODE_N -> if (event.isShiftPressed) browser.newTab(Browser.PRIVATE_SPACE) else return super.onKeyShortcut(keyCode, event)
            KeyEvent.KEYCODE_Y -> libraryAsked = Library.History
            KeyEvent.KEYCODE_W -> tab?.let(browser::close)
            KeyEvent.KEYCODE_R -> page?.reload()
            KeyEvent.KEYCODE_F -> page?.startFinding()
            KeyEvent.KEYCODE_LEFT_BRACKET -> page?.view?.goBack()
            KeyEvent.KEYCODE_RIGHT_BRACKET -> page?.view?.goForward()
            // Through the space's tabs as the sidebar lists them, and
            // straight to one of the first eight; 9 is the last.
            KeyEvent.KEYCODE_TAB -> step(if (event.isShiftPressed) -1 else 1)
            in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> {
                val row = browser.tabs(browser.space)
                (if (keyCode == KeyEvent.KEYCODE_9) row.lastOrNull() else row.getOrNull(keyCode - KeyEvent.KEYCODE_1))?.let(browser::show)
            }
            else -> return super.onKeyShortcut(keyCode, event)
        }
        return true
    }

    /** The tab `by` rows below the one in front (above: negative), around the ends; the first one with none in front. */
    private fun step(by: Int) {
        val row = browser.tabs(browser.space)
        if (row.isEmpty()) return
        val at = row.indexOfFirst { it.id == browser.front }.takeIf { it >= 0 }?.let { (it + by + row.size) % row.size } ?: 0
        browser.show(row[at])
    }
}

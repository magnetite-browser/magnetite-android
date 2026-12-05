# Magnetite for Android

The phone and tablet app of [Magnetite](https://github.com/magnetite-browser/magnetite).
It browses with the system's web engine (Android System WebView) and shows
the spaces, favorites and pinned tabs of a sync chain, and its archive of
closed tabs. Its changes to the sidebar (pin, favorite, bookmark, new space,
rename, sort, remove) and to the archive (bring a tab back, remove one for
good) it writes into the chain itself; what it removes from the sidebar goes
to the archive. A tab that was not on screen for the time set in Settings
goes to the archive too, as on the desktop. Until a change is written it
shows marked as waiting. The app also lists the tabs open on it among the
chain's devices, where another device can take them over ("Send to Desktop"
asks for that). It is meant to do what
[the iOS app](https://github.com/magnetite-browser/magnetite-ios) does, the
same way.

## Build

Needs JDK 17, the Android SDK (platform 37) with an NDK, Rust (with the
targets in the core's `rust-toolchain.toml`) and `cargo-ndk`. The shared Rust
core is its own repository,
[magnetite-mobile-core](https://github.com/magnetite-browser/magnetite-mobile-core),
expected beside this one as `../magnetite-mobile-core`.

```sh
export ANDROID_HOME=…                        # the SDK
export ANDROID_NDK_HOME=$ANDROID_HOME/ndk/…  # the NDK in it
echo "sdk.dir=$ANDROID_HOME" > local.properties
scripts/core.sh              # builds the core into core/ (again after the core changed)
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
```

## Test

The UI tests join a demo chain. `JoinAndBrowseTest` opens a page from it;
one of its tests runs on a phone, the other on a tablet (a screen at least
720 dp wide). `OrganizingTest` (a phone) holds and moves tiles of the
sidebar, opens a folder's sheet and goes through the settings. `OpenLinkTest` hands the app web
links, as other apps do. Start the demo server and an emulator or device,
then:

```sh
(cd ../magnetite-mobile-core && cargo run --example demo_server) &
scripts/test.sh              # each class with an app without data
```

`scripts/test.sh build/shots OrganizingTest` runs one class. With the demo
server on another port (`DEMO_PORT=8790 cargo run --example demo_server`),
run `DEMO_PORT=8790 scripts/test.sh`: the device's port 8787 then leads to
it. `JoinAndBrowseTest` and `OrganizingTest` change the demo chain's
sidebar, so start the demo server again before the next run. The tests
open pages of the web (example.org, rust-lang.org, Wikipedia), so they
need the internet.

The pictures the tests take land in `build/shots`. To try the app by hand,
run `adb reverse tcp:8787 tcp:8787` and join `http://localhost:8787` ("Your
own server") with the words the demo server prints.
`curl -X POST localhost:8787/demo/take` plays a desktop that takes over the
tabs the device lists, `…/demo/apply` one that makes the changes to the
sidebar the device asked for (pin, favorite, new space, rename, remove).

## Layout

- `model/`: the tabs of this device (`Browser`, with a private space of the
  phone's own whose tabs leave nothing behind), the sync chain (`Sync`), the
  sync code encrypted with a key of the device's key store (`SecretStore`),
  the pages visited here (`BrowsingHistory`, kept by the core, never synced,
  nothing from private spaces), content blocking (`ContentBlocker`: the
  desktop's filter lists; the web view has no rules to give them to, so
  each page asks the core's engine about every request it makes),
  downloads (`Downloads`: the system's download manager fetches them into
  the device's Downloads folder), what the address field's text means
  (`Address`) and offers while typing (`Suggestions`), the text size chosen
  for a site (`SiteZoom`), links without tracking parameters (`Links`), a
  pinned tree's rows moved (`PinnedTree`), site icons (`Favicons`: kept
  when a page of the site was loaded here; a row never contacts a site),
  pictures of the open pages for their tabs' cards (`Snapshots`: taken
  while a page is on screen, kept in the cache until its tab closes, a
  private tab's in memory only).
- `web/`: one tab's web view and its state.
- `ui/`: the page with its bars (`Bars.kt`: the way to the site's sheet at
  the address and to the tab's sheet, a swipe along the bar to the tab
  beside the one in front), the sheets from below (`Sheets.kt`: what can be
  done with the tab, how the site is shown, the spaces by name, what a
  pinned folder holds), the sidebar (a page per space, swiped through as on
  the desktop; `SpaceIcon` draws the desktop's space icons), the library (bookmarks of all spaces,
  history, archive, downloads), joining (by typing the 24 words or by
  scanning the QR code a computer shows beside them), and the settings: a
  list of sections to search, each a page, in the groups and by the names
  the desktop has them under, with a page per space and its pinned tabs,
  the favorites of all profiles in their one order, the bookmarks by space,
  and the sites that keep something here. A space's page of the sidebar has
  its favorites in a row that stays, its pinned pages and folders as tiles
  (a folder opens a sheet with what it holds), the other devices' tabs in a
  line, and last the tabs open here as cards with a picture of their page,
  under a heading that stays in view; from the bar's Tabs button it opens
  at the cards. A pinned tile or a card that is held lifts and shows its
  menu; moved, it is carried and the others make room, and a folder takes a
  tile let go over it (`SidebarDrag.kt`). On a wide screen (tablet) the
  sidebar is a column beside the page; on a narrow one it is the start page
  and a sheet, and the bar floats over the page's bottom.
- `core/`: generated, not in the repository.

Each profile of the chain is a profile of the web engine, so spaces keep
their cookies and logins apart as on the desktop. That needs a web engine
with profiles (`WebViewFeature.MULTI_PROFILE`); on an older one all spaces share one, and a private space is not
private.

## Default browser

The app opens the web links other apps hand it (the `http` and `https`
filter in `AndroidManifest.xml`), so Android offers it as the default
browser. Settings → Default Browser asks the system to make it one (on
Android 9 and older it leads to the system's default apps). A link opens as
a new tab of the space in front, at launch or while the app runs; other
links are left alone.

## Licence

[EUPL-1.2](LICENSE), as Magnetite itself. The icons in
`app/src/main/res/drawable` are from Google's
[Material Icons](https://github.com/google/material-design-icons), the space
icons (`ic_space_*`) and the new-tab icons from its Material Symbols
(both Apache-2.0); `ic_space_mask` is the app's own.
QR codes are read with [ZXing](https://github.com/zxing/zxing) (Apache-2.0).

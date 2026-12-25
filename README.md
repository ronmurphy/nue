# nue

A personal Android home screen: widgets at the top, apps and groups low by the thumb, and an A-Z strip for everything else.

![nue](docs/nue-0.1.png)

nue is built on [Victoria Launcher](https://github.com/adelmonte/victoria-launcher) 0.99.11 (commit 02d5459) and, like it, is
[GPL-3.0-or-later](LICENSE). Its own README is kept in [docs/README-victoria.md](docs/README-victoria.md).

## What nue adds

- One or two columns of apps, resting at the bottom of the screen.
- Edit layout, in cells: draw a line across the home screen and it divides, pinch two areas and they join, drag a wall to resize, hold a thing to carry it to another cell, tap a cell for its alignment, sliders and look. A widget that can't get smaller says so. The A-Z strip is placed there too (`dev/nue/cells`). Settings › Layout, show and hide › Cells switches back to the older layout with three shelves (`dev/nue/arrange`).
- The music player knows audiobooks: in Audible and any app you add, its buttons go 30 seconds back and forward (hold for a chapter), over a time line you can drag. Buttons and line follow the icon theme and the panel behind them. While nothing plays it can stay, and go on with what your chosen apps played last without opening them.
- Groups (folders) open in a panel of glass beside them, on a tap or a press. A group can hold widgets, the music player and other groups, or be only widgets, each the full width or half of it. A group can also stand on its own, apart from the apps (⋮ › More › Place on its own). ⋮ in the panel changes the group, and New group is in the wallpaper's long-press menu.
- A widget spot below the apps as well as the one at the top.
- Settings › Layout, show and hide › Widgets › Clock: nue's own clock, Lines (time, date, battery, next events) or Tall (large and bold, for easy reading). Drag it anywhere in Edit layout (`dev/nue/clock`).
- Edit layout › tap a part › Look: Solid, Soft, Aero or Liquid behind the clock, widgets, Now playing or the apps, with opacity, blur, corners and color. The glass uses a copy of your wallpaper: allow nue "All files access" and it follows the wallpaper by itself, or pick the picture (`dev/nue/glass`).
- Pinned apps: a ★ in the bottom corner, right or left. Press, slide to an app and let go, or tap to leave them out. They come out as a fan on a circle of glass, a grid, a dock that swells, a column or a row. Groups do the same when pressed, as a grid with names unless you choose another (`dev/nue/slide`). The star can hold your recent apps instead, or both: the last four near the thumb and the pinned ones further out. Recent apps need Android's Usage access.
- Recent apps as a block in any cell of the home screen: a grid as large as the cell, with or without names. Hold an app to pin it to its place, hold it again to let it move (`dev/nue/recents`).
- The clock, the recent apps and Now Playing come off the home screen with the bin in Edit layout, and go back on from the bar at the bottom.
- Swipe an app for its pop-up: its notifications with quick reply, its shortcuts, and apps you tuck in there (`dev/nue/popup`).
- Settings › Layout, show and hide: a switch for each widget, the search bar, names, icons and the A-Z strip.
- Settings › Appearance › Letter style: four ways to keep the alphabet and names readable on the wallpaper.
- Settings › Appearance › Icon style: eight redrawn icon looks with 20 color sets and 12 effects, from TabDesk (`dev/nue/icons`).
- Settings › Appearance › Font: over 1,200 Google Fonts, fetched through Google Play services (`dev/nue/fonts`).
- Settings › Backup › Import settings also takes a list of groups, favorites and hidden apps, and adds them without changing what is there. The format is in `dev/nue/setup/AddSetup.kt`.

## Build

JDK 17 and an Android SDK with platform 35:

    ./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk
    ./gradlew testDebugUnitTest

Without a `keystore.properties`, the release is signed with this computer's debug key.

## Notes for changing it

- The code keeps Victoria's package name (`dev.victorialauncher`), so its fixes are easier to bring over. The app installs as `dev.nue`.
- `HomeRoute` and the settings destination are as large as one method can be. Pass new values around them (`NueHome`, `LayoutSettings`), not through them.
- Keep Kotlin at 2.0.20 until those are split: 2.2.20 refuses the settings destination. The Android Gradle plugin must stay newer than 8.5.2, whose debug builds crash on start.

Icon symbols are Google's Material Symbols, Apache License 2.0 (`assets/symbols.ttf`, names in `assets/symbols.txt`). nue needs Android 12 or later.

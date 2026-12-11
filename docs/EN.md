# DP Launcher — English overview

Local-first Android HOME replacement, Android 8.0+ (API 26), Kotlin, GPL-3.0-only, Russian/English. No account required.

- Single desktop, one level of folders, New/Unused containers, drag gestures, shortcuts and dock.
- Command search for apps, contacts and links (not folders); select Google, Yandex, Bing, DuckDuckGo or Brave Search under search settings. Queries open in the external browser, not an embedded results view.
- Native widgets, icon packs, themes and optional accessibility-based navigation.
- DPW 1, Matrix, GIF and muted video, layered HOME wallpaper, separate local media library.
- Manual/automatic backups, encryption, inventory and verified GitHub updates.

Swipe right on HOME for settings, down from a blank desktop area to search; long-press a blank cell for its menu. Install the signed APK from [Releases](https://github.com/dpsmpx/DP_Launcher/releases) over the existing installation; do not clear data. Keep another launcher available. Version 0.1.5 (code 125) is prepared as the stable successor to 0.1.4; publication depends on exact-build CI, signing and production upgrade gates. The owner previously reported faster folders and smooth video+script in dev.58 but an unsuccessful built-in update. Physical acceptance remains incomplete; this is not a 1.0 release.

[User guide](USER_GUIDE.md) · [Updates](UPDATES.md) · [Wallpapers](WALLPAPERS.md) · [Privacy](DATA_AND_PRIVACY.md) · [Development](DEVELOPMENT.md) · [Roadmap](../ROADMAP.md) · [Changelog](CHANGELOG.md).

Since dev.97, folders can only exist on the desktop. Legacy nested folders are promoted to free desktop slots; existing archived items remain archived, with former archived folder names retained as empty desktop folders. Folder compact view and quick access show direct contents only.

With reinstall-position restoration enabled, archived apps stay in Unused even when their former slot is occupied. Free coordinates are chosen independently for each orientation; disabling restoration preserves normal new-app placement.

// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

/** Stable presentation order. HOME handles all action authorization and I/O. */
internal enum class BackupMenuAction(val label:Int){
    EXPORT(R.string.backup_export),
    IMPORT(R.string.backup_import),
    INVENTORY_EXPORT(R.string.inventory_export),
    INVENTORY_IMPORT(R.string.inventory_import),
    RECOVER(R.string.backup_recover),
    ENCRYPT_EXPORT(R.string.backup_encrypt_export),
    SHARE(R.string.backup_share),
    AUTO(R.string.backup_auto),
    LOCAL(R.string.backup_local),
    EXTERNAL(R.string.backup_external_copies),
    MEDIA_EXPORT(R.string.wallpaper_archive_export),
    MEDIA_IMPORT(R.string.wallpaper_archive_import),
    LIBRARY_EXPORT(R.string.wallpaper_library_export),
    LIBRARY_IMPORT(R.string.wallpaper_library_import)
}

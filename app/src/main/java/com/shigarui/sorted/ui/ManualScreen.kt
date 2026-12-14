package com.shigarui.sorted.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import java.security.MessageDigest
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shigarui.sorted.BuildConfig

data class ManualEntry(
    val heading: String,
    val body: String,
    val copyLabel: String? = null,
    val copyValue: String? = null,
)

data class ManualSection(
    val id: String,
    val title: String,
    val summary: String,
    val icon: ImageVector,
    val tint: Color,
    val entries: List<ManualEntry>,
)

object ManualContent {
    const val APP_PACKAGE = "com.shigarui.sorted"
    const val COPY_RUNTIME_SHA1 = "__RUNTIME_SIGNING_SHA1__"
    const val ONEDRIVE_REDIRECT = "com.shigarui.sorted://oauth/onedrive"

    /** Reads this installed build's signing certificate SHA-1 at runtime (works for any debug or release keystore). */
    fun signingSha1(ctx: Context): String? = runCatching {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val sig = info.signingInfo?.apkContentsSigners?.firstOrNull() ?: return@runCatching null
        MessageDigest.getInstance("SHA-1").digest(sig.toByteArray())
            .joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
    }.getOrNull()

    val sections: List<ManualSection> = listOf(
        ManualSection(
            id = "files",
            title = "1. Dual-Pane Files & Niagara Scroller",
            summary = "Browsing, multi-select, clipboard, APK installs, and the two-zone alphabet sidebar",
            icon = Icons.Filled.FolderOpen,
            tint = Pal.Gold,
            entries = listOf(
                ManualEntry(
                    "Dual-Pane Layout (Z Fold Adaptive)",
                    "Unfolded (>=720dp), Sorted shows Pane 1 and Pane 2 side-by-side so you can copy, move, or build auto-sort rules directly between folders. Folded (<720dp), swipe or tap the Pane 1 / Pane 2 pill at the top—or enable stacked dual-pane mode from the toolbar.",
                ),
                ManualEntry(
                    "Two-Zone Niagara Alphabet Sidebar",
                    "Drag along the right edge to jump instantly with haptic feedback and a floating letter bubble. When 'Folders first' is on and a folder contains both subfolders and standalone files, Gold letters on top jump through Folders (DIR), followed by a divider and Silver letters below for standalone Files (FILE). Open the Sort menu → toggle 'Folders first' off if you prefer folders and files mixed A–Z.",
                ),
                ManualEntry(
                    "Multi-Select, Clipboard & Actions",
                    "Tap any file/folder icon to start multi-select. Tap the Select All button in the selection bar (or Sort menu → 'Select all in this pane') to pick everything in the folder; tap it again to clear. Use Cut or Copy, navigate anywhere (Local, Android/data, SAF, NAS, or Cloud), and tap Paste Here. Long-press any item for Rename, Zip/Unzip, Properties, Share, Install APK, or Create Auto-Sort Rule.",
                ),
                ManualEntry(
                    "Sort Per Folder",
                    "The sort menu sorts the folder you're in, and that folder keeps it: Downloads by Newest, Music by Name, a backups folder by Largest. Folders you never changed use the default. In a folder with its own sort, the menu also offers 'Use the default here' and 'Make … the default'. Settings → Browsing shows how many folders have their own sort and can reset them all.",
                ),
                ManualEntry(
                    "Start Folders",
                    "Choose what each pane opens to when Sorted starts after being closed (swiped away, Back out of the app, or after a restart): open the folder, then sort menu → 'Open here on start (Pane 1)'. Tap it again to go back to 'where you left off'. Settings → Browsing lists both panes' start folders and can set or clear them. A start folder on a USB drive that isn't plugged in is skipped.",
                ),
                ManualEntry(
                    "USB Drives & SD Cards",
                    "Plug in a USB stick or drive (OTG) or an SD card and it appears in the drawer and in each pane's storage menu (tap the storage pill) with Android's name for it. The pill shows how much room is left on the drive you're in (it turns red under 5% or 512 MB); the storage menu shows free and total space for each drive. Browse, copy, move, zip, extract and make rules on it like phone storage; Up stops at the top of the drive. Game tools, Sort-games rules, Delete rules and Extract rules all work on a drive too (handhelds usually keep their ROMs on the SD card): in Game tools → Sort into console folders, tap the '<drive>: ROMs' shortcut to file games into <drive>/ROMs/<console>. Instant rules on a drive start watching as soon as it is plugged in. A rule whose folder or destination is on a drive that isn't plugged in waits quietly (no failure entries) and carries on when the drive is back. Pull the drive out and any pane showing it goes back to phone storage. Deleting on a drive moves items into a hidden .SortedTrash on that same drive for 30 days (Settings → 'Trash on SD cards and USB drives', on by default; it uses space on the drive, and Open trash lists it only while the drive is plugged in; turn it off and deletes on a drive are permanent). When a drive is low on space, Sorted warns before moving items into its trash (and lets you delete them for good instead) and flags low-space drives inside Open trash. Copying onto a drive removes a half-written file if it fails; a file of 4 GB or more can't go on a FAT32 drive (format it exFAT). If Android won't let Sorted read a drive directly, add it with Settings → 'Add SAF Folder Bookmark' and open it from the drawer.",
                ),
                ManualEntry(
                    "In-App APK / APKS / XAPK Installer & Folder Sizes",
                    "Tap any .apk, .apks, or .xapk file (on phone storage, Android/data, or NAS) to install directly—enable 'Install Apps' once in Settings. Recursive folder sizes are cached automatically; use Sort menu → 'Re-index folder sizes' to force a fresh scan.",
                ),
            ),
        ),
        ManualSection(
            id = "rules",
            title = "2. Auto-Sort Rules (If That, Then This)",
            summary = "1-tap quick rules from any file, per-folder switches, instant watch, and schedules",
            icon = Icons.Filled.AutoFixHigh,
            tint = Pal.RustLight,
            entries = listOf(
                ManualEntry(
                    "Quick Rule Creation",
                    "Open your destination folder in the other pane, then long-press any file and tap 'Create Auto-Sort Rule from this file'. Sorted pre-fills the file extension, source folder, and destination pane.",
                ),
                ManualEntry(
                    "Describe It In Plain Words",
                    "At the top of the rule editor, type what you want and tap Apply, e.g. 'delete all files but leave folders and subfolders', 'move pdfs older than 30 days to Documents', 'extract zips and delete the archive', 'move videos bigger than 500 MB to Movies' or 'delete files matching regex ^IMG_\\d+\\.jpg$'. Sorted fills in the fields it understood and lists them; check them and Save. It understands delete / move / copy / extract / sort games, file types (pdfs, .mkv, photos, videos, music, documents, archives, apks), 'all files', 'subfolders', 'older than N hours/days/weeks/months', 'bigger/smaller than N MB', 'to <folder>' / 'from <folder>' (a full path or Download, Documents, Pictures, DCIM, Movies, Music), 'named …', 'matching regex …', and instantly / daily / manually. It runs on the phone; nothing is sent anywhere.",
                ),
                ManualEntry(
                    "Matching, Priority & Conflicts",
                    "Match files by extensions, categories (Images, Video, Audio, Docs, Archives, APKs), name glob (e.g. invoice_*.pdf), regex, or min/max size. Reorder rules in the Rules tab—the first matching rule wins. Choose Move or Copy and Rename (1), Skip, or Overwrite on conflicts. Use Dry-Run to preview before moving anything.",
                ),
                ManualEntry(
                    "Delete Rules (Clean-Up)",
                    "Pick the Delete action to remove matching files. On phone storage they go to Sorted's trash for 30 days (if Use trash is on); elsewhere they're deleted for good. Examples: Extensions 'zip' + Delete = all zip files; any match + 'older than 30 Days' + Delete = files older than 30 days. Delete rules only ever remove files, never folders. Age uses the last-modified time, so age rules act on Scheduled or Manual runs. Always try Dry Run first.",
                ),
                ManualEntry(
                    "Delete All Files, Keep The Folders",
                    "Extensions '*' + Include subfolders + Delete empties every file in the folder and all its subfolders (every level, on phone storage, USB drives, NAS, connections and picked folders) and leaves the whole folder tree in place. Sorted's own trash folder is never touched. To protect you, a Delete rule with subfolders can't start at the top of a drive (phone storage, a USB drive / SD card, the NAS or a connection): pick a folder inside it. Instant rules only see files landing in the top folder; the schedule or Run Now covers the subfolders.",
                ),
                ManualEntry(
                    "Regex & Name Patterns",
                    "Regex tests the file name, ignoring case, and can match anywhere in it unless you use ^ (start) and $ (end): ^IMG_\\d+\\.jpg$, ^(IMG|VID)_, \\d{4}-\\d{2}-\\d{2}. Put a / in it to test the path inside the rule's folder instead: ^Camera/.*\\.jpg$ (handy with Include subfolders). To leave files out, use a negative lookahead: ^(?!.*keep).*\\.pdf$ is every pdf without 'keep' in its name. The editor marks a broken regex in red (it can't be saved), has example chips, and a 'Try a file name' box that says Matches / Doesn't match. Name Pattern works the same way with * and ? (Camera/IMG_*). Regexes with | survive Markdown sync.",
                ),
                ManualEntry(
                    "Auto-Extract Rules",
                    "Pick the Extract action to unpack matching archives (zip, rar, 7z, tar, tar.gz…) into the destination, each in its own folder (game.7z → game/). Turn on 'Delete archive after extraction' to remove the archive (and its .part2.rar, .part3.rar… volumes) once it extracted without errors. Archives whose folder already exists are skipped, unless you choose Overwrite. Works on phone storage only (Local source and destination). Large archives extract in the background; check Activity for the result.",
                ),
                ManualEntry(
                    "Per-Folder ON/OFF Toggles",
                    "Every folder header has an Auto-Sort switch (also managed under Rules → Folder Toggles). Turn a folder OFF to pause all rules scoped to that folder without deleting them.",
                ),
                ManualEntry(
                    "Instant Watch, Schedules & Failure Queue",
                    "Instant FileObserver sorts files seconds after a download completes (waiting out partial .crdownload/.tmp files). Scheduled WorkManager runs every 15m–24h (optional Wi-Fi only) to catch anything missed, retry queued failures, and prune the 14-day Audit Log in Activity.",
                ),
            ),
        ),
        ManualSection(
            id = "deep_access",
            title = "3. Android/data & obb Overrides (No Shizuku)",
            summary = "Built-in Wireless ADB helper, post-reboot Wi-Fi auto-reconnect, and permanent SAF grants",
            icon = Icons.Filled.Security,
            tint = Pal.Mint,
            entries = listOf(
                ManualEntry(
                    "Why Android/data Needs an Override",
                    "On Android 11–17, Google blocks third-party apps from reading other apps' /Android/data and /Android/obb folders even with All Files Access. (/Android itself, /Android/media, and Sorted's own /Android/data/com.shigarui.sorted work natively without any override.)",
                ),
                ManualEntry(
                    "Option 1: Built-In Wireless ADB Helper (One-Time Setup)",
                    "Go to Settings → Android/data & obb Overrides → tap 'Pair Once'. Open Developer Options in split-screen → enable Wireless Debugging → tap 'Pair device with pairing code'. The pairing port auto-fills via mDNS; enter the 6-digit code and tap 'Pair & Start'. Sorted pairs permanently, spawns its own UID 2000 helper (no Shizuku app required), and automatically self-grants WRITE_SECURE_SETTINGS so it can silently reconnect on Wi-Fi after future phone reboots.",
                ),
                ManualEntry(
                    "Option 2: Permanent Per-Folder SAF Overrides",
                    "Under Settings → Android/data & obb Overrides → 'Grant Folder via SAF' (or from the blocked-folder screen), grant specific folders or apps that expose a DocumentsProvider (e.g. Termux, Obsidian). Persisted SAF overrides are checked first and survive reboots with zero ADB or Shizuku.",
                ),
                ManualEntry(
                    "Option 3: Shizuku Fallback",
                    "If you already run Shizuku, Sorted still supports it automatically as a fallback whenever the built-in helper isn't active.",
                ),
            ),
        ),
        ManualSection(
            id = "cloud_connections",
            title = "4. Cloud Drives & Remote Servers",
            summary = "Google Drive, Dropbox, OneDrive, SFTP, FTP/FTPS, and Custom WebDAV setup",
            icon = Icons.Filled.Dns,
            tint = Pal.BlueLight,
            entries = listOf(
                ManualEntry(
                    "Google Drive Setup (No Client ID Needed in Sorted)",
                    "1. Open console.cloud.google.com → create/select a project.\n2. APIs & Services → Library → enable 'Google Drive API'.\n3. Google Auth Platform (OAuth consent screen) → External → add scope 'https://www.googleapis.com/auth/drive'.\n4. Audience → add your Google account under Test users (or click Publish app so login doesn't expire every 7 days).\n5. Clients → Create client → type Android → enter package name ($APP_PACKAGE) and this build's SHA-1 (tap Copy Signing SHA-1 below).\n6. In Sorted: Settings → Connections → Add connection → Google Drive → Sign in with Google (make sure the Drive permission checkbox is ticked!).",
                    copyLabel = "Copy Signing SHA-1",
                    copyValue = COPY_RUNTIME_SHA1,
                ),
                ManualEntry(
                    "Dropbox Setup",
                    "Go to dropbox.com/developers/apps → Create app → Scoped access → Full Dropbox → enable files.metadata.read/write, files.content.read/write, account_info.read → copy the App key into Sorted → Settings → Connections → Add connection → Dropbox.",
                ),
                ManualEntry(
                    "OneDrive Setup",
                    "Go to entra.microsoft.com → App registrations → New registration (personal + org accounts) → Redirect URI platform 'Public client/native' with the URI below → copy Application (client) ID into Sorted → Connections → Add connection → OneDrive.",
                    copyLabel = "Copy OneDrive Redirect URI",
                    copyValue = ONEDRIVE_REDIRECT,
                ),
                ManualEntry(
                    "SFTP, FTP, FTPS & Custom WebDAV",
                    "Add any server under Settings → Connections. SFTP pins the server host key on first connect and supports password or PEM/OpenSSH RSA/ECDSA private keys. Open any saved connection from either pane's storage pill or the side drawer.",
                ),
            ),
        ),
        ManualSection(
            id = "nas",
            title = "5. Synology / NAS WebDAV",
            summary = "LAN + Tailscale auto-selection, background keep-alive, and Samsung battery tips",
            icon = Icons.Filled.Cloud,
            tint = Pal.BlueLight,
            entries = listOf(
                ManualEntry(
                    "Dual LAN + Tailscale URLs",
                    "Enter both your local LAN WebDAV URL (e.g. http://192.168.1.50:5005) and your Tailscale/remote URL in Settings → NAS Connection. Sorted tests both in parallel and automatically picks the fastest working route when you switch networks.",
                ),
                ManualEntry(
                    "Preventing Drops on Screen Lock (Samsung One UI)",
                    "Enable 'Background Battery (Unrestricted)' in Settings so One UI won't freeze transfers when your screen locks. Optionally toggle 'Keep NAS alive in background' for a low-priority foreground notification, Wi-Fi lock, and 25-second heartbeat.",
                ),
            ),
        ),
        ManualSection(
            id = "sync",
            title = "6. Rules Markdown Sync (sorted-rules.md)",
            summary = "Automatic cloud/SAF backup of rules without needing temporary Bearer tokens",
            icon = Icons.Filled.Sync,
            tint = Pal.Mint,
            entries = listOf(
                ManualEntry(
                    "No Manual OAuth Bearer Token Needed!",
                    "When you sign into Google Drive, Dropbox, or OneDrive under Settings → Connections, Rules Sync automatically reuses that signed-in connection and refreshes tokens in the background. You do NOT need to hunt down a temporary OAuth Bearer token. (If you ever want a standalone manual token instead, you can generate a 1-hour test token at developers.google.com/oauthplayground with scope https://www.googleapis.com/auth/drive, though a saved Connection is strongly recommended.)",
                ),
                ManualEntry(
                    "SAF / Syncthing / NAS Sync & Pull .md",
                    "Pick any SAF folder (for Syncthing / FolderSync) or enable NAS / Custom WebDAV sync. Sorted writes human-readable sorted-rules.md whenever rules change (skipping identical writes). Edit it on another device and tap 'Pull .md' to import changes back.",
                ),
            ),
        ),
        ManualSection(
            id = "search_undo",
            title = "7. Search, Trash, Undo & Shortcuts",
            summary = "Search filters, whole-phone search, trash, undo, links, tile and drag between panes",
            icon = Icons.Filled.Search,
            tint = Pal.BlueLight,
            entries = listOf(
                ManualEntry(
                    "Search Filters",
                    "Tap the search icon. Every word must match; case and accents are ignored (cafe finds Café). a|b means either one, \"two words\" an exact phrase, *.pdf or IMG_???? wildcards match the whole name, and ! leaves something out (!tmp, !ext:tmp). Filters: ext:pdf;docx, type:image|video|audio|doc|archive|apk|code|folder|file, size:>100mb (also <2kb, 10mb..1gb, empty), dm:today / yesterday / thisweek / lastweek / thismonth / 7d / 3m / >2026-01-01 / 2026-01-01..2026-02-01, path:download and regex:. The chips add common filters; tap ? for the cheat sheet. Your last 10 searches appear under the box.",
                    copyLabel = "Example",
                    copyValue = "type:video size:>500mb dm:3m !path:whatsapp",
                ),
                ManualEntry(
                    "Whole-Phone Search (Index)",
                    "Pick 'Whole phone' (it reads 'Phone + drives' while an SD card or USB drive is plugged in) under the search box to search all of phone storage and every plugged-in drive instantly. Sorted keeps a list of every file name (not /Android/data or the trash). A drive is added to the list the moment you plug it in and dropped when you pull it out, so results never show files of a drive that isn't there. It does a full scan when you open the app if the last one is over 30 minutes old, and updates folders as you browse and as rules move files. Settings → Search index & Trash shows the count and has Rebuild index. A picked SAF folder, the NAS and connections search the current folder only.",
                ),
                ManualEntry(
                    "Trash",
                    "Deleting on phone storage, an SD card or a USB drive (by you or by a Delete rule) moves items to .SortedTrash for 30 days (on a drive, a .SortedTrash at the top of that drive). Open it from the drawer or Settings → Open trash to restore an item to where it was, delete it for good, or empty the trash; a drive's items show up there while it is plugged in. If an SD card or USB drive is low on space, Sorted warns before trashing (with a Delete for good option) and shows how much space its trash is using in Open trash. /Android/data, NAS and connections still delete straight away. Turn it off with Settings → Use trash, or only for drives with Settings → Trash on SD cards and USB drives.",
                ),
                ManualEntry(
                    "Undo From Activity",
                    "In Activity, rule entries on phone storage have an Undo button: a move goes back to where it came from, a copy or an extracted folder goes to the trash, and a trashed delete is restored. Undone entries are marked Undone.",
                ),
                ManualEntry(
                    "Shortcuts, Quick Settings Tile & Links",
                    "Long-press the Sorted icon for Search, Downloads, Sort now and Trash. Add the 'Sort now' tile from your Quick Settings edit screen to run every enabled rule without opening the app. Other apps (automation tools, launchers, adb) can use sorted:// links: open?path=…, search?q=…(&path=…), run-rules, trash, tab/rules. Web pages can't open them.",
                    copyLabel = "adb example",
                    copyValue = "adb shell am start -a android.intent.action.VIEW -d \"sorted://search?q=ext:pdf dm:7d\"",
                ),
                ManualEntry(
                    "Drag Between Panes",
                    "With both panes on screen (unfolded, or the stacked split), long-press a file's icon and drag it onto the other pane, then pick Copy or Move. If the file is selected, the whole selection goes.",
                ),
            ),
        ),
        ManualSection(
            id = "games",
            title = "8. Game Tools (ROMs & Discs)",
            summary = "Official names, console folders, duplicates, compression, fix-ups, RetroAchievements, collection report",
            icon = Icons.Filled.SportsEsports,
            tint = Pal.Gold,
            entries = listOf(
                ManualEntry(
                    "Opening Game Tools",
                    "In any folder on the phone, an SD card or a USB drive, tap the + button → Game tools… (the gamepad icon, under New Auto-Sort Rule). Everything works on that folder. Use these only with games you own. Settings → Games holds your preferred regions, RetroArch folder and RetroAchievements login.",
                ),
                ManualEntry(
                    "Rename to Official Names",
                    "Each game is fingerprinted (CRC/SHA-1, with and without its header) and looked up in the No-Intro list for cartridges or the Redump list for cue/bin, ISO and CHD discs (a CHD is read in place and matched on its first track, so a CHD can take a long time to check), so badly named files are still found. Lists come from libretro-database on GitHub, one console at a time, the first time they're needed, and refresh after 60 days. You see every change first; nothing is ever written over. Saves, states and screenshots with the same name, next to the game and in RetroArch's saves/states folders, are renamed too, and .m3u playlists and cue sheets are updated.",
                ),
                ManualEntry(
                    "Sort Games Into Console Folders",
                    "Game tools → Sort into console folders makes a rule (or pick the 'Sort games' action in any rule): games go to <destination>/snes, psx, gba, megadrive… (ES-DE folder names). Sorted recognises games by extension and by looking inside .bin, .iso, .cue, zip and 7z files; a .cue moves with its tracks, and a matching .srm save moves with its game; other files stay put.",
                ),
                ManualEntry(
                    "Duplicates & One Version per Game",
                    "Finds identical copies (any name) and extra versions of the same game, keeping the best one (two CHDs of one disc count as identical even when they were compressed differently): a good dump in your first preferred region with the highest revision. Multi-disc games keep every disc, the same game for two consoles is never touched, and removed files go to the trash.",
                ),
                ManualEntry(
                    "Compress Each Game",
                    "One zip (works everywhere) or 7z (smaller) per game, a cue sheet with its tracks in one archive. Each archive is read back and every file's CRC compared before it gets its name; originals go to the trash only if you ask.",
                ),
                ManualEntry(
                    "ROM Fix-ups & Header Checks",
                    "N64 byte-swapped or little-endian dumps → .z64, interleaved Mega Drive .smd → .md, removing SNES/PC Engine copier headers, trimming DS ROMs. Header checks say whether N64, SNES, Mega Drive and DS ROMs match the checksum in their own header.",
                ),
                ManualEntry(
                    "RetroAchievements Check",
                    "Hashes cartridge games, and PlayStation, PS2, Saturn and Sega CD discs (.cue/.bin/.iso, or a .chd, read from the disc's own file system), the way RetroArch does and checks them against RetroAchievements: Has achievements, Game has achievements but not this version (tap to see the versions it accepts), or No achievements. The Subfolders chip (on by default) also checks games kept one per folder inside the folder you opened; an empty result says so. Needs your username and web API key from retroachievements.org/settings (stored encrypted). PSP, Dreamcast and GameCube discs aren't checked yet. Sorted reads CHD files made with the cdlz, cdzl, lzma and zlib codecs (chdman's usual ones); a CHD with a hunk in another codec (cdfl audio, huff, zstd) or one that needs a parent file says so on its row. A game that can't be checked says why on its row (list download failed, key refused, cue sheet's track not found, CHD it can't read, not a recognised disc), and the same reason goes to Settings → Diagnostics → Export activity log. Save report writes an HTML page to Download/Sorted.",
                ),
                ManualEntry(
                    "Collection Report",
                    "Run it on your ROMs folder: a searchable HTML page of every game in its console subfolders, with a console filter and a switch for games you have on more than one console. Saved to Download/Sorted and opened in your browser.",
                ),
            ),
        ),
        ManualSection(
            id = "themes_diag",
            title = "9. Themes, Security & Diagnostics",
            summary = "Live Ember-to-Ocean palette customization, encryption, and safe log exports",
            icon = Icons.Filled.Palette,
            tint = Pal.Gold,
            entries = listOf(
                ManualEntry(
                    "15-Slot ThemeStore",
                    "Customize presets, individual surface/accent/text colors via the HSV picker, and frosted glass cards under Settings → Appearance.",
                ),
                ManualEntry(
                    "Randomize Theme",
                    "Settings → Theme → Randomize picks two matching hues (analogous, complementary, split or triadic) and fills all 15 colors with a new dark look. Text, buttons, links and highlights are checked for contrast, so a random theme is always readable. Tap Randomize again for another, or Undo to get back the colors you had before.",
                ),
                ManualEntry(
                    "Encryption & Diagnostics Export",
                    "All NAS passwords, SFTP keys, cloud refresh tokens, and built-in ADB private keys are encrypted with Android Keystore AES-256-GCM. Settings → Diagnostics → Export activity log writes a troubleshooting file to Download/Sorted/ with all credentials scrubbed.",
                ),
            ),
        ),
        ManualSection(
            id = "credits",
            title = "10. Credits & Open-Source Licenses",
            summary = "Sorted license (Apache-2.0), bundled libraries (LGPL-2.1, UnRAR, MIT, BSD), and clean-room credits",
            icon = Icons.AutoMirrored.Filled.MenuBook,
            tint = Pal.Mint,
            entries = listOf(
                ManualEntry(
                    "Sorted License",
                    "Sorted is licensed under the Apache License, Version 2.0 (Copyright 2026 Shigarui). Full LICENSE, NOTICE, and THIRD_PARTY_LICENSES.md files are included in the source repository.",
                ),
                ManualEntry(
                    "Apache-2.0, MIT, BSD & 0BSD Libraries",
                    "• Apache-2.0: AndroidX / Jetpack (Compose, Room, WorkManager, DocumentFile, Core, Activity, Lifecycle), Kotlin & kotlinx.coroutines, KSP, OkHttp (Square), Apache Commons Net, Apache Commons Compress, Conscrypt Android, and libadb-android (Muntashir Al-Islam; dual-licensed GPL-3.0-or-later OR Apache-2.0, used under Apache-2.0).\n" +
                        "• MIT: Shizuku API & Provider (RikkaApps / RikkaW).\n" +
                        "• Revised BSD-3-Clause: JSch (mwiede fork; originally Atsuhiko Yamanaka / JCraft, Inc., with BSD/ISC components).\n" +
                        "• 0BSD: XZ for Java (Lasse Collin / Tukaani Project).\n" +
                        "• Android SDK / Google APIs ToS: Google Play Services Auth.",
                ),
                ManualEntry(
                    "7-Zip-JBinding-4Android (GNU LGPL-2.1) & junrar (UnRAR License)",
                    "• 7-Zip-JBinding-4Android (SorrowBlue, wrapping Boris Brodski's 7-Zip-JBinding and Igor Pavlov's 7-Zip / p7zip) is licensed under the GNU LGPL v2.1 (with the unRAR restriction on RAR decompression) and is dynamically linked unmodified as lib7-Zip-JBinding.so. Source code: github.com/SorrowBlue/7-Zip-JBinding-4Android, sourceforge.net/projects/sevenzipjbind/, 7-zip.org. You may relink a modified version by rebuilding Sorted from its public source.\n" +
                        "• junrar (Edmund Wagner & contributors, derived from Alexander Roshal's UnRAR sources) is used under the UnRAR License solely as a RAR extraction fallback. Neither library is used to create RAR archives.",
                ),
                ManualEntry(
                    "Format Specifications, Clean-Room Rewrites & Runtime Data",
                    "Rewritten from scratch in Kotlin against public specs/behaviors (no source copied): MAME CHD v5 & libchdr (BSD-3-Clause, ECMA-130 Annex A CD-ROM ECC), RetroAchievements rcheevos rc_hash (MIT) & Web API, GameForge feature design (MIT), ISO 9660, ES-DE console folder conventions, and RetroArch save/state/playlist layouts. Game name .dat lists are downloaded on demand at runtime from libretro-database (CC-BY-SA-4.0), No-Intro, and Redump (not bundled in this app).",
                ),
                ManualEntry(
                    "UI Inspiration & AI Development Assistants",
                    "UI/workflow inspiration (no code copied): Solid Explorer (dual-pane & off-heap native 7-Zip architecture), Everything by voidtools (instant filename index & filter syntax), and Niagara Launcher (edge wave alphabet scroller). Built with assistance from Anthropic Claude (Claude Code / Desktop), Google Gemini & Antigravity, Vreach Agents, Gandalf, Perplexity Computer, and the ucas MCP server.",
                ),
            ),
        ),
    )

    fun filterSections(query: String): List<ManualSection> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return sections
        return sections.mapNotNull { sec ->
            val sectionMatches = sec.title.lowercase().contains(q) || sec.summary.lowercase().contains(q)
            val matchedEntries = if (sectionMatches) {
                sec.entries
            } else {
                sec.entries.filter { e ->
                    e.heading.lowercase().contains(q) || e.body.lowercase().contains(q)
                }
            }
            if (matchedEntries.isEmpty()) null else sec.copy(entries = matchedEntries)
        }
    }
}

@Composable
fun ManualScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var expandedIds by remember { mutableStateOf(setOf(ManualContent.sections.first().id)) }
    val visibleSections = remember(query) { ManualContent.filterSections(query) }
    val searching = query.isNotBlank()

    fun copyToClipboard(label: String, value: String) {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText(label, value))
        toast(ctx, "Copied $label")
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        // Top header
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.Text)
            }
            Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = Pal.Mint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Sorted User Manual", style = MaterialTheme.typography.titleLarge)
                Text("v${BuildConfig.VERSION_NAME} · Tap any chapter to expand", style = MaterialTheme.typography.bodySmall)
            }
        }

        Spacer(Modifier.height(8.dp))

        // Live search box
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search manual (e.g. Google Drive, Niagara, Android/data, NAS…)") },
            leadingIcon = { Icon(Icons.Filled.Search, null, tint = Pal.Silver) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, "Clear search", tint = Pal.Silver)
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))

        // Quick expand/collapse row
        if (!searching) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FrostButton("Expand All") { expandedIds = ManualContent.sections.map { it.id }.toSet() }
                FrostButton("Collapse All") { expandedIds = emptySet() }
                FrostButton("Copy SHA-1", icon = Icons.Filled.ContentCopy) {
                    val sha = ManualContent.signingSha1(ctx)
                    if (sha != null) copyToClipboard("Signing SHA-1", sha)
                    else toast(ctx, "Could not read signing SHA-1")
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (visibleSections.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.Search,
                title = "No matching topics",
                body = "Try searching for 'Google Drive', 'Niagara', 'rules', 'Android/data', 'SAF', or 'NAS'.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visibleSections, key = { it.id }) { section ->
                    val expanded = searching || section.id in expandedIds
                    GlassCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expandedIds = if (section.id in expandedIds) expandedIds - section.id else expandedIds + section.id
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(section.icon, null, tint = section.tint, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(section.title, style = MaterialTheme.typography.titleMedium, color = Pal.Text)
                                Text(section.summary, style = MaterialTheme.typography.bodySmall, color = Pal.Silver)
                            }
                            Icon(
                                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (expanded) "Collapse" else "Expand",
                                tint = Pal.Silver,
                            )
                        }

                        AnimatedVisibility(visible = expanded) {
                            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                section.entries.forEach { entry ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            entry.heading,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = section.tint,
                                        )
                                        Text(
                                            entry.body,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Pal.Text.copy(alpha = 0.92f),
                                        )
                                        if (entry.copyLabel != null && entry.copyValue != null) {
                                            Spacer(Modifier.height(2.dp))
                                            FrostButton(entry.copyLabel, icon = Icons.Filled.ContentCopy) {
                                                val v = if (entry.copyValue == ManualContent.COPY_RUNTIME_SHA1) {
                                                    ManualContent.signingSha1(ctx)
                                                } else entry.copyValue
                                                if (v != null) copyToClipboard(entry.copyLabel, v)
                                                else toast(ctx, "Could not read signing SHA-1")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

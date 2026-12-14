# Sorted for Android

[![Android Unit Tests](https://github.com/Shigarui/sorted/actions/workflows/ci.yml/badge.svg)](https://github.com/Shigarui/sorted/actions/workflows/ci.yml)
[![License: Apache-2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

**Sorted** (`com.shigarui.sorted`) is a dual-pane Android file manager, folder-scoped auto-sort automation engine, off-heap archive manager, and on-device retro gaming / ROM library toolkit.

Built in Kotlin and Jetpack Compose for Android phones, foldables (Galaxy Z Fold adaptive dual-pane & navigation rail), tablets, and Android retro gaming handhelds (Retroid, Odin, Anbernic, Ayaneo, etc.), Sorted lets you organize files, access `/Android/data`, transfer across NAS/SFTP/cloud storage, and manage entire ROM & disc libraries directly on-device without needing a PC.

> Looking for a deep dive specifically for Android retro handhelds? See [Sorted-Retro-Handheld-Features-and-Credits.txt](Sorted-Retro-Handheld-Features-and-Credits.txt).

---

## Feature Rundown

### 1. Dual-Pane File Manager & Everyday QoL
- **Adaptive Dual-Pane Layout:** Side-by-side Pane 1 & Pane 2 on wide screens (`>=720dp`, e.g., landscape handhelds, tablets, unfolded foldables) plus a quick Pane 1/2 switcher and optional stacked split on compact screens.
- **Drag-and-Drop & Cross-Storage Clipboard:** Drag files directly from one pane to the other (Copy/Move), or Cut/Copy and Paste across Local storage, SD cards, USB OTG drives, `/Android/data`, SAF folders, NAS, SFTP/FTP, and Cloud drives.
- **Two-Zone Niagara Alphabet Wave Scroller:** Right-edge touch wave with floating `DIR` / `FILE` letter bubble, haptic ticks, proportional compaction for huge directories, and a **Folders first** toggle.
- **Everything-Style Whole-Device + Drives Instant Search:** In-memory filename index across phone storage and all plugged-in SD cards / USB drives (up to 600k items), with query filters (`ext:`, `type:`, `size:`, `dm:`, `path:`, `regex:`, wildcards, `a|b`, `!` exclusions, quotes, accent-insensitive matching), quick-filter chips, cheat sheet, and search history.
- **Start Folders & Per-Folder Sort Memory:** Pin a default start folder for each pane on fresh launch and keep independent sort orders (Name, Newest, Largest, etc.) per folder.
- **Recursive Folder Size Index:** Persistent bottom-up folder size cache so every folder row displays its full recursive size and item count, sortable by **Largest**.
- **30-Day Trash (`.SortedTrash`) & Low-Space Warnings:** Reversible deletes on phone storage AND per-drive `.SortedTrash` on SD cards and USB OTG drives (with `.nomedia`), plus low-space warnings and a one-tap **Delete for good** fallback when a drive is nearly full.
- **In-App `.apk` / `.apks` / `.xapk` Installer:** Install single APKs and split bundles directly from local storage, SD/USB, `/Android/data`, SAF, or straight off your NAS.
- **Shortcuts, Quick Settings Tile & Deep Links:** App icon shortcuts (*Search*, *Downloads*, *Sort now*, *Trash*), a **"Sort now"** Quick Settings tile, and `sorted://` deep links (`open`, `search`, `run-rules`, `trash`, `tab/...`; non-browsable so web pages cannot trigger them).

### 2. Auto-Sort Rules ("If That, Then This")
- **1-Tap Quick Rules:** Long-press any file to pre-fill a rule with its extension, source folder, and the other pane as destination.
- **Offline Plain-Words Rule Builder:** Type plain English at the top of the rule editor (e.g. *"delete all files but leave folders and subfolders"*, *"move pdfs older than 30 days to Documents"*, *"extract zips and delete the archive"*) — parsed 100% on-device with zero external AI calls.
- **Flexible Matching & Actions:** Match by extensions, file categories, name glob, regex (with live syntax check + filename tester + path matching via `/`), size range, and file age. Actions include **Move**, **Copy**, **Delete** (files only, with drive-root safety guards), **Extract** (with optional delete-after-extract + multi-part `.partN.rar` cleanup), and **Sort games**.
- **Per-Folder ON/OFF Toggles:** Pause or resume rules for any folder directly from its header or the Rules screen.
- **Instant & Scheduled Execution:** `FileObserver` instant watching (waits out partial `.crdownload`/`.tmp`/`.part` downloads) + WorkManager periodic schedule (15m–24h, optional Wi-Fi-only) + **Dry-Run** preview.
- **Failure Queue, 14-Day Audit Log & 1-Tap Undo:** Automatic retry queue for failed transfers, 14-day pruned activity log, and one-tap **Undo** on rule actions (with a 7-day hold so instant rules don't immediately re-sort restored files).
- **Rules Markdown Sync (`sorted-rules.md`):** Mirrors rules and folder toggles as human-readable Markdown to a SAF folder (for Syncthing/FolderSync), NAS, or connected Cloud Drive — and pulls external edits back into Room.

### 3. Retro Gaming & Emulation Toolkit (Game Tools)
Accessible via **`+` -> Game tools...** (gamepad icon) inside any folder on internal storage, SD card, or USB OTG drive:
- **34 Consoles Recognized (ES-DE Folder Names):** 25 cartridge systems (NES, FDS, SNES, N64, GB, GBC, GBA, NDS, Virtual Boy, Pokémon Mini, Mega Drive/Genesis, Master System, Game Gear, SG-1000, 32X, PC Engine, Atari 2600/7800/Lynx/Jaguar, ColecoVision, Neo Geo Pocket/Color, WonderSwan/Color) + 9 disc systems (PS1, PS2, PSP, Saturn, Mega-CD/Sega CD, Dreamcast, GameCube, Wii, PC Engine CD), with deep `.bin`/`.iso`/`.cue`/`.zip`/`.7z` content sniffing.
- **No-Intro & Redump Fingerprint Renaming:** Matches games by single-pass CRC32/MD5/SHA-1 (full and headerless) against on-demand `libretro-database` `.dat` lists (60-day cache). Never overwrites existing files. Automatically renames matching **saves, save states, and screenshots** (next to the game AND inside RetroArch's `saves/`, `states/`, and `screenshots/` per-core subfolders), rewrites **`.cue` sheets**, and updates **`.m3u` playlists**.
- **Built-In Read-Only CHD v5 Reader:** Pure-Kotlin CHD v5 reader (`cdlz`, `cdzl`, `lzma`, `zlib`, stored/repeated hunks + ECMA-130 P/Q ECC regeneration) unlocking RetroAchievements disc checks, Redump track-1 renaming, and instant header-SHA-1 duplicate matching directly on `.chd` files without needing `chdman`.
- **Sort Into Console Folders (`Sort games` Rules):** Files ROMs and discs into ES-DE folders (`snes/`, `psx/`, `gba/`, `megadrive/`, etc.), moving `.cue` tracks and matching `.srm` saves alongside their games.
- **Duplicates & 1G1R (ROM-Hack Safe):** Finds byte-identical copies (including differently compressed CHDs of the same disc) and reduces multi-region/revision sets to one best version using your preferred region priority. **ROM hacks, fan translations, patches, randomizers, Kaizo, and non-standard tags are never grouped or offered for removal**; multi-disc games and cross-console titles stay untouched.
- **Verified Per-Game Compression:** Packs each loose game (and `.cue` + tracks) into its own `.zip` or native solid `.7z`, reads back and verifies every CRC32 before renaming, and optionally trashes originals only after verification.
- **ROM Fix-Ups & Header Checksums:** Safe byte-verified conversions (N64 `.v64`/`.n64` -> `.z64`, Mega Drive `.smd` -> `.md`, SNES/PCE 512-byte copier header removal, NDS trim preserving RSA signature) plus read-only header integrity checks (N64 CIC 6101–6106, SNES LoROM/HiROM/ExHiROM, Mega Drive, NDS).
- **RetroAchievements Checker:** Implements `rc_hash` hashing for cartridges plus PlayStation 1, PlayStation 2, Saturn, and Sega CD discs (`.cue`/`.bin`/`.iso`/`.chd`), checks against your RetroAchievements account (API key encrypted in Keystore, 7-day console cache), links directly to `/hashes` when you have an unsupported revision, and exports an HTML report.
- **Offline HTML Collection Report:** Generates a searchable dark/light-mode HTML catalog of your library with console filters and a *"On more than one console"* toggle.

### 4. External Drives, Deep Access (`/Android/data`), Archives & Remote Storage
- **First-Class microSD & USB OTG Support:** Auto-detected volumes with live free-space readout, per-drive `.SortedTrash`, unplugged-drive rule pausing, `FileObserver` re-attach on plug-in, partial-copy cleanup, and FAT32 4 GB limit warnings.
- **Built-In `/Android/data` & `/Android/obb` Overrides (No External Shizuku Required):**
  1. Permanent per-folder SAF `DocumentsProvider` overrides.
  2. Built-in Wireless ADB UID 2000 loopback helper (one-time 6-digit Wireless Debugging pair with mDNS auto-port, Keystore-encrypted RSA-2048 cert, optional `WRITE_SECURE_SETTINGS` silent post-reboot Wi-Fi reconnect).
  3. Optional Shizuku `UserService` fallback.
- **Off-Heap Native Archive Engine:** Native C++ 7-Zip via `sevenzipjbinding` JNI extracts multi-gigabyte solid `.7z` and `.rar` archives outside the Java heap (preventing OOM crashes), with pure-Java fallback and TAR/GZ/BZ2/XZ browsing, Zip-Slip protection, and foreground-service progress + Cancel.
- **NAS, Remote Servers & Cloud Drives:**
  - **Synology / NAS WebDAV** with parallel LAN + Tailscale URL auto-selection, Basic/Digest auth, CPU & low-latency Wi-Fi locks, and optional 25s background heartbeat.
  - **Saved Connections:** Unlimited SFTP (host-key TOFU pinning, password or RSA/ECDSA keys), FTP/FTPS, custom WebDAV, **Google Drive**, **Dropbox**, and **OneDrive** (setup guide in [docs/cloud-setup.md](docs/cloud-setup.md)).

### 5. Security, Diagnostics & Customizable Themes
- **Zero-Plaintext Secret Storage:** NAS passwords, SFTP keys/passphrases, cloud refresh tokens, RetroAchievements API keys, and Wireless ADB private keys are encrypted with **Android Keystore AES-256-GCM** and scrubbed from logs, Markdown sync, and Diagnostics exports.
- **Built-In 10-Chapter Searchable User Manual** (including runtime Signing SHA-1 copy for Google Drive setup and full in-app **Credits & Open-Source Licenses**) & rolling 512 KB `AppLog` Diagnostics exporter.
- **15-Slot Live `ThemeStore` + Contrast-Checked Theme Randomizer (v0.9.5):** 5 built-in presets (*Ember to Ocean*, *Teal & Rust*, *Graphite & Umber*, *Midnight Blue*, *OLED Black*), full per-slot HSV/opacity editor, frosted-glass toggle, and a **Randomize** button (with 1-tap **Undo**) that builds colour-harmonious dark palettes while enforcing WCAG-style contrast ratios (`>=7:1` main text, `>=4.5:1` secondary text/buttons/highlights, `>=3:1` controls) on every surface.

---

## Building & Testing

**Toolchain:** Kotlin `2.3.21` · AGP `8.10.1` · Gradle `8.11.1` · JDK `17` · Compose BOM `2025.02.00` · `minSdk 29` · `targetSdk 35` · `compileSdk 36`

```powershell
# Build debug APK
powershell -ExecutionPolicy Bypass -File .\build.ps1

# Run JVM unit test suite (178 tests)
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Test

# Build and install to connected ADB device
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Install

# Build R8-minified release APK
powershell -ExecutionPolicy Bypass -File .\build.ps1 -Release
```

**CI release builds.** The current workflow only runs JVM tests. To avoid the Kotlin 2.3 metadata warning when running `assembleRelease`, use Android Studio's `plugins/android/lib/r8.jar` (8.13.19 or newer in the 8.x series, or 9.0.28 and above). Without this override, AGP 8.10.1 uses its bundled R8 and the build can still succeed with the warning.

- **Direct Gradle invocation on CI** — Set `SORTED_R8_JAR` to the jar's absolute path and pass `"-PsortedR8Jar=$SORTED_R8_JAR"` to Gradle. The environment variable alone has no effect on Gradle.
- **Windows** — `build.ps1 -Release` checks `SORTED_R8_JAR` or, if unset, the default Android Studio installation under `%ProgramFiles%\Android`. Look for `Using R8 <version> for Kotlin 2.3 metadata` in the build output.

---

## Current Status & Known Limitations (`v0.9.9`)
- **Unit Tests:** 178/178 JVM unit tests pass.
- **CHD Reader:** Read-only CHD v5 (`cdlz`, `cdzl`, `lzma`, `zlib`, stored, repeated). Does not encode CHDs and does not yet decode `cdfl` (FLAC audio), `huff`, `cdzs`/Zstd, parent/delta CHDs, Dreamcast GD-ROM CHDs, or CHD v1–v4.
- **RetroAchievements Disc Hashing:** Covers PS1, PS2, Saturn, and Sega CD; PSP, Dreamcast, GameCube, and PC Engine CD are not yet implemented.
- **Scope Boundaries:** Not a game launcher/scraper (designed to feed ES-DE, Daijishō, Beacon, RetroArch), no on-device CHD/RVZ/CSO/NSZ conversion, no SMB/CIFS yet (use WebDAV/SFTP/FTP).
- **Pending Live Hardware Verification:** Real `chdman`-built CHDs, live RetroAchievements disc hashing against the RA API, built-in Wireless ADB pairing on hardware, and the `v0.9.5` theme randomizer UI are unit-tested and awaiting end-to-end verification on device.

---

## License & Compliance

Sorted is licensed under the **Apache License, Version 2.0** — see [LICENSE](LICENSE), [NOTICE](NOTICE), and [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) (also bundled inside the app under **User Manual -> 10. Credits & Open-Source Licenses**).

- **`7-Zip-JBinding-4Android` (GNU LGPL-2.1):** Dynamically linked unmodified via JNI (`lib7-Zip-JBinding.so`). Users may substitute a modified version and rebuild Sorted from this repository.
- **`junrar` & 7-Zip unRAR module (UnRAR License):** Used strictly for archive extraction; Sorted never creates `.rar` archives.
- **`libadb-android`:** Dual-licensed `GPL-3.0-or-later OR Apache-2.0`; used by Sorted under **Apache-2.0**.
- **Runtime External Data:** No copyrighted ROMs, BIOS files, or `.dat` files are bundled in this repository or APK.

---

## Accreditations & Credits

### AI Agents & Development Assistants
Sorted was designed, directed, and built by **Shigarui** together with a multi-agent AI toolchain:

| Agent / Tool | Provider / Origin | Role in Sorted |
|---|---|---|
| **Claude Code & Claude Desktop** *(Claude Opus 4.6, Claude Opus 5.5, Claude Sonnet 5.5)* | Anthropic | Core Kotlin/Compose implementation across versions: archive engines, native `sevenzipjbinding` integration, auto-sort rules, Search/Trash/Undo, Game Tools, disc RetroAchievements hashing, read-only CHD v5 reader, SD/USB drive support, and the contrast-checked Theme Randomizer. |
| **Antigravity & Gemini CLI** *(Google Gemini)* | Google / Google DeepMind | Documentation, retro-handheld feature breakdown, open-source license compliance, repository auditing, and multi-agent development workflows. |
| **Vreach Studio & Vreach Agents** | Shigarui (custom tooling) | Multi-agent workspace orchestration, repository initialization, and release tracking. |
| **Gandalf** *(Phone Agent)* | Shigarui (custom tooling) | On-device automation partner integrated via `sorted://` deep links. |
| **Perplexity Computer** | Perplexity | Cross-agent research and workflow support. |
| **`ucas` MCP Server** | Symbolic / SAT math tool | Formal verification of N64 unsigned 32-bit checksum carry/overflow math in `games/RomTools.kt`. |

### Third-Party Open-Source Libraries (Bundled via Gradle)

| Library / Artifact | Version | Author / Organization | License | Usage in Sorted |
|---|---|---|---|---|
| **AndroidX / Jetpack** *(Compose BOM, Material3, Icons Extended, Activity, Core KTX, Lifecycle, DocumentFile, Room, WorkManager)* | Compose `2025.02.00`, Room `2.8.5`, Work `2.10.0` | Google / AOSP | Apache-2.0 | UI, Room DB, background rule worker, SAF file access |
| **Kotlin & `kotlinx-coroutines`** | `2.3.21` / `1.9.0` | JetBrains s.r.o. | Apache-2.0 | Language runtime, Compose compiler, async execution |
| **KSP** (`com.google.devtools.ksp`) | `2.3.6` | Google | Apache-2.0 | Compile-time Room DAO/DB code generation |
| **OkHttp** (`com.squareup.okhttp3:okhttp`) | `4.12.0` | Square, Inc. | Apache-2.0 | WebDAV, Cloud APIs, `.dat` downloads, RA Web API |
| **JSch** (`com.github.mwiede:jsch`) | `2.28.9` | Matthias Wiedemann (orig. Atsuhiko Yamanaka / JCraft) | Revised BSD-3-Clause *(+ BSD/ISC components)* | SFTP connections & host-key pinning |
| **Apache Commons Net** (`commons-net:commons-net`) | `3.13.0` | Apache Software Foundation | Apache-2.0 | FTP & explicit FTPS connections |
| **Google Play Services Auth** (`play-services-auth`) | `22.0.0` | Google LLC | Android SDK / Google APIs ToS | Google Drive `AuthorizationClient` sign-in |
| **Shizuku API & Provider** (`dev.rikka.shizuku`) | `13.1.5` | RikkaApps (RikkaW) | MIT | Optional privileged UID 2000 `UserService` fallback |
| **libadb-android** (`com.github.MuntashirAkon:libadb-android`) | `3.1.1` | Muntashir Al-Islam | GPL-3.0-or-later OR Apache-2.0 *(used under Apache-2.0)* | Built-in Wireless ADB pairing & mDNS discovery |
| **Conscrypt Android** (`org.conscrypt:conscrypt-android`) | `2.5.3` | Google / Conscrypt | Apache-2.0 | TLS provider for Wireless ADB |
| **7-Zip-JBinding-4Android** (`com.sorrowblue.sevenzipjbinding`) | `16.02-2.03.1` | SorrowBlue / Boris Brodski / Igor Pavlov (7-Zip) | LGPL-2.1 *(with unRAR restriction)* | Off-heap native C++ `.7z`/`.rar` extraction & `.7z` creation |
| **junrar** (`com.github.junrar:junrar`) | `7.5.5` | Edmund Wagner & maintainers *(from UnRAR)* | UnRAR License | Pure-Java RAR extraction fallback |
| **Apache Commons Compress** (`org.apache.commons:commons-compress`) | `1.27.1` | Apache Software Foundation | Apache-2.0 | TAR/GZ/BZ2/XZ archives & pure-Java `.7z` fallback |
| **XZ for Java** (`org.tukaani:xz`) | `1.10` | Lasse Collin / Tukaani Project | 0BSD | XZ/LZMA2 codec & raw LZMA decoding inside `ChdFile.kt` |
| **JUnit 4** (`junit:junit`, test only) | `4.13.2` | JUnit Team | EPL-1.0 | JVM unit testing (not shipped in APK) |

### Clean-Room Rewrites, Format Specifications & External Databases
No source files from the projects below were copied directly into Sorted; all Kotlin code was written from scratch against the public format specifications, algorithms, or catalogs credited here:

- **`libchdr` (`rtissera/libchdr`, BSD-3-Clause) & MAME `chdman` (MAMEdev, BSD-3-Clause / GPL-2.0+):** Format reference for Sorted's read-only CHD v5 reader (`games/ChdFile.kt`, `CdEcc`, `TestChd.kt`), including compressed hunk-map Huffman/RLE decoding, CRC-16/CCITT verification, and ECMA-130 Annex A CD-ROM P/Q ECC regeneration.
- **RetroAchievements `rcheevos` (`RetroAchievements/rcheevos`, MIT) & RetroAchievements Web API:** Reference for cartridge and disc `rc_hash` algorithms (`games/RetroAchievements.kt`, `games/DiscHash.kt`) and online hash compatibility lookups.
- **GameForge (`tpt-solutions/gameforge` / `tschertel/gameforge`, MIT):** Feature blueprint and workflow inspiration for the 7-tool Game Tools suite, rewritten from scratch in Kotlin for Android.
- **`libretro-database` (`libretro/libretro-database`, CC-BY-SA-4.0), No-Intro & Redump:** On-demand ClrMamePro `.dat` fingerprint catalogs (`metadat/no-intro`, `metadat/redump`) used for official game naming and release-tag parsing.
- **ES-DE (EmulationStation Desktop Edition) & RetroArch (libretro):** Standard console folder naming conventions, RetroArch save/state/screenshot folder layout, and `.m3u` playlist compatibility.
- **ISO 9660 & ECMA-130 (Annex A):** Open optical-disc standards implemented for disc filesystem walking and CD-ROM P/Q parity regeneration.

### UI / Architectural Inspiration & In-House Foundations (No Code Copied)
- **Solid Explorer (NeatBytes):** Architectural inspiration for dual-pane Android file management and adopting native off-heap `sevenzipjbinding` JNI extraction.
- **Everything (voidtools):** Design inspiration for the whole-device filename index (`storage/FileIndex.kt`) and search filter syntax (`storage/SearchQuery.kt`).
- **Niagara Launcher:** Visual/interaction inspiration for the right-edge Gaussian wave alphabet scroller (`ui/NiagaraAlphabetScroller.kt`).
- **Author's Android App Framework:** Shared patterns for the Ember-to-Ocean 15-slot `ThemeStore`, Synology WebDAV LAN/Tailscale auto-selection, Android Keystore AES-256-GCM encryption, `AppLog`, and scrubbed `Diagnostics` exports.

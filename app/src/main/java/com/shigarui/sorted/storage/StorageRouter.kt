package com.shigarui.sorted.storage

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.shigarui.sorted.App
import com.shigarui.sorted.AppLog
import com.shigarui.sorted.data.ConflictPolicy
import com.shigarui.sorted.data.RuleAction
import com.shigarui.sorted.data.StorageType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream

/**
 * Unified storage router for Local, Shizuku-protected (`/Android/data`, `/Android/obb`), SAF, and NAS WebDAV backends.
 * Supports listing, file management, and cross-storage Move/Copy (files AND recursive folders) with byte-accurate progress.
 */
interface StorageBackend {
    suspend fun list(storage: StorageType, path: String, includeSubfolders: Boolean = false): List<FileEntry>
    suspend fun transferFile(
        srcType: StorageType,
        srcPath: String,
        destType: StorageType,
        destDirPath: String,
        action: RuleAction,
        conflict: ConflictPolicy,
    ): TransferOutcome

    /**
     * Deletes a single file (Delete rules, archive cleanup after Extract). Folders are refused.
     * Returns where the file went in Sorted's trash, or null when it was deleted for good.
     */
    suspend fun deleteEntry(entry: FileEntry): String? = throw UnsupportedOperationException("Delete is not supported here")

    /**
     * Extracts [archive] into `destDir/<archive name>/` (Extract rules). If that folder already exists the archive
     * counts as already extracted and is skipped, unless [overwrite] is set.
     */
    suspend fun extractArchive(archive: FileEntry, destDir: String, overwrite: Boolean): TransferOutcome =
        throw UnsupportedOperationException("Extract is not supported here")
}

sealed class TransferOutcome {
    data class Completed(val destPath: String, val itemCount: Int = 1) : TransferOutcome()
    data class Skipped(val reason: String) : TransferOutcome()
}

data class TransferProgress(
    val doneItems: Int,
    val totalItems: Int,
    val bytesDone: Long = 0L,
    val totalBytes: Long = 0L,
    val bytesPerSec: Double = 0.0,
    val currentName: String = "",
    val phase: String = "",
) {
    val fraction: Float
        get() = when {
            totalBytes > 0L -> (bytesDone.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
            totalItems > 0 -> (doneItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val percent: Int get() = (fraction * 100f).toInt().coerceIn(0, 100)

    val isIndeterminate: Boolean get() = totalBytes <= 0L && totalItems <= 0
}

/** Rate-limits progress callbacks (~100ms) and computes live transfer throughput. */
internal class ProgressMeter(
    private val callback: ((TransferProgress) -> Unit)?,
) {
    private val startNs = System.nanoTime()
    private var lastEmitNs = 0L

    fun emit(
        doneItems: Int,
        totalItems: Int,
        bytesDone: Long,
        totalBytes: Long,
        currentName: String,
        phase: String = "",
        force: Boolean = false,
    ) {
        val cb = callback ?: return
        val now = System.nanoTime()
        if (!force && now - lastEmitNs < 100_000_000L) return
        lastEmitNs = now
        val elapsedSec = (now - startNs) / 1_000_000_000.0
        val speed = if (elapsedSec > 0.15 && bytesDone > 0L) bytesDone / elapsedSec else 0.0
        cb(
            TransferProgress(
                doneItems = doneItems,
                totalItems = totalItems,
                bytesDone = bytesDone,
                totalBytes = totalBytes,
                bytesPerSec = speed,
                currentName = currentName,
                phase = phase,
            )
        )
    }
}

class StorageRouter(
    private val ctx: Context,
    val nas: NasClient,
    val remote: ConnectionManager,
) : StorageBackend {

    override suspend fun list(storage: StorageType, path: String, includeSubfolders: Boolean): List<FileEntry> =
        withContext(Dispatchers.IO) {
            when (storage) {
                StorageType.LOCAL -> {
                    if (ShizukuBridge.isProtectedAndroidDir(path)) {
                        if (includeSubfolders) ShizukuBridge.listRecursive(path, RecursiveWalk.MAX_DEPTH) else ShizukuBridge.listDir(path)
                    } else {
                        if (includeSubfolders) LocalStorage.listLocalRecursive(path) else LocalStorage.listLocal(path)
                    }
                }
                // These list one level per call; rules with "Include subfolders" walk the whole tree.
                StorageType.SAF ->
                    if (includeSubfolders) RecursiveWalk.files(path) { LocalStorage.listSaf(ctx, it) } else LocalStorage.listSaf(ctx, path)
                StorageType.NAS_WEBDAV ->
                    if (includeSubfolders) RecursiveWalk.files(path) { nas.list(it) } else nas.list(path)
                StorageType.REMOTE ->
                    if (includeSubfolders) RecursiveWalk.files(path) { remote.list(it) } else remote.list(path)
            }
        }

    suspend fun mkdir(storage: StorageType, parentPath: String, name: String) = withContext(Dispatchers.IO) {
        val clean = FilePaths.safeName(name)
        when (storage) {
            StorageType.LOCAL -> {
                if (ShizukuBridge.isProtectedAndroidDir(parentPath)) ShizukuBridge.mkdir(parentPath, clean)
                else LocalStorage.mkdirLocal(parentPath, clean)
            }
            StorageType.SAF -> {
                val tree = DocumentFile.fromTreeUri(ctx, Uri.parse(parentPath)) ?: throw IOException("SAF folder unavailable")
                tree.createDirectory(clean) ?: throw IOException("Could not create folder $clean")
            }
            StorageType.NAS_WEBDAV -> nas.mkdir(FilePaths.join(parentPath, clean))
            StorageType.REMOTE -> remote.mkdir(FilePaths.join(parentPath, clean))
        }
    }

    suspend fun createFile(storage: StorageType, parentPath: String, name: String) = withContext(Dispatchers.IO) {
        val clean = FilePaths.safeName(name)
        when (storage) {
            StorageType.LOCAL -> {
                if (ShizukuBridge.isProtectedAndroidDir(parentPath)) ShizukuBridge.createFile(parentPath, clean)
                else LocalStorage.createEmptyFileLocal(parentPath, clean)
            }
            StorageType.SAF -> {
                val tree = DocumentFile.fromTreeUri(ctx, Uri.parse(parentPath)) ?: throw IOException("SAF folder unavailable")
                tree.createFile(FileKind.mimeFromName(clean), clean) ?: throw IOException("Could not create $clean")
            }
            StorageType.NAS_WEBDAV -> {
                nas.upload(FilePaths.join(parentPath, clean), 0L, FileKind.mimeFromName(clean)) { "".byteInputStream() }
            }
            StorageType.REMOTE -> remote.write(FilePaths.join(parentPath, clean), 0L, "".byteInputStream())
        }
    }

    suspend fun rename(entry: FileEntry, newName: String) = withContext(Dispatchers.IO) {
        val clean = FilePaths.safeName(newName)
        when (entry.storage) {
            StorageType.LOCAL -> {
                if (ShizukuBridge.isProtectedAndroidDir(entry.path)) ShizukuBridge.rename(entry.path, clean)
                else LocalStorage.renameLocal(entry.path, clean)
            }
            StorageType.SAF -> {
                val doc = DocumentFile.fromSingleUri(ctx, Uri.parse(entry.path)) ?: throw IOException("SAF item unavailable")
                if (!doc.renameTo(clean)) throw IOException("Could not rename ${entry.name}")
            }
            StorageType.NAS_WEBDAV -> {
                val dest = FilePaths.join(FilePaths.parent(entry.path), clean)
                nas.move(entry.path, dest, overwrite = false)
            }
            StorageType.REMOTE -> remote.rename(entry.path, FilePaths.join(FilePaths.parent(entry.path), clean))
        }
    }

    /** Sorted's trash on phone storage (see [Trash]). */
    val trash = Trash(LocalStorage.defaultRoot())

    private val driveTrashes = java.util.concurrent.ConcurrentHashMap<String, Trash>()

    private fun driveTrash(root: String): Trash = driveTrashes.getOrPut(root) { Trash(root) }

    /**
     * The trash that would take [path] right now: phone storage's, or its SD card / USB drive's own when
     * Settings → "Trash on SD cards and USB drives" is on and the drive isn't read-only. Null means a delete is
     * permanent (trash off, SAF, NAS, connections, /Android/data, items already in a trash).
     */
    fun trashFor(path: String): Trash? {
        if (!App.prefs.useTrash || ShizukuBridge.isProtectedAndroidDir(path)) return null
        val vols = StorageVolumes.volumes.value
        val root = Trash.rootOf(path, trash.root, vols.map { it.path }) ?: return null
        val t = if (root == trash.root) {
            trash
        } else {
            val vol = vols.firstOrNull { it.path.trimEnd('/') == root } ?: return null
            if (vol.readOnly || !App.prefs.useDriveTrash) return null
            driveTrash(root)
        }
        return t.takeIf { it.canTrash(path) }
    }

    fun canTrash(path: String): Boolean = trashFor(path) != null

    /** Phone trash plus the trash of every writable drive that is plugged in. */
    fun allTrashes(): List<Trash> =
        listOf(trash) + StorageVolumes.volumes.value.filter { !it.readOnly }.map { driveTrash(it.path.trimEnd('/')) }

    fun listTrash(): List<Trash.Item> = allTrashes().flatMap { it.list() }.sortedByDescending { it.deletedAtMs }

    private fun trashOf(item: Trash.Item): Trash =
        allTrashes().firstOrNull { it.isInTrash(item.trashPath) } ?: throw IOException("${item.name}'s drive isn't plugged in")

    fun restoreFromTrash(item: Trash.Item): String = trashOf(item).restore(item)

    fun deleteFromTrashForever(item: Trash.Item) = trashOf(item).deleteForever(item)

    fun emptyAllTrash(): Int = allTrashes().sumOf { it.empty() }

    fun purgeExpiredTrash(): Int = allTrashes().sumOf { runCatching { it.purgeExpired() }.getOrDefault(0) }

    /** Finds the trash item that holds [trashPath] (as recorded in the Activity log), on any plugged-in volume. */
    fun findTrashItem(trashPath: String): Trash.Item? = allTrashes().firstNotNullOfOrNull { it.findByTrashPath(trashPath) }

    /** Non-null when trashing [paths] would go to an external drive whose free space is low. */
    fun lowSpaceDriveWarning(paths: Collection<String>): DriveTrashWarning? =
        DriveTrashWarning.checkBeforeTrash(paths, StorageVolumes.volumes.value, StorageVolumes::spaceOf, ::canTrash)

    /** Plugged-in external drives that have items in their trash while free space is low. */
    fun lowSpaceTrashWarnings(items: List<Trash.Item>): List<DriveTrashWarning> =
        DriveTrashWarning.checkInTrash(items, StorageVolumes.volumes.value, StorageVolumes::spaceOf)

    /**
     * Deletes [entry]. On phone storage, or on an SD card / USB drive when its trash is on (Settings), it goes to
     * that volume's trash and the trash path is returned (unless [permanent] is true); everything else
     * (/Android/data, SAF, NAS, connections, items already in the trash) is deleted for good and null is returned.
     */
    suspend fun delete(entry: FileEntry, permanent: Boolean = false): String? = withContext(Dispatchers.IO) {
        val t = if (!permanent && entry.storage == StorageType.LOCAL) trashFor(entry.path) else null
        if (t != null) {
            return@withContext t.moveToTrash(entry.path).also {
                App.fileIndex.touch(entry.path)
                val space = if (t !== trash) StorageVolumes.spaceOf(t.root) else null
                if (space?.isLow == true) AppLog.w("Trash", "Moved ${entry.name} to drive trash on low-space drive (${space.freeText})")
                else AppLog.i("Trash", "Moved ${entry.name} to the trash")
            }
        }
        when (entry.storage) {
            StorageType.LOCAL -> {
                if (ShizukuBridge.isProtectedAndroidDir(entry.path)) ShizukuBridge.delete(entry.path)
                else LocalStorage.deleteLocal(entry.path)
            }
            StorageType.SAF -> {
                val doc = DocumentFile.fromSingleUri(ctx, Uri.parse(entry.path)) ?: throw IOException("SAF item unavailable")
                if (!doc.delete()) throw IOException("Could not delete ${entry.name}")
            }
            StorageType.NAS_WEBDAV -> nas.delete(entry.path)
            StorageType.REMOTE -> remote.delete(entry.path, entry.isDir)
        }
        App.fileIndex.touch(entry.path)
        null
    }

    override suspend fun deleteEntry(entry: FileEntry): String? = withContext(Dispatchers.IO) {
        // delete() is recursive for folders on several backends, so rules may only ever delete files.
        if (entry.isDir) throw IOException("Rules never delete folders (${entry.name})")
        delete(entry)
    }

    override suspend fun extractArchive(archive: FileEntry, destDir: String, overwrite: Boolean): TransferOutcome =
        withContext(Dispatchers.IO) {
            if (archive.storage != StorageType.LOCAL || ShizukuBridge.isProtectedAndroidDir(archive.path) ||
                ShizukuBridge.isProtectedAndroidDir(destDir)
            ) {
                throw IOException("Extract rules work on phone storage only (not ${archive.storage.label} or /Android/data)")
            }
            val target = File(destDir, extractFolderName(archive.name))
            val existed = target.exists()
            if (existed && !overwrite) {
                return@withContext TransferOutcome.Skipped("Already extracted to ${target.absolutePath}")
            }
            try {
                val count = ArchiveFs.extractAll(
                    archivePath = archive.path,
                    destDir = target.absolutePath,
                    conflict = if (overwrite) ConflictPolicy.OVERWRITE else ConflictPolicy.RENAME,
                )
                TransferOutcome.Completed(target.absolutePath, count)
            } catch (e: Throwable) {
                if (!existed) target.deleteRecursively() // don't leave a half-extracted folder that looks "done"
                throw if (e is OutOfMemoryError) IOException("${archive.name} is too large to extract on this device") else e
            }
        }

    /**
     * Searches [rootPath] with Everything-style filters ([SearchQuery]). Phone storage searches subfolders (whole-phone search covers plugged-in drives too);
     * a picked SAF folder, the NAS and connections search the current folder only.
     */
    suspend fun search(storage: StorageType, requestedRoot: String, query: String): List<FileEntry> = withContext(Dispatchers.IO) {
        // "Whole phone" is the index's ALL root; until the index is ready it falls back to phone storage alone.
        val rootPath = if (requestedRoot == FileIndex.ALL && !App.fileIndex.isReady) App.fileIndex.root else requestedRoot
        val q = SearchQuery.parse(query)
        if (q.isEmpty) return@withContext emptyList()
        when (storage) {
            StorageType.LOCAL -> {
                if (ShizukuBridge.isProtectedAndroidDir(rootPath)) {
                    val pool = if (q.nameHint.isNotEmpty()) ShizukuBridge.search(rootPath, q.nameHint, 1000)
                    else ShizukuBridge.listRecursive(rootPath)
                    pool.filter(q::matches)
                } else if (App.fileIndex.isReady && App.fileIndex.covers(rootPath)) {
                    App.fileIndex.search(q, rootPath)
                } else {
                    LocalStorage.searchLocal(rootPath, q)
                }
            }
            StorageType.SAF -> LocalStorage.listSaf(ctx, rootPath).filter(q::matches)
            StorageType.NAS_WEBDAV -> nas.list(rootPath).filter(q::matches)
            StorageType.REMOTE -> remote.list(rootPath).filter(q::matches)
        }
    }

    override suspend fun transferFile(
        srcType: StorageType,
        srcPath: String,
        destType: StorageType,
        destDirPath: String,
        action: RuleAction,
        conflict: ConflictPolicy,
    ): TransferOutcome = transferWithProgress(srcType, srcPath, destType, destDirPath, action, conflict, onProgress = null)

    suspend fun transferWithProgress(
        srcType: StorageType,
        srcPath: String,
        destType: StorageType,
        destDirPath: String,
        action: RuleAction,
        conflict: ConflictPolicy,
        onProgress: ((TransferProgress) -> Unit)? = null,
    ): TransferOutcome = withContext(Dispatchers.IO) {
        val meter = ProgressMeter(onProgress)
        val srcProtected = srcType == StorageType.LOCAL && ShizukuBridge.isProtectedAndroidDir(srcPath)
        val dstProtected = destType == StorageType.LOCAL && ShizukuBridge.isProtectedAndroidDir(destDirPath)

        AppLog.i("Transfer", "${action.label} $srcType:$srcPath -> $destType:$destDirPath (conflict=$conflict)")

        when {
            // Anything to or from a saved connection (SFTP / FTP / FTPS / WebDAV) streams through the phone
            srcType == StorageType.REMOTE || destType == StorageType.REMOTE ->
                transferStreaming(srcType, srcPath, destType, destDirPath, action, conflict, meter)

            // Local -> Local (automatically escalates to Shizuku if either end is in Android/data or Android/obb)
            srcType == StorageType.LOCAL && destType == StorageType.LOCAL -> {
                if (srcProtected || dstProtected) {
                    val outcome = transferProtectedLocal(srcPath, destDirPath, action, conflict, meter)
                    outcome
                } else {
                    val result = if (action == RuleAction.MOVE) {
                        LocalStorage.moveLocal(srcPath, destDirPath, conflict) { doneF, totalF, doneB, totalB, name ->
                            meter.emit(doneF, totalF, doneB, totalB, name, force = doneF >= totalF)
                        }
                    } else {
                        LocalStorage.copyLocal(srcPath, destDirPath, conflict) { doneF, totalF, doneB, totalB, name ->
                            meter.emit(doneF, totalF, doneB, totalB, name, force = doneF >= totalF)
                        }
                    }
                    if (result == null) TransferOutcome.Skipped("Destination already exists")
                    else TransferOutcome.Completed(result.absolutePath)
                }
            }

            // Local (normal or Shizuku) -> NAS WebDAV (files AND recursive folders with byte-level streaming progress)
            srcType == StorageType.LOCAL && destType == StorageType.NAS_WEBDAV -> {
                val fileName = FilePaths.name(srcPath)
                val isDir = if (srcProtected) ShizukuBridge.isDirectory(srcPath) else File(srcPath).isDirectory
                if (!srcProtected && !File(srcPath).exists()) throw IOException("Source not found: $srcPath")
                if (srcProtected && !ShizukuBridge.exists(srcPath)) throw IOException("Source not found: $srcPath")

                val destPath = resolveNasDest(destDirPath, fileName, conflict)
                    ?: return@withContext TransferOutcome.Skipped("Destination exists on NAS")

                if (isDir) {
                    val uploadedCount = uploadLocalFolderToNas(srcPath, destPath, srcProtected, meter)
                    if (action == RuleAction.MOVE) {
                        if (srcProtected) ShizukuBridge.delete(srcPath) else LocalStorage.deleteLocal(srcPath)
                    }
                    AppLog.i("Transfer", "Uploaded folder '$fileName' ($uploadedCount file(s)) to NAS:$destPath")
                    TransferOutcome.Completed(destPath, uploadedCount.coerceAtLeast(1))
                } else {
                    val fileSize = if (srcProtected) ShizukuBridge.fileLength(srcPath) else File(srcPath).length()
                    meter.emit(0, 1, 0L, fileSize, fileName, force = true)
                    uploadSingleLocalFileToNas(srcPath, destPath, srcProtected) { sent ->
                        meter.emit(0, 1, sent, fileSize, fileName)
                    }
                    meter.emit(1, 1, fileSize, fileSize, fileName, force = true)
                    if (action == RuleAction.MOVE) {
                        if (srcProtected) ShizukuBridge.delete(srcPath) else LocalStorage.deleteLocal(srcPath)
                    }
                    TransferOutcome.Completed(destPath, 1)
                }
            }

            // NAS WebDAV -> Local (normal or Shizuku; files AND recursive folders with byte-level streaming progress)
            srcType == StorageType.NAS_WEBDAV && destType == StorageType.LOCAL -> {
                val fileName = FilePaths.name(srcPath)
                meter.emit(0, 0, 0L, 0L, fileName, phase = "Checking NAS…", force = true)
                val info = nas.stat(srcPath) ?: throw IOException("Not found on NAS: $srcPath")
                if (info.isDir) {
                    val destRoot = if (dstProtected) {
                        ShizukuBridge.resolveDestination(destDirPath, fileName, conflict)
                            ?: return@withContext TransferOutcome.Skipped("Destination already exists locally")
                    } else {
                        LocalStorage.resolveLocalDestination(File(destDirPath), fileName, conflict)?.absolutePath
                            ?: return@withContext TransferOutcome.Skipped("Destination already exists locally")
                    }
                    val count = downloadNasFolderToLocal(srcPath, destRoot, dstProtected, meter)
                    if (action == RuleAction.MOVE) nas.delete(srcPath)
                    AppLog.i("Transfer", "Downloaded folder '$fileName' ($count file(s)) from NAS to $destRoot")
                    TransferOutcome.Completed(destRoot, count.coerceAtLeast(1))
                } else {
                    val totalSize = info.size.coerceAtLeast(0L)
                    var doneBytes = 0L
                    meter.emit(0, 1, 0L, totalSize, fileName, force = true)
                    val destPath = downloadSingleNasFileToLocal(srcPath, destDirPath, fileName, dstProtected, conflict) { delta ->
                        doneBytes += delta
                        meter.emit(0, 1, doneBytes, totalSize.coerceAtLeast(doneBytes), fileName)
                    } ?: return@withContext TransferOutcome.Skipped("Destination already exists locally")
                    meter.emit(1, 1, totalSize.coerceAtLeast(doneBytes), totalSize.coerceAtLeast(doneBytes), fileName, force = true)
                    if (action == RuleAction.MOVE) nas.delete(srcPath)
                    TransferOutcome.Completed(destPath, 1)
                }
            }

            // NAS WebDAV -> NAS WebDAV (server-side WebDAV MOVE/COPY)
            srcType == StorageType.NAS_WEBDAV && destType == StorageType.NAS_WEBDAV -> {
                val fileName = FilePaths.name(srcPath)
                val destPath = resolveNasDest(destDirPath, fileName, conflict)
                    ?: return@withContext TransferOutcome.Skipped("Destination exists on NAS")
                if (FilePaths.normalizeDav(srcPath) == FilePaths.normalizeDav(destPath)) {
                    return@withContext TransferOutcome.Skipped("Source and destination are identical")
                }
                meter.emit(0, 0, 0L, 0L, fileName, phase = "Server-side ${action.label.lowercase()}…", force = true)
                val overwrite = conflict == ConflictPolicy.OVERWRITE
                if (action == RuleAction.MOVE) nas.move(srcPath, destPath, overwrite) else nas.copy(srcPath, destPath, overwrite)
                meter.emit(1, 1, 1L, 1L, fileName, force = true)
                TransferOutcome.Completed(destPath)
            }

            // Local (normal or Shizuku) -> SAF (files AND recursive folders with byte progress)
            srcType == StorageType.LOCAL && destType == StorageType.SAF -> {
                val fileName = FilePaths.name(srcPath)
                val tree = DocumentFile.fromTreeUri(ctx, Uri.parse(destDirPath)) ?: throw IOException("SAF destination unavailable")
                val isDir = if (srcProtected) ShizukuBridge.isDirectory(srcPath) else File(srcPath).isDirectory
                if (isDir) {
                    val dirDoc = tree.findFile(fileName)?.takeIf { it.isDirectory }
                        ?: tree.createDirectory(fileName)
                        ?: throw IOException("Could not create SAF folder $fileName")
                    val count = copyLocalFolderToSaf(srcPath, dirDoc, srcProtected, meter)
                    if (action == RuleAction.MOVE) {
                        if (srcProtected) ShizukuBridge.delete(srcPath) else LocalStorage.deleteLocal(srcPath)
                    }
                    TransferOutcome.Completed(dirDoc.uri.toString(), count.coerceAtLeast(1))
                } else {
                    val totalSize = if (srcProtected) ShizukuBridge.fileLength(srcPath) else File(srcPath).length()
                    var doneBytes = 0L
                    meter.emit(0, 1, 0L, totalSize, fileName, force = true)
                    val uri = copySingleLocalFileToSaf(srcPath, tree, fileName, srcProtected, conflict) { delta ->
                        doneBytes += delta
                        meter.emit(0, 1, doneBytes, totalSize, fileName)
                    } ?: return@withContext TransferOutcome.Skipped("Exists in SAF destination")
                    meter.emit(1, 1, totalSize, totalSize, fileName, force = true)
                    if (action == RuleAction.MOVE) {
                        if (srcProtected) ShizukuBridge.delete(srcPath) else LocalStorage.deleteLocal(srcPath)
                    }
                    TransferOutcome.Completed(uri)
                }
            }

            else -> throw IOException("Unsupported transfer route: $srcType -> $destType")
        }
    }

    // ------------------------------------------------------------------ streaming route (connections)

    private fun endpointName(type: StorageType) = when (type) {
        StorageType.LOCAL -> "phone"
        StorageType.SAF -> "picked folder"
        StorageType.NAS_WEBDAV -> "NAS"
        StorageType.REMOTE -> "connection"
    }

    private fun requireStreamable(type: StorageType) {
        if (type == StorageType.SAF) {
            throw IOException("Copying between a picked (SAF) folder and a connection isn't supported yet: copy it to the phone first")
        }
    }

    private suspend fun gStat(type: StorageType, path: String): FileEntry? = when (type) {
        StorageType.LOCAL -> if (ShizukuBridge.isProtectedAndroidDir(path)) {
            if (!ShizukuBridge.exists(path)) null else {
                val dir = ShizukuBridge.isDirectory(path)
                FileEntry(type, path, FilePaths.name(path), dir, if (dir) 0L else ShizukuBridge.fileLength(path))
            }
        } else {
            File(path).takeIf { it.exists() }?.let {
                FileEntry(type, it.absolutePath, it.name, it.isDirectory, if (it.isDirectory) 0L else it.length(), it.lastModified())
            }
        }
        StorageType.NAS_WEBDAV -> nas.stat(path)
        StorageType.REMOTE -> remote.stat(path)
        StorageType.SAF -> null
    }

    private suspend fun gList(type: StorageType, path: String): List<FileEntry> = when (type) {
        StorageType.LOCAL -> if (ShizukuBridge.isProtectedAndroidDir(path)) ShizukuBridge.listDir(path) else LocalStorage.listLocal(path)
        StorageType.NAS_WEBDAV -> nas.list(path)
        StorageType.REMOTE -> remote.list(path)
        StorageType.SAF -> emptyList()
    }

    private suspend fun gOpen(type: StorageType, path: String): InputStream = when (type) {
        StorageType.LOCAL -> if (ShizukuBridge.isProtectedAndroidDir(path)) ShizukuBridge.openInputStream(path) else FileInputStream(File(path))
        StorageType.NAS_WEBDAV -> {
            val res = nas.download(path)
            object : java.io.FilterInputStream(res.body!!.byteStream()) {
                override fun close() {
                    try { super.close() } finally { res.close() }
                }
            }
        }
        StorageType.REMOTE -> remote.openRead(path)
        StorageType.SAF -> throw IOException("SAF source not supported here")
    }

    /** [open] may be called again if the NAS retries an upload, so it must return a fresh stream each time. */
    private suspend fun gWrite(type: StorageType, path: String, size: Long, open: suspend () -> InputStream, onBytes: (Long) -> Unit) {
        when (type) {
            StorageType.LOCAL -> {
                val out = if (ShizukuBridge.isProtectedAndroidDir(path)) ShizukuBridge.openOutputStream(path)
                else File(path).also { it.parentFile?.mkdirs() }.outputStream()
                var sent = 0L
                open().use { input -> out.use { LocalStorage.copyStreamWithProgress(input, it) { d -> sent += d; onBytes(sent) } } }
            }
            StorageType.NAS_WEBDAV -> nas.upload(path, size, FileKind.mimeFromName(FilePaths.name(path)), onBytes, open)
            StorageType.REMOTE -> open().use { input -> remote.write(path, size, input, onBytes) }
            StorageType.SAF -> throw IOException("SAF destination not supported here")
        }
    }

    private suspend fun gMkdir(type: StorageType, path: String) {
        when (type) {
            StorageType.LOCAL -> if (ShizukuBridge.isProtectedAndroidDir(path)) {
                if (!ShizukuBridge.exists(path)) ShizukuBridge.mkdir(FilePaths.parent(path), FilePaths.name(path))
            } else {
                val f = File(path)
                if (!f.isDirectory && !f.mkdirs()) throw IOException("Could not create folder ${f.name}")
            }
            StorageType.NAS_WEBDAV -> nas.mkdirIfMissing(path)
            StorageType.REMOTE -> remote.mkdirIfMissing(path)
            StorageType.SAF -> throw IOException("SAF destination not supported here")
        }
    }

    private suspend fun gDelete(type: StorageType, entry: FileEntry) {
        when (type) {
            StorageType.LOCAL -> if (ShizukuBridge.isProtectedAndroidDir(entry.path)) ShizukuBridge.delete(entry.path) else LocalStorage.deleteLocal(entry.path)
            StorageType.NAS_WEBDAV -> nas.delete(entry.path)
            StorageType.REMOTE -> remote.delete(entry.path, entry.isDir)
            StorageType.SAF -> throw IOException("SAF not supported here")
        }
    }

    /** Picks the destination path for [name] in [destDir] under [conflict]; null = skip. */
    private suspend fun resolveStreamDest(type: StorageType, destDir: String, name: String, conflict: ConflictPolicy): String? {
        val direct = FilePaths.join(destDir, name)
        if (gStat(type, direct) == null) return direct
        return when (conflict) {
            ConflictPolicy.SKIP -> null
            ConflictPolicy.OVERWRITE -> direct
            ConflictPolicy.RENAME -> {
                val names = runCatching { gList(type, destDir).map { it.name }.toSet() }.getOrDefault(emptySet())
                FilePaths.join(destDir, FilePaths.nextAvailableName(name) { it in names })
            }
        }
    }

    /**
     * Files and whole folders between any two of: phone (incl. Shizuku folders), NAS, saved connections.
     * Bytes stream through the phone with live progress; a move inside one connection is a server-side rename.
     */
    private suspend fun transferStreaming(
        srcType: StorageType,
        srcPath: String,
        destType: StorageType,
        destDirPath: String,
        action: RuleAction,
        conflict: ConflictPolicy,
        meter: ProgressMeter,
    ): TransferOutcome {
        requireStreamable(srcType)
        requireStreamable(destType)
        if (destType == StorageType.REMOTE && RemotePaths.split(destDirPath).first.isEmpty()) {
            throw IOException("Open a connection folder in the other pane first")
        }
        meter.emit(0, 0, 0L, 0L, FilePaths.name(srcPath), phase = "Checking ${endpointName(srcType)}…", force = true)
        val src = gStat(srcType, srcPath) ?: throw IOException("Not found: ${FilePaths.name(srcPath)}")
        val name = FilePaths.safeName(src.name)
        val destPath = resolveStreamDest(destType, destDirPath, name, conflict)
            ?: return TransferOutcome.Skipped("Destination already exists")
        if (srcType == destType && RemotePaths.normalize(srcPath) == RemotePaths.normalize(destPath)) {
            return TransferOutcome.Skipped("Source and destination are identical")
        }

        // Move inside one connection: just rename on the server.
        if (action == RuleAction.MOVE && srcType == StorageType.REMOTE && destType == StorageType.REMOTE &&
            RemotePaths.split(srcPath).first == RemotePaths.split(destPath).first &&
            (conflict != ConflictPolicy.OVERWRITE || gStat(destType, destPath) == null)
        ) {
            meter.emit(0, 1, 0L, 0L, name, phase = "Moving on server…", force = true)
            remote.rename(srcPath, destPath)
            meter.emit(1, 1, 1L, 1L, name, force = true)
            return TransferOutcome.Completed(destPath, 1)
        }

        if (!src.isDir) {
            val total = src.size.coerceAtLeast(0L)
            meter.emit(0, 1, 0L, total, name, force = true)
            gWrite(destType, destPath, total, { gOpen(srcType, src.path) }) { sent ->
                meter.emit(0, 1, sent, total.coerceAtLeast(sent), name)
            }
            meter.emit(1, 1, total, total, name, force = true)
            if (action == RuleAction.MOVE) gDelete(srcType, src)
            return TransferOutcome.Completed(destPath, 1)
        }

        meter.emit(0, 0, 0L, 0L, name, phase = "Scanning folder…", force = true)
        val dirs = mutableListOf(destPath)
        val files = mutableListOf<Triple<FileEntry, String, Long>>() // (source, destination, size)
        var totalBytes = 0L
        suspend fun collect(dir: String, dest: String) {
            for (child in gList(srcType, dir)) {
                val childDest = FilePaths.join(dest, FilePaths.safeName(child.name))
                if (child.isDir) {
                    dirs += childDest
                    collect(child.path, childDest)
                } else {
                    files += Triple(child, childDest, child.size.coerceAtLeast(0L))
                    totalBytes += child.size.coerceAtLeast(0L)
                }
            }
        }
        collect(src.path, destPath)
        val totalFiles = files.size.coerceAtLeast(1)
        meter.emit(0, totalFiles, 0L, totalBytes, "Creating ${dirs.size} folder(s)…", force = true)
        for (d in dirs) gMkdir(destType, d)

        var doneFiles = 0
        var doneBytes = 0L
        for ((file, dest, size) in files) {
            meter.emit(doneFiles, totalFiles, doneBytes, totalBytes, file.name, force = true)
            gWrite(destType, dest, size, { gOpen(srcType, file.path) }) { sent ->
                meter.emit(doneFiles, totalFiles, doneBytes + sent, totalBytes.coerceAtLeast(doneBytes + sent), file.name)
            }
            doneBytes += size
            doneFiles++
            meter.emit(doneFiles, totalFiles, doneBytes, totalBytes.coerceAtLeast(doneBytes), file.name, force = doneFiles == totalFiles)
        }
        if (action == RuleAction.MOVE) gDelete(srcType, src)
        AppLog.i("Transfer", "Streamed folder '$name' ($doneFiles file(s)) $srcType -> $destType:$destPath")
        return TransferOutcome.Completed(destPath, doneFiles.coerceAtLeast(1))
    }

    /** Copies a NAS or connection file into the app cache so it can be opened or shared with other apps. */
    suspend fun stageForOpen(entry: FileEntry): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "remote_open").apply { mkdirs() }
        // Keep the cache small: drop staged files older than a day.
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }?.forEach { it.delete() }
        val out = File(dir, FilePaths.safeName(entry.name))
        gOpen(entry.storage, entry.path).use { inp -> out.outputStream().use { o -> inp.copyTo(o, 128 * 1024) } }
        out
    }

    /** Byte-accurate Local↔Local transfer when either source or destination is Shizuku-protected. */
    private suspend fun transferProtectedLocal(
        srcPath: String,
        destDirPath: String,
        action: RuleAction,
        conflict: ConflictPolicy,
        meter: ProgressMeter,
    ): TransferOutcome {
        val fileName = FilePaths.name(srcPath)
        val isDir = ShizukuBridge.isDirectory(srcPath)
        val destRoot = ShizukuBridge.resolveDestination(destDirPath, fileName, conflict)
            ?: return TransferOutcome.Skipped("Destination already exists")

        if (!isDir) {
            val totalSize = ShizukuBridge.fileLength(srcPath)
            meter.emit(0, 1, 0L, totalSize, fileName, force = true)
            var doneBytes = 0L
            ShizukuBridge.openInputStream(srcPath).use { inp ->
                ShizukuBridge.openOutputStream(destRoot).use { out ->
                    LocalStorage.copyStreamWithProgress(inp, out) { delta ->
                        doneBytes += delta
                        meter.emit(0, 1, doneBytes, totalSize, fileName)
                    }
                }
            }
            if (action == RuleAction.MOVE) ShizukuBridge.delete(srcPath)
            meter.emit(1, 1, totalSize, totalSize, fileName, force = true)
            return TransferOutcome.Completed(destRoot, 1)
        }

        meter.emit(0, 0, 0L, 0L, fileName, phase = "Scanning folder…", force = true)
        val dirs = mutableListOf(destRoot)
        val files = mutableListOf<Triple<String, String, Long>>() // (src, dst, size)
        var totalBytes = 0L

        suspend fun collect(sDir: String, dDir: String) {
            for (child in ShizukuBridge.listDir(sDir)) {
                val childDst = FilePaths.join(dDir, child.name)
                if (child.isDir) {
                    dirs += childDst
                    collect(child.path, childDst)
                } else {
                    files += Triple(child.path, childDst, child.size)
                    totalBytes += child.size
                }
            }
        }
        collect(srcPath, destRoot)

        for (d in dirs) {
            ShizukuBridge.mkdir(FilePaths.parent(d), FilePaths.name(d))
        }
        val totalFiles = files.size.coerceAtLeast(1)
        var doneFiles = 0
        var doneBytes = 0L
        meter.emit(0, totalFiles, 0L, totalBytes, fileName, force = true)

        for ((sFile, dFile, _) in files) {
            val name = FilePaths.name(sFile)
            ShizukuBridge.openInputStream(sFile).use { inp ->
                ShizukuBridge.openOutputStream(dFile).use { out ->
                    LocalStorage.copyStreamWithProgress(inp, out) { delta ->
                        doneBytes += delta
                        meter.emit(doneFiles, totalFiles, doneBytes, totalBytes, name)
                    }
                }
            }
            doneFiles++
            meter.emit(doneFiles, totalFiles, doneBytes, totalBytes, name, force = doneFiles == totalFiles)
        }
        if (action == RuleAction.MOVE) ShizukuBridge.delete(srcPath)
        return TransferOutcome.Completed(destRoot, doneFiles.coerceAtLeast(1))
    }

    private suspend fun uploadSingleLocalFileToNas(
        srcPath: String,
        destNasPath: String,
        srcProtected: Boolean,
        onBytesSent: ((Long) -> Unit)? = null,
    ) {
        val fileName = FilePaths.name(srcPath)
        val mime = FileKind.mimeFromName(fileName)
        if (srcProtected) {
            val size = ShizukuBridge.fileLength(srcPath)
            nas.upload(destNasPath, size, mime, onBytesSent) { ShizukuBridge.openInputStream(srcPath) }
        } else {
            val srcFile = File(srcPath)
            if (!srcFile.exists()) throw IOException("Source file missing: $srcPath")
            nas.upload(destNasPath, srcFile.length(), mime, onBytesSent) { FileInputStream(srcFile) }
        }
    }

    private suspend fun uploadLocalFolderToNas(
        srcDirPath: String,
        destNasDir: String,
        srcProtected: Boolean,
        meter: ProgressMeter,
    ): Int {
        meter.emit(0, 0, 0L, 0L, FilePaths.name(srcDirPath), phase = "Scanning folder…", force = true)
        val foldersToCreate = mutableListOf(destNasDir)
        val filesToUpload = mutableListOf<Triple<String, String, Long>>() // (localPath, nasPath, size)
        var totalBytes = 0L

        suspend fun collect(localDir: String, nasDir: String) {
            val children = if (srcProtected) ShizukuBridge.listDir(localDir) else LocalStorage.listLocal(localDir)
            for (child in children) {
                val childNasPath = FilePaths.join(nasDir, child.name)
                if (child.isDir) {
                    foldersToCreate += childNasPath
                    collect(child.path, childNasPath)
                } else {
                    filesToUpload += Triple(child.path, childNasPath, child.size)
                    totalBytes += child.size
                }
            }
        }

        collect(srcDirPath, destNasDir)
        val totalFiles = filesToUpload.size.coerceAtLeast(1)
        meter.emit(0, totalFiles, 0L, totalBytes, "Creating ${foldersToCreate.size} folder(s)…", force = true)

        nas.mkdirs(destNasDir)
        for (folder in foldersToCreate) {
            nas.mkdirIfMissing(folder)
        }

        var doneFiles = 0
        var completedBytes = 0L
        for ((localFile, nasDest, fileSize) in filesToUpload) {
            val name = FilePaths.name(localFile)
            meter.emit(doneFiles, totalFiles, completedBytes, totalBytes, name, force = true)
            uploadSingleLocalFileToNas(localFile, nasDest, srcProtected) { sentForFile ->
                meter.emit(doneFiles, totalFiles, completedBytes + sentForFile, totalBytes, name)
            }
            completedBytes += fileSize
            doneFiles++
            meter.emit(doneFiles, totalFiles, completedBytes, totalBytes, name, force = true)
        }
        return doneFiles
    }

    private suspend fun downloadSingleNasFileToLocal(
        srcNasPath: String,
        destDirPath: String,
        fileName: String,
        dstProtected: Boolean,
        conflict: ConflictPolicy,
        onChunk: ((Long) -> Unit)? = null,
    ): String? {
        if (dstProtected) {
            val dstPath = ShizukuBridge.resolveDestination(destDirPath, fileName, conflict) ?: return null
            nas.download(srcNasPath).use { res ->
                res.body!!.byteStream().use { input ->
                    ShizukuBridge.openOutputStream(dstPath).use { output ->
                        LocalStorage.copyStreamWithProgress(input, output) { onChunk?.invoke(it) }
                    }
                }
            }
            return dstPath
        } else {
            val dstFile = LocalStorage.resolveLocalDestination(File(destDirPath), fileName, conflict) ?: return null
            nas.download(srcNasPath).use { res ->
                res.body!!.byteStream().use { input ->
                    dstFile.outputStream().use { output ->
                        LocalStorage.copyStreamWithProgress(input, output) { onChunk?.invoke(it) }
                    }
                }
            }
            return dstFile.absolutePath
        }
    }

    private suspend fun downloadNasFolderToLocal(
        srcNasDir: String,
        destLocalRoot: String,
        dstProtected: Boolean,
        meter: ProgressMeter,
    ): Int {
        meter.emit(0, 0, 0L, 0L, FilePaths.name(srcNasDir), phase = "Scanning NAS folder…", force = true)
        val dirs = mutableListOf(destLocalRoot)
        val files = mutableListOf<Triple<String, String, Long>>() // (nasPath, localParentDir, size)
        var totalBytes = 0L

        suspend fun collect(nasDir: String, localDir: String) {
            for (child in nas.list(nasDir)) {
                val safe = FilePaths.safeName(child.name)
                if (child.isDir) {
                    val subLocal = FilePaths.join(localDir, safe)
                    dirs += subLocal
                    collect(child.path, subLocal)
                } else {
                    files += Triple(child.path, localDir, child.size.coerceAtLeast(0L))
                    totalBytes += child.size.coerceAtLeast(0L)
                }
            }
        }

        collect(srcNasDir, destLocalRoot)
        for (d in dirs) {
            if (dstProtected) ShizukuBridge.mkdir(FilePaths.parent(d), FilePaths.name(d))
            else File(d).mkdirs()
        }

        val totalFiles = files.size.coerceAtLeast(1)
        var doneFiles = 0
        var doneBytes = 0L
        meter.emit(0, totalFiles, 0L, totalBytes, FilePaths.name(srcNasDir), force = true)

        for ((nasFile, localParent, _) in files) {
            val name = FilePaths.safeName(FilePaths.name(nasFile))
            meter.emit(doneFiles, totalFiles, doneBytes, totalBytes, name, force = true)
            downloadSingleNasFileToLocal(nasFile, localParent, name, dstProtected, ConflictPolicy.OVERWRITE) { delta ->
                doneBytes += delta
                meter.emit(doneFiles, totalFiles, doneBytes, totalBytes.coerceAtLeast(doneBytes), name)
            }
            doneFiles++
            meter.emit(doneFiles, totalFiles, doneBytes, totalBytes.coerceAtLeast(doneBytes), name, force = true)
        }
        return doneFiles
    }

    private suspend fun copySingleLocalFileToSaf(
        srcPath: String,
        tree: DocumentFile,
        fileName: String,
        srcProtected: Boolean,
        conflict: ConflictPolicy,
        onChunk: ((Long) -> Unit)? = null,
    ): String? {
        val existing = tree.findFile(fileName)
        val targetName = when {
            existing == null -> fileName
            conflict == ConflictPolicy.SKIP -> return null
            conflict == ConflictPolicy.OVERWRITE -> {
                existing.delete()
                fileName
            }
            else -> FilePaths.nextAvailableName(fileName) { tree.findFile(it) != null }
        }
        val created = tree.createFile(FileKind.mimeFromName(targetName), targetName)
            ?: throw IOException("Could not create $targetName in SAF folder")
        val inputStream = if (srcProtected) ShizukuBridge.openInputStream(srcPath) else FileInputStream(File(srcPath))
        inputStream.use { inp ->
            ctx.contentResolver.openOutputStream(created.uri)?.use { out ->
                LocalStorage.copyStreamWithProgress(inp, out) { onChunk?.invoke(it) }
            } ?: throw IOException("Could not open SAF output stream")
        }
        return created.uri.toString()
    }

    private suspend fun copyLocalFolderToSaf(
        srcDirPath: String,
        destDirDoc: DocumentFile,
        srcProtected: Boolean,
        meter: ProgressMeter,
    ): Int {
        meter.emit(0, 0, 0L, 0L, FilePaths.name(srcDirPath), phase = "Scanning folder…", force = true)
        var totalFiles = 0
        var totalBytes = 0L
        suspend fun scan(dir: String) {
            val children = if (srcProtected) ShizukuBridge.listDir(dir) else LocalStorage.listLocal(dir)
            for (c in children) {
                if (c.isDir) scan(c.path) else {
                    totalFiles++
                    totalBytes += c.size
                }
            }
        }
        scan(srcDirPath)

        var doneFiles = 0
        var doneBytes = 0L
        suspend fun walk(localDir: String, docDir: DocumentFile) {
            val children = if (srcProtected) ShizukuBridge.listDir(localDir) else LocalStorage.listLocal(localDir)
            for (child in children) {
                if (child.isDir) {
                    val subDoc = docDir.findFile(child.name)?.takeIf { it.isDirectory }
                        ?: docDir.createDirectory(child.name)
                        ?: throw IOException("Could not create SAF folder ${child.name}")
                    walk(child.path, subDoc)
                } else {
                    meter.emit(doneFiles, totalFiles.coerceAtLeast(1), doneBytes, totalBytes, child.name, force = true)
                    copySingleLocalFileToSaf(child.path, docDir, child.name, srcProtected, ConflictPolicy.OVERWRITE) { delta ->
                        doneBytes += delta
                        meter.emit(doneFiles, totalFiles.coerceAtLeast(1), doneBytes, totalBytes, child.name)
                    }
                    doneFiles++
                    meter.emit(doneFiles, totalFiles.coerceAtLeast(1), doneBytes, totalBytes, child.name, force = true)
                }
            }
        }
        walk(srcDirPath, destDirDoc)
        return doneFiles
    }

    private suspend fun resolveNasDest(destDirPath: String, fileName: String, conflict: ConflictPolicy): String? {
        val normDir = FilePaths.normalizeDav(destDirPath)
        val direct = FilePaths.join(normDir, fileName)
        if (!nas.exists(direct)) return direct
        return when (conflict) {
            ConflictPolicy.SKIP -> null
            ConflictPolicy.OVERWRITE -> direct
            ConflictPolicy.RENAME -> {
                val existingNames = runCatching { nas.list(normDir).map { it.name }.toSet() }.getOrDefault(emptySet())
                val next = FilePaths.nextAvailableName(fileName) { it in existingNames }
                FilePaths.join(normDir, next)
            }
        }
    }
}

/** Folder name an archive extracts into: `photos.zip` -> `photos`, `src.tar.gz` -> `src`, `game.part1.rar` -> `game`. */
fun extractFolderName(archiveName: String): String {
    var n = FilePaths.name(archiveName)
    val lower = n.lowercase()
    for (suffix in listOf(".tar.gz", ".tar.bz2", ".tar.xz")) {
        if (lower.endsWith(suffix)) return n.dropLast(suffix.length).ifBlank { n }
    }
    n = FilePaths.baseName(n)
    return n.replace(Regex("""\.part0*1$""", RegexOption.IGNORE_CASE), "").ifBlank { n }
}

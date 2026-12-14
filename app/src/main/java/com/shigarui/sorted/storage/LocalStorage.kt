package com.shigarui.sorted.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.content.FileProvider
import com.shigarui.sorted.data.ConflictPolicy
import com.shigarui.sorted.data.StorageType
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Local filesystem and SAF operations. */
object LocalStorage {

    fun defaultRoot(): String = Environment.getExternalStorageDirectory().absolutePath

    fun listLocal(dirPath: String): List<FileEntry> {
        val dir = File(dirPath)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        val children = dir.listFiles() ?: return emptyList()
        return children.map { f ->
            FileEntry(
                storage = StorageType.LOCAL,
                path = f.absolutePath,
                name = f.name,
                isDir = f.isDirectory,
                size = if (f.isDirectory) 0L else f.length(),
                modifiedMs = f.lastModified(),
            )
        }
    }

    /** Every file under [dirPath] (see [RecursiveWalk] for the depth limit and the trash skip). */
    fun listLocalRecursive(dirPath: String, maxDepth: Int = RecursiveWalk.MAX_DEPTH): List<FileEntry> {
        val out = mutableListOf<FileEntry>()
        fun walk(dir: File, depth: Int) {
            if (depth > maxDepth) return
            val children = dir.listFiles() ?: return
            for (f in children) {
                if (f.isDirectory) {
                    if (!RecursiveWalk.skipFolder(f.name)) walk(f, depth + 1)
                } else {
                    out += FileEntry(
                        storage = StorageType.LOCAL,
                        path = f.absolutePath,
                        name = f.name,
                        isDir = false,
                        size = f.length(),
                        modifiedMs = f.lastModified(),
                    )
                }
            }
        }
        walk(File(dirPath), 0)
        return out
    }

    private val childColumns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)

    /** Read the whole listing in one provider call, including nested documents under the original grant. */
    fun listSaf(ctx: Context, treeUriString: String, localParent: String? = null): List<FileEntry> {
        val tree = Uri.parse(treeUriString)
        val parent = if (tree.pathSegments.size == 2 && tree.pathSegments[0] == "tree") DocumentsContract.getTreeDocumentId(tree)
            else DocumentsContract.getDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        val cursor = ctx.contentResolver.query(children, childColumns, null, null, null)
            ?: throw IOException("SAF folder unavailable")
        return cursor.use {
            readSafChildren(it, localParent) { id -> DocumentsContract.buildDocumentUriUsingTree(tree, id).toString() }
        }
    }

    internal fun readSafChildren(cursor: android.database.Cursor, localParent: String?, childUri: (String) -> String): List<FileEntry> {
        val id = cursor.getColumnIndexOrThrow(Document.COLUMN_DOCUMENT_ID)
        val name = cursor.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME)
        val type = cursor.getColumnIndexOrThrow(Document.COLUMN_MIME_TYPE)
        val size = cursor.getColumnIndex(Document.COLUMN_SIZE)
        val modified = cursor.getColumnIndex(Document.COLUMN_LAST_MODIFIED)
        fun number(column: Int) = if (column < 0 || cursor.isNull(column)) 0L else cursor.getLong(column)
        return buildList {
            while (cursor.moveToNext()) {
                val n = cursor.getString(name) ?: continue
                val documentId = cursor.getString(id) ?: continue
                val mime = cursor.getString(type)
                val dir = mime == Document.MIME_TYPE_DIR
                val uri = if (localParent == null) childUri(documentId) else null
                add(FileEntry(
                    storage = if (uri == null) StorageType.LOCAL else StorageType.SAF,
                    path = uri ?: "$localParent/$n",
                    name = n,
                    isDir = dir,
                    size = if (dir) 0L else number(size),
                    modifiedMs = number(modified),
                    mimeType = if (dir) null else mime,
                    uriString = uri,
                ))
            }
        }
    }

    fun mkdirLocal(parentPath: String, name: String): File {
        val clean = FilePaths.safeName(name)
        val target = File(parentPath, clean)
        if (!target.exists() && !target.mkdirs()) {
            throw IOException("Could not create folder $clean")
        }
        return target
    }

    fun createEmptyFileLocal(parentPath: String, name: String): File {
        val clean = FilePaths.safeName(name)
        val target = File(parentPath, clean)
        if (!target.createNewFile()) throw IOException("File already exists: $clean")
        return target
    }

    fun renameLocal(path: String, newName: String): File {
        val src = File(path)
        val clean = FilePaths.safeName(newName)
        val dst = File(src.parentFile, clean)
        if (dst.exists()) throw IOException("Already exists: $clean")
        if (!src.renameTo(dst)) throw IOException("Could not rename ${src.name}")
        return dst
    }

    fun deleteLocal(path: String) {
        val target = File(path)
        if (!target.exists()) return
        val ok = if (target.isDirectory) target.deleteRecursively() else target.delete()
        if (!ok) throw IOException("Could not delete ${target.name}")
    }

    fun resolveLocalDestination(destDir: File, fileName: String, conflict: ConflictPolicy): File? {
        if (!destDir.exists() && !destDir.mkdirs()) {
            throw IOException("Could not create destination folder ${destDir.absolutePath}")
        }
        val direct = File(destDir, fileName)
        if (!direct.exists()) return direct
        return when (conflict) {
            ConflictPolicy.SKIP -> null
            ConflictPolicy.OVERWRITE -> direct
            ConflictPolicy.RENAME -> {
                val chosen = FilePaths.nextAvailableName(fileName) { File(destDir, it).exists() }
                File(destDir, chosen)
            }
        }
    }

    fun copyStreamWithProgress(input: InputStream, output: OutputStream, onChunk: (Long) -> Unit): Long {
        val buf = ByteArray(128 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (n > 0) {
                output.write(buf, 0, n)
                total += n
                onChunk(n.toLong())
            }
        }
        return total
    }

    /** FAT32 drives can't hold a file of 4 GB or more; say so instead of a bare "File too large". */
    internal fun fatLimitHint(e: IOException, size: Long): IOException =
        if (size >= FAT32_MAX_FILE && (e.message?.contains("too large", ignoreCase = true) == true ||
                e.message?.contains("EFBIG", ignoreCase = true) == true)
        ) IOException("This file is 4 GB or more and the drive is probably FAT32, which can't hold it. Format the drive as exFAT, or keep this file on the phone.", e)
        else e

    private const val FAT32_MAX_FILE = 4L * 1024 * 1024 * 1024 - 1

    /** Copies a local file or directory into [destDirPath]. Returns the created file or null if skipped. */
    fun copyLocal(
        srcPath: String,
        destDirPath: String,
        conflict: ConflictPolicy = ConflictPolicy.RENAME,
        onFileProgress: ((doneFiles: Int, totalFiles: Int, bytesDone: Long, totalBytes: Long, currentName: String) -> Unit)? = null,
    ): File? {
        val src = File(srcPath)
        if (!src.exists()) throw IOException("Source does not exist: ${src.name}")
        val dst = resolveLocalDestination(File(destDirPath), src.name, conflict) ?: return null
        if (src.absolutePath == dst.absolutePath) return dst
        if (src.isDirectory) {
            val files = mutableListOf<Pair<File, File>>()
            val dirs = mutableListOf(dst)
            var totalBytes = 0L
            fun collect(s: File, d: File) {
                s.listFiles()?.forEach { child ->
                    val out = File(d, child.name)
                    if (child.isDirectory) {
                        dirs += out
                        collect(child, out)
                    } else {
                        files += child to out
                        totalBytes += child.length()
                    }
                }
            }
            collect(src, dst)
            dirs.forEach { if (!it.exists()) it.mkdirs() }
            val totalFiles = files.size.coerceAtLeast(1)
            var doneFiles = 0
            var bytesDone = 0L
            onFileProgress?.invoke(0, totalFiles, 0L, totalBytes, src.name)
            for ((sFile, dFile) in files) {
                dFile.parentFile?.mkdirs()
                sFile.inputStream().use { inp ->
                    dFile.outputStream().use { out ->
                        copyStreamWithProgress(inp, out) { delta ->
                            bytesDone += delta
                            onFileProgress?.invoke(doneFiles, totalFiles, bytesDone, totalBytes, sFile.name)
                        }
                    }
                }
                dFile.setLastModified(sFile.lastModified())
                doneFiles++
                onFileProgress?.invoke(doneFiles, totalFiles, bytesDone, totalBytes, sFile.name)
            }
        } else {
            if (dst.exists() && conflict == ConflictPolicy.OVERWRITE) dst.delete()
            val totalBytes = src.length()
            var bytesDone = 0L
            onFileProgress?.invoke(0, 1, 0L, totalBytes, src.name)
            try {
                src.inputStream().use { input ->
                    dst.outputStream().use { output ->
                        copyStreamWithProgress(input, output) { delta ->
                            bytesDone += delta
                            onFileProgress?.invoke(0, 1, bytesDone, totalBytes, src.name)
                        }
                    }
                }
            } catch (e: Throwable) {
                // Don't leave a half-written copy behind (cancel, drive pulled out, full drive, FAT32 4 GB limit).
                runCatching { dst.delete() }
                throw if (e is IOException) fatLimitHint(e, totalBytes) else e
            }
            dst.setLastModified(src.lastModified())
            onFileProgress?.invoke(1, 1, totalBytes, totalBytes, src.name)
        }
        return dst
    }

    /** Moves a local file or directory into [destDirPath] (fast atomic rename when possible, else copy+delete). */
    fun moveLocal(
        srcPath: String,
        destDirPath: String,
        conflict: ConflictPolicy = ConflictPolicy.RENAME,
        onFileProgress: ((doneFiles: Int, totalFiles: Int, bytesDone: Long, totalBytes: Long, currentName: String) -> Unit)? = null,
    ): File? {
        val src = File(srcPath)
        if (!src.exists()) throw IOException("Source does not exist: ${src.name}")
        val destDir = File(destDirPath)
        if (src.parentFile?.absolutePath == destDir.absolutePath) return src
        val dst = resolveLocalDestination(destDir, src.name, conflict) ?: return null
        if (dst.exists() && conflict == ConflictPolicy.OVERWRITE) {
            if (dst.isDirectory) dst.deleteRecursively() else dst.delete()
        }
        if (src.renameTo(dst)) {
            val sz = if (dst.isDirectory) 0L else dst.length()
            onFileProgress?.invoke(1, 1, sz, sz, dst.name)
            return dst
        }
        // Fallback across mount points
        val copied = copyLocal(srcPath, destDirPath, conflict, onFileProgress) ?: return null
        deleteLocal(srcPath)
        return copied
    }

    fun zipLocal(sourcePaths: List<String>, destZipPath: String): File {
        val outFile = File(destZipPath)
        outFile.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
            fun add(file: File, basePrefix: String) {
                val entryName = if (basePrefix.isEmpty()) file.name else "$basePrefix/${file.name}"
                if (file.isDirectory) {
                    val children = file.listFiles() ?: emptyArray()
                    if (children.isEmpty()) {
                        zos.putNextEntry(ZipEntry("$entryName/"))
                        zos.closeEntry()
                    } else {
                        children.forEach { add(it, entryName) }
                    }
                } else {
                    zos.putNextEntry(ZipEntry(entryName))
                    BufferedInputStream(FileInputStream(file)).use { it.copyTo(zos, 64 * 1024) }
                    zos.closeEntry()
                }
            }
            sourcePaths.map { File(it) }.filter { it.exists() }.forEach { add(it, "") }
        }
        return outFile
    }

    fun unzipLocal(zipPath: String, destDirPath: String): Int {
        val destDir = File(destDirPath).apply { mkdirs() }
        val canonicalDest = destDir.canonicalPath + File.separator
        var count = 0
        ZipInputStream(BufferedInputStream(FileInputStream(zipPath))).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val out = File(destDir, entry.name)
                // Guard against Zip Slip path traversal
                if (!out.canonicalPath.startsWith(canonicalDest)) {
                    throw IOException("Blocked unsafe zip entry: ${entry.name}")
                }
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    BufferedOutputStream(FileOutputStream(out)).use { zis.copyTo(it, 64 * 1024) }
                    count++
                }
                zis.closeEntry()
            }
        }
        return count
    }

    fun searchLocal(rootPath: String, query: SearchQuery, maxResults: Int = 500): List<FileEntry> {
        if (query.isEmpty) return emptyList()
        val results = mutableListOf<FileEntry>()
        fun walk(dir: File, depth: Int) {
            if (depth > 8 || results.size >= maxResults) return
            val children = dir.listFiles() ?: return
            for (f in children) {
                if (results.size >= maxResults) return
                val isDir = f.isDirectory
                val entry = FileEntry(
                    storage = StorageType.LOCAL,
                    path = f.absolutePath,
                    name = f.name,
                    isDir = isDir,
                    size = if (isDir) 0L else f.length(),
                    modifiedMs = f.lastModified(),
                )
                if (query.matches(entry)) results += entry
                if (f.isDirectory && !f.name.startsWith(".")) {
                    walk(f, depth + 1)
                }
            }
        }
        walk(File(rootPath), 0)
        return results
    }

    fun computeFolderStats(path: String): Pair<Int, Long> {
        val root = File(path)
        if (!root.exists()) return 0 to 0L
        if (!root.isDirectory) return 1 to root.length()
        var files = 0
        var bytes = 0L
        fun walk(d: File, depth: Int) {
            if (depth > 10) return
            d.listFiles()?.forEach { f ->
                if (f.isDirectory) walk(f, depth + 1) else {
                    files++
                    bytes += f.length()
                }
            }
        }
        walk(root, 0)
        return files to bytes
    }

    fun openLocalFile(ctx: Context, entry: FileEntry) {
        val file = File(entry.path)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, entry.mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(Intent.createChooser(intent, "Open ${entry.name}"))
    }

    fun shareLocalFile(ctx: Context, entry: FileEntry) {
        val file = File(entry.path)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = entry.mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, entry.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(Intent.createChooser(intent, "Share ${entry.name}"))
    }
}

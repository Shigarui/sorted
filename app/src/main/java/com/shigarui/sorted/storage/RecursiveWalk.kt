package com.shigarui.sorted.storage

/**
 * Lists every file under a folder, one folder at a time, for storages that only list one level
 * (NAS, connections, picked SAF folders) and for phone storage. Used by rules with "Include subfolders".
 *
 * - Goes [MAX_DEPTH] levels deep (enough for any real folder tree; stops symlink loops).
 * - Never walks into Sorted's own trash (`.SortedTrash`), so a "delete all files" rule can't empty it.
 * - Stops after [maxFolders] folders so a rule on a huge share can't run forever.
 * - A folder that fails to list is skipped (the rest still runs).
 * Folders themselves are never returned: rules only act on files.
 */
object RecursiveWalk {
    const val MAX_DEPTH = 32
    const val MAX_FOLDERS = 20_000

    fun skipFolder(name: String): Boolean = name == Trash.DIR_NAME

    suspend fun files(
        rootPath: String,
        maxDepth: Int = MAX_DEPTH,
        maxFolders: Int = MAX_FOLDERS,
        listOne: suspend (String) -> List<FileEntry>,
    ): List<FileEntry> {
        val out = ArrayList<FileEntry>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.addLast(rootPath to 0)
        var folders = 0
        while (queue.isNotEmpty() && folders < maxFolders) {
            val (dir, depth) = queue.removeFirst()
            folders++
            val children = try {
                listOne(dir)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (depth == 0) throw e // the rule's own folder must list, or the caller logs it
                continue
            }
            for (c in children) {
                if (c.isDir) {
                    if (depth < maxDepth && !skipFolder(c.name)) queue.addLast(c.path to depth + 1)
                } else {
                    out += c
                }
            }
        }
        return out
    }
}

package com.maestrogen.core.diff

import kotlinx.serialization.Serializable

@Serializable
data class DiffFile(
    val path: String,
    val status: FileStatus,
    val hunks: List<DiffHunk> = emptyList(),
    val oldPath: String? = null // for renames
) {
    val addedLines: Int get() = hunks.sumOf { it.addedLines }
    val removedLines: Int get() = hunks.sumOf { it.removedLines }
    val extension: String get() = path.substringAfterLast('.', "")
    val fileName: String get() = path.substringAfterLast('/')
}

@Serializable
enum class FileStatus {
    ADDED, MODIFIED, DELETED, RENAMED
}

@Serializable
data class DiffHunk(
    val header: String,
    val content: String,
    val addedLines: Int,
    val removedLines: Int
)

object DiffParser {

    fun parse(unifiedDiff: String): List<DiffFile> {
        if (unifiedDiff.isBlank()) return emptyList()

        val files = mutableListOf<DiffFile>()
        val diffBlocks = unifiedDiff.split(Regex("(?=^diff --git )", RegexOption.MULTILINE))
            .filter { it.isNotBlank() }

        for (block in diffBlocks) {
            parseDiffBlock(block)?.let { files.add(it) }
        }

        return files
    }

    private fun parseDiffBlock(block: String): DiffFile? {
        val lines = block.lines()
        if (lines.isEmpty()) return null

        // Parse header: diff --git a/path b/path
        val headerMatch = Regex("^diff --git a/(.+) b/(.+)").find(lines[0]) ?: return null
        val oldPath = headerMatch.groupValues[1]
        val newPath = headerMatch.groupValues[2]

        // Determine status
        var status = FileStatus.MODIFIED
        var renamedFrom: String? = null

        for (line in lines) {
            when {
                line.startsWith("new file mode") -> status = FileStatus.ADDED
                line.startsWith("deleted file mode") -> status = FileStatus.DELETED
                line.startsWith("rename from ") -> {
                    status = FileStatus.RENAMED
                    renamedFrom = line.removePrefix("rename from ")
                }
            }
        }

        // Parse hunks
        val hunks = mutableListOf<DiffHunk>()
        var currentHunkHeader = ""
        val currentHunkContent = StringBuilder()
        var addedCount = 0
        var removedCount = 0
        var inHunk = false

        for (line in lines) {
            if (line.startsWith("@@")) {
                if (inHunk) {
                    hunks.add(DiffHunk(currentHunkHeader, currentHunkContent.toString(), addedCount, removedCount))
                }
                currentHunkHeader = line
                currentHunkContent.clear()
                addedCount = 0
                removedCount = 0
                inHunk = true
            } else if (inHunk) {
                currentHunkContent.appendLine(line)
                when {
                    line.startsWith("+") && !line.startsWith("+++") -> addedCount++
                    line.startsWith("-") && !line.startsWith("---") -> removedCount++
                }
            }
        }

        if (inHunk) {
            hunks.add(DiffHunk(currentHunkHeader, currentHunkContent.toString(), addedCount, removedCount))
        }

        return DiffFile(
            path = newPath,
            status = status,
            hunks = hunks,
            oldPath = if (status == FileStatus.RENAMED) renamedFrom else null
        )
    }
}

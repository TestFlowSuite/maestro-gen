package com.maestrogen.core.util

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.extension
import kotlin.io.path.readText
import kotlin.io.path.writeText

object FileHelpers {

    fun readFileIfExists(path: Path): String? =
        if (path.exists()) path.readText() else null

    fun writeFile(path: Path, content: String) {
        Files.createDirectories(path.parent)
        path.writeText(content)
    }

    fun findFilesWithExtension(root: Path, extension: String): List<Path> =
        Files.walk(root)
            .filter { it.extension == extension }
            .toList()

    fun findMaestroTests(root: Path): List<Path> {
        val maestroDir = root.resolve(".maestro")
        if (!maestroDir.exists()) return emptyList()
        return Files.walk(maestroDir)
            .filter { it.extension == "yaml" || it.extension == "yml" }
            .toList()
    }

    fun estimateTokenCount(text: String): Int = text.length / 4

    val BUILD_ARTIFACT_PATTERNS = setOf(
        "build/", "bin/", ".gradle/", ".idea/",
        "*.apk", "*.aab", "*.dex", "*.class",
        "gradle-wrapper.jar"
    )

    val LOCKFILE_PATTERNS = setOf(
        "gradle.lockfile", "*.lock",
        "package-lock.json", "yarn.lock"
    )

    val IMAGE_PATTERNS = setOf(
        "*.png", "*.jpg", "*.jpeg", "*.gif", "*.svg",
        "*.webp", "*.ico", "*.bmp"
    )

    fun shouldExcludeFile(path: String): Boolean {
        val normalizedPath = path.replace('\\', '/')
        return BUILD_ARTIFACT_PATTERNS.any { pattern ->
            matchesPattern(normalizedPath, pattern)
        } || LOCKFILE_PATTERNS.any { pattern ->
            matchesPattern(normalizedPath, pattern)
        } || IMAGE_PATTERNS.any { pattern ->
            matchesPattern(normalizedPath, pattern)
        }
    }

    private fun matchesPattern(path: String, pattern: String): Boolean = when {
        pattern.endsWith("/") -> path.contains("/$pattern") || path.startsWith(pattern)
        pattern.startsWith("*.") -> path.endsWith(pattern.removePrefix("*"))
        else -> path.endsWith("/$pattern") || path == pattern
    }
}

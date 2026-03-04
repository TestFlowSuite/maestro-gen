package com.maestrogen.core.git

import com.maestrogen.core.util.MaestroGenException
import org.slf4j.LoggerFactory
import java.io.File
import java.nio.file.Path
import java.util.concurrent.TimeUnit

class CliGitOperations(private val repoPath: Path) : GitOperations {

    private val logger = LoggerFactory.getLogger(CliGitOperations::class.java)

    override fun getDiff(baseRef: String, headRef: String): String {
        return runGit("diff", baseRef, headRef)
    }

    override fun getFileContent(ref: String, filePath: String): String? {
        return try {
            runGit("show", "$ref:$filePath")
        } catch (e: Exception) {
            null
        }
    }

    override fun listFiles(ref: String): List<String> {
        return runGit("ls-tree", "-r", "--name-only", ref)
            .lines()
            .filter { it.isNotBlank() }
    }

    override fun getCurrentBranch(): String {
        return runGit("rev-parse", "--abbrev-ref", "HEAD").trim()
    }

    override fun createBranch(branchName: String) {
        runGit("branch", branchName)
    }

    override fun checkout(branchName: String) {
        runGit("checkout", branchName)
    }

    override fun add(paths: List<String>) {
        runGit("add", *paths.toTypedArray())
    }

    override fun commit(message: String) {
        runGit("commit", "-m", message)
    }

    override fun push(remote: String, branchName: String?) {
        if (branchName != null) {
            runGit("push", "-u", remote, branchName)
        } else {
            runGit("push", remote)
        }
    }

    override fun createPr(title: String, body: String, baseBranch: String): String {
        return runCommand(
            "gh", "pr", "create",
            "--title", title,
            "--body", body,
            "--base", baseBranch
        ).trim()
    }

    override fun getRepoRoot(): Path {
        return Path.of(runGit("rev-parse", "--show-toplevel").trim())
    }

    override fun close() {
        // No resources to release for CLI operations
    }

    private fun runGit(vararg args: String): String {
        return runCommand("git", *args)
    }

    private fun runCommand(vararg command: String): String {
        logger.debug("Running: {}", command.joinToString(" "))
        val process = ProcessBuilder(*command)
            .directory(repoPath.toFile())
            .redirectErrorStream(false)
            .start()

        val stdout = process.inputStream.bufferedReader().readText()
        val stderr = process.errorStream.bufferedReader().readText()

        val exited = process.waitFor(60, TimeUnit.SECONDS)
        if (!exited) {
            process.destroyForcibly()
            throw MaestroGenException.GitError("Command timed out: ${command.joinToString(" ")}")
        }

        if (process.exitValue() != 0) {
            throw MaestroGenException.GitError(
                "Command failed (exit ${process.exitValue()}): ${command.joinToString(" ")}\n$stderr"
            )
        }

        return stdout
    }
}

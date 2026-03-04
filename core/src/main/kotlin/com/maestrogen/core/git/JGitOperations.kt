package com.maestrogen.core.git

import com.maestrogen.core.util.MaestroGenException
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.storage.file.FileRepositoryBuilder
import org.eclipse.jgit.treewalk.TreeWalk
import org.slf4j.LoggerFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Path

class JGitOperations(repoPath: Path) : GitOperations {

    private val logger = LoggerFactory.getLogger(JGitOperations::class.java)
    private val repository: Repository
    private val git: Git

    init {
        try {
            repository = FileRepositoryBuilder()
                .setGitDir(repoPath.resolve(".git").toFile())
                .readEnvironment()
                .findGitDir()
                .build()
            git = Git(repository)
        } catch (e: Exception) {
            throw MaestroGenException.GitError("Failed to open repository at $repoPath", e)
        }
    }

    override fun getDiff(baseRef: String, headRef: String): String {
        return try {
            val baseId = resolveRef(baseRef)
            val headId = resolveRef(headRef)

            val revWalk = RevWalk(repository)
            val baseCommit = revWalk.parseCommit(baseId)
            val headCommit = revWalk.parseCommit(headId)

            val outputStream = ByteArrayOutputStream()
            val formatter = DiffFormatter(outputStream)
            formatter.setRepository(repository)
            formatter.format(baseCommit.tree, headCommit.tree)
            formatter.flush()

            outputStream.toString("UTF-8")
        } catch (e: MaestroGenException) {
            throw e
        } catch (e: Exception) {
            throw MaestroGenException.GitError("Failed to compute diff between $baseRef and $headRef", e)
        }
    }

    override fun getFileContent(ref: String, filePath: String): String? {
        return try {
            val commitId = resolveRef(ref)
            val revWalk = RevWalk(repository)
            val commit = revWalk.parseCommit(commitId)

            val treeWalk = TreeWalk.forPath(repository, filePath, commit.tree) ?: return null
            val objectId = treeWalk.getObjectId(0)
            val loader = repository.open(objectId)
            String(loader.bytes, Charsets.UTF_8)
        } catch (e: Exception) {
            logger.debug("Failed to read file {} at ref {}: {}", filePath, ref, e.message)
            null
        }
    }

    override fun listFiles(ref: String): List<String> {
        return try {
            val commitId = resolveRef(ref)
            val revWalk = RevWalk(repository)
            val commit = revWalk.parseCommit(commitId)

            val treeWalk = TreeWalk(repository)
            treeWalk.addTree(commit.tree)
            treeWalk.isRecursive = true

            val files = mutableListOf<String>()
            while (treeWalk.next()) {
                files.add(treeWalk.pathString)
            }
            files
        } catch (e: Exception) {
            throw MaestroGenException.GitError("Failed to list files at ref $ref", e)
        }
    }

    override fun getCurrentBranch(): String {
        return try {
            repository.branch ?: "HEAD"
        } catch (e: Exception) {
            throw MaestroGenException.GitError("Failed to get current branch", e)
        }
    }

    override fun createBranch(branchName: String) {
        try {
            git.branchCreate().setName(branchName).call()
        } catch (e: Exception) {
            throw MaestroGenException.GitError("Failed to create branch $branchName", e)
        }
    }

    override fun checkout(branchName: String) {
        try {
            git.checkout().setName(branchName).call()
        } catch (e: Exception) {
            throw MaestroGenException.GitError("Failed to checkout branch $branchName", e)
        }
    }

    override fun add(paths: List<String>) {
        try {
            val addCommand = git.add()
            paths.forEach { addCommand.addFilepattern(it) }
            addCommand.call()
        } catch (e: Exception) {
            throw MaestroGenException.GitError("Failed to stage files", e)
        }
    }

    override fun commit(message: String) {
        try {
            git.commit().setMessage(message).call()
        } catch (e: Exception) {
            throw MaestroGenException.GitError("Failed to commit: ${e.message}", e)
        }
    }

    override fun push(remote: String, branchName: String?) {
        try {
            val pushCommand = git.push().setRemote(remote)
            branchName?.let { pushCommand.add(it) }
            pushCommand.call()
        } catch (e: Exception) {
            throw MaestroGenException.GitError("Failed to push to $remote", e)
        }
    }

    override fun createPr(title: String, body: String, baseBranch: String): String {
        // JGit doesn't support PR creation - delegate to CLI
        throw MaestroGenException.GitError("PR creation requires CLI git operations (use CliGitOperations)")
    }

    override fun getRepoRoot(): Path {
        return repository.workTree.toPath()
    }

    override fun close() {
        git.close()
        repository.close()
    }

    private fun resolveRef(ref: String): ObjectId {
        return repository.resolve(ref)
            ?: throw MaestroGenException.GitError("Cannot resolve ref: $ref")
    }
}

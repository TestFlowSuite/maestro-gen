package com.maestrogen.core.git

import java.nio.file.Path

interface GitOperations {
    fun getDiff(baseRef: String, headRef: String): String
    fun getFileContent(ref: String, filePath: String): String?
    fun listFiles(ref: String): List<String>
    fun getCurrentBranch(): String
    fun createBranch(branchName: String)
    fun checkout(branchName: String)
    fun add(paths: List<String>)
    fun commit(message: String)
    fun push(remote: String = "origin", branchName: String? = null)
    fun createPr(title: String, body: String, baseBranch: String): String
    fun getRepoRoot(): Path
    fun close()
}

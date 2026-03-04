package com.maestrogen.core.project

import com.maestrogen.core.pipeline.PipelineContext
import com.maestrogen.core.pipeline.PipelineStage
import org.slf4j.LoggerFactory

class ProjectDetectionStage : PipelineStage {
    override val name = "Project Detection"
    private val logger = LoggerFactory.getLogger(ProjectDetectionStage::class.java)

    override suspend fun execute(context: PipelineContext) {
        val repoRoot = context.gitOperations.getRepoRoot()

        // Try to find and parse build.gradle.kts or build.gradle
        val buildGradleContent = findBuildGradle(context)
        val manifestContent = findManifest(context)

        val parsedGradle = buildGradleContent?.let { parseBuildGradle(it) } ?: GradleInfo()
        val parsedManifest = manifestContent?.let { parseManifest(it) } ?: ManifestInfo()

        // Config overrides take priority
        val appId = context.config.appId
            ?: parsedGradle.applicationId
            ?: parsedManifest.packageName
            ?: "com.example.app"

        val launcherActivity = context.config.launcherActivity
            ?: parsedManifest.launcherActivity

        context.projectMetadata = ProjectMetadata(
            packageName = parsedManifest.packageName ?: parsedGradle.applicationId ?: appId,
            appId = appId,
            launcherActivity = launcherActivity,
            minSdk = parsedGradle.minSdk,
            targetSdk = parsedGradle.targetSdk,
            compileSdk = parsedGradle.compileSdk,
            usesCompose = parsedGradle.usesCompose,
            usesNavigation = parsedGradle.usesNavigation,
            usesHilt = parsedGradle.usesHilt,
            usesRetrofit = parsedGradle.usesRetrofit,
            usesRoom = parsedGradle.usesRoom,
            dependencies = parsedGradle.dependencies
        )

        val meta = context.projectMetadata!!
        logger.info("Project metadata:")
        logger.info("  App ID: ${meta.appId}")
        logger.info("  Package: ${meta.packageName}")
        meta.launcherActivity?.let { logger.info("  Launcher: $it") }
        logger.info("  Compose: ${meta.usesCompose}")
        logger.info("  Min SDK: ${meta.minSdk ?: "unknown"}")
    }

    private fun findBuildGradle(context: PipelineContext): String? {
        // Try common locations
        val paths = listOf(
            "app/build.gradle.kts",
            "app/build.gradle",
            "build.gradle.kts",
            "build.gradle"
        )
        for (path in paths) {
            val content = context.gitOperations.getFileContent(context.config.headRef, path)
            if (content != null && content.contains("android")) return content
        }
        return null
    }

    private fun findManifest(context: PipelineContext): String? {
        val paths = listOf(
            "app/src/main/AndroidManifest.xml",
            "src/main/AndroidManifest.xml"
        )
        for (path in paths) {
            val content = context.gitOperations.getFileContent(context.config.headRef, path)
            if (content != null) return content
        }
        return null
    }

    private data class GradleInfo(
        val applicationId: String? = null,
        val minSdk: Int? = null,
        val targetSdk: Int? = null,
        val compileSdk: Int? = null,
        val usesCompose: Boolean = false,
        val usesNavigation: Boolean = false,
        val usesHilt: Boolean = false,
        val usesRetrofit: Boolean = false,
        val usesRoom: Boolean = false,
        val dependencies: List<String> = emptyList()
    )

    private fun parseBuildGradle(content: String): GradleInfo {
        val applicationId = Regex("""applicationId\s*=?\s*["'](.+?)["']""").find(content)?.groupValues?.get(1)
        val minSdk = Regex("""minSdk\s*=?\s*(\d+)""").find(content)?.groupValues?.get(1)?.toIntOrNull()
        val targetSdk = Regex("""targetSdk\s*=?\s*(\d+)""").find(content)?.groupValues?.get(1)?.toIntOrNull()
        val compileSdk = Regex("""compileSdk\s*=?\s*(\d+)""").find(content)?.groupValues?.get(1)?.toIntOrNull()

        val deps = mutableListOf<String>()
        Regex("""(?:implementation|api|compileOnly)\s*\(?["'](.+?)["']\)?""").findAll(content).forEach {
            deps.add(it.groupValues[1])
        }

        return GradleInfo(
            applicationId = applicationId,
            minSdk = minSdk,
            targetSdk = targetSdk,
            compileSdk = compileSdk,
            usesCompose = content.contains("compose", ignoreCase = true),
            usesNavigation = content.contains("navigation", ignoreCase = true),
            usesHilt = content.contains("hilt", ignoreCase = true),
            usesRetrofit = content.contains("retrofit", ignoreCase = true),
            usesRoom = content.contains("room", ignoreCase = true),
            dependencies = deps
        )
    }

    private data class ManifestInfo(
        val packageName: String? = null,
        val launcherActivity: String? = null
    )

    private fun parseManifest(content: String): ManifestInfo {
        val packageName = Regex("""package\s*=\s*["'](.+?)["']""").find(content)?.groupValues?.get(1)

        // Find launcher activity (has MAIN + LAUNCHER intent filter)
        var launcherActivity: String? = null
        val activityRegex = Regex(
            """<activity[^>]*android:name\s*=\s*["']([^"']+)["'][^>]*>[\s\S]*?</activity>""",
            RegexOption.DOT_MATCHES_ALL
        )

        for (match in activityRegex.findAll(content)) {
            val activityBlock = match.value
            val activityName = match.groupValues[1]

            if (activityBlock.contains("android.intent.action.MAIN") &&
                activityBlock.contains("android.intent.category.LAUNCHER")
            ) {
                launcherActivity = if (activityName.startsWith(".")) {
                    "$packageName$activityName"
                } else {
                    activityName
                }
                break
            }
        }

        return ManifestInfo(packageName = packageName, launcherActivity = launcherActivity)
    }
}

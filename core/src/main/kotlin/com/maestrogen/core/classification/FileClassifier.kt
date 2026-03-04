package com.maestrogen.core.classification

import com.maestrogen.core.diff.DiffFile
import kotlinx.serialization.Serializable

@Serializable
enum class FileCategory {
    ACTIVITY,
    FRAGMENT,
    COMPOSABLE,
    VIEW_MODEL,
    ADAPTER,
    LAYOUT_XML,
    NAVIGATION,
    SERVICE,
    BROADCAST_RECEIVER,
    DATA_MODEL,
    REPOSITORY,
    NETWORK,
    DATABASE,
    MANIFEST,
    BUILD_CONFIG,
    RESOURCE,
    TEST,
    OTHER
}

@Serializable
data class ClassifiedFile(
    val diffFile: DiffFile,
    val category: FileCategory,
    val uiImpactScore: Double, // 0.0 to 1.0
    val componentName: String? = null
)

object FileClassifier {

    fun classify(diffFile: DiffFile, fileContent: String? = null): ClassifiedFile {
        val category = categorize(diffFile.path, fileContent)
        val uiScore = calculateUiImpact(category, diffFile, fileContent)
        val componentName = extractComponentName(diffFile.path, category)

        return ClassifiedFile(
            diffFile = diffFile,
            category = category,
            uiImpactScore = uiScore,
            componentName = componentName
        )
    }

    private fun categorize(path: String, content: String?): FileCategory {
        val fileName = path.substringAfterLast('/')
        val ext = path.substringAfterLast('.', "")

        // Check by file name/path patterns
        return when {
            path.contains("test/", ignoreCase = true) ||
                path.contains("androidTest/", ignoreCase = true) ||
                fileName.endsWith("Test.kt") || fileName.endsWith("Test.java") -> FileCategory.TEST

            path.contains("AndroidManifest.xml") -> FileCategory.MANIFEST
            path.endsWith("build.gradle.kts") || path.endsWith("build.gradle") -> FileCategory.BUILD_CONFIG

            ext == "xml" && path.contains("layout/") -> FileCategory.LAYOUT_XML
            ext == "xml" && path.contains("navigation/") -> FileCategory.NAVIGATION
            ext == "xml" && path.contains("res/") -> FileCategory.RESOURCE

            else -> categorizeByContent(fileName, content)
        }
    }

    private fun categorizeByContent(fileName: String, content: String?): FileCategory {
        if (content == null) {
            // Heuristic based on naming conventions
            return when {
                fileName.endsWith("Activity.kt") || fileName.endsWith("Activity.java") -> FileCategory.ACTIVITY
                fileName.endsWith("Fragment.kt") || fileName.endsWith("Fragment.java") -> FileCategory.FRAGMENT
                fileName.endsWith("ViewModel.kt") || fileName.endsWith("ViewModel.java") -> FileCategory.VIEW_MODEL
                fileName.endsWith("Adapter.kt") || fileName.endsWith("Adapter.java") -> FileCategory.ADAPTER
                fileName.endsWith("Service.kt") || fileName.endsWith("Service.java") -> FileCategory.SERVICE
                fileName.endsWith("Receiver.kt") || fileName.endsWith("Receiver.java") -> FileCategory.BROADCAST_RECEIVER
                fileName.endsWith("Repository.kt") || fileName.endsWith("Repository.java") -> FileCategory.REPOSITORY
                fileName.endsWith("Api.kt") || fileName.endsWith("ApiService.kt") ||
                    fileName.endsWith("Client.kt") -> FileCategory.NETWORK
                fileName.endsWith("Dao.kt") || fileName.endsWith("Database.kt") -> FileCategory.DATABASE
                fileName.endsWith("Entity.kt") || fileName.endsWith("Model.kt") ||
                    fileName.endsWith("Dto.kt") -> FileCategory.DATA_MODEL
                else -> FileCategory.OTHER
            }
        }

        return when {
            content.contains(": AppCompatActivity()") || content.contains(": ComponentActivity()") ||
                content.contains(": Activity()") -> FileCategory.ACTIVITY
            content.contains(": Fragment()") || content.contains("BottomSheetDialogFragment") ||
                content.contains("DialogFragment") -> FileCategory.FRAGMENT
            content.contains("@Composable") -> FileCategory.COMPOSABLE
            content.contains(": ViewModel()") || content.contains(": AndroidViewModel(") -> FileCategory.VIEW_MODEL
            content.contains("RecyclerView.Adapter") || content.contains("ListAdapter") -> FileCategory.ADAPTER
            content.contains(": Service()") || content.contains(": IntentService(") -> FileCategory.SERVICE
            content.contains(": BroadcastReceiver()") -> FileCategory.BROADCAST_RECEIVER
            content.contains("@Dao") || content.contains("interface") && content.contains("Dao") -> FileCategory.DATABASE
            content.contains("@Database") || content.contains("RoomDatabase") -> FileCategory.DATABASE
            content.contains("Retrofit") || content.contains("OkHttpClient") ||
                content.contains("@GET") || content.contains("@POST") -> FileCategory.NETWORK
            content.contains("Repository") && (content.contains("suspend fun") || content.contains("Flow<")) -> FileCategory.REPOSITORY
            content.contains("@Entity") || content.contains("data class") -> FileCategory.DATA_MODEL
            else -> FileCategory.OTHER
        }
    }

    private fun calculateUiImpact(category: FileCategory, diffFile: DiffFile, content: String?): Double {
        val baseScore = when (category) {
            FileCategory.ACTIVITY -> 0.9
            FileCategory.FRAGMENT -> 0.85
            FileCategory.COMPOSABLE -> 0.9
            FileCategory.LAYOUT_XML -> 0.8
            FileCategory.NAVIGATION -> 0.7
            FileCategory.VIEW_MODEL -> 0.5
            FileCategory.ADAPTER -> 0.6
            FileCategory.RESOURCE -> 0.3
            FileCategory.MANIFEST -> 0.4
            FileCategory.SERVICE -> 0.2
            FileCategory.BROADCAST_RECEIVER -> 0.1
            FileCategory.NETWORK -> 0.3
            FileCategory.REPOSITORY -> 0.2
            FileCategory.DATABASE -> 0.1
            FileCategory.DATA_MODEL -> 0.15
            FileCategory.BUILD_CONFIG -> 0.1
            FileCategory.TEST -> 0.0
            FileCategory.OTHER -> 0.2
        }

        // Adjust based on diff size (larger changes = higher impact)
        val changeSizeFactor = minOf(1.0, (diffFile.addedLines + diffFile.removedLines) / 50.0) * 0.1

        return minOf(1.0, baseScore + changeSizeFactor)
    }

    private fun extractComponentName(path: String, category: FileCategory): String? {
        val fileName = path.substringAfterLast('/').substringBeforeLast('.')
        return when (category) {
            FileCategory.ACTIVITY, FileCategory.FRAGMENT, FileCategory.COMPOSABLE,
            FileCategory.VIEW_MODEL, FileCategory.ADAPTER, FileCategory.SERVICE -> fileName
            else -> null
        }
    }
}

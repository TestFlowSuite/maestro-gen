package com.maestrogen.core.project

import kotlinx.serialization.Serializable

@Serializable
data class ProjectMetadata(
    val packageName: String,
    val appId: String,
    val launcherActivity: String? = null,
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

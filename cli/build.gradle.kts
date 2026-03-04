plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.shadow)
    application
}

application {
    mainClass.set("com.maestrogen.cli.MainKt")
}

dependencies {
    implementation(project(":core"))
    implementation(libs.clikt)
    implementation(libs.coroutines.core)
    implementation(libs.serialization.json)
    implementation(libs.kaml)
    implementation(libs.logback.classic)

    testImplementation(libs.kotest.runner.junit5)
    testImplementation(libs.kotest.assertions.core)
    testImplementation(libs.mockk)
}

tasks.shadowJar {
    archiveBaseName.set("maestro-gen")
    archiveClassifier.set("")
    archiveVersion.set("")
    mergeServiceFiles()
}

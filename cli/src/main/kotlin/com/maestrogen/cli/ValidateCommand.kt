package com.maestrogen.cli

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.arguments.default
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.readText

class ValidateCommand : CliktCommand(name = "validate") {
    override fun help(context: Context) = "Validate existing Maestro test YAML files"

    private val path by argument().default(".maestro")

    override fun run() {
        val target = Path.of(path)
        val yaml = Yaml(configuration = YamlConfiguration(strictMode = false))

        val files = if (Files.isDirectory(target)) {
            Files.walk(target)
                .filter { it.extension == "yaml" || it.extension == "yml" }
                .toList()
        } else {
            listOf(target)
        }

        if (files.isEmpty()) {
            echo("No YAML files found at $path")
            return
        }

        var valid = 0
        var invalid = 0

        for (file in files) {
            try {
                val content = file.readText()
                val docs = content.split(Regex("^---$", RegexOption.MULTILINE))
                docs.forEach { doc ->
                    if (doc.isNotBlank()) {
                        yaml.parseToYamlNode(doc.trim())
                    }
                }

                if (!content.contains("appId:")) {
                    echo("WARN  $file: missing appId")
                }
                if (!content.contains("launchApp")) {
                    echo("WARN  $file: missing launchApp command")
                }

                echo("OK    $file")
                valid++
            } catch (e: Exception) {
                echo("FAIL  $file: ${e.message}")
                invalid++
            }
        }

        echo()
        echo("Results: $valid valid, $invalid invalid out of ${files.size} file(s)")
    }
}

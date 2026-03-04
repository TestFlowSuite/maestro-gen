package com.maestrogen.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.main
import com.github.ajalt.clikt.core.subcommands

class MaestroGen : CliktCommand(name = "maestro-gen") {
    override fun help(context: com.github.ajalt.clikt.core.Context) = "Auto-generate Maestro E2E tests from git diffs using LLMs"
    override fun run() = Unit
}

fun main(args: Array<String>) {
    MaestroGen()
        .subcommands(
            GenerateCommand(),
            PlanCommand(),
            ValidateCommand(),
            ConfigCommand()
        )
        .main(args)
}

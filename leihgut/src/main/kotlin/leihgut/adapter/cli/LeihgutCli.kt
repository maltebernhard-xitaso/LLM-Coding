package leihgut.adapter.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.subcommands
import leihgut.domain.service.EinweisungService
import leihgut.domain.service.KatalogService

class LeihgutCli(
    katalogService: KatalogService,
    einweisungService: EinweisungService
) : CliktCommand(name = "leihgut-cli", help = "Leihgut Kommandozeilen-Tool") {
    init {
        subcommands(
            KategorieCommand(katalogService),
            GegenstandCommand(katalogService),
            EinweisungCommand(einweisungService)
        )
    }
    override fun run() = Unit
}

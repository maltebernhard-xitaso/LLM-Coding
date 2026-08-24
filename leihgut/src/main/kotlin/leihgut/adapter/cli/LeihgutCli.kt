package leihgut.adapter.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.subcommands
import leihgut.domain.service.EinweisungService
import leihgut.domain.service.KatalogService
import leihgut.domain.service.PruefungService

class LeihgutCli(
    katalogService: KatalogService,
    einweisungService: EinweisungService,
    pruefungService: PruefungService
) : CliktCommand(name = "leihgut-cli", help = "Leihgut Kommandozeilen-Tool") {
    init {
        subcommands(
            KategorieCommand(katalogService),
            GegenstandCommand(katalogService),
            EinweisungCommand(einweisungService),
            PruefungCommand(pruefungService)
        )
    }
    override fun run() = Unit
}

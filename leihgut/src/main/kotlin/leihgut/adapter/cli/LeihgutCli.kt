package leihgut.adapter.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.subcommands
import leihgut.domain.service.EinweisungService
import leihgut.domain.service.KatalogService
import leihgut.domain.service.PruefungService
import leihgut.domain.service.WartungService

class LeihgutCli(
    katalogService: KatalogService,
    einweisungService: EinweisungService,
    pruefungService: PruefungService,
    wartungService: WartungService
) : CliktCommand(name = "leihgut-cli", help = "Leihgut Kommandozeilen-Tool") {
    init {
        subcommands(
            KategorieCommand(katalogService),
            GegenstandCommand(katalogService),
            EinweisungCommand(einweisungService),
            PruefungCommand(pruefungService),
            WartungCommand(wartungService)
        )
    }
    override fun run() = Unit
}

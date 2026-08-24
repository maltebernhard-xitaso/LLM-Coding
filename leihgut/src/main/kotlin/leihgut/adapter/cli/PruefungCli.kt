package leihgut.adapter.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.double
import leihgut.domain.exception.LeihgutException
import leihgut.domain.service.PruefungService
import java.math.BigDecimal
import java.util.UUID
import kotlin.system.exitProcess

// UC-INS-01
class PruefungAbschliessenCommand(private val service: PruefungService) : CliktCommand(
    name = "abschliessen",
    help = "Schließt eine Prüfung ab"
) {
    private val ausleihId by option("--ausleihe-id", help = "Ausleihe-ID (UUID)").required()
    private val zustand by option("--zustand", help = "Zustandsbeschreibung").required()
    private val kautionsabzug by option("--kautionsabzug", help = "Kautionsabzug in EUR").double().required()
    private val neuerZustand by option("--neuer-zustand", help = "Neuer Gegenstandstatus (verfuegbar|wartungsfaellig|ausgemustert)").required()

    override fun run() {
        val id = try {
            UUID.fromString(ausleihId)
        } catch (e: IllegalArgumentException) {
            System.err.println("Fehler: Ungültige Ausleihe-ID: $ausleihId")
            exitProcess(1)
        }
        try {
            val ausleihe = service.pruefungAbschliessen(
                ausleihId = id,
                beschreibung = zustand,
                kautionsabzugEur = BigDecimal(kautionsabzug.toString()),
                neuerZustandStr = neuerZustand
            )
            echo("Prüfung abgeschlossen für Ausleihe ${ausleihe.id}, Status: ${ausleihe.status}")
        } catch (e: LeihgutException) {
            System.err.println("Fehler: ${e.message}")
            exitProcess(1)
        }
    }
}

class PruefungCommand(service: PruefungService) : CliktCommand(name = "pruefung", help = "Prüfungs-Verwaltung") {
    init { subcommands(PruefungAbschliessenCommand(service)) }
    override fun run() = Unit
}

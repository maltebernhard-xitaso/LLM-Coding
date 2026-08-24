package leihgut.adapter.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import leihgut.domain.exception.LeihgutException
import leihgut.domain.service.WartungService
import java.util.UUID
import kotlin.system.exitProcess

// UC-MNT-01
class WartungAbschliessenCommand(private val service: WartungService) : CliktCommand(
    name = "abschliessen",
    help = "Schließt eine Wartung ab und setzt den Nutzungszähler zurück"
) {
    private val gegenstandId by option("--gegenstand", help = "Gegenstand-ID (UUID)").required()

    override fun run() {
        val id = try {
            UUID.fromString(gegenstandId)
        } catch (e: IllegalArgumentException) {
            System.err.println("Fehler: Ungültige Gegenstand-ID: $gegenstandId")
            exitProcess(1)
        }
        try {
            val gegenstand = service.wartungAbschliessen(id)
            echo("Wartung abgeschlossen für Gegenstand ${gegenstand.id}, neuer Status: ${gegenstand.status}")
        } catch (e: LeihgutException) {
            System.err.println("Fehler: ${e.message}")
            exitProcess(1)
        }
    }
}

class WartungCommand(service: WartungService) : CliktCommand(name = "wartung", help = "Wartungs-Verwaltung") {
    init { subcommands(WartungAbschliessenCommand(service)) }
    override fun run() = Unit
}

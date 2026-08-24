package leihgut.adapter.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import leihgut.domain.exception.LeihgutException
import leihgut.domain.service.EinweisungService
import java.util.UUID
import kotlin.system.exitProcess

// Issue-0011: UC-TRN-01
class EinweisungAnlegenCommand(private val service: EinweisungService) : CliktCommand(
    name = "anlegen",
    help = "Dokumentiert eine Einweisung für ein Mitglied"
) {
    private val mitgliedId by option("--mitglied", help = "Mitglied-ID").required()
    private val kategorieId by option("--kategorie", help = "Kategorie-ID (UUID)").required()

    override fun run() {
        try {
            val katId = try {
                UUID.fromString(kategorieId)
            } catch (e: IllegalArgumentException) {
                System.err.println("Fehler: Ungültige Kategorie-ID: $kategorieId")
                exitProcess(1)
            }
            val einweisung = service.einweisungDokumentieren(mitgliedId, katId)
            echo("Einweisung dokumentiert: ${einweisung.id} (Mitglied: ${einweisung.mitgliedId}, Datum: ${einweisung.dokumentiertAm})")
        } catch (e: LeihgutException) {
            System.err.println("Fehler: ${e.message}")
            exitProcess(1)
        }
    }
}

class EinweisungCommand(service: EinweisungService) : CliktCommand(name = "einweisung", help = "Einweisungs-Verwaltung") {
    init { subcommands(EinweisungAnlegenCommand(service)) }
    override fun run() = Unit
}

package leihgut.adapter.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.boolean
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.double
import leihgut.domain.exception.LeihgutException
import leihgut.domain.service.KatalogService
import java.math.BigDecimal
import java.util.UUID
import kotlin.system.exitProcess

// Issue-0008: UC-CAT-02
class KategorieAnlegenCommand(private val service: KatalogService) : CliktCommand(
    name = "anlegen",
    help = "Legt eine neue Kategorie an"
) {
    private val name by option("--name", help = "Name der Kategorie").required()
    private val leihdauer by option("--leihdauer", help = "Leihdauer in Tagen").int().required()
    private val wartungsintervall by option("--wartungsintervall", help = "Wartungsintervall (Anzahl Ausleihen)").int().required()
    private val einweisung by option("--einweisung", help = "Einweisungspflichtig (true/false)").boolean().required()

    override fun run() {
        try {
            val kategorie = service.kategorieAnlegen(name, leihdauer, wartungsintervall, einweisung)
            echo("Kategorie angelegt: ${kategorie.id} (${kategorie.name})")
        } catch (e: LeihgutException) {
            System.err.println("Fehler: ${e.message}")
            exitProcess(1)
        }
    }
}

class KategorieCommand(service: KatalogService) : CliktCommand(name = "kategorie", help = "Kategorie-Verwaltung") {
    init { subcommands(KategorieAnlegenCommand(service)) }
    override fun run() = Unit
}

// Issue-0009: UC-CAT-01
class GegenstandAnlegenCommand(private val service: KatalogService) : CliktCommand(
    name = "anlegen",
    help = "Legt einen neuen Gegenstand an"
) {
    private val inventarnummer by option("--inventarnummer", help = "Inventarnummer (eindeutig)").required()
    private val kategorieId by option("--kategorie", help = "Kategorie-ID (UUID)").required()
    private val wert by option("--wert", help = "Wiederbeschaffungswert in EUR").double().required()

    override fun run() {
        try {
            val katId = try {
                UUID.fromString(kategorieId)
            } catch (e: IllegalArgumentException) {
                System.err.println("Fehler: Ungültige Kategorie-ID: $kategorieId")
                exitProcess(1)
            }
            val gegenstand = service.gegenstandAnlegen(
                inventarnummer = inventarnummer,
                kategorieId = katId,
                wiederbeschaffungswertEur = BigDecimal(wert.toString())
            )
            echo("Gegenstand angelegt: ${gegenstand.id} (${gegenstand.inventarnummer}), Kaution: ${gegenstand.kautionBetragEur()} EUR")
        } catch (e: LeihgutException) {
            System.err.println("Fehler: ${e.message}")
            exitProcess(1)
        }
    }
}

class GegenstandCommand(service: KatalogService) : CliktCommand(name = "gegenstand", help = "Gegenstand-Verwaltung") {
    init { subcommands(GegenstandAnlegenCommand(service)) }
    override fun run() = Unit
}

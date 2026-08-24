package leihgut.domain.service

import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.*
import leihgut.domain.port.*
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

// UC-MNT-01 | BR-MNT-03, BR-MNT-04, BR-RSV-04, BR-RSV-09
class WartungService(
    private val katalogRepository: KatalogRepository,
    private val ausleihRepository: AusleihRepository,
    private val vormerkungRepository: VormerkungRepository,
    private val auditService: AuditService,
    private val clock: Clock
) {
    fun wartungAbschliessen(gegenstandId: GegenstandId): Gegenstand {
        val now = Instant.now(clock)
        val today = LocalDate.now(clock)

        val gegenstand = katalogRepository.findGegenstandById(gegenstandId)
            ?: throw LeihgutException.GegenstandNichtGefunden(gegenstandId.toString())

        // BR-MNT-03: only wartungsfaellig items can be serviced
        if (gegenstand.status != GegenstandStatus.wartungsfaellig) {
            throw LeihgutException.GegenstandNichtWartungsfaellig(gegenstandId.toString())
        }

        // BR-MNT-03: reset nutzungszaehler to 0
        val gegenstandNachWartung = gegenstand.copy(nutzungszaehler = 0)

        // BR-RSV-04/BR-RSV-09: assign to first non-blocked queued member if any
        val queue = vormerkungRepository.findQueueByKategorie(gegenstand.kategorieId)
        val nextMitglied = queue.firstOrNull { v ->
            ausleihRepository.findOverdueByMitglied(v.mitgliedId, today).isEmpty()
        }

        val updatedStatus: GegenstandStatus
        if (nextMitglied != null) {
            vormerkungRepository.saveReservierung(
                Reservierung(
                    gegenstandId = gegenstand.id,
                    mitgliedId = nextMitglied.mitgliedId,
                    erstelltAm = now,
                    verfaelltAm = now.plusSeconds(3L * 24 * 3600)
                )
            )
            vormerkungRepository.deleteVormerkung(nextMitglied.id)
            updatedStatus = GegenstandStatus.reserviert
        } else {
            updatedStatus = GegenstandStatus.verfuegbar
        }

        val finalGegenstand = katalogRepository.updateGegenstand(
            gegenstandNachWartung.copy(status = updatedStatus)
        )

        auditService.logStatusChange(
            ereignisTyp = "WARTUNG_ABGESCHLOSSEN",
            entityId = gegenstand.id,
            vonStatus = GegenstandStatus.wartungsfaellig.name,
            nachStatus = updatedStatus.name,
            ausloser = "WARTUNG"
        )

        return finalGegenstand
    }
}

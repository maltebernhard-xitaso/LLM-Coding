package leihgut.domain.service

import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.*
import leihgut.domain.port.*
import java.time.Clock
import java.time.Instant

// UC-RSV-01 | BR-RSV-01, BR-RSV-02, BR-RSV-08
class VormerkungService(
    private val katalogRepository: KatalogRepository,
    private val vormerkungRepository: VormerkungRepository,
    private val auditService: AuditService,
    private val clock: Clock
) {
    fun vormerkungAnlegen(mitgliedId: MitgliedId, kategorieId: KategorieId): Pair<Vormerkung, Int> {
        // Validate: category exists
        katalogRepository.findKategorieById(kategorieId)
            ?: throw LeihgutException.KategorieNichtGefunden(kategorieId.toString())

        // Validate: at least one Gegenstand in this category
        val hasGegenstand = katalogRepository.findAllGegenstaende(null).any { it.kategorieId == kategorieId }
        if (!hasGegenstand) {
            throw LeihgutException.KategorieNichtGefunden(kategorieId.toString())
        }

        // BR-RSV-08: blocked members CAN create Vormerkung — no blocking check here

        // BR-RSV-02: duplicates allowed; capture queue size before adding for position
        val queueSizeBefore = vormerkungRepository.findQueueByKategorie(kategorieId).size

        val vormerkung = Vormerkung(
            mitgliedId = mitgliedId,
            kategorieId = kategorieId,
            eingangszeit = Instant.now(clock)
        )
        val saved = vormerkungRepository.saveVormerkung(vormerkung)

        auditService.logStatusChange(
            ereignisTyp = "VORMERKUNG_ANGELEGT",
            entityId = saved.id,
            vonStatus = null,
            nachStatus = "angelegt",
            ausloser = mitgliedId
        )

        return Pair(saved, queueSizeBefore + 1)
    }
}

package leihgut.domain.service

import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.*
import leihgut.domain.port.AusleihRepository
import leihgut.domain.port.KatalogRepository
import leihgut.domain.port.KautionRepository
import java.time.Clock
import java.time.Instant

// UC-LOS-01 | BR-DEP-03, BR-DEP-04
class VerlustService(
    private val ausleihRepository: AusleihRepository,
    private val katalogRepository: KatalogRepository,
    private val kautionRepository: KautionRepository,
    private val auditService: AuditService,
    private val clock: Clock
) {
    fun gegenstandAlsVerlorenMelden(ausleihId: AusleihId, ausloeserId: String): Ausleihe {
        val ausleihe = ausleihRepository.findById(ausleihId)
            ?: throw LeihgutException.AusleiheNichtGefunden(ausleihId.toString())

        // BR-DEP-03: status must be aktiv or zurueckgegeben
        if (ausleihe.status !in setOf(AusleihStatus.aktiv, AusleihStatus.zurueckgegeben)) {
            throw LeihgutException.AusleiheNichtAktiv(ausleihId.toString())
        }

        val gegenstand = katalogRepository.findGegenstandById(ausleihe.gegenstandId)
            ?: throw LeihgutException.GegenstandNichtGefunden(ausleihe.gegenstandId.toString())

        val now = Instant.now(clock)

        // BR-DEP-04: full kaution einbehalt
        kautionRepository.save(
            Kautionsbewegung(
                ausleihId = ausleihId,
                typ = KautionsbewegungTyp.ABZUG,
                betragEur = ausleihe.kautionBetragEur,
                zeitstempel = now,
                ausloser = ausloeserId
            )
        )

        katalogRepository.updateGegenstand(
            gegenstand.copy(status = GegenstandStatus.ausgemustert)
        )

        val savedAusleihe = ausleihRepository.update(ausleihe.copy(status = AusleihStatus.abgeschlossen))

        auditService.logStatusChange(
            ereignisTyp = "GEGENSTAND_AUSGEMUSTERT",
            entityId = gegenstand.id,
            vonStatus = gegenstand.status.name,
            nachStatus = GegenstandStatus.ausgemustert.name,
            ausloser = ausloeserId
        )

        return savedAusleihe
    }
}

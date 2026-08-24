package leihgut.domain.service

import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.*
import leihgut.domain.port.AusleihRepository
import leihgut.domain.port.KatalogRepository
import java.time.Clock

// UC-RET-01 | BR-RET-01, BR-RET-02
class RueckgabeService(
    private val ausleihRepository: AusleihRepository,
    private val katalogRepository: KatalogRepository,
    private val auditService: AuditService,
    private val clock: Clock
) {
    fun rueckgabeEntgegennehmen(ausleihId: AusleihId, auffaelligkeiten: String?): Ausleihe {
        val ausleihe = ausleihRepository.findById(ausleihId)
            ?: throw LeihgutException.AusleiheNichtGefunden(ausleihId.toString())

        // BR-RET-01: ausleihe must be aktiv
        if (ausleihe.status != AusleihStatus.aktiv) {
            throw LeihgutException.AusleiheNichtAktiv(ausleihId.toString())
        }

        val gegenstand = katalogRepository.findGegenstandById(ausleihe.gegenstandId)
            ?: throw LeihgutException.GegenstandNichtGefunden(ausleihe.gegenstandId.toString())

        // BR-RET-02: set ausleihe → zurueckgegeben, save auffaelligkeiten
        val updatedAusleihe = ausleihe.copy(
            status = AusleihStatus.zurueckgegeben,
            auffaelligkeiten = auffaelligkeiten
        )
        val savedAusleihe = ausleihRepository.update(updatedAusleihe)

        // BR-RET-02: set gegenstand → in_pruefung
        katalogRepository.updateGegenstand(
            gegenstand.copy(status = GegenstandStatus.in_pruefung)
        )

        auditService.logStatusChange(
            ereignisTyp = "RUECKGABE_ENTGEGENGENOMMEN",
            entityId = gegenstand.id,
            vonStatus = GegenstandStatus.in_ausleihe.name,
            nachStatus = GegenstandStatus.in_pruefung.name,
            ausloser = ausleihe.mitgliedId
        )

        return savedAusleihe
    }
}

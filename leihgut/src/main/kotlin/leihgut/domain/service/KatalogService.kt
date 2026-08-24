package leihgut.domain.service

import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.*
import leihgut.domain.port.KatalogRepository
import java.math.BigDecimal
import java.time.Clock

// UC-CAT-01, UC-CAT-02
class KatalogService(
    private val katalogRepository: KatalogRepository,
    private val auditService: AuditService,
    private val clock: Clock
) {
    // UC-CAT-02 | BR-CAT-02
    fun kategorieAnlegen(
        name: String,
        leihdauerTage: Int,
        wartungsintervallAnzahl: Int,
        einweisungspflichtig: Boolean
    ): Kategorie {
        val kategorie = Kategorie(
            name = name,
            leihdauerTage = leihdauerTage,
            wartungsintervallAnzahl = wartungsintervallAnzahl,
            einweisungspflichtig = einweisungspflichtig
        )
        val saved = katalogRepository.saveKategorie(kategorie)
        auditService.logStatusChange(
            ereignisTyp = "KATEGORIE_ANGELEGT",
            entityId = saved.id,
            vonStatus = null,
            nachStatus = "aktiv",
            ausloser = "system"
        )
        return saved
    }

    // UC-CAT-01 | BR-CAT-01, BR-CAT-03, BR-CAT-04
    fun gegenstandAnlegen(
        inventarnummer: String,
        kategorieId: KategorieId,
        wiederbeschaffungswertEur: BigDecimal
    ): Gegenstand {
        katalogRepository.findGegenstandByInventarnummer(inventarnummer)
            ?.let { throw LeihgutException.InventarnummerBereitsVergeben(inventarnummer) }

        katalogRepository.findKategorieById(kategorieId)
            ?: throw LeihgutException.KategorieNichtGefunden(kategorieId.toString())

        val gegenstand = Gegenstand(
            inventarnummer = inventarnummer,
            kategorieId = kategorieId,
            wiederbeschaffungswertEur = wiederbeschaffungswertEur
        )
        val saved = katalogRepository.saveGegenstand(gegenstand)
        auditService.logStatusChange(
            ereignisTyp = "GEGENSTAND_ANGELEGT",
            entityId = saved.id,
            vonStatus = null,
            nachStatus = GegenstandStatus.verfuegbar.name,
            ausloser = "system"
        )
        return saved
    }
}

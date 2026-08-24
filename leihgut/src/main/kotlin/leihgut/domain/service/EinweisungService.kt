package leihgut.domain.service

import leihgut.domain.model.*
import leihgut.domain.port.EinweisungRepository
import leihgut.domain.port.KatalogRepository
import leihgut.domain.exception.LeihgutException
import java.time.Clock
import java.time.LocalDate

// UC-TRN-01 | BR-LND-04
class EinweisungService(
    private val einweisungRepository: EinweisungRepository,
    private val katalogRepository: KatalogRepository,
    private val clock: Clock
) {
    // Idempotent: returns existing if already documented. VR-TRN-01
    fun einweisungDokumentieren(mitgliedId: MitgliedId, kategorieId: KategorieId): Einweisung {
        katalogRepository.findKategorieById(kategorieId)
            ?: throw LeihgutException.KategorieNichtGefunden(kategorieId.toString())

        einweisungRepository.findByMitgliedAndKategorie(mitgliedId, kategorieId)
            ?.let { return it }

        val einweisung = Einweisung(
            mitgliedId = mitgliedId,
            kategorieId = kategorieId,
            dokumentiertAm = LocalDate.now(clock)
        )
        return einweisungRepository.save(einweisung)
    }
}

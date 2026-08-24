package leihgut.domain.service

import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.*
import leihgut.domain.port.*
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

// UC-LND-01 | BR-LND-01..04, BR-MNT-04, BR-LND-06..08
class AusleihService(
    private val ausleihRepository: AusleihRepository,
    private val vormerkungRepository: VormerkungRepository,
    private val katalogRepository: KatalogRepository,
    private val einweisungRepository: EinweisungRepository,
    private val auditRepository: AuditRepository,
    private val auditService: AuditService,
    private val clock: Clock
) {
    // UC-LND-01
    fun gegenstandAusleihen(gegenstandId: GegenstandId, mitgliedId: MitgliedId): Ausleihe {
        val today = LocalDate.now(clock)

        val gegenstand = katalogRepository.findGegenstandById(gegenstandId)
            ?: throw LeihgutException.GegenstandNichtGefunden(gegenstandId.toString())

        // BR-LND-01: verfuegbar, or reserviert with matching reservierung
        val reservierungToDelete: Reservierung? = when (gegenstand.status) {
            GegenstandStatus.verfuegbar -> null
            GegenstandStatus.reserviert -> {
                val res = vormerkungRepository.findReservierungByGegenstand(gegenstandId)
                if (res == null || res.mitgliedId != mitgliedId) {
                    throw LeihgutException.GegenstandNichtVerfuegbar(gegenstandId.toString())
                }
                res
            }
            else -> throw LeihgutException.GegenstandNichtVerfuegbar(gegenstandId.toString())
        }

        // BR-LND-03: no overdue loans
        if (ausleihRepository.findOverdueByMitglied(mitgliedId, today).isNotEmpty()) {
            throw LeihgutException.MitgliedGesperrt(mitgliedId)
        }

        // BR-LND-02: active loan limit
        if (ausleihRepository.findActiveByMitglied(mitgliedId).size >= 3) {
            throw LeihgutException.AusleihLimitUeberschritten(mitgliedId)
        }

        val kategorie = katalogRepository.findKategorieById(gegenstand.kategorieId)
            ?: throw LeihgutException.KategorieNichtGefunden(gegenstand.kategorieId.toString())

        // BR-LND-04: einweisung required
        if (kategorie.einweisungspflichtig) {
            einweisungRepository.findByMitgliedAndKategorie(mitgliedId, kategorie.id)
                ?: throw LeihgutException.EinweisungFehlt(mitgliedId, kategorie.id.toString())
        }

        // BR-MNT-04: explicit wartungsfaellig guard (unreachable after BR-LND-01, kept as safety net)
        if (gegenstand.status == GegenstandStatus.wartungsfaellig) {
            throw LeihgutException.GegenstandWartungsfaellig(gegenstandId.toString())
        }

        val kautionBetrag = gegenstand.kautionBetragEur()
        val ausleihe = Ausleihe(
            gegenstandId = gegenstandId,
            mitgliedId = mitgliedId,
            ausgabeDatum = today,
            rueckgabefrist = today.plusDays(kategorie.leihdauerTage.toLong()),
            kautionBetragEur = kautionBetrag
        )
        val savedAusleihe = ausleihRepository.save(ausleihe)

        katalogRepository.updateGegenstand(
            gegenstand.copy(
                nutzungszaehler = gegenstand.nutzungszaehler + 1,
                status = GegenstandStatus.in_ausleihe
            )
        )

        reservierungToDelete?.let { vormerkungRepository.deleteReservierung(it.id) }

        auditRepository.saveKautionsbewegung(
            Kautionsbewegung(
                ausleihId = savedAusleihe.id,
                typ = KautionsbewegungTyp.HINTERLEGUNG,
                betragEur = kautionBetrag,
                zeitstempel = Instant.now(clock),
                ausloser = mitgliedId
            )
        )
        auditService.logStatusChange(
            ereignisTyp = "AUSLEIHE_AUSGEGEBEN",
            entityId = savedAusleihe.id,
            vonStatus = null,
            nachStatus = AusleihStatus.aktiv.name,
            ausloser = mitgliedId
        )

        return savedAusleihe
    }

    // issue 14 | BR-LND-06..08
    fun ausleiheVerlaengern(ausleiheId: AusleihId, today: LocalDate): Ausleihe {
        val ausleihe = ausleihRepository.findById(ausleiheId)
            ?: throw LeihgutException.AusleiheNichtGefunden(ausleiheId.toString())

        if (ausleihe.status != AusleihStatus.aktiv) {
            throw LeihgutException.AusleiheNichtAktiv(ausleiheId.toString())
        }

        if (ausleihe.verlaengert) {
            throw LeihgutException.BereitsVerlaengert(ausleiheId.toString())
        }

        if (ausleihe.rueckgabefrist < today) {
            throw LeihgutException.VerlängerungNichtMoeglich("überfällig")
        }

        val gegenstand = katalogRepository.findGegenstandById(ausleihe.gegenstandId)
            ?: throw LeihgutException.GegenstandNichtGefunden(ausleihe.gegenstandId.toString())
        val kategorie = katalogRepository.findKategorieById(gegenstand.kategorieId)
            ?: throw LeihgutException.KategorieNichtGefunden(gegenstand.kategorieId.toString())

        if (vormerkungRepository.findQueueByKategorie(kategorie.id).isNotEmpty()) {
            throw LeihgutException.VerlängerungNichtMoeglich("Vormerkung vorhanden")
        }

        val newFrist = ausleihe.rueckgabefrist.plusDays(kategorie.leihdauerTage.toLong())
        val updated = ausleihe.copy(verlaengert = true, rueckgabefrist = newFrist)
        val saved = ausleihRepository.update(updated)

        auditService.logStatusChange(
            ereignisTyp = "AUSLEIHE_VERLAENGERT",
            entityId = saved.id,
            vonStatus = AusleihStatus.aktiv.name,
            nachStatus = AusleihStatus.aktiv.name,
            ausloser = ausleihe.mitgliedId
        )

        return saved
    }
}

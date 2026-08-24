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
    // Issue 24 | BR-RSV-05, BR-RSV-06, BR-RSV-09
    private fun expireReservierungIfNeeded(gegenstand: Gegenstand, today: LocalDate): Gegenstand {
        if (gegenstand.status != GegenstandStatus.reserviert) return gegenstand

        val reservierung = vormerkungRepository.findReservierungByGegenstand(gegenstand.id)
            ?: return gegenstand

        val now = Instant.now(clock)
        if (reservierung.verfaelltAm > now) return gegenstand

        // Reservierung expired: delete it, keep the Vormerkung of the expired member
        vormerkungRepository.deleteReservierung(reservierung.id)

        // BR-RSV-06: advance to next non-blocked member in queue (BR-RSV-09)
        val queue = vormerkungRepository.findQueueByKategorie(gegenstand.kategorieId)
        val nextMitglied = queue.firstOrNull { v ->
            ausleihRepository.findOverdueByMitglied(v.mitgliedId, today).isEmpty()
        }

        return if (nextMitglied != null) {
            vormerkungRepository.saveReservierung(
                Reservierung(
                    gegenstandId = gegenstand.id,
                    mitgliedId = nextMitglied.mitgliedId,
                    erstelltAm = now,
                    verfaelltAm = now.plusSeconds(3L * 24 * 3600)
                )
            )
            vormerkungRepository.deleteVormerkung(nextMitglied.id)
            katalogRepository.updateGegenstand(gegenstand.copy(status = GegenstandStatus.reserviert))
        } else {
            katalogRepository.updateGegenstand(gegenstand.copy(status = GegenstandStatus.verfuegbar))
        }
    }

    // UC-LND-01
    fun gegenstandAusleihen(gegenstandId: GegenstandId, mitgliedId: MitgliedId): Ausleihe {
        val today = LocalDate.now(clock)

        val gegenstand = (katalogRepository.findGegenstandById(gegenstandId)
            ?: throw LeihgutException.GegenstandNichtGefunden(gegenstandId.toString()))
            .let { expireReservierungIfNeeded(it, today) }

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

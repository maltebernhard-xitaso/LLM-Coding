package leihgut.domain.service

import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.*
import leihgut.domain.port.*
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

// UC-INS-01 | BR-DEP-02, BR-MNT-01, BR-MNT-02, BR-RSV-04
class PruefungService(
    private val ausleihRepository: AusleihRepository,
    private val katalogRepository: KatalogRepository,
    private val pruefungRepository: PruefungRepository,
    private val kautionRepository: KautionRepository,
    private val vormerkungRepository: VormerkungRepository,
    private val auditService: AuditService,
    private val clock: Clock
) {
    private val allowedZustaende = setOf(
        GegenstandStatus.verfuegbar,
        GegenstandStatus.wartungsfaellig,
        GegenstandStatus.ausgemustert
    )

    fun pruefungAbschliessen(
        ausleihId: AusleihId,
        beschreibung: String,
        kautionsabzugEur: BigDecimal,
        neuerZustandStr: String
    ): Ausleihe {
        val now = Instant.now(clock)
        val today = LocalDate.now(clock)

        val ausleihe = ausleihRepository.findById(ausleihId)
            ?: throw LeihgutException.AusleiheNichtGefunden(ausleihId.toString())

        if (ausleihe.status != AusleihStatus.zurueckgegeben) {
            throw LeihgutException.AusleiheNichtZurueckgegeben(ausleihId.toString())
        }

        // BR-DEP-02: kautionsabzug must not exceed kaution
        if (kautionsabzugEur > ausleihe.kautionBetragEur) {
            throw LeihgutException.AbzugUebersteigtKaution(
                kautionsabzugEur.toPlainString(),
                ausleihe.kautionBetragEur.toPlainString()
            )
        }

        val requestedStatus = try {
            GegenstandStatus.valueOf(neuerZustandStr)
        } catch (e: IllegalArgumentException) {
            throw LeihgutException.UngueltigerZustand(neuerZustandStr)
        }
        if (requestedStatus !in allowedZustaende) {
            throw LeihgutException.UngueltigerZustand(neuerZustandStr)
        }

        val gegenstand = katalogRepository.findGegenstandById(ausleihe.gegenstandId)
            ?: throw LeihgutException.GegenstandNichtGefunden(ausleihe.gegenstandId.toString())

        val kategorie = katalogRepository.findKategorieById(gegenstand.kategorieId)
            ?: throw LeihgutException.KategorieNichtGefunden(gegenstand.kategorieId.toString())

        val neuesNutzungszaehler = gegenstand.nutzungszaehler + 1

        // BR-MNT-01/02: override verfuegbar → wartungsfaellig when maintenance threshold reached
        val neuerStatus = if (requestedStatus == GegenstandStatus.verfuegbar &&
            neuesNutzungszaehler >= kategorie.wartungsintervallAnzahl
        ) {
            GegenstandStatus.wartungsfaellig
        } else {
            requestedStatus
        }

        pruefungRepository.savePruefprotokoll(
            Pruefprotokoll(
                ausleihId = ausleihId,
                zustandsBeschreibung = beschreibung,
                kautionsabzugEur = kautionsabzugEur,
                erstelltAm = now
            )
        )

        val savedAusleihe = ausleihRepository.update(ausleihe.copy(status = AusleihStatus.abgeschlossen))

        katalogRepository.updateGegenstand(
            gegenstand.copy(nutzungszaehler = neuesNutzungszaehler, status = neuerStatus)
        )

        // FREIGABE: return (kaution - abzug) to member
        kautionRepository.save(
            Kautionsbewegung(
                ausleihId = ausleihId,
                typ = KautionsbewegungTyp.FREIGABE,
                betragEur = ausleihe.kautionBetragEur - kautionsabzugEur,
                zeitstempel = now,
                ausloser = "PRUEFUNG"
            )
        )

        if (kautionsabzugEur > BigDecimal.ZERO) {
            kautionRepository.save(
                Kautionsbewegung(
                    ausleihId = ausleihId,
                    typ = KautionsbewegungTyp.ABZUG,
                    betragEur = kautionsabzugEur,
                    zeitstempel = now,
                    ausloser = "PRUEFUNG"
                )
            )
        }

        auditService.logStatusChange(
            ereignisTyp = "PRUEFUNG_ABGESCHLOSSEN",
            entityId = gegenstand.id,
            vonStatus = GegenstandStatus.in_pruefung.name,
            nachStatus = neuerStatus.name,
            ausloser = "PRUEFUNG"
        )

        // BR-RSV-04: if verfuegbar and queue exists, reserve for first non-blocked member
        if (neuerStatus == GegenstandStatus.verfuegbar) {
            val queue = vormerkungRepository.findQueueByKategorie(gegenstand.kategorieId)
            val nextMitglied = queue.firstOrNull { v ->
                ausleihRepository.findOverdueByMitglied(v.mitgliedId, today).isEmpty()
            }
            if (nextMitglied != null) {
                vormerkungRepository.saveReservierung(
                    Reservierung(
                        gegenstandId = gegenstand.id,
                        mitgliedId = nextMitglied.mitgliedId,
                        erstelltAm = now,
                        verfaelltAm = now.plusSeconds(48 * 3600)
                    )
                )
                vormerkungRepository.deleteVormerkung(nextMitglied.id)
            }
        }

        return savedAusleihe
    }
}

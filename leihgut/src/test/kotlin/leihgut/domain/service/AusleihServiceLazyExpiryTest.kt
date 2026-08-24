package leihgut.domain.service

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.*
import leihgut.domain.model.*
import leihgut.domain.port.*
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

// Issue 24 | BR-RSV-05, BR-RSV-06, BR-RSV-09
class AusleihServiceLazyExpiryTest : FunSpec({
    val ausleihRepo = mockk<AusleihRepository>()
    val vormerkungRepo = mockk<VormerkungRepository>()
    val katalogRepo = mockk<KatalogRepository>()
    val einweisungRepo = mockk<EinweisungRepository>()
    val auditRepo = mockk<AuditRepository>(relaxed = true)
    val auditService = mockk<AuditService>(relaxed = true)

    val fixedDate = LocalDate.of(2025, 6, 1)
    val clock = Clock.fixed(fixedDate.atStartOfDay(ZoneId.of("UTC")).toInstant(), ZoneId.of("UTC"))
    val now = fixedDate.atStartOfDay(ZoneId.of("UTC")).toInstant()
    val today = fixedDate

    val service = AusleihService(ausleihRepo, vormerkungRepo, katalogRepo, einweisungRepo, auditRepo, auditService, clock)

    beforeTest { clearAllMocks() }

    val kategorieId = UUID.randomUUID()
    val gegenstandId = UUID.randomUUID()
    val mitgliedId = "M-001"

    val kategorie = Kategorie(
        id = kategorieId,
        name = "Schleifmaschine",
        leihdauerTage = 7,
        wartungsintervallAnzahl = 20,
        einweisungspflichtig = false
    )
    val gegenstand = Gegenstand(
        id = gegenstandId,
        inventarnummer = "INV-002",
        status = GegenstandStatus.reserviert,
        wiederbeschaffungswertEur = BigDecimal("200"),
        nutzungszaehler = 0,
        kategorieId = kategorieId
    )

    fun setupAusleihHappy(gegenstandForBR: Gegenstand = gegenstand.copy(status = GegenstandStatus.verfuegbar)) {
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, today) } returns emptyList()
        every { ausleihRepo.findActiveByMitglied(mitgliedId) } returns emptyList()
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { ausleihRepo.save(any()) } answers { firstArg() }
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }
        every { auditRepo.saveKautionsbewegung(any()) } answers { firstArg() }
        // Return the updated gegenstand when status update is done
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstandForBR
    }

    // BR-RSV-06: expired Reservierung, empty queue → gegenstand becomes verfuegbar, ausleihe proceeds
    test("gegenstandAusleihen expires stale Reservierung and lends when queue is empty") {
        val expiredRes = Reservierung(
            gegenstandId = gegenstandId,
            mitgliedId = "M-OTHER",
            erstelltAm = now.minusSeconds(5 * 24 * 3600),
            verfaelltAm = now.minusSeconds(2 * 24 * 3600)  // expired 2 days ago
        )
        val verfuegbarerGegenstand = gegenstand.copy(status = GegenstandStatus.verfuegbar)

        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { vormerkungRepo.findReservierungByGegenstand(gegenstandId) } returns expiredRes
        every { vormerkungRepo.deleteReservierung(expiredRes.id) } just Runs
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns emptyList()
        every { katalogRepo.updateGegenstand(match { it.status == GegenstandStatus.verfuegbar }) } returns verfuegbarerGegenstand
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, today) } returns emptyList()
        every { ausleihRepo.findActiveByMitglied(mitgliedId) } returns emptyList()
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { ausleihRepo.save(any()) } answers { firstArg() }
        every { katalogRepo.updateGegenstand(match { it.status == GegenstandStatus.in_ausleihe }) } returns verfuegbarerGegenstand.copy(status = GegenstandStatus.in_ausleihe)

        val result = service.gegenstandAusleihen(gegenstandId, mitgliedId)

        result.mitgliedId shouldBe mitgliedId
        verify { vormerkungRepo.deleteReservierung(expiredRes.id) }
        verify { katalogRepo.updateGegenstand(match { it.status == GegenstandStatus.verfuegbar }) }
    }

    // BR-RSV-06/BR-RSV-09: expired Reservierung, next non-blocked member gets new Reservierung
    test("gegenstandAusleihen assigns new Reservierung to next non-blocked member on expiry") {
        val expiredRes = Reservierung(
            gegenstandId = gegenstandId,
            mitgliedId = "M-EXPIRED",
            erstelltAm = now.minusSeconds(5 * 24 * 3600),
            verfaelltAm = now.minusSeconds(1)  // just expired
        )
        val nextMitglied = "M-NEXT"
        val nextVm = Vormerkung(mitgliedId = nextMitglied, kategorieId = kategorieId, eingangszeit = now.minusSeconds(200))

        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { vormerkungRepo.findReservierungByGegenstand(gegenstandId) } returns expiredRes
        every { vormerkungRepo.deleteReservierung(expiredRes.id) } just Runs
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns listOf(nextVm)
        every { ausleihRepo.findOverdueByMitglied(nextMitglied, today) } returns emptyList()
        every { vormerkungRepo.saveReservierung(any()) } answers { firstArg() }
        every { vormerkungRepo.deleteVormerkung(nextVm.id) } just Runs
        val reserviertGegenstand = gegenstand.copy(status = GegenstandStatus.reserviert)
        every { katalogRepo.updateGegenstand(match { it.status == GegenstandStatus.reserviert }) } returns reserviertGegenstand

        // After expiry a new Reservierung for nextMitglied is created;
        // mitgliedId tries to borrow but it's now reserved for nextMitglied → not available
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, today) } returns emptyList()
        // The loan will throw GegenstandNichtVerfuegbar (reserved for someone else), which is correct
        try { service.gegenstandAusleihen(gegenstandId, mitgliedId) } catch (_: Exception) {}

        verify { vormerkungRepo.deleteReservierung(expiredRes.id) }
        verify { vormerkungRepo.saveReservierung(match { it.mitgliedId == nextMitglied && it.gegenstandId == gegenstandId }) }
        verify { vormerkungRepo.deleteVormerkung(nextVm.id) }
    }

    // BR-RSV-05: non-expired Reservierung → expiry handler not triggered
    test("gegenstandAusleihen does not expire valid Reservierung") {
        val validRes = Reservierung(
            gegenstandId = gegenstandId,
            mitgliedId = mitgliedId,
            erstelltAm = now.minusSeconds(3600),
            verfaelltAm = now.plusSeconds(2 * 24 * 3600)  // expires in 2 days
        )

        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { vormerkungRepo.findReservierungByGegenstand(gegenstandId) } returns validRes
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, today) } returns emptyList()
        every { ausleihRepo.findActiveByMitglied(mitgliedId) } returns emptyList()
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { ausleihRepo.save(any()) } answers { firstArg() }
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }
        every { vormerkungRepo.deleteReservierung(any()) } just Runs

        service.gegenstandAusleihen(gegenstandId, mitgliedId)

        // Expiry handler must not have consulted the queue or created a new Reservierung
        verify(exactly = 0) { vormerkungRepo.findQueueByKategorie(any()) }
        verify(exactly = 0) { vormerkungRepo.saveReservierung(any()) }
    }

    // verfuegbar item: no expiry check needed
    test("gegenstandAusleihen does not query Reservierung for verfuegbar Gegenstand") {
        val verfuegbar = gegenstand.copy(status = GegenstandStatus.verfuegbar)
        every { katalogRepo.findGegenstandById(gegenstandId) } returns verfuegbar
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, today) } returns emptyList()
        every { ausleihRepo.findActiveByMitglied(mitgliedId) } returns emptyList()
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { ausleihRepo.save(any()) } answers { firstArg() }
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }

        service.gegenstandAusleihen(gegenstandId, mitgliedId)

        verify(exactly = 0) { vormerkungRepo.findReservierungByGegenstand(any()) }
    }
})

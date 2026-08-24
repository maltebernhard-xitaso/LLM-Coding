package leihgut.domain.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.*
import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.*
import leihgut.domain.port.*
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

// UC-MNT-01 | BR-MNT-03, BR-MNT-04, BR-RSV-04, BR-RSV-09
class WartungServiceTest : FunSpec({
    val katalogRepo = mockk<KatalogRepository>()
    val ausleihRepo = mockk<AusleihRepository>()
    val vormerkungRepo = mockk<VormerkungRepository>()
    val auditService = mockk<AuditService>(relaxed = true)

    val fixedInstant = Instant.parse("2025-06-01T10:00:00Z")
    val clock = Clock.fixed(fixedInstant, ZoneId.of("UTC"))
    val today = LocalDate.of(2025, 6, 1)

    val service = WartungService(katalogRepo, ausleihRepo, vormerkungRepo, auditService, clock)

    beforeTest { clearAllMocks() }

    val kategorieId = UUID.randomUUID()
    val gegenstandId = UUID.randomUUID()

    val gegenstand = Gegenstand(
        id = gegenstandId,
        inventarnummer = "INV-001",
        status = GegenstandStatus.wartungsfaellig,
        wiederbeschaffungswertEur = BigDecimal("300"),
        nutzungszaehler = 10,
        kategorieId = kategorieId
    )

    // UC-MNT-01 happy path: wartungsfaellig, no queue → verfuegbar, nutzungszaehler reset
    test("wartungAbschliessen resets nutzungszaehler and sets status verfuegbar when queue is empty") {
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns emptyList()
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }

        val result = service.wartungAbschliessen(gegenstandId)

        result.nutzungszaehler shouldBe 0  // BR-MNT-03
        result.status shouldBe GegenstandStatus.verfuegbar
        verify { katalogRepo.updateGegenstand(match { it.nutzungszaehler == 0 && it.status == GegenstandStatus.verfuegbar }) }
        verify { auditService.logStatusChange(ereignisTyp = "WARTUNG_ABGESCHLOSSEN", entityId = gegenstandId, vonStatus = "wartungsfaellig", nachStatus = "verfuegbar", ausloser = "WARTUNG") }
    }

    // BR-RSV-04: queue with non-blocked member → reserviert, Reservierung created
    test("wartungAbschliessen sets status reserviert and creates Reservierung when non-blocked member in queue") {
        val mitglied = "M-001"
        val vormerkung = Vormerkung(mitgliedId = mitglied, kategorieId = kategorieId, eingangszeit = fixedInstant)
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns listOf(vormerkung)
        every { ausleihRepo.findOverdueByMitglied(mitglied, today) } returns emptyList()
        every { vormerkungRepo.saveReservierung(any()) } answers { firstArg() }
        every { vormerkungRepo.deleteVormerkung(vormerkung.id) } just Runs
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }

        val result = service.wartungAbschliessen(gegenstandId)

        result.status shouldBe GegenstandStatus.reserviert
        result.nutzungszaehler shouldBe 0
        verify { vormerkungRepo.saveReservierung(match { it.gegenstandId == gegenstandId && it.mitgliedId == mitglied }) }
        verify { vormerkungRepo.deleteVormerkung(vormerkung.id) }
    }

    // BR-RSV-09: blocked first member is skipped, next gets Reservierung
    test("wartungAbschliessen skips blocked member and assigns to next non-blocked member") {
        val blockedMitglied = "M-BLOCKED"
        val goodMitglied = "M-002"
        val vm1 = Vormerkung(mitgliedId = blockedMitglied, kategorieId = kategorieId, eingangszeit = fixedInstant.minusSeconds(100))
        val vm2 = Vormerkung(mitgliedId = goodMitglied, kategorieId = kategorieId, eingangszeit = fixedInstant)
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns listOf(vm1, vm2)
        every { ausleihRepo.findOverdueByMitglied(blockedMitglied, today) } returns listOf(mockk())
        every { ausleihRepo.findOverdueByMitglied(goodMitglied, today) } returns emptyList()
        every { vormerkungRepo.saveReservierung(any()) } answers { firstArg() }
        every { vormerkungRepo.deleteVormerkung(vm2.id) } just Runs
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }

        val result = service.wartungAbschliessen(gegenstandId)

        result.status shouldBe GegenstandStatus.reserviert
        verify { vormerkungRepo.saveReservierung(match { it.mitgliedId == goodMitglied }) }
        verify { vormerkungRepo.deleteVormerkung(vm2.id) }
    }

    // BR-RSV-09: all queue members blocked → verfuegbar
    test("wartungAbschliessen sets verfuegbar when all queue members are blocked") {
        val blocked = "M-BLOCKED"
        val vm = Vormerkung(mitgliedId = blocked, kategorieId = kategorieId, eingangszeit = fixedInstant)
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns listOf(vm)
        every { ausleihRepo.findOverdueByMitglied(blocked, today) } returns listOf(mockk())
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }

        val result = service.wartungAbschliessen(gegenstandId)

        result.status shouldBe GegenstandStatus.verfuegbar
        verify(exactly = 0) { vormerkungRepo.saveReservierung(any()) }
    }

    // Error: Gegenstand not found
    test("wartungAbschliessen throws GegenstandNichtGefunden when Gegenstand does not exist") {
        every { katalogRepo.findGegenstandById(gegenstandId) } returns null

        shouldThrow<LeihgutException.GegenstandNichtGefunden> {
            service.wartungAbschliessen(gegenstandId)
        }
    }

    // BR-MNT-03/04: only wartungsfaellig items can be serviced
    test("wartungAbschliessen throws GegenstandNichtWartungsfaellig when status is not wartungsfaellig") {
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand.copy(status = GegenstandStatus.verfuegbar)

        shouldThrow<LeihgutException.GegenstandNichtWartungsfaellig> {
            service.wartungAbschliessen(gegenstandId)
        }
    }

    // BR-RSV-05: Reservierung expires after 3 days
    test("wartungAbschliessen creates Reservierung with verfaelltAm = now + 3 days") {
        val mitglied = "M-001"
        val vm = Vormerkung(mitgliedId = mitglied, kategorieId = kategorieId, eingangszeit = fixedInstant)
        var capturedReservierung: Reservierung? = null
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns listOf(vm)
        every { ausleihRepo.findOverdueByMitglied(mitglied, today) } returns emptyList()
        every { vormerkungRepo.saveReservierung(any()) } answers {
            capturedReservierung = firstArg()
            firstArg()
        }
        every { vormerkungRepo.deleteVormerkung(vm.id) } just Runs
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }

        service.wartungAbschliessen(gegenstandId)

        val expected = fixedInstant.plusSeconds(3L * 24 * 3600)
        capturedReservierung!!.verfaelltAm shouldBe expected
    }
})

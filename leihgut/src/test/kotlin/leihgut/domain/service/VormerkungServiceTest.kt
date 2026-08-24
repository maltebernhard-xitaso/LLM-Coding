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
import java.time.ZoneId
import java.util.UUID

// UC-RSV-01 | BR-RSV-01, BR-RSV-02, BR-RSV-08
class VormerkungServiceTest : FunSpec({
    val katalogRepo = mockk<KatalogRepository>()
    val vormerkungRepo = mockk<VormerkungRepository>()
    val auditService = mockk<AuditService>(relaxed = true)

    val fixedInstant = Instant.parse("2025-06-01T10:00:00Z")
    val clock = Clock.fixed(fixedInstant, ZoneId.of("UTC"))

    val service = VormerkungService(katalogRepo, vormerkungRepo, auditService, clock)

    beforeTest { clearAllMocks() }

    val kategorieId = UUID.randomUUID()
    val mitgliedId = "M-001"

    val kategorie = Kategorie(
        id = kategorieId,
        name = "Bohrmaschine",
        leihdauerTage = 7,
        wartungsintervallAnzahl = 20,
        einweisungspflichtig = false
    )
    val gegenstand = Gegenstand(
        id = UUID.randomUUID(),
        inventarnummer = "INV-001",
        status = GegenstandStatus.verfuegbar,
        wiederbeschaffungswertEur = BigDecimal("200"),
        kategorieId = kategorieId
    )

    // UC-RSV-01 happy path: empty queue → position 1
    test("vormerkungAnlegen returns position 1 when queue is empty") {
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { katalogRepo.findAllGegenstaende(null) } returns listOf(gegenstand)
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns emptyList()
        every { vormerkungRepo.saveVormerkung(any()) } answers { firstArg() }

        val (saved, position) = service.vormerkungAnlegen(mitgliedId, kategorieId)

        position shouldBe 1
        saved.mitgliedId shouldBe mitgliedId
        saved.kategorieId shouldBe kategorieId
        verify { vormerkungRepo.saveVormerkung(match { it.mitgliedId == mitgliedId && it.kategorieId == kategorieId }) }
    }

    // BR-RSV-02: duplicates allowed; second entry gets position 2
    test("vormerkungAnlegen returns correct position when queue already has entries") {
        val existing = listOf(
            Vormerkung(mitgliedId = "M-002", kategorieId = kategorieId, eingangszeit = fixedInstant.minusSeconds(10))
        )
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { katalogRepo.findAllGegenstaende(null) } returns listOf(gegenstand)
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns existing
        every { vormerkungRepo.saveVormerkung(any()) } answers { firstArg() }

        val (_, position) = service.vormerkungAnlegen(mitgliedId, kategorieId)

        position shouldBe 2
    }

    // BR-RSV-02: same member can create multiple Vormerkungen
    test("vormerkungAnlegen allows same mitglied to create duplicate Vormerkung") {
        val existing = listOf(
            Vormerkung(mitgliedId = mitgliedId, kategorieId = kategorieId, eingangszeit = fixedInstant.minusSeconds(5))
        )
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { katalogRepo.findAllGegenstaende(null) } returns listOf(gegenstand)
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns existing
        every { vormerkungRepo.saveVormerkung(any()) } answers { firstArg() }

        val (saved, position) = service.vormerkungAnlegen(mitgliedId, kategorieId)

        position shouldBe 2
        saved.mitgliedId shouldBe mitgliedId
    }

    // BR-RSV-08: blocked member can create Vormerkung (no overdue check performed)
    test("vormerkungAnlegen does not check overdue status — blocked members can queue") {
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { katalogRepo.findAllGegenstaende(null) } returns listOf(gegenstand)
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns emptyList()
        every { vormerkungRepo.saveVormerkung(any()) } answers { firstArg() }

        // No AusleihRepository mock needed — if it were called the test would fail
        val (saved, _) = service.vormerkungAnlegen("M-BLOCKED", kategorieId)

        saved.mitgliedId shouldBe "M-BLOCKED"
    }

    // Error: kategorie not found
    test("vormerkungAnlegen throws KategorieNichtGefunden when category does not exist") {
        every { katalogRepo.findKategorieById(kategorieId) } returns null

        shouldThrow<LeihgutException.KategorieNichtGefunden> {
            service.vormerkungAnlegen(mitgliedId, kategorieId)
        }
    }

    // Error: category has no Gegenstand
    test("vormerkungAnlegen throws KategorieNichtGefunden when category has no Gegenstand") {
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { katalogRepo.findAllGegenstaende(null) } returns emptyList()

        shouldThrow<LeihgutException.KategorieNichtGefunden> {
            service.vormerkungAnlegen(mitgliedId, kategorieId)
        }
    }

    // Verify audit log is written
    test("vormerkungAnlegen logs VORMERKUNG_ANGELEGT audit event") {
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { katalogRepo.findAllGegenstaende(null) } returns listOf(gegenstand)
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns emptyList()
        every { vormerkungRepo.saveVormerkung(any()) } answers { firstArg() }

        val (saved, _) = service.vormerkungAnlegen(mitgliedId, kategorieId)

        verify {
            auditService.logStatusChange(
                ereignisTyp = "VORMERKUNG_ANGELEGT",
                entityId = saved.id,
                vonStatus = null,
                nachStatus = "angelegt",
                ausloser = mitgliedId
            )
        }
    }
})

package leihgut.domain.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.*
import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.*
import leihgut.domain.port.KatalogRepository
import java.math.BigDecimal
import java.time.Clock
import java.util.UUID

// UC-CAT-01, UC-CAT-02
class KatalogServiceTest : FunSpec({
    val katalogRepo = mockk<KatalogRepository>()
    val auditService = mockk<AuditService>(relaxed = true)
    val clock = Clock.systemUTC()
    val service = KatalogService(katalogRepo, auditService, clock)

    beforeTest { clearAllMocks() }

    val kategorieId = UUID.randomUUID()
    val katBohrer = Kategorie(
        id = kategorieId,
        name = "Bohrhammer",
        leihdauerTage = 7,
        wartungsintervallAnzahl = 20,
        einweisungspflichtig = false
    )

    // UC-CAT-02
    test("kategorieAnlegen saves and returns the category") {
        every { katalogRepo.saveKategorie(any()) } answers { firstArg() }

        val result = service.kategorieAnlegen("Bohrhammer", 7, 20, false)

        result.name shouldBe "Bohrhammer"
        result.leihdauerTage shouldBe 7
        result.einweisungspflichtig shouldBe false
        verify(exactly = 1) { katalogRepo.saveKategorie(any()) }
    }

    // UC-CAT-01 | BR-CAT-01: unique inventarnummer
    test("gegenstandAnlegen throws InventarnummerBereitsVergeben when duplicate") {
        every { katalogRepo.findGegenstandByInventarnummer("INV-001") } returns mockk()

        shouldThrow<LeihgutException.InventarnummerBereitsVergeben> {
            service.gegenstandAnlegen("INV-001", kategorieId, BigDecimal("300"))
        }
    }

    // UC-CAT-01 | KategorieNichtGefunden
    test("gegenstandAnlegen throws KategorieNichtGefunden when category missing") {
        every { katalogRepo.findGegenstandByInventarnummer("INV-002") } returns null
        every { katalogRepo.findKategorieById(kategorieId) } returns null

        shouldThrow<LeihgutException.KategorieNichtGefunden> {
            service.gegenstandAnlegen("INV-002", kategorieId, BigDecimal("300"))
        }
    }

    // UC-CAT-01 happy path
    test("gegenstandAnlegen saves gegenstand with verfuegbar status") {
        every { katalogRepo.findGegenstandByInventarnummer("INV-003") } returns null
        every { katalogRepo.findKategorieById(kategorieId) } returns katBohrer
        every { katalogRepo.saveGegenstand(any()) } answers { firstArg() }

        val result = service.gegenstandAnlegen("INV-003", kategorieId, BigDecimal("300"))

        result.inventarnummer shouldBe "INV-003"
        result.status shouldBe GegenstandStatus.verfuegbar
        result.kategorieId shouldBe kategorieId
        result.id shouldNotBe null
    }

    // BR-CAT-04: kaution is calculated (20%, min 5, max 100)
    test("gegenstandAnlegen stores correct kaution via model") {
        every { katalogRepo.findGegenstandByInventarnummer("INV-004") } returns null
        every { katalogRepo.findKategorieById(kategorieId) } returns katBohrer
        every { katalogRepo.saveGegenstand(any()) } answers { firstArg() }

        val result = service.gegenstandAnlegen("INV-004", kategorieId, BigDecimal("300"))

        result.kautionBetragEur() shouldBe BigDecimal("60")
    }
})

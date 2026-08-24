package leihgut.domain.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.TestCase
import io.kotest.core.test.TestResult
import io.kotest.matchers.shouldBe
import io.mockk.*
import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.*
import leihgut.domain.port.EinweisungRepository
import leihgut.domain.port.KatalogRepository
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

// UC-TRN-01 | BR-LND-04
class EinweisungServiceTest : FunSpec({
    val einweisungRepo = mockk<EinweisungRepository>()
    val katalogRepo = mockk<KatalogRepository>()
    val clock = Clock.systemUTC()
    val service = EinweisungService(einweisungRepo, katalogRepo, clock)

    beforeTest { clearAllMocks() }

    val kategorieId = UUID.randomUUID()
    val mitgliedId = "M-001"
    val kategorie = Kategorie(
        id = kategorieId,
        name = "Kettensäge",
        leihdauerTage = 3,
        wartungsintervallAnzahl = 10,
        einweisungspflichtig = true
    )

    // UC-TRN-01 happy path
    test("einweisungDokumentieren saves new Einweisung when none exists") {
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { einweisungRepo.findByMitgliedAndKategorie(mitgliedId, kategorieId) } returns null
        every { einweisungRepo.save(any()) } answers { firstArg() }

        val result = service.einweisungDokumentieren(mitgliedId, kategorieId)

        result.mitgliedId shouldBe mitgliedId
        result.kategorieId shouldBe kategorieId
        result.dokumentiertAm shouldBe LocalDate.now(clock)
        verify(exactly = 1) { einweisungRepo.save(any()) }
    }

    // VR-TRN-01: idempotent – existing einweisung returned as-is
    test("einweisungDokumentieren returns existing Einweisung (idempotent)") {
        val existing = Einweisung(
            mitgliedId = mitgliedId,
            kategorieId = kategorieId,
            dokumentiertAm = LocalDate.of(2025, 1, 1)
        )
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { einweisungRepo.findByMitgliedAndKategorie(mitgliedId, kategorieId) } returns existing

        val result = service.einweisungDokumentieren(mitgliedId, kategorieId)

        result shouldBe existing
        verify(exactly = 0) { einweisungRepo.save(any()) }
    }

    // KategorieNichtGefunden
    test("einweisungDokumentieren throws when category not found") {
        every { katalogRepo.findKategorieById(kategorieId) } returns null

        shouldThrow<LeihgutException.KategorieNichtGefunden> {
            service.einweisungDokumentieren(mitgliedId, kategorieId)
        }
    }
})

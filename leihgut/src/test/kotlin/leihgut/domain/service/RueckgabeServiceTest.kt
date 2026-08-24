package leihgut.domain.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.*
import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.*
import leihgut.domain.port.AusleihRepository
import leihgut.domain.port.KatalogRepository
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

// UC-RET-01 | BR-RET-01, BR-RET-02
class RueckgabeServiceTest : FunSpec({
    val ausleihRepo = mockk<AusleihRepository>()
    val katalogRepo = mockk<KatalogRepository>()
    val auditService = mockk<AuditService>(relaxed = true)
    val clock = Clock.fixed(
        LocalDate.of(2025, 6, 1).atStartOfDay(ZoneId.of("UTC")).toInstant(),
        ZoneId.of("UTC")
    )
    val service = RueckgabeService(ausleihRepo, katalogRepo, auditService, clock)

    beforeTest { clearAllMocks() }

    val gegenstandId = UUID.randomUUID()
    val ausleihId = UUID.randomUUID()
    val mitgliedId = "M-001"

    val gegenstand = Gegenstand(
        id = gegenstandId,
        inventarnummer = "INV-001",
        status = GegenstandStatus.in_ausleihe,
        wiederbeschaffungswertEur = BigDecimal("300"),
        nutzungszaehler = 1,
        kategorieId = UUID.randomUUID()
    )
    val ausleihe = Ausleihe(
        id = ausleihId,
        gegenstandId = gegenstandId,
        mitgliedId = mitgliedId,
        ausgabeDatum = LocalDate.of(2025, 5, 25),
        rueckgabefrist = LocalDate.of(2025, 6, 1),
        kautionBetragEur = BigDecimal("60"),
        status = AusleihStatus.aktiv
    )

    // UC-RET-01 happy path: sets zurueckgegeben + in_pruefung, logs audit
    test("rueckgabeEntgegennehmen sets ausleihe to zurueckgegeben and gegenstand to in_pruefung") {
        every { ausleihRepo.findById(ausleihId) } returns ausleihe
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { ausleihRepo.update(any()) } answers { firstArg() }
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }

        val result = service.rueckgabeEntgegennehmen(ausleihId, null)

        result.status shouldBe AusleihStatus.zurueckgegeben
        result.auffaelligkeiten shouldBe null
        verify(exactly = 1) { ausleihRepo.update(match { it.status == AusleihStatus.zurueckgegeben }) }
        verify(exactly = 1) { katalogRepo.updateGegenstand(match { it.status == GegenstandStatus.in_pruefung }) }
    }

    // BR-RET-02: auffaelligkeiten are saved on the ausleihe
    test("rueckgabeEntgegennehmen saves auffaelligkeiten") {
        every { ausleihRepo.findById(ausleihId) } returns ausleihe
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { ausleihRepo.update(any()) } answers { firstArg() }
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }

        val result = service.rueckgabeEntgegennehmen(ausleihId, "Kratzer am Gehäuse")

        result.auffaelligkeiten shouldBe "Kratzer am Gehäuse"
        verify { ausleihRepo.update(match { it.auffaelligkeiten == "Kratzer am Gehäuse" }) }
    }

    // BR-RET-01: throw AusleiheNichtGefunden when ausleihe does not exist
    test("rueckgabeEntgegennehmen throws AusleiheNichtGefunden when ausleihe missing") {
        every { ausleihRepo.findById(ausleihId) } returns null

        shouldThrow<LeihgutException.AusleiheNichtGefunden> {
            service.rueckgabeEntgegennehmen(ausleihId, null)
        }
    }

    // BR-RET-01: throw AusleiheNichtAktiv when ausleihe is not aktiv
    test("rueckgabeEntgegennehmen throws AusleiheNichtAktiv when already zurueckgegeben") {
        every { ausleihRepo.findById(ausleihId) } returns ausleihe.copy(status = AusleihStatus.zurueckgegeben)

        shouldThrow<LeihgutException.AusleiheNichtAktiv> {
            service.rueckgabeEntgegennehmen(ausleihId, null)
        }
    }

    // BR-RET-01: throw AusleiheNichtAktiv when ausleihe is abgeschlossen
    test("rueckgabeEntgegennehmen throws AusleiheNichtAktiv when already abgeschlossen") {
        every { ausleihRepo.findById(ausleihId) } returns ausleihe.copy(status = AusleihStatus.abgeschlossen)

        shouldThrow<LeihgutException.AusleiheNichtAktiv> {
            service.rueckgabeEntgegennehmen(ausleihId, null)
        }
    }

    // Audit log is written with correct status transition
    test("rueckgabeEntgegennehmen logs ZustandswechselLog in_ausleihe → in_pruefung") {
        every { ausleihRepo.findById(ausleihId) } returns ausleihe
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { ausleihRepo.update(any()) } answers { firstArg() }
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }

        service.rueckgabeEntgegennehmen(ausleihId, null)

        verify {
            auditService.logStatusChange(
                ereignisTyp = "RUECKGABE_ENTGEGENGENOMMEN",
                entityId = gegenstandId,
                vonStatus = GegenstandStatus.in_ausleihe.name,
                nachStatus = GegenstandStatus.in_pruefung.name,
                ausloser = mitgliedId
            )
        }
    }
})

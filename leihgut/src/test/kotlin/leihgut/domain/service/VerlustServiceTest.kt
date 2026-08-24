package leihgut.domain.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.*
import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.*
import leihgut.domain.port.AusleihRepository
import leihgut.domain.port.KatalogRepository
import leihgut.domain.port.KautionRepository
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

// UC-LOS-01 | BR-DEP-03, BR-DEP-04
class VerlustServiceTest : FunSpec({
    val ausleihRepo = mockk<AusleihRepository>()
    val katalogRepo = mockk<KatalogRepository>()
    val kautionRepo = mockk<KautionRepository>(relaxed = true)
    val auditService = mockk<AuditService>(relaxed = true)
    val clock = Clock.fixed(
        LocalDate.of(2025, 6, 1).atStartOfDay(ZoneId.of("UTC")).toInstant(),
        ZoneId.of("UTC")
    )
    val service = VerlustService(ausleihRepo, katalogRepo, kautionRepo, auditService, clock)

    beforeTest { clearAllMocks() }

    val gegenstandId = UUID.randomUUID()
    val ausleihId = UUID.randomUUID()
    val ausloeserId = "WART-001"

    val gegenstand = Gegenstand(
        id = gegenstandId,
        inventarnummer = "INV-001",
        status = GegenstandStatus.in_ausleihe,
        wiederbeschaffungswertEur = BigDecimal("300"),
        nutzungszaehler = 3,
        kategorieId = UUID.randomUUID()
    )
    val ausleiheAktiv = Ausleihe(
        id = ausleihId,
        gegenstandId = gegenstandId,
        mitgliedId = "M-001",
        ausgabeDatum = LocalDate.of(2025, 5, 25),
        rueckgabefrist = LocalDate.of(2025, 6, 1),
        kautionBetragEur = BigDecimal("60"),
        status = AusleihStatus.aktiv
    )

    fun setupHappy(ausleihe: Ausleihe = ausleiheAktiv) {
        every { ausleihRepo.findById(ausleihId) } returns ausleihe
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { ausleihRepo.update(any()) } answers { firstArg() }
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }
    }

    // UC-LOS-01 happy path (aktiv): sets abgeschlossen + ausgemustert + full abzug
    test("gegenstandAlsVerlorenMelden closes aktiv ausleihe and retires gegenstand") {
        setupHappy()

        val result = service.gegenstandAlsVerlorenMelden(ausleihId, ausloeserId)

        result.status shouldBe AusleihStatus.abgeschlossen
        verify { katalogRepo.updateGegenstand(match { it.status == GegenstandStatus.ausgemustert }) }
        verify { ausleihRepo.update(match { it.status == AusleihStatus.abgeschlossen }) }
    }

    // BR-DEP-04: full kautionBetragEur is charged as ABZUG
    test("gegenstandAlsVerlorenMelden saves full kaution as ABZUG Kautionsbewegung") {
        setupHappy()

        service.gegenstandAlsVerlorenMelden(ausleihId, ausloeserId)

        verify {
            kautionRepo.save(match {
                it.typ == KautionsbewegungTyp.ABZUG && it.betragEur == BigDecimal("60") && it.ausloser == ausloeserId
            })
        }
    }

    // UC-LOS-01 happy path (zurueckgegeben): loss can also be reported after return
    test("gegenstandAlsVerlorenMelden works when ausleihe is zurueckgegeben") {
        setupHappy(ausleiheAktiv.copy(status = AusleihStatus.zurueckgegeben))

        val result = service.gegenstandAlsVerlorenMelden(ausleihId, ausloeserId)

        result.status shouldBe AusleihStatus.abgeschlossen
    }

    // AusleiheNichtGefunden when ausleihe does not exist
    test("gegenstandAlsVerlorenMelden throws AusleiheNichtGefunden when ausleihe missing") {
        every { ausleihRepo.findById(ausleihId) } returns null

        shouldThrow<LeihgutException.AusleiheNichtGefunden> {
            service.gegenstandAlsVerlorenMelden(ausleihId, ausloeserId)
        }
    }

    // BR-DEP-03: throw AusleiheNichtAktiv when already abgeschlossen
    test("gegenstandAlsVerlorenMelden throws AusleiheNichtAktiv when ausleihe already abgeschlossen") {
        every { ausleihRepo.findById(ausleihId) } returns ausleiheAktiv.copy(status = AusleihStatus.abgeschlossen)

        shouldThrow<LeihgutException.AusleiheNichtAktiv> {
            service.gegenstandAlsVerlorenMelden(ausleihId, ausloeserId)
        }
    }

    // Audit log GEGENSTAND_AUSGEMUSTERT is written
    test("gegenstandAlsVerlorenMelden logs GEGENSTAND_AUSGEMUSTERT audit event") {
        setupHappy()

        service.gegenstandAlsVerlorenMelden(ausleihId, ausloeserId)

        verify {
            auditService.logStatusChange(
                ereignisTyp = "GEGENSTAND_AUSGEMUSTERT",
                entityId = gegenstandId,
                vonStatus = GegenstandStatus.in_ausleihe.name,
                nachStatus = GegenstandStatus.ausgemustert.name,
                ausloser = ausloeserId
            )
        }
    }
})

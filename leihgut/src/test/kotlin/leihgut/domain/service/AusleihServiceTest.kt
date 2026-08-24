package leihgut.domain.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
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

// UC-LND-01 | BR-LND-01..04, BR-LND-06..08
class AusleihServiceTest : FunSpec({
    val ausleihRepo = mockk<AusleihRepository>()
    val vormerkungRepo = mockk<VormerkungRepository>()
    val katalogRepo = mockk<KatalogRepository>()
    val einweisungRepo = mockk<EinweisungRepository>()
    val auditRepo = mockk<AuditRepository>(relaxed = true)
    val auditService = mockk<AuditService>(relaxed = true)
    val fixedDate = LocalDate.of(2025, 6, 1)
    val clock = Clock.fixed(fixedDate.atStartOfDay(ZoneId.of("UTC")).toInstant(), ZoneId.of("UTC"))
    val service = AusleihService(ausleihRepo, vormerkungRepo, katalogRepo, einweisungRepo, auditRepo, auditService, clock)

    beforeTest { clearAllMocks() }

    val kategorieId = UUID.randomUUID()
    val gegenstandId = UUID.randomUUID()
    val mitgliedId = "M-001"

    val kategorie = Kategorie(
        id = kategorieId,
        name = "Bohrhammer",
        leihdauerTage = 7,
        wartungsintervallAnzahl = 20,
        einweisungspflichtig = false
    )
    val gegenstand = Gegenstand(
        id = gegenstandId,
        inventarnummer = "INV-001",
        status = GegenstandStatus.verfuegbar,
        wiederbeschaffungswertEur = BigDecimal("300"),
        nutzungszaehler = 0,
        kategorieId = kategorieId
    )

    // UC-LND-01 happy path: verfuegbar item, no overdue, <3 loans, no einweisung required
    test("gegenstandAusleihen creates Ausleihe with correct fields for verfuegbar item") {
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, fixedDate) } returns emptyList()
        every { ausleihRepo.findActiveByMitglied(mitgliedId) } returns emptyList()
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { einweisungRepo.findByMitgliedAndKategorie(any(), any()) } returns null
        every { ausleihRepo.save(any()) } answers { firstArg() }
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }

        val result = service.gegenstandAusleihen(gegenstandId, mitgliedId)

        result.gegenstandId shouldBe gegenstandId
        result.mitgliedId shouldBe mitgliedId
        result.ausgabeDatum shouldBe fixedDate
        result.rueckgabefrist shouldBe fixedDate.plusDays(7)
        result.kautionBetragEur shouldBe BigDecimal("60")
        result.status shouldBe AusleihStatus.aktiv
        result.verlaengert shouldBe false
        verify(exactly = 1) { ausleihRepo.save(any()) }
        verify(exactly = 1) { katalogRepo.updateGegenstand(match { it.status == GegenstandStatus.in_ausleihe && it.nutzungszaehler == 1 }) }
    }

    // BR-LND-01: throw GegenstandNichtVerfuegbar when status = in_ausleihe
    test("gegenstandAusleihen throws GegenstandNichtVerfuegbar when status is in_ausleihe") {
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand.copy(status = GegenstandStatus.in_ausleihe)

        shouldThrow<LeihgutException.GegenstandNichtVerfuegbar> {
            service.gegenstandAusleihen(gegenstandId, mitgliedId)
        }
    }

    // BR-LND-01: allow ausleihen when status = reserviert AND reservierung.mitgliedId matches
    test("gegenstandAusleihen succeeds when status is reserviert and reservierung belongs to mitglied") {
        val reservierung = Reservierung(
            gegenstandId = gegenstandId,
            mitgliedId = mitgliedId,
            erstelltAm = Instant.now(),
            verfaelltAm = Instant.now().plusSeconds(3600)
        )
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand.copy(status = GegenstandStatus.reserviert)
        every { vormerkungRepo.findReservierungByGegenstand(gegenstandId) } returns reservierung
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, fixedDate) } returns emptyList()
        every { ausleihRepo.findActiveByMitglied(mitgliedId) } returns emptyList()
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { einweisungRepo.findByMitgliedAndKategorie(any(), any()) } returns null
        every { ausleihRepo.save(any()) } answers { firstArg() }
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }
        every { vormerkungRepo.deleteReservierung(reservierung.id) } just Runs

        val result = service.gegenstandAusleihen(gegenstandId, mitgliedId)

        result shouldNotBe null
        verify(exactly = 1) { vormerkungRepo.deleteReservierung(reservierung.id) }
    }

    // BR-LND-01: throw when reserviert but reservierung is for another member
    test("gegenstandAusleihen throws GegenstandNichtVerfuegbar when reserviert for different mitglied") {
        val reservierung = Reservierung(
            gegenstandId = gegenstandId,
            mitgliedId = "OTHER-MEMBER",
            erstelltAm = Instant.now(),
            verfaelltAm = Instant.now().plusSeconds(3600)
        )
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand.copy(status = GegenstandStatus.reserviert)
        every { vormerkungRepo.findReservierungByGegenstand(gegenstandId) } returns reservierung

        shouldThrow<LeihgutException.GegenstandNichtVerfuegbar> {
            service.gegenstandAusleihen(gegenstandId, mitgliedId)
        }
    }

    // BR-LND-03: throw MitgliedGesperrt when overdue loans exist
    test("gegenstandAusleihen throws MitgliedGesperrt when overdue loans exist") {
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, fixedDate) } returns listOf(mockk())

        shouldThrow<LeihgutException.MitgliedGesperrt> {
            service.gegenstandAusleihen(gegenstandId, mitgliedId)
        }
    }

    // BR-LND-02: throw AusleihLimitUeberschritten when 3 active loans
    test("gegenstandAusleihen throws AusleihLimitUeberschritten when 3 active loans exist") {
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, fixedDate) } returns emptyList()
        every { ausleihRepo.findActiveByMitglied(mitgliedId) } returns listOf(mockk(), mockk(), mockk())

        shouldThrow<LeihgutException.AusleihLimitUeberschritten> {
            service.gegenstandAusleihen(gegenstandId, mitgliedId)
        }
    }

    // BR-LND-04: throw EinweisungFehlt when einweisungspflichtig and no einweisung found
    test("gegenstandAusleihen throws EinweisungFehlt when einweisung required but missing") {
        val katMitEinweisung = kategorie.copy(einweisungspflichtig = true)
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, fixedDate) } returns emptyList()
        every { ausleihRepo.findActiveByMitglied(mitgliedId) } returns emptyList()
        every { katalogRepo.findKategorieById(kategorieId) } returns katMitEinweisung
        every { einweisungRepo.findByMitgliedAndKategorie(mitgliedId, kategorieId) } returns null

        shouldThrow<LeihgutException.EinweisungFehlt> {
            service.gegenstandAusleihen(gegenstandId, mitgliedId)
        }
    }

    // ausleiheVerlaengern happy path
    test("ausleiheVerlaengern sets verlaengert=true and extends rueckgabefrist by leihdauer") {
        val ausleihId = UUID.randomUUID()
        val originalFrist = fixedDate.plusDays(3)
        val ausleihe = Ausleihe(
            id = ausleihId,
            gegenstandId = gegenstandId,
            mitgliedId = mitgliedId,
            ausgabeDatum = fixedDate.minusDays(4),
            rueckgabefrist = originalFrist,
            kautionBetragEur = BigDecimal("60")
        )
        every { ausleihRepo.findById(ausleihId) } returns ausleihe
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns emptyList()
        every { ausleihRepo.update(any()) } answers { firstArg() }

        val result = service.ausleiheVerlaengern(ausleihId, fixedDate)

        result.verlaengert shouldBe true
        result.rueckgabefrist shouldBe originalFrist.plusDays(7)
        verify(exactly = 1) { ausleihRepo.update(match { it.verlaengert && it.rueckgabefrist == originalFrist.plusDays(7) }) }
    }

    // BereitsVerlaengert: ausleihe.verlaengert=true
    test("ausleiheVerlaengern throws BereitsVerlaengert when already extended") {
        val ausleihId = UUID.randomUUID()
        val ausleihe = Ausleihe(
            id = ausleihId,
            gegenstandId = gegenstandId,
            mitgliedId = mitgliedId,
            ausgabeDatum = fixedDate.minusDays(4),
            rueckgabefrist = fixedDate.plusDays(3),
            kautionBetragEur = BigDecimal("60"),
            verlaengert = true
        )
        every { ausleihRepo.findById(ausleihId) } returns ausleihe

        shouldThrow<LeihgutException.BereitsVerlaengert> {
            service.ausleiheVerlaengern(ausleihId, fixedDate)
        }
    }

    // VerlängerungNichtMoeglich: overdue
    test("ausleiheVerlaengern throws VerlängerungNichtMoeglich when loan is overdue") {
        val ausleihId = UUID.randomUUID()
        val ausleihe = Ausleihe(
            id = ausleihId,
            gegenstandId = gegenstandId,
            mitgliedId = mitgliedId,
            ausgabeDatum = fixedDate.minusDays(10),
            rueckgabefrist = fixedDate.minusDays(1),  // overdue: frist before today
            kautionBetragEur = BigDecimal("60")
        )
        every { ausleihRepo.findById(ausleihId) } returns ausleihe

        shouldThrow<LeihgutException.VerlängerungNichtMoeglich> {
            service.ausleiheVerlaengern(ausleihId, fixedDate)
        }
    }

    // VerlängerungNichtMoeglich: open Vormerkung
    test("ausleiheVerlaengern throws VerlängerungNichtMoeglich when Vormerkung exists for kategorie") {
        val ausleihId = UUID.randomUUID()
        val ausleihe = Ausleihe(
            id = ausleihId,
            gegenstandId = gegenstandId,
            mitgliedId = mitgliedId,
            ausgabeDatum = fixedDate.minusDays(4),
            rueckgabefrist = fixedDate.plusDays(3),
            kautionBetragEur = BigDecimal("60")
        )
        every { ausleihRepo.findById(ausleihId) } returns ausleihe
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstand
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns listOf(mockk())

        shouldThrow<LeihgutException.VerlängerungNichtMoeglich> {
            service.ausleiheVerlaengern(ausleihId, fixedDate)
        }
    }
})

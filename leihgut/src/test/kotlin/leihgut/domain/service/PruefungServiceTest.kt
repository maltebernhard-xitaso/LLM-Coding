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

// UC-INS-01 | BR-DEP-02, BR-MNT-01, BR-MNT-02, BR-RSV-04
class PruefungServiceTest : FunSpec({
    val ausleihRepo = mockk<AusleihRepository>()
    val katalogRepo = mockk<KatalogRepository>()
    val pruefungRepo = mockk<PruefungRepository>(relaxed = true)
    val kautionRepo = mockk<KautionRepository>(relaxed = true)
    val vormerkungRepo = mockk<VormerkungRepository>(relaxed = true)
    val auditService = mockk<AuditService>(relaxed = true)
    val fixedDate = LocalDate.of(2025, 6, 1)
    val clock = Clock.fixed(
        fixedDate.atStartOfDay(ZoneId.of("UTC")).toInstant(),
        ZoneId.of("UTC")
    )
    val service = PruefungService(
        ausleihRepo, katalogRepo, pruefungRepo, kautionRepo, vormerkungRepo, auditService, clock
    )

    beforeTest { clearAllMocks() }

    val kategorieId = UUID.randomUUID()
    val gegenstandId = UUID.randomUUID()
    val ausleihId = UUID.randomUUID()

    val kategorie = Kategorie(
        id = kategorieId,
        name = "Bohrhammer",
        leihdauerTage = 7,
        wartungsintervallAnzahl = 10,
        einweisungspflichtig = false
    )
    val gegenstand = Gegenstand(
        id = gegenstandId,
        inventarnummer = "INV-001",
        status = GegenstandStatus.in_pruefung,
        wiederbeschaffungswertEur = BigDecimal("300"),
        nutzungszaehler = 5,
        kategorieId = kategorieId
    )
    val ausleihe = Ausleihe(
        id = ausleihId,
        gegenstandId = gegenstandId,
        mitgliedId = "M-001",
        ausgabeDatum = LocalDate.of(2025, 5, 25),
        rueckgabefrist = LocalDate.of(2025, 6, 1),
        kautionBetragEur = BigDecimal("60"),
        status = AusleihStatus.zurueckgegeben
    )

    fun setupHappy(gegenstandOverride: Gegenstand = gegenstand) {
        every { ausleihRepo.findById(ausleihId) } returns ausleihe
        every { katalogRepo.findGegenstandById(gegenstandId) } returns gegenstandOverride
        every { katalogRepo.findKategorieById(kategorieId) } returns kategorie
        every { ausleihRepo.update(any()) } answers { firstArg() }
        every { katalogRepo.updateGegenstand(any()) } answers { firstArg() }
        every { kautionRepo.save(any()) } answers { firstArg() }
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns emptyList()
    }

    // UC-INS-01 happy path: no abzug, verfuegbar
    test("pruefungAbschliessen closes inspection, sets status abgeschlossen and verfuegbar") {
        setupHappy()

        val result = service.pruefungAbschliessen(ausleihId, "Gut", BigDecimal.ZERO, "verfuegbar")

        result.status shouldBe AusleihStatus.abgeschlossen
        verify { katalogRepo.updateGegenstand(match { it.status == GegenstandStatus.verfuegbar && it.nutzungszaehler == 6 }) }
        verify { pruefungRepo.savePruefprotokoll(any()) }
    }

    // Kaution: only FREIGABE when kautionsabzug == 0
    test("pruefungAbschliessen saves only FREIGABE bewegung when kautionsabzug is zero") {
        setupHappy()

        service.pruefungAbschliessen(ausleihId, "OK", BigDecimal.ZERO, "verfuegbar")

        verify(exactly = 1) { kautionRepo.save(match { it.typ == KautionsbewegungTyp.FREIGABE && it.betragEur == BigDecimal("60") }) }
        verify(exactly = 0) { kautionRepo.save(match { it.typ == KautionsbewegungTyp.ABZUG }) }
    }

    // Kaution: FREIGABE + ABZUG when kautionsabzug > 0
    test("pruefungAbschliessen saves FREIGABE and ABZUG bewegungen when kautionsabzug > 0") {
        setupHappy()

        service.pruefungAbschliessen(ausleihId, "Kratzer", BigDecimal("10"), "verfuegbar")

        verify(exactly = 1) { kautionRepo.save(match { it.typ == KautionsbewegungTyp.FREIGABE && it.betragEur == BigDecimal("50") }) }
        verify(exactly = 1) { kautionRepo.save(match { it.typ == KautionsbewegungTyp.ABZUG && it.betragEur == BigDecimal("10") }) }
    }

    // BR-DEP-02: kautionsabzug > kautionBetragEur → AbzugUebersteigtKaution
    test("pruefungAbschliessen throws AbzugUebersteigtKaution when abzug exceeds kaution") {
        every { ausleihRepo.findById(ausleihId) } returns ausleihe

        shouldThrow<LeihgutException.AbzugUebersteigtKaution> {
            service.pruefungAbschliessen(ausleihId, "Totalschaden", BigDecimal("100"), "verfuegbar")
        }
    }

    // AusleiheNichtGefunden when ausleihe missing
    test("pruefungAbschliessen throws AusleiheNichtGefunden when ausleihe does not exist") {
        every { ausleihRepo.findById(ausleihId) } returns null

        shouldThrow<LeihgutException.AusleiheNichtGefunden> {
            service.pruefungAbschliessen(ausleihId, "X", BigDecimal.ZERO, "verfuegbar")
        }
    }

    // AusleiheNichtZurueckgegeben when ausleihe is still aktiv
    test("pruefungAbschliessen throws AusleiheNichtZurueckgegeben when status is aktiv") {
        every { ausleihRepo.findById(ausleihId) } returns ausleihe.copy(status = AusleihStatus.aktiv)

        shouldThrow<LeihgutException.AusleiheNichtZurueckgegeben> {
            service.pruefungAbschliessen(ausleihId, "X", BigDecimal.ZERO, "verfuegbar")
        }
    }

    // UngueltigerZustand for unknown status string
    test("pruefungAbschliessen throws UngueltigerZustand for unknown neuerZustand") {
        every { ausleihRepo.findById(ausleihId) } returns ausleihe

        shouldThrow<LeihgutException.UngueltigerZustand> {
            service.pruefungAbschliessen(ausleihId, "X", BigDecimal.ZERO, "UNKNOWN")
        }
    }

    // UngueltigerZustand for disallowed status (in_ausleihe)
    test("pruefungAbschliessen throws UngueltigerZustand for disallowed status in_ausleihe") {
        every { ausleihRepo.findById(ausleihId) } returns ausleihe

        shouldThrow<LeihgutException.UngueltigerZustand> {
            service.pruefungAbschliessen(ausleihId, "X", BigDecimal.ZERO, "in_ausleihe")
        }
    }

    // BR-MNT-01/02: verfuegbar → wartungsfaellig when nutzungszaehler(after+1) >= wartungsintervall
    test("pruefungAbschliessen overrides verfuegbar to wartungsfaellig when maintenance threshold reached") {
        // nutzungszaehler=9, wartungsintervall=10 → after +1 = 10 >= 10 → wartungsfaellig
        setupHappy(gegenstand.copy(nutzungszaehler = 9))

        service.pruefungAbschliessen(ausleihId, "Alt", BigDecimal.ZERO, "verfuegbar")

        verify { katalogRepo.updateGegenstand(match { it.status == GegenstandStatus.wartungsfaellig && it.nutzungszaehler == 10 }) }
    }

    // BR-MNT-01/02: wartungsfaellig is NOT overridden even when below threshold
    test("pruefungAbschliessen sets wartungsfaellig when explicitly requested") {
        setupHappy()

        service.pruefungAbschliessen(ausleihId, "Defekt", BigDecimal.ZERO, "wartungsfaellig")

        verify { katalogRepo.updateGegenstand(match { it.status == GegenstandStatus.wartungsfaellig }) }
    }

    // ausgemustert is passed through directly
    test("pruefungAbschliessen sets ausgemustert when explicitly requested") {
        setupHappy()

        service.pruefungAbschliessen(ausleihId, "Kaputt", BigDecimal("60"), "ausgemustert")

        verify { katalogRepo.updateGegenstand(match { it.status == GegenstandStatus.ausgemustert }) }
    }

    // BR-RSV-04: verfuegbar + non-empty queue + non-blocked member → Reservierung created
    test("pruefungAbschliessen creates Reservierung for first non-blocked member in queue") {
        setupHappy()
        val vormerkung = Vormerkung(
            id = UUID.randomUUID(),
            mitgliedId = "M-002",
            kategorieId = kategorieId,
            eingangszeit = Instant.now(clock)
        )
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns listOf(vormerkung)
        every { ausleihRepo.findOverdueByMitglied("M-002", fixedDate) } returns emptyList()
        every { vormerkungRepo.saveReservierung(any()) } answers { firstArg() }
        every { vormerkungRepo.deleteVormerkung(vormerkung.id) } just Runs

        service.pruefungAbschliessen(ausleihId, "OK", BigDecimal.ZERO, "verfuegbar")

        verify { vormerkungRepo.saveReservierung(match { it.mitgliedId == "M-002" && it.gegenstandId == gegenstandId }) }
        verify { vormerkungRepo.deleteVormerkung(vormerkung.id) }
    }

    // BR-RSV-04: skip blocked member, pick next non-blocked
    test("pruefungAbschliessen skips blocked member and picks next non-blocked for Reservierung") {
        setupHappy()
        val blockedVormerkung = Vormerkung(UUID.randomUUID(), "M-BLOCKED", kategorieId, Instant.now(clock))
        val validVormerkung = Vormerkung(UUID.randomUUID(), "M-OK", kategorieId, Instant.now(clock).plusSeconds(1))
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns listOf(blockedVormerkung, validVormerkung)
        every { ausleihRepo.findOverdueByMitglied("M-BLOCKED", fixedDate) } returns listOf(mockk())
        every { ausleihRepo.findOverdueByMitglied("M-OK", fixedDate) } returns emptyList()
        every { vormerkungRepo.saveReservierung(any()) } answers { firstArg() }
        every { vormerkungRepo.deleteVormerkung(validVormerkung.id) } just Runs

        service.pruefungAbschliessen(ausleihId, "OK", BigDecimal.ZERO, "verfuegbar")

        verify { vormerkungRepo.saveReservierung(match { it.mitgliedId == "M-OK" }) }
        verify(exactly = 0) { vormerkungRepo.saveReservierung(match { it.mitgliedId == "M-BLOCKED" }) }
    }

    // BR-RSV-04: no Reservierung when neuerStatus is not verfuegbar
    test("pruefungAbschliessen does not create Reservierung when status is wartungsfaellig") {
        setupHappy()

        service.pruefungAbschliessen(ausleihId, "Defekt", BigDecimal.ZERO, "wartungsfaellig")

        verify(exactly = 0) { vormerkungRepo.saveReservierung(any()) }
    }
})

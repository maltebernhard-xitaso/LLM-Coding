package leihgut.integration

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import leihgut.adapter.persistence.exposed.DatabaseFactory
import leihgut.adapter.persistence.exposed.ExposedEinweisungRepository
import leihgut.adapter.persistence.exposed.ExposedKatalogRepository
import leihgut.domain.model.*
import java.math.BigDecimal
import java.time.LocalDate

// Issue-0004, Issue-0008, Issue-0009, Issue-0011
class KatalogRepositoryIntegrationTest : FunSpec({
    val db = DatabaseFactory.initInMemory()
    val katalogRepo = ExposedKatalogRepository(db)
    val einweisungRepo = ExposedEinweisungRepository(db)

    val kategorie = Kategorie(
        name = "Bohrhammer",
        leihdauerTage = 7,
        wartungsintervallAnzahl = 20,
        einweisungspflichtig = false
    )

    // UC-CAT-02
    test("saveKategorie and findKategorieById round-trip") {
        val saved = katalogRepo.saveKategorie(kategorie)
        val found = katalogRepo.findKategorieById(saved.id)

        found shouldNotBe null
        found!!.name shouldBe "Bohrhammer"
        found.leihdauerTage shouldBe 7
    }

    // UC-CAT-02
    test("findAllKategorien returns saved categories") {
        val all = katalogRepo.findAllKategorien()
        (all.size >= 1) shouldBe true
    }

    // UC-CAT-01 | BR-CAT-01
    test("saveGegenstand and findGegenstandById round-trip") {
        val gegenstand = Gegenstand(
            inventarnummer = "INV-001",
            wiederbeschaffungswertEur = BigDecimal("300"),
            kategorieId = kategorie.id
        )
        val saved = katalogRepo.saveGegenstand(gegenstand)
        val found = katalogRepo.findGegenstandById(saved.id)

        found shouldNotBe null
        found!!.inventarnummer shouldBe "INV-001"
        found.status shouldBe GegenstandStatus.verfuegbar
    }

    // BR-CAT-01: unique inventarnummer lookup
    test("findGegenstandByInventarnummer returns item by number") {
        val found = katalogRepo.findGegenstandByInventarnummer("INV-001")
        found shouldNotBe null
    }

    // UC-CAT-01: status filter
    test("findAllGegenstaende with statusFilter returns matching items") {
        val verfuegbar = katalogRepo.findAllGegenstaende(GegenstandStatus.verfuegbar)
        verfuegbar.all { it.status == GegenstandStatus.verfuegbar } shouldBe true
    }

    // UC-CAT-01: update
    test("updateGegenstand persists status change") {
        val gegenstand = Gegenstand(
            inventarnummer = "INV-002",
            wiederbeschaffungswertEur = BigDecimal("100"),
            kategorieId = kategorie.id
        )
        katalogRepo.saveGegenstand(gegenstand)
        val updated = katalogRepo.updateGegenstand(gegenstand.copy(status = GegenstandStatus.in_ausleihe))
        val found = katalogRepo.findGegenstandById(updated.id)

        found!!.status shouldBe GegenstandStatus.in_ausleihe
    }

    // UC-TRN-01: einweisung save and find
    test("ExposedEinweisungRepository saves and finds einweisung") {
        val einweisung = Einweisung(
            mitgliedId = "M-001",
            kategorieId = kategorie.id,
            dokumentiertAm = LocalDate.of(2025, 1, 15)
        )
        val saved = einweisungRepo.save(einweisung)
        val found = einweisungRepo.findByMitgliedAndKategorie("M-001", kategorie.id)

        found shouldNotBe null
        found!!.id shouldBe saved.id
        found.dokumentiertAm shouldBe LocalDate.of(2025, 1, 15)
    }

    // VR-TRN-01: no second einweisung for same combination
    test("findByMitgliedAndKategorie returns null for unknown combination") {
        val found = einweisungRepo.findByMitgliedAndKategorie("M-999", kategorie.id)
        found shouldBe null
    }
})

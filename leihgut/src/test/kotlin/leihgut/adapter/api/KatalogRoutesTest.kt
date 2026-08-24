package leihgut.adapter.api

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain as stringContain
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import io.mockk.*
import kotlinx.serialization.json.*
import leihgut.domain.model.*
import leihgut.domain.port.*
import java.math.BigDecimal
import java.time.Clock
import java.util.UUID

// UC-QRY-01 (issues 26-28)
class KatalogRoutesTest : FunSpec({
    val katalogRepo = mockk<KatalogRepository>()
    val ausleihRepo = mockk<AusleihRepository>()
    val einweisungRepo = mockk<EinweisungRepository>()
    val vormerkungRepo = mockk<VormerkungRepository>()
    val clock = Clock.systemUTC()

    beforeTest { clearAllMocks() }

    fun testApp(block: suspend ApplicationTestBuilder.() -> Unit) =
        testApplication {
            application {
                install(ContentNegotiation) { json() }
                routing { katalogRoutes(katalogRepo, ausleihRepo, einweisungRepo, vormerkungRepo, clock) }
            }
            block()
        }

    val kategorieId = UUID.randomUUID()
    val gegenstandId = UUID.randomUUID()

    val sampleKategorie = Kategorie(
        id = kategorieId,
        name = "Bohrmaschinen",
        leihdauerTage = 7,
        wartungsintervallAnzahl = 10,
        einweisungspflichtig = false
    )

    val sampleGegenstand = Gegenstand(
        id = gegenstandId,
        inventarnummer = "INV-001",
        status = GegenstandStatus.verfuegbar,
        wiederbeschaffungswertEur = BigDecimal("100"),
        kategorieId = kategorieId
    )

    // Issue 26: GET /gegenstaende returns list
    test("GET /gegenstaende returns 200 with items and total") {
        every { katalogRepo.findAllGegenstaende(null) } returns listOf(sampleGegenstand)

        testApp {
            val response = client.get("/gegenstaende")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["total"]!!.jsonPrimitive.int shouldBe 1
            body["items"]!!.jsonArray.size shouldBe 1
            val item = body["items"]!!.jsonArray[0].jsonObject
            item["id"]!!.jsonPrimitive.content shouldBe gegenstandId.toString()
            item["inventarnummer"]!!.jsonPrimitive.content shouldBe "INV-001"
            item["status"]!!.jsonPrimitive.content shouldBe "verfuegbar"
        }
    }

    test("GET /gegenstaende with status filter delegates to repo") {
        every { katalogRepo.findAllGegenstaende(GegenstandStatus.verfuegbar) } returns listOf(sampleGegenstand)

        testApp {
            val response = client.get("/gegenstaende?status=verfuegbar")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["total"]!!.jsonPrimitive.int shouldBe 1
        }
    }

    test("GET /gegenstaende with invalid status returns 400") {
        testApp {
            val response = client.get("/gegenstaende?status=ungueltig")
            response.status shouldBe HttpStatusCode.BadRequest
            response.bodyAsText() stringContain "BAD_REQUEST"
        }
    }

    test("GET /gegenstaende returns empty list when no items") {
        every { katalogRepo.findAllGegenstaende(null) } returns emptyList()

        testApp {
            val response = client.get("/gegenstaende")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["total"]!!.jsonPrimitive.int shouldBe 0
            body["items"]!!.jsonArray.size shouldBe 0
        }
    }

    // Issue 27: GET /gegenstaende/{id}
    test("GET /gegenstaende/{id} without mitgliedId returns ausleihenMoeglich=true for verfuegbar") {
        every { katalogRepo.findGegenstandById(gegenstandId) } returns sampleGegenstand

        testApp {
            val response = client.get("/gegenstaende/$gegenstandId")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["id"]!!.jsonPrimitive.content shouldBe gegenstandId.toString()
            body["ausleihenMoeglich"]!!.jsonPrimitive.boolean shouldBe true
            body["ausschlussGruende"]!!.jsonArray.size shouldBe 0
        }
    }

    test("GET /gegenstaende/{id} without mitgliedId returns ausleihenMoeglich=false for in_ausleihe") {
        val notAvailable = sampleGegenstand.copy(status = GegenstandStatus.in_ausleihe)
        every { katalogRepo.findGegenstandById(gegenstandId) } returns notAvailable

        testApp {
            val response = client.get("/gegenstaende/$gegenstandId")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["ausleihenMoeglich"]!!.jsonPrimitive.boolean shouldBe false
        }
    }

    test("GET /gegenstaende/{id} returns 404 ITEM_NOT_FOUND when missing") {
        every { katalogRepo.findGegenstandById(gegenstandId) } returns null

        testApp {
            val response = client.get("/gegenstaende/$gegenstandId")
            response.status shouldBe HttpStatusCode.NotFound
            response.bodyAsText() stringContain "ITEM_NOT_FOUND"
        }
    }

    test("GET /gegenstaende/{id} with mitgliedId checks loan conditions") {
        val mitgliedId = "M-002"
        every { katalogRepo.findGegenstandById(gegenstandId) } returns sampleGegenstand
        every { vormerkungRepo.findReservierungByGegenstand(gegenstandId) } returns null
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, any()) } returns emptyList()
        every { ausleihRepo.findActiveByMitglied(mitgliedId) } returns emptyList()
        every { katalogRepo.findKategorieById(kategorieId) } returns sampleKategorie

        testApp {
            val response = client.get("/gegenstaende/$gegenstandId?mitgliedId=$mitgliedId")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["ausleihenMoeglich"]!!.jsonPrimitive.boolean shouldBe true
            body["ausschlussGruende"]!!.jsonArray.size shouldBe 0
        }
    }

    test("GET /gegenstaende/{id} with mitgliedId returns MEMBER_BLOCKED when overdue") {
        val mitgliedId = "M-003"
        val overdueAusleihe = Ausleihe(
            gegenstandId = gegenstandId,
            mitgliedId = mitgliedId,
            ausgabeDatum = java.time.LocalDate.now().minusDays(10),
            rueckgabefrist = java.time.LocalDate.now().minusDays(3),
            kautionBetragEur = BigDecimal("20"),
            status = AusleihStatus.aktiv
        )
        every { katalogRepo.findGegenstandById(gegenstandId) } returns sampleGegenstand
        every { vormerkungRepo.findReservierungByGegenstand(gegenstandId) } returns null
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, any()) } returns listOf(overdueAusleihe)
        every { ausleihRepo.findActiveByMitglied(mitgliedId) } returns listOf(overdueAusleihe)
        every { katalogRepo.findKategorieById(kategorieId) } returns sampleKategorie

        testApp {
            val response = client.get("/gegenstaende/$gegenstandId?mitgliedId=$mitgliedId")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["ausleihenMoeglich"]!!.jsonPrimitive.boolean shouldBe false
            val gruende = body["ausschlussGruende"]!!.jsonArray.map { it.jsonPrimitive.content }
            gruende shouldContain "MEMBER_BLOCKED"
        }
    }

    // Issue 28: GET /kategorien
    test("GET /kategorien returns 200 with items and total") {
        every { katalogRepo.findAllKategorien() } returns listOf(sampleKategorie)

        testApp {
            val response = client.get("/kategorien")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["total"]!!.jsonPrimitive.int shouldBe 1
            val item = body["items"]!!.jsonArray[0].jsonObject
            item["name"]!!.jsonPrimitive.content shouldBe "Bohrmaschinen"
            item["leihdauerTage"]!!.jsonPrimitive.int shouldBe 7
            item["einweisungspflichtig"]!!.jsonPrimitive.boolean shouldBe false
        }
    }

    test("GET /kategorien returns empty list when no categories") {
        every { katalogRepo.findAllKategorien() } returns emptyList()

        testApp {
            val response = client.get("/kategorien")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["total"]!!.jsonPrimitive.int shouldBe 0
        }
    }
})

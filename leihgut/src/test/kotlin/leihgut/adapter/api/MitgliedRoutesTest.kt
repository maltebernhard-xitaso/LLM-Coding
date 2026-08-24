package leihgut.adapter.api

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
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
import java.time.LocalDate
import java.util.UUID

// UC-QRY-04, UC-QRY-05 (issues 29, 30)
class MitgliedRoutesTest : FunSpec({
    val ausleihRepo = mockk<AusleihRepository>()
    val vormerkungRepo = mockk<VormerkungRepository>()
    val katalogRepo = mockk<KatalogRepository>()
    val clock = Clock.systemUTC()
    val mitgliedId = "M-001"

    beforeTest { clearAllMocks() }

    fun testApp(block: suspend ApplicationTestBuilder.() -> Unit) =
        testApplication {
            application {
                install(ContentNegotiation) { json() }
                routing { mitgliedRoutes(ausleihRepo, vormerkungRepo, katalogRepo, clock) }
            }
            block()
        }

    val today = LocalDate.now(clock)
    val gegenstandId = UUID.randomUUID()
    val ausleihId = UUID.randomUUID()
    val kategorieId = UUID.randomUUID()

    val sampleAusleihe = Ausleihe(
        id = ausleihId,
        gegenstandId = gegenstandId,
        mitgliedId = mitgliedId,
        ausgabeDatum = today.minusDays(3),
        rueckgabefrist = today.plusDays(4),
        kautionBetragEur = BigDecimal("20"),
        status = AusleihStatus.aktiv
    )

    // Issue 29: GET /mitglieder/{id}/ausleihen
    test("GET /mitglieder/{id}/ausleihen returns 200 with ausleihen and gesperrt=false") {
        every { ausleihRepo.findAllByMitglied(mitgliedId) } returns listOf(sampleAusleihe)
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, today) } returns emptyList()

        testApp {
            val response = client.get("/mitglieder/$mitgliedId/ausleihen")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["gesperrt"]!!.jsonPrimitive.boolean shouldBe false
            body["total"]!!.jsonPrimitive.int shouldBe 1
            val ausleihe = body["ausleihen"]!!.jsonArray[0].jsonObject
            ausleihe["ausleihId"]!!.jsonPrimitive.content shouldBe ausleihId.toString()
            ausleihe["ueberfaellig"]!!.jsonPrimitive.boolean shouldBe false
        }
    }

    test("GET /mitglieder/{id}/ausleihen marks gesperrt=true when overdue loans exist") {
        val overdueAusleihe = sampleAusleihe.copy(rueckgabefrist = today.minusDays(2))
        every { ausleihRepo.findAllByMitglied(mitgliedId) } returns listOf(overdueAusleihe)
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, today) } returns listOf(overdueAusleihe)

        testApp {
            val response = client.get("/mitglieder/$mitgliedId/ausleihen")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["gesperrt"]!!.jsonPrimitive.boolean shouldBe true
        }
    }

    test("GET /mitglieder/{id}/ausleihen marks ueberfaellig=true for overdue active ausleihe") {
        val overdueAusleihe = sampleAusleihe.copy(rueckgabefrist = today.minusDays(1))
        every { ausleihRepo.findAllByMitglied(mitgliedId) } returns listOf(overdueAusleihe)
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, today) } returns listOf(overdueAusleihe)

        testApp {
            val response = client.get("/mitglieder/$mitgliedId/ausleihen")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            val ausleihe = body["ausleihen"]!!.jsonArray[0].jsonObject
            ausleihe["ueberfaellig"]!!.jsonPrimitive.boolean shouldBe true
        }
    }

    test("GET /mitglieder/{id}/ausleihen returns empty list when no ausleihen") {
        every { ausleihRepo.findAllByMitglied(mitgliedId) } returns emptyList()
        every { ausleihRepo.findOverdueByMitglied(mitgliedId, today) } returns emptyList()

        testApp {
            val response = client.get("/mitglieder/$mitgliedId/ausleihen")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["total"]!!.jsonPrimitive.int shouldBe 0
            body["gesperrt"]!!.jsonPrimitive.boolean shouldBe false
        }
    }

    // Issue 30: GET /mitglieder/{id}/vormerkungen
    test("GET /mitglieder/{id}/vormerkungen returns empty list") {
        every { vormerkungRepo.findByMitglied(mitgliedId) } returns emptyList()
        every { vormerkungRepo.findReservierungenByMitglied(mitgliedId) } returns emptyList()

        testApp {
            val response = client.get("/mitglieder/$mitgliedId/vormerkungen")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["total"]!!.jsonPrimitive.int shouldBe 0
            body["items"]!!.jsonArray.size shouldBe 0
        }
    }

    test("GET /mitglieder/{id}/vormerkungen returns Vormerkung entries with position") {
        val vormerkungId = UUID.randomUUID()
        val v = leihgut.domain.model.Vormerkung(
            id = vormerkungId,
            mitgliedId = mitgliedId,
            kategorieId = kategorieId,
            eingangszeit = java.time.Instant.now()
        )
        every { vormerkungRepo.findByMitglied(mitgliedId) } returns listOf(v)
        every { vormerkungRepo.findReservierungenByMitglied(mitgliedId) } returns emptyList()
        every { vormerkungRepo.findQueueByKategorie(kategorieId) } returns listOf(v)

        testApp {
            val response = client.get("/mitglieder/$mitgliedId/vormerkungen")
            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["total"]!!.jsonPrimitive.int shouldBe 1
            val item = body["items"]!!.jsonArray[0].jsonObject
            item["typ"]!!.jsonPrimitive.content shouldBe "Vormerkung"
            item["vormerkungId"]!!.jsonPrimitive.content shouldBe vormerkungId.toString()
            item["position"]!!.jsonPrimitive.int shouldBe 1
        }
    }
})

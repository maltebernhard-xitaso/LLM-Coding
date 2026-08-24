package leihgut.adapter.api

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import io.mockk.*
import kotlinx.serialization.json.*
import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.*
import leihgut.domain.service.AusleihService
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

// UC-LND-01
class AusleihRoutesTest : FunSpec({
    val ausleihService = mockk<AusleihService>()

    beforeTest { clearAllMocks() }

    val gegenstandId = UUID.randomUUID()
    val mitgliedId = "M-001"
    val ausleihId = UUID.randomUUID()
    val today = LocalDate.now()

    fun testApp(block: suspend ApplicationTestBuilder.() -> Unit) =
        testApplication {
            application { ausleihModule(ausleihService) }
            block()
        }

    val sampleAusleihe = Ausleihe(
        id = ausleihId,
        gegenstandId = gegenstandId,
        mitgliedId = mitgliedId,
        ausgabeDatum = today,
        rueckgabefrist = today.plusDays(7),
        kautionBetragEur = BigDecimal("60"),
        status = AusleihStatus.aktiv
    )

    // UC-LND-01 happy path: POST /ausleihen returns 201 with correct body
    test("POST /ausleihen returns 201 with ausleihId, kaution and rueckgabefrist") {
        every { ausleihService.gegenstandAusleihen(gegenstandId, mitgliedId) } returns sampleAusleihe

        testApp {
            val response = client.post("/ausleihen") {
                contentType(ContentType.Application.Json)
                setBody("""{"gegenstandId":"$gegenstandId","mitgliedId":"$mitgliedId"}""")
            }

            response.status shouldBe HttpStatusCode.Created
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["ausleihId"]!!.jsonPrimitive.content shouldBe ausleihId.toString()
            body["kautionBetragEur"]!!.jsonPrimitive.content shouldBe "60"
            body["rueckgabefrist"]!!.jsonPrimitive.content shouldBe today.plusDays(7).toString()
        }
    }

    // 404 when gegenstand not found
    test("POST /ausleihen returns 404 ITEM_NOT_FOUND when gegenstand missing") {
        every { ausleihService.gegenstandAusleihen(gegenstandId, mitgliedId) } throws
            LeihgutException.GegenstandNichtGefunden(gegenstandId.toString())

        testApp {
            val response = client.post("/ausleihen") {
                contentType(ContentType.Application.Json)
                setBody("""{"gegenstandId":"$gegenstandId","mitgliedId":"$mitgliedId"}""")
            }

            response.status shouldBe HttpStatusCode.NotFound
            response.bodyAsText() shouldContain "ITEM_NOT_FOUND"
        }
    }

    // 422 MEMBER_BLOCKED
    test("POST /ausleihen returns 422 MEMBER_BLOCKED when member has overdue loans") {
        every { ausleihService.gegenstandAusleihen(gegenstandId, mitgliedId) } throws
            LeihgutException.MitgliedGesperrt(mitgliedId)

        testApp {
            val response = client.post("/ausleihen") {
                contentType(ContentType.Application.Json)
                setBody("""{"gegenstandId":"$gegenstandId","mitgliedId":"$mitgliedId"}""")
            }

            response.status shouldBe HttpStatusCode.UnprocessableEntity
            response.bodyAsText() shouldContain "MEMBER_BLOCKED"
        }
    }

    // 422 LOAN_LIMIT_EXCEEDED
    test("POST /ausleihen returns 422 LOAN_LIMIT_EXCEEDED when limit reached") {
        every { ausleihService.gegenstandAusleihen(gegenstandId, mitgliedId) } throws
            LeihgutException.AusleihLimitUeberschritten(mitgliedId)

        testApp {
            val response = client.post("/ausleihen") {
                contentType(ContentType.Application.Json)
                setBody("""{"gegenstandId":"$gegenstandId","mitgliedId":"$mitgliedId"}""")
            }

            response.status shouldBe HttpStatusCode.UnprocessableEntity
            response.bodyAsText() shouldContain "LOAN_LIMIT_EXCEEDED"
        }
    }

    // 422 TRAINING_REQUIRED
    test("POST /ausleihen returns 422 TRAINING_REQUIRED when einweisung missing") {
        every { ausleihService.gegenstandAusleihen(gegenstandId, mitgliedId) } throws
            LeihgutException.EinweisungFehlt(mitgliedId, UUID.randomUUID().toString())

        testApp {
            val response = client.post("/ausleihen") {
                contentType(ContentType.Application.Json)
                setBody("""{"gegenstandId":"$gegenstandId","mitgliedId":"$mitgliedId"}""")
            }

            response.status shouldBe HttpStatusCode.UnprocessableEntity
            response.bodyAsText() shouldContain "TRAINING_REQUIRED"
        }
    }

    // 422 ITEM_NOT_AVAILABLE
    test("POST /ausleihen returns 422 ITEM_NOT_AVAILABLE when gegenstand not available") {
        every { ausleihService.gegenstandAusleihen(gegenstandId, mitgliedId) } throws
            LeihgutException.GegenstandNichtVerfuegbar(gegenstandId.toString())

        testApp {
            val response = client.post("/ausleihen") {
                contentType(ContentType.Application.Json)
                setBody("""{"gegenstandId":"$gegenstandId","mitgliedId":"$mitgliedId"}""")
            }

            response.status shouldBe HttpStatusCode.UnprocessableEntity
            response.bodyAsText() shouldContain "ITEM_NOT_AVAILABLE"
        }
    }

    // UC-LND-01 happy path: POST /ausleihen/{id}/verlaengerung returns 200
    test("POST /ausleihen/{id}/verlaengerung returns 200 with updated frist and verlaengert=true") {
        val extended = sampleAusleihe.copy(
            verlaengert = true,
            rueckgabefrist = today.plusDays(14)
        )
        every { ausleihService.ausleiheVerlaengern(ausleihId, any()) } returns extended

        testApp {
            val response = client.post("/ausleihen/$ausleihId/verlaengerung")

            response.status shouldBe HttpStatusCode.OK
            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
            body["ausleihId"]!!.jsonPrimitive.content shouldBe ausleihId.toString()
            body["verlaengert"]!!.jsonPrimitive.boolean shouldBe true
            body["rueckgabefrist"]!!.jsonPrimitive.content shouldBe today.plusDays(14).toString()
        }
    }

    // 404 LOAN_NOT_FOUND
    test("POST /ausleihen/{id}/verlaengerung returns 404 LOAN_NOT_FOUND when ausleihe missing") {
        every { ausleihService.ausleiheVerlaengern(ausleihId, any()) } throws
            LeihgutException.AusleiheNichtGefunden(ausleihId.toString())

        testApp {
            val response = client.post("/ausleihen/$ausleihId/verlaengerung")

            response.status shouldBe HttpStatusCode.NotFound
            response.bodyAsText() shouldContain "LOAN_NOT_FOUND"
        }
    }

    // 422 ALREADY_EXTENDED
    test("POST /ausleihen/{id}/verlaengerung returns 422 ALREADY_EXTENDED") {
        every { ausleihService.ausleiheVerlaengern(ausleihId, any()) } throws
            LeihgutException.BereitsVerlaengert(ausleihId.toString())

        testApp {
            val response = client.post("/ausleihen/$ausleihId/verlaengerung")

            response.status shouldBe HttpStatusCode.UnprocessableEntity
            response.bodyAsText() shouldContain "ALREADY_EXTENDED"
        }
    }

    // 422 LOAN_OVERDUE
    test("POST /ausleihen/{id}/verlaengerung returns 422 LOAN_OVERDUE when overdue") {
        every { ausleihService.ausleiheVerlaengern(ausleihId, any()) } throws
            LeihgutException.VerlängerungNichtMoeglich("überfällig")

        testApp {
            val response = client.post("/ausleihen/$ausleihId/verlaengerung")

            response.status shouldBe HttpStatusCode.UnprocessableEntity
            response.bodyAsText() shouldContain "LOAN_OVERDUE"
        }
    }

    // 422 RESERVATION_EXISTS
    test("POST /ausleihen/{id}/verlaengerung returns 422 RESERVATION_EXISTS when Vormerkung exists") {
        every { ausleihService.ausleiheVerlaengern(ausleihId, any()) } throws
            LeihgutException.VerlängerungNichtMoeglich("Vormerkung vorhanden")

        testApp {
            val response = client.post("/ausleihen/$ausleihId/verlaengerung")

            response.status shouldBe HttpStatusCode.UnprocessableEntity
            response.bodyAsText() shouldContain "RESERVATION_EXISTS"
        }
    }
})

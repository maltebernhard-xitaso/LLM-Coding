package leihgut.adapter.api

import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import leihgut.domain.exception.LeihgutException
import leihgut.domain.service.AusleihService
import java.time.LocalDate
import java.util.UUID

@Serializable
data class ApiError(val fehlercode: String, val nachricht: String)

@Serializable
data class AusleiheRequest(val gegenstandId: String, val mitgliedId: String)

@Serializable
data class AusleiheResponse(val ausleihId: String, val kautionBetragEur: String, val rueckgabefrist: String)

@Serializable
data class VerlaengerungResponse(val ausleihId: String, val rueckgabefrist: String, val verlaengert: Boolean)

fun Application.ausleihModule(ausleihService: AusleihService) {
    install(ContentNegotiation) { json() }
    install(StatusPages) {
        exception<LeihgutException.GegenstandNichtGefunden> { call, e ->
            call.respond(HttpStatusCode.NotFound, ApiError("ITEM_NOT_FOUND", e.message ?: ""))
        }
        exception<LeihgutException.AusleiheNichtGefunden> { call, e ->
            call.respond(HttpStatusCode.NotFound, ApiError("LOAN_NOT_FOUND", e.message ?: ""))
        }
        exception<LeihgutException.GegenstandNichtVerfuegbar> { call, e ->
            call.respond(HttpStatusCode.UnprocessableEntity, ApiError("ITEM_NOT_AVAILABLE", e.message ?: ""))
        }
        exception<LeihgutException.MitgliedGesperrt> { call, e ->
            call.respond(HttpStatusCode.UnprocessableEntity, ApiError("MEMBER_BLOCKED", e.message ?: ""))
        }
        exception<LeihgutException.AusleihLimitUeberschritten> { call, e ->
            call.respond(HttpStatusCode.UnprocessableEntity, ApiError("LOAN_LIMIT_EXCEEDED", e.message ?: ""))
        }
        exception<LeihgutException.EinweisungFehlt> { call, e ->
            call.respond(HttpStatusCode.UnprocessableEntity, ApiError("TRAINING_REQUIRED", e.message ?: ""))
        }
        exception<LeihgutException.GegenstandWartungsfaellig> { call, e ->
            call.respond(HttpStatusCode.UnprocessableEntity, ApiError("ITEM_MAINTENANCE_DUE", e.message ?: ""))
        }
        exception<LeihgutException.BereitsVerlaengert> { call, e ->
            call.respond(HttpStatusCode.UnprocessableEntity, ApiError("ALREADY_EXTENDED", e.message ?: ""))
        }
        exception<LeihgutException.VerlängerungNichtMoeglich> { call, e ->
            val fehlercode = when {
                "überfällig" in (e.message ?: "") -> "LOAN_OVERDUE"
                else -> "RESERVATION_EXISTS"
            }
            call.respond(HttpStatusCode.UnprocessableEntity, ApiError(fehlercode, e.message ?: ""))
        }
        exception<LeihgutException.AusleiheNichtAktiv> { call, e ->
            call.respond(HttpStatusCode.UnprocessableEntity, ApiError("LOAN_NOT_ACTIVE", e.message ?: ""))
        }
    }
    routing {
        ausleihRoutes(ausleihService)
    }
}

fun Route.ausleihRoutes(ausleihService: AusleihService) {
    post("/ausleihen") {
        val req = call.receive<AusleiheRequest>()
        val gegenstandId = UUID.fromString(req.gegenstandId)
        val ausleihe = ausleihService.gegenstandAusleihen(gegenstandId, req.mitgliedId)
        call.respond(
            HttpStatusCode.Created,
            AusleiheResponse(
                ausleihId = ausleihe.id.toString(),
                kautionBetragEur = ausleihe.kautionBetragEur.toPlainString(),
                rueckgabefrist = ausleihe.rueckgabefrist.toString()
            )
        )
    }

    post("/ausleihen/{id}/verlaengerung") {
        val idStr = call.parameters["id"]
            ?: return@post call.respond(HttpStatusCode.BadRequest, ApiError("BAD_REQUEST", "Missing id"))
        val ausleihId = UUID.fromString(idStr)
        val today = LocalDate.now()
        val ausleihe = ausleihService.ausleiheVerlaengern(ausleihId, today)
        call.respond(
            HttpStatusCode.OK,
            VerlaengerungResponse(
                ausleihId = ausleihe.id.toString(),
                rueckgabefrist = ausleihe.rueckgabefrist.toString(),
                verlaengert = ausleihe.verlaengert
            )
        )
    }
}

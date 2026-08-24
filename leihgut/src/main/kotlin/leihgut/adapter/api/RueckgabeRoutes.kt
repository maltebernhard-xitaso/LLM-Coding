package leihgut.adapter.api

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import leihgut.domain.exception.LeihgutException
import leihgut.domain.model.GegenstandStatus
import leihgut.domain.service.RueckgabeService
import leihgut.domain.service.VerlustService
import java.util.UUID

@Serializable
data class RueckgabeRequest(val auffaelligkeiten: String? = null)

@Serializable
data class RueckgabeResponse(val ausleihId: String, val gegenstandStatus: String)

@Serializable
data class VerlustRequest(val ausleihId: String, val ausloeserId: String)

@Serializable
data class VerlustResponse(val ausleihId: String, val gegenstandStatus: String)

fun Route.rueckgabeRoutes(rueckgabeService: RueckgabeService, verlustService: VerlustService) {
    // UC-RET-01
    post("/ausleihen/{ausleihId}/rueckgabe") {
        val idStr = call.parameters["ausleihId"]
        if (idStr == null) {
            call.respond(HttpStatusCode.BadRequest, ApiError("BAD_REQUEST", "Missing ausleihId"))
            return@post
        }
        val ausleihId = runCatching { UUID.fromString(idStr) }.getOrNull()
        if (ausleihId == null) {
            call.respond(HttpStatusCode.BadRequest, ApiError("BAD_REQUEST", "Invalid ausleihId"))
            return@post
        }
        val req = call.receive<RueckgabeRequest>()
        try {
            val ausleihe = rueckgabeService.rueckgabeEntgegennehmen(ausleihId, req.auffaelligkeiten)
            call.respond(
                HttpStatusCode.OK,
                RueckgabeResponse(
                    ausleihId = ausleihe.id.toString(),
                    gegenstandStatus = GegenstandStatus.in_pruefung.name
                )
            )
        } catch (e: LeihgutException.AusleiheNichtGefunden) {
            call.respond(HttpStatusCode.NotFound, ApiError("LOAN_NOT_FOUND", e.message ?: ""))
        } catch (e: LeihgutException.AusleiheNichtAktiv) {
            call.respond(HttpStatusCode.UnprocessableEntity, ApiError("LOAN_NOT_ACTIVE", e.message ?: ""))
        } catch (e: LeihgutException) {
            call.respond(HttpStatusCode.UnprocessableEntity, ApiError("UNPROCESSABLE", e.message ?: ""))
        }
    }

    // UC-LOS-01
    post("/verlust") {
        val req = call.receive<VerlustRequest>()
        val ausleihId = runCatching { UUID.fromString(req.ausleihId) }.getOrNull()
        if (ausleihId == null) {
            call.respond(HttpStatusCode.BadRequest, ApiError("BAD_REQUEST", "Invalid ausleihId"))
            return@post
        }
        try {
            val ausleihe = verlustService.gegenstandAlsVerlorenMelden(ausleihId, req.ausloeserId)
            call.respond(
                HttpStatusCode.OK,
                VerlustResponse(
                    ausleihId = ausleihe.id.toString(),
                    gegenstandStatus = GegenstandStatus.ausgemustert.name
                )
            )
        } catch (e: LeihgutException.AusleiheNichtGefunden) {
            call.respond(HttpStatusCode.NotFound, ApiError("LOAN_NOT_FOUND", e.message ?: ""))
        } catch (e: LeihgutException.AusleiheNichtAktiv) {
            call.respond(HttpStatusCode.UnprocessableEntity, ApiError("LOAN_NOT_ACTIVE", e.message ?: ""))
        } catch (e: LeihgutException) {
            call.respond(HttpStatusCode.UnprocessableEntity, ApiError("UNPROCESSABLE", e.message ?: ""))
        }
    }
}


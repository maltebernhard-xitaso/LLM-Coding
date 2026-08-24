package leihgut.adapter.api

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import leihgut.domain.exception.LeihgutException
import leihgut.domain.port.AusleihRepository
import leihgut.domain.service.VormerkungService
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

@Serializable
data class VormerkungRequest(val kategorieId: String, val mitgliedId: String)

@Serializable
data class VormerkungResponse(val vormerkungId: String, val position: Int, val gesperrtHinweis: Boolean)

fun Route.vormerkungRoutes(
    vormerkungService: VormerkungService,
    ausleihRepository: AusleihRepository,
    clock: Clock
) {
    post("/vormerkungen") {
        val req = call.receive<VormerkungRequest>()
        val kategorieId = runCatching { UUID.fromString(req.kategorieId) }.getOrNull()
        if (kategorieId == null) {
            call.respond(HttpStatusCode.BadRequest, ApiError("BAD_REQUEST", "Invalid kategorieId"))
            return@post
        }
        try {
            val (vormerkung, position) = vormerkungService.vormerkungAnlegen(req.mitgliedId, kategorieId)
            val today = LocalDate.now(clock)
            val gesperrtHinweis = ausleihRepository.findOverdueByMitglied(req.mitgliedId, today).isNotEmpty()
            call.respond(
                HttpStatusCode.Created,
                VormerkungResponse(
                    vormerkungId = vormerkung.id.toString(),
                    position = position,
                    gesperrtHinweis = gesperrtHinweis
                )
            )
        } catch (e: LeihgutException.KategorieNichtGefunden) {
            call.respond(HttpStatusCode.NotFound, ApiError("CATEGORY_NOT_FOUND", e.message ?: ""))
        }
    }
}

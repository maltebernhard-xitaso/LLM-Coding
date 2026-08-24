package leihgut.adapter.api

import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import leihgut.domain.exception.LeihgutException
import leihgut.domain.port.AusleihRepository
import leihgut.domain.port.EinweisungRepository
import leihgut.domain.port.KatalogRepository
import leihgut.domain.port.VormerkungRepository
import leihgut.domain.service.*
import java.time.Clock

fun Application.leihgutModule(
    ausleihService: AusleihService,
    rueckgabeService: RueckgabeService,
    pruefungService: PruefungService,
    verlustService: VerlustService,
    wartungService: WartungService,
    vormerkungService: VormerkungService,
    katalogRepo: KatalogRepository,
    ausleihRepo: AusleihRepository,
    vormerkungRepo: VormerkungRepository,
    einweisungRepo: EinweisungRepository,
    clock: Clock
) {
    install(ContentNegotiation) { json() }
    install(StatusPages) {
        exception<LeihgutException.GegenstandNichtGefunden> { call, e ->
            call.respond(HttpStatusCode.NotFound, ApiError("ITEM_NOT_FOUND", e.message ?: ""))
        }
        exception<LeihgutException.AusleiheNichtGefunden> { call, e ->
            call.respond(HttpStatusCode.NotFound, ApiError("LOAN_NOT_FOUND", e.message ?: ""))
        }
        exception<LeihgutException.KategorieNichtGefunden> { call, e ->
            call.respond(HttpStatusCode.NotFound, ApiError("CATEGORY_NOT_FOUND", e.message ?: ""))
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
        exception<LeihgutException> { call, e ->
            call.respond(HttpStatusCode.UnprocessableEntity, ApiError("UNPROCESSABLE", e.message ?: ""))
        }
        exception<Exception> { call, e ->
            call.respond(HttpStatusCode.InternalServerError, ApiError("INTERNAL_ERROR", e.message ?: ""))
        }
    }
    routing {
        ausleihRoutes(ausleihService)
        rueckgabeRoutes(rueckgabeService, verlustService)
        vormerkungRoutes(vormerkungService, ausleihRepo, clock)
        katalogRoutes(katalogRepo, ausleihRepo, einweisungRepo, vormerkungRepo, clock)
        mitgliedRoutes(ausleihRepo, vormerkungRepo, katalogRepo, clock)
    }
}

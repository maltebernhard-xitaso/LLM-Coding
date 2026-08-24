package leihgut.adapter.api

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import leihgut.domain.model.GegenstandStatus
import leihgut.domain.port.AusleihRepository
import leihgut.domain.port.EinweisungRepository
import leihgut.domain.port.KatalogRepository
import leihgut.domain.port.VormerkungRepository
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

@Serializable
data class GegenstandListItem(
    val id: String,
    val inventarnummer: String,
    val status: String,
    val kautionBetragEur: String,
    val kategorieId: String
)

@Serializable
data class GegenstandListResponse(val items: List<GegenstandListItem>, val total: Int)

@Serializable
data class GegenstandDetailResponse(
    val id: String,
    val inventarnummer: String,
    val status: String,
    val kautionBetragEur: String,
    val kategorieId: String,
    val ausleihenMoeglich: Boolean,
    val ausschlussGruende: List<String>
)

@Serializable
data class KategorieListItem(
    val id: String,
    val name: String,
    val leihdauerTage: Int,
    val wartungsintervallAnzahl: Int,
    val einweisungspflichtig: Boolean
)

@Serializable
data class KategorieListResponse(val items: List<KategorieListItem>, val total: Int)

// Issues 26, 27, 28: UC-QRY-01..03
fun Route.katalogRoutes(
    katalogRepo: KatalogRepository,
    ausleihRepo: AusleihRepository,
    einweisungRepo: EinweisungRepository,
    vormerkungRepo: VormerkungRepository,
    clock: Clock
) {
    // Issue 26
    get("/gegenstaende") {
        val statusParam = call.request.queryParameters["status"]
        val statusFilter = if (statusParam != null) {
            runCatching { GegenstandStatus.valueOf(statusParam) }.getOrElse {
                call.respond(HttpStatusCode.BadRequest, ApiError("BAD_REQUEST", "Invalid status: $statusParam"))
                return@get
            }
        } else null

        val gegenstaende = katalogRepo.findAllGegenstaende(statusFilter)
        call.respond(
            HttpStatusCode.OK,
            GegenstandListResponse(
                items = gegenstaende.map { g ->
                    GegenstandListItem(
                        id = g.id.toString(),
                        inventarnummer = g.inventarnummer,
                        status = g.status.name,
                        kautionBetragEur = g.kautionBetragEur().toPlainString(),
                        kategorieId = g.kategorieId.toString()
                    )
                },
                total = gegenstaende.size
            )
        )
    }

    // Issue 27: BR-LND-01..05
    get("/gegenstaende/{id}") {
        val idStr = call.parameters["id"]
            ?: return@get call.respond(HttpStatusCode.BadRequest, ApiError("BAD_REQUEST", "Missing id"))
        val id = runCatching { UUID.fromString(idStr) }.getOrNull()
            ?: return@get call.respond(HttpStatusCode.BadRequest, ApiError("BAD_REQUEST", "Invalid id"))

        val gegenstand = katalogRepo.findGegenstandById(id)
            ?: return@get call.respond(HttpStatusCode.NotFound, ApiError("ITEM_NOT_FOUND", "Gegenstand nicht gefunden: $id"))

        val mitgliedId = call.request.queryParameters["mitgliedId"]

        if (mitgliedId == null) {
            val moeglich = gegenstand.status == GegenstandStatus.verfuegbar ||
                gegenstand.status == GegenstandStatus.reserviert
            call.respond(
                HttpStatusCode.OK,
                GegenstandDetailResponse(
                    id = gegenstand.id.toString(),
                    inventarnummer = gegenstand.inventarnummer,
                    status = gegenstand.status.name,
                    kautionBetragEur = gegenstand.kautionBetragEur().toPlainString(),
                    kategorieId = gegenstand.kategorieId.toString(),
                    ausleihenMoeglich = moeglich,
                    ausschlussGruende = emptyList()
                )
            )
            return@get
        }

        val today = LocalDate.now(clock)
        val ausschlussGruende = mutableListOf<String>()

        // BR-LND-01: status check
        when (gegenstand.status) {
            GegenstandStatus.verfuegbar -> { /* ok */ }
            GegenstandStatus.reserviert -> {
                val res = vormerkungRepo.findReservierungByGegenstand(gegenstand.id)
                if (res == null || res.mitgliedId != mitgliedId) {
                    ausschlussGruende += "ITEM_NOT_AVAILABLE"
                }
            }
            else -> ausschlussGruende += "ITEM_NOT_AVAILABLE"
        }

        // BR-LND-03: no overdue loans
        if (ausleihRepo.findOverdueByMitglied(mitgliedId, today).isNotEmpty()) {
            ausschlussGruende += "MEMBER_BLOCKED"
        }

        // BR-LND-02: active loan limit
        if (ausleihRepo.findActiveByMitglied(mitgliedId).size >= 3) {
            ausschlussGruende += "LOAN_LIMIT_EXCEEDED"
        }

        // BR-LND-04: einweisung required
        val kategorie = katalogRepo.findKategorieById(gegenstand.kategorieId)
        if (kategorie != null && kategorie.einweisungspflichtig) {
            if (einweisungRepo.findByMitgliedAndKategorie(mitgliedId, kategorie.id) == null) {
                ausschlussGruende += "TRAINING_REQUIRED"
            }
        }

        // BR-MNT-04: wartungsfaellig check
        if (gegenstand.status == GegenstandStatus.wartungsfaellig) {
            ausschlussGruende += "ITEM_MAINTENANCE_DUE"
        }

        call.respond(
            HttpStatusCode.OK,
            GegenstandDetailResponse(
                id = gegenstand.id.toString(),
                inventarnummer = gegenstand.inventarnummer,
                status = gegenstand.status.name,
                kautionBetragEur = gegenstand.kautionBetragEur().toPlainString(),
                kategorieId = gegenstand.kategorieId.toString(),
                ausleihenMoeglich = ausschlussGruende.isEmpty(),
                ausschlussGruende = ausschlussGruende
            )
        )
    }

    // Issue 28
    get("/kategorien") {
        val kategorien = katalogRepo.findAllKategorien()
        call.respond(
            HttpStatusCode.OK,
            KategorieListResponse(
                items = kategorien.map { k ->
                    KategorieListItem(
                        id = k.id.toString(),
                        name = k.name,
                        leihdauerTage = k.leihdauerTage,
                        wartungsintervallAnzahl = k.wartungsintervallAnzahl,
                        einweisungspflichtig = k.einweisungspflichtig
                    )
                },
                total = kategorien.size
            )
        )
    }
}

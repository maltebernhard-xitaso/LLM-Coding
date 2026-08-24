@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package leihgut.adapter.api

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator
import leihgut.domain.model.AusleihStatus
import leihgut.domain.port.AusleihRepository
import leihgut.domain.port.KatalogRepository
import leihgut.domain.port.VormerkungRepository
import java.time.Clock
import java.time.LocalDate

@Serializable
data class AusleiheItem(
    val ausleihId: String,
    val gegenstandId: String,
    val status: String,
    val rueckgabefrist: String,
    val ueberfaellig: Boolean
)

@Serializable
data class MitgliedAusleihenResponse(
    val gesperrt: Boolean,
    val ausleihen: List<AusleiheItem>,
    val total: Int
)

@Serializable
@JsonClassDiscriminator("typ")
sealed class VormerkungListeEintrag

@Serializable
@SerialName("Vormerkung")
data class VormerkungEintrag(
    val vormerkungId: String,
    val kategorieId: String,
    val position: Int
) : VormerkungListeEintrag()

@Serializable
@SerialName("Reservierung")
data class ReservierungEintrag(
    val reservierungId: String,
    val gegenstandId: String,
    val kategorieId: String,
    val verfaelltAm: String
) : VormerkungListeEintrag()

@Serializable
data class MitgliedVormerkungenResponse(
    val items: List<VormerkungListeEintrag>,
    val total: Int
)

// Issues 29, 30: UC-QRY-04, UC-QRY-05
fun Route.mitgliedRoutes(
    ausleihRepo: AusleihRepository,
    vormerkungRepo: VormerkungRepository,
    katalogRepo: KatalogRepository,
    clock: Clock
) {
    // Issue 29
    get("/mitglieder/{mitgliedId}/ausleihen") {
        val mitgliedId = call.parameters["mitgliedId"]
            ?: return@get call.respond(HttpStatusCode.BadRequest, ApiError("BAD_REQUEST", "Missing mitgliedId"))

        val today = LocalDate.now(clock)
        val ausleihen = ausleihRepo.findAllByMitglied(mitgliedId)
        val gesperrt = ausleihRepo.findOverdueByMitglied(mitgliedId, today).isNotEmpty()

        call.respond(
            HttpStatusCode.OK,
            MitgliedAusleihenResponse(
                gesperrt = gesperrt,
                ausleihen = ausleihen.map { a ->
                    AusleiheItem(
                        ausleihId = a.id.toString(),
                        gegenstandId = a.gegenstandId.toString(),
                        status = a.status.name,
                        rueckgabefrist = a.rueckgabefrist.toString(),
                        ueberfaellig = a.status == AusleihStatus.aktiv && a.rueckgabefrist < today
                    )
                },
                total = ausleihen.size
            )
        )
    }

    // Issue 30
    get("/mitglieder/{mitgliedId}/vormerkungen") {
        val mitgliedId = call.parameters["mitgliedId"]
            ?: return@get call.respond(HttpStatusCode.BadRequest, ApiError("BAD_REQUEST", "Missing mitgliedId"))

        val vormerkungen = vormerkungRepo.findByMitglied(mitgliedId)
        val reservierungen = vormerkungRepo.findReservierungenByMitglied(mitgliedId)

        val items = mutableListOf<VormerkungListeEintrag>()

        for (v in vormerkungen) {
            val queue = vormerkungRepo.findQueueByKategorie(v.kategorieId)
            val position = queue.indexOfFirst { it.id == v.id } + 1
            items += VormerkungEintrag(
                vormerkungId = v.id.toString(),
                kategorieId = v.kategorieId.toString(),
                position = position
            )
        }

        for (r in reservierungen) {
            val gegenstand = katalogRepo.findGegenstandById(r.gegenstandId)
            val kategorieId = gegenstand?.kategorieId?.toString() ?: ""
            items += ReservierungEintrag(
                reservierungId = r.id.toString(),
                gegenstandId = r.gegenstandId.toString(),
                kategorieId = kategorieId,
                verfaelltAm = r.verfaelltAm.toString()
            )
        }

        call.respond(HttpStatusCode.OK, MitgliedVormerkungenResponse(items = items, total = items.size))
    }
}

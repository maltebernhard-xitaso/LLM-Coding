package leihgut.domain.model

import java.util.UUID

data class Reservierung(
    val id: ReservierungId = UUID.randomUUID(),
    val gegenstandId: GegenstandId,
    val mitgliedId: MitgliedId,
    val erstelltAm: java.time.Instant,
    val verfaelltAm: java.time.Instant
)

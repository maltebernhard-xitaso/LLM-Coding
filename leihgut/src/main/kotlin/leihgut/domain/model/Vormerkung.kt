package leihgut.domain.model

import java.util.UUID

data class Vormerkung(
    val id: VormerkungId = UUID.randomUUID(),
    val mitgliedId: MitgliedId,
    val kategorieId: KategorieId,
    val eingangszeit: java.time.Instant
)

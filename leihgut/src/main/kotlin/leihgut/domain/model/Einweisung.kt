package leihgut.domain.model

import java.util.UUID

data class Einweisung(
    val id: EinweisungId = UUID.randomUUID(),
    val mitgliedId: MitgliedId,
    val kategorieId: KategorieId,
    val dokumentiertAm: java.time.LocalDate
)

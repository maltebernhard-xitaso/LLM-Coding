package leihgut.domain.model

import java.util.UUID

data class Pruefprotokoll(
    val id: UUID = UUID.randomUUID(),
    val ausleihId: AusleihId,
    val zustandsBeschreibung: String,
    val kautionsabzugEur: java.math.BigDecimal,
    val erstelltAm: java.time.Instant
)

package leihgut.domain.model

import java.util.UUID

enum class KautionsbewegungTyp { HINTERLEGUNG, ABZUG, FREIGABE }

data class Kautionsbewegung(
    val id: UUID = UUID.randomUUID(),
    val ausleihId: AusleihId,
    val typ: KautionsbewegungTyp,
    val betragEur: java.math.BigDecimal,
    val zeitstempel: java.time.Instant,
    val ausloser: String
)

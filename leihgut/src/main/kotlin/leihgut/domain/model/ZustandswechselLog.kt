package leihgut.domain.model

import java.util.UUID

data class ZustandswechselLog(
    val id: UUID = UUID.randomUUID(),
    val ereignisTyp: String,
    val entityId: UUID,
    val vonStatus: String?,
    val nachStatus: String?,
    val zeitstempel: java.time.Instant,
    val ausloser: String
)

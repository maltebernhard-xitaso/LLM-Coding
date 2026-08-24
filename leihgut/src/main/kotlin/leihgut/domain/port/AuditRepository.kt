package leihgut.domain.port

import leihgut.domain.model.*
import java.util.UUID

interface AuditRepository {
    fun save(log: ZustandswechselLog): ZustandswechselLog
    fun saveKautionsbewegung(b: Kautionsbewegung): Kautionsbewegung
    fun findByEntity(entityId: UUID): List<ZustandswechselLog>
}

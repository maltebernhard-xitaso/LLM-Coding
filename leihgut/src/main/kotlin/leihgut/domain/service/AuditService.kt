package leihgut.domain.service

import leihgut.domain.model.ZustandswechselLog
import leihgut.domain.port.AuditRepository
import java.util.UUID

class AuditService(
    private val auditRepository: AuditRepository,
    private val clock: java.time.Clock
) {
    fun logStatusChange(
        ereignisTyp: String,
        entityId: UUID,
        vonStatus: String?,
        nachStatus: String?,
        ausloser: String
    ): ZustandswechselLog {
        val log = ZustandswechselLog(
            ereignisTyp = ereignisTyp,
            entityId = entityId,
            vonStatus = vonStatus,
            nachStatus = nachStatus,
            zeitstempel = java.time.Instant.now(clock),
            ausloser = ausloser
        )
        return auditRepository.save(log)
    }
}

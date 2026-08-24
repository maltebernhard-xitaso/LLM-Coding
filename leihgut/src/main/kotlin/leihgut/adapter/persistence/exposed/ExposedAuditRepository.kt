package leihgut.adapter.persistence.exposed

import leihgut.domain.model.*
import leihgut.domain.port.AuditRepository
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.UUID

class ExposedAuditRepository(private val db: Database) : AuditRepository {

    override fun save(log: ZustandswechselLog): ZustandswechselLog {
        transaction(db) {
            ZustandswechselLogTable.insert {
                it[id] = log.id
                it[ereignisTyp] = log.ereignisTyp
                it[entityId] = log.entityId
                it[vonStatus] = log.vonStatus
                it[nachStatus] = log.nachStatus
                it[zeitstempel] = log.zeitstempel
                it[ausloser] = log.ausloser
            }
        }
        return log
    }

    override fun saveKautionsbewegung(b: Kautionsbewegung): Kautionsbewegung {
        transaction(db) {
            KautionsbewegungTable.insert {
                it[id] = b.id
                it[ausleihId] = b.ausleihId
                it[typ] = b.typ.name
                it[betragEur] = b.betragEur
                it[zeitstempel] = b.zeitstempel
                it[ausloser] = b.ausloser
            }
        }
        return b
    }

    override fun findByEntity(entityId: UUID): List<ZustandswechselLog> =
        transaction(db) {
            ZustandswechselLogTable.selectAll()
                .where { ZustandswechselLogTable.entityId eq entityId }
                .map {
                    ZustandswechselLog(
                        id = it[ZustandswechselLogTable.id],
                        ereignisTyp = it[ZustandswechselLogTable.ereignisTyp],
                        entityId = it[ZustandswechselLogTable.entityId],
                        vonStatus = it[ZustandswechselLogTable.vonStatus],
                        nachStatus = it[ZustandswechselLogTable.nachStatus],
                        zeitstempel = it[ZustandswechselLogTable.zeitstempel],
                        ausloser = it[ZustandswechselLogTable.ausloser]
                    )
                }
        }
}

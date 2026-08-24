package leihgut.adapter.persistence.exposed

import leihgut.domain.model.*
import leihgut.domain.port.KautionRepository
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction

class ExposedKautionRepository(private val db: Database) : KautionRepository {

    override fun save(bewegung: Kautionsbewegung): Kautionsbewegung {
        transaction(db) {
            KautionsbewegungTable.insert {
                it[id] = bewegung.id
                it[ausleihId] = bewegung.ausleihId
                it[typ] = bewegung.typ.name
                it[betragEur] = bewegung.betragEur
                it[zeitstempel] = bewegung.zeitstempel
                it[ausloser] = bewegung.ausloser
            }
        }
        return bewegung
    }

    override fun findByAusleihe(ausleihId: AusleihId): List<Kautionsbewegung> =
        transaction(db) {
            KautionsbewegungTable.selectAll()
                .where { KautionsbewegungTable.ausleihId eq ausleihId }
                .map { it.toKautionsbewegung() }
        }

    private fun ResultRow.toKautionsbewegung() = Kautionsbewegung(
        id = this[KautionsbewegungTable.id],
        ausleihId = this[KautionsbewegungTable.ausleihId],
        typ = KautionsbewegungTyp.valueOf(this[KautionsbewegungTable.typ]),
        betragEur = this[KautionsbewegungTable.betragEur],
        zeitstempel = this[KautionsbewegungTable.zeitstempel],
        ausloser = this[KautionsbewegungTable.ausloser]
    )
}

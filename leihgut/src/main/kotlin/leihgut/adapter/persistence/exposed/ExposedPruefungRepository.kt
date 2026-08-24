package leihgut.adapter.persistence.exposed

import leihgut.domain.model.*
import leihgut.domain.port.PruefungRepository
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction

class ExposedPruefungRepository(private val db: Database) : PruefungRepository {

    override fun savePruefprotokoll(p: Pruefprotokoll): Pruefprotokoll {
        transaction(db) {
            PruefprotokollTable.insert {
                it[id] = p.id
                it[ausleihId] = p.ausleihId
                it[zustandsBeschreibung] = p.zustandsBeschreibung
                it[kautionsabzugEur] = p.kautionsabzugEur
                it[erstelltAm] = p.erstelltAm
            }
        }
        return p
    }

    // Joins PruefprotokollTable with AusleihTable to filter by gegenstandId
    override fun findLatestByGegenstand(gegenstandId: GegenstandId): Pruefprotokoll? =
        transaction(db) {
            (PruefprotokollTable innerJoin AusleihTable)
                .selectAll()
                .where { AusleihTable.gegenstandId eq gegenstandId }
                .orderBy(PruefprotokollTable.erstelltAm, SortOrder.DESC)
                .firstOrNull()
                ?.toPruefprotokoll()
        }

    private fun ResultRow.toPruefprotokoll() = Pruefprotokoll(
        id = this[PruefprotokollTable.id],
        ausleihId = this[PruefprotokollTable.ausleihId],
        zustandsBeschreibung = this[PruefprotokollTable.zustandsBeschreibung],
        kautionsabzugEur = this[PruefprotokollTable.kautionsabzugEur],
        erstelltAm = this[PruefprotokollTable.erstelltAm]
    )
}

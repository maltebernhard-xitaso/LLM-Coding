package leihgut.adapter.persistence.exposed

import leihgut.domain.model.*
import leihgut.domain.port.VormerkungRepository
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction

class ExposedVormerkungRepository(private val db: Database) : VormerkungRepository {

    override fun saveVormerkung(v: Vormerkung): Vormerkung {
        transaction(db) {
            VormerkungTable.insert {
                it[id] = v.id
                it[mitgliedId] = v.mitgliedId
                it[kategorieId] = v.kategorieId
                it[eingangszeit] = v.eingangszeit
            }
        }
        return v
    }

    override fun findQueueByKategorie(kategorieId: KategorieId): List<Vormerkung> =
        transaction(db) {
            VormerkungTable.selectAll()
                .where { VormerkungTable.kategorieId eq kategorieId }
                .orderBy(VormerkungTable.eingangszeit, SortOrder.ASC)
                .map { it.toVormerkung() }
        }

    override fun findByMitglied(mitgliedId: MitgliedId): List<Vormerkung> =
        transaction(db) {
            VormerkungTable.selectAll()
                .where { VormerkungTable.mitgliedId eq mitgliedId }
                .map { it.toVormerkung() }
        }

    override fun deleteVormerkung(id: VormerkungId) {
        transaction(db) {
            VormerkungTable.deleteWhere { VormerkungTable.id eq id }
        }
    }

    override fun saveReservierung(r: Reservierung): Reservierung {
        transaction(db) {
            ReservierungTable.insert {
                it[id] = r.id
                it[gegenstandId] = r.gegenstandId
                it[mitgliedId] = r.mitgliedId
                it[erstelltAm] = r.erstelltAm
                it[verfaelltAm] = r.verfaelltAm
            }
        }
        return r
    }

    override fun findReservierungByGegenstand(gegenstandId: GegenstandId): Reservierung? =
        transaction(db) {
            ReservierungTable.selectAll()
                .where { ReservierungTable.gegenstandId eq gegenstandId }
                .singleOrNull()
                ?.toReservierung()
        }

    override fun findReservierungenByMitglied(mitgliedId: MitgliedId): List<Reservierung> =
        transaction(db) {
            ReservierungTable.selectAll()
                .where { ReservierungTable.mitgliedId eq mitgliedId }
                .map { it.toReservierung() }
        }

    override fun deleteReservierung(id: ReservierungId) {
        transaction(db) {
            ReservierungTable.deleteWhere { ReservierungTable.id eq id }
        }
    }

    private fun ResultRow.toVormerkung() = Vormerkung(
        id = this[VormerkungTable.id],
        mitgliedId = this[VormerkungTable.mitgliedId],
        kategorieId = this[VormerkungTable.kategorieId],
        eingangszeit = this[VormerkungTable.eingangszeit]
    )

    private fun ResultRow.toReservierung() = Reservierung(
        id = this[ReservierungTable.id],
        gegenstandId = this[ReservierungTable.gegenstandId],
        mitgliedId = this[ReservierungTable.mitgliedId],
        erstelltAm = this[ReservierungTable.erstelltAm],
        verfaelltAm = this[ReservierungTable.verfaelltAm]
    )
}

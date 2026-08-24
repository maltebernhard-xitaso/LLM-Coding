package leihgut.adapter.persistence.exposed

import leihgut.domain.model.*
import leihgut.domain.port.AusleihRepository
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.LocalDate

class ExposedAusleihRepository(private val db: Database) : AusleihRepository {

    override fun save(ausleihe: Ausleihe): Ausleihe {
        transaction(db) {
            AusleihTable.insert {
                it[id] = ausleihe.id
                it[gegenstandId] = ausleihe.gegenstandId
                it[mitgliedId] = ausleihe.mitgliedId
                it[ausgabeDatum] = ausleihe.ausgabeDatum
                it[rueckgabefrist] = ausleihe.rueckgabefrist
                it[kautionBetragEur] = ausleihe.kautionBetragEur
                it[verlaengert] = ausleihe.verlaengert
                it[status] = ausleihe.status.name
                it[auffaelligkeiten] = ausleihe.auffaelligkeiten
            }
        }
        return ausleihe
    }

    override fun findById(id: AusleihId): Ausleihe? =
        transaction(db) {
            AusleihTable.selectAll()
                .where { AusleihTable.id eq id }
                .singleOrNull()
                ?.toAusleihe()
        }

    override fun findActiveByMitglied(mitgliedId: MitgliedId): List<Ausleihe> =
        transaction(db) {
            AusleihTable.selectAll()
                .where {
                    (AusleihTable.mitgliedId eq mitgliedId) and
                    (AusleihTable.status eq AusleihStatus.aktiv.name)
                }
                .map { it.toAusleihe() }
        }

    override fun findAllByMitglied(mitgliedId: MitgliedId): List<Ausleihe> =
        transaction(db) {
            AusleihTable.selectAll()
                .where { AusleihTable.mitgliedId eq mitgliedId }
                .map { it.toAusleihe() }
        }

    override fun update(ausleihe: Ausleihe): Ausleihe {
        transaction(db) {
            AusleihTable.update({ AusleihTable.id eq ausleihe.id }) {
                it[gegenstandId] = ausleihe.gegenstandId
                it[mitgliedId] = ausleihe.mitgliedId
                it[ausgabeDatum] = ausleihe.ausgabeDatum
                it[rueckgabefrist] = ausleihe.rueckgabefrist
                it[kautionBetragEur] = ausleihe.kautionBetragEur
                it[verlaengert] = ausleihe.verlaengert
                it[status] = ausleihe.status.name
                it[auffaelligkeiten] = ausleihe.auffaelligkeiten
            }
        }
        return ausleihe
    }

    // BR-BLK-01, BR-BLK-02: active loans where rueckgabefrist < today
    override fun findOverdueByMitglied(mitgliedId: MitgliedId, today: LocalDate): List<Ausleihe> =
        transaction(db) {
            AusleihTable.selectAll()
                .where {
                    (AusleihTable.mitgliedId eq mitgliedId) and
                    (AusleihTable.status eq AusleihStatus.aktiv.name) and
                    (AusleihTable.rueckgabefrist less today)
                }
                .map { it.toAusleihe() }
        }

    private fun ResultRow.toAusleihe() = Ausleihe(
        id = this[AusleihTable.id],
        gegenstandId = this[AusleihTable.gegenstandId],
        mitgliedId = this[AusleihTable.mitgliedId],
        ausgabeDatum = this[AusleihTable.ausgabeDatum],
        rueckgabefrist = this[AusleihTable.rueckgabefrist],
        kautionBetragEur = this[AusleihTable.kautionBetragEur],
        verlaengert = this[AusleihTable.verlaengert],
        status = AusleihStatus.valueOf(this[AusleihTable.status]),
        auffaelligkeiten = this[AusleihTable.auffaelligkeiten]
    )
}

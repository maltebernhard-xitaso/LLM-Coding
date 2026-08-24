package leihgut.adapter.persistence.exposed

import leihgut.domain.model.*
import leihgut.domain.port.EinweisungRepository
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction

class ExposedEinweisungRepository(private val db: Database) : EinweisungRepository {

    override fun save(einweisung: Einweisung): Einweisung {
        transaction(db) {
            EinweisungTable.insert {
                it[id] = einweisung.id
                it[mitgliedId] = einweisung.mitgliedId
                it[kategorieId] = einweisung.kategorieId
                it[dokumentiertAm] = einweisung.dokumentiertAm
            }
        }
        return einweisung
    }

    override fun findByMitgliedAndKategorie(mitgliedId: MitgliedId, kategorieId: KategorieId): Einweisung? =
        transaction(db) {
            EinweisungTable.selectAll()
                .where {
                    (EinweisungTable.mitgliedId eq mitgliedId) and
                    (EinweisungTable.kategorieId eq kategorieId)
                }
                .singleOrNull()
                ?.let {
                    Einweisung(
                        id = it[EinweisungTable.id],
                        mitgliedId = it[EinweisungTable.mitgliedId],
                        kategorieId = it[EinweisungTable.kategorieId],
                        dokumentiertAm = it[EinweisungTable.dokumentiertAm]
                    )
                }
        }
}

package leihgut.adapter.persistence.exposed

import leihgut.domain.model.*
import leihgut.domain.port.KatalogRepository
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction

class ExposedKatalogRepository(private val db: Database) : KatalogRepository {

    override fun saveKategorie(kategorie: Kategorie): Kategorie {
        transaction(db) {
            KategorieTable.insert {
                it[id] = kategorie.id
                it[name] = kategorie.name
                it[leihdauerTage] = kategorie.leihdauerTage
                it[wartungsintervallAnzahl] = kategorie.wartungsintervallAnzahl
                it[einweisungspflichtig] = kategorie.einweisungspflichtig
            }
        }
        return kategorie
    }

    override fun findKategorieById(id: KategorieId): Kategorie? =
        transaction(db) {
            KategorieTable.selectAll()
                .where { KategorieTable.id eq id }
                .singleOrNull()
                ?.toKategorie()
        }

    override fun findAllKategorien(): List<Kategorie> =
        transaction(db) {
            KategorieTable.selectAll().map { it.toKategorie() }
        }

    override fun saveGegenstand(gegenstand: Gegenstand): Gegenstand {
        transaction(db) {
            GegenstandTable.insert {
                it[id] = gegenstand.id
                it[inventarnummer] = gegenstand.inventarnummer
                it[status] = gegenstand.status.name
                it[wiederbeschaffungswertEur] = gegenstand.wiederbeschaffungswertEur
                it[nutzungszaehler] = gegenstand.nutzungszaehler
                it[kategorieId] = gegenstand.kategorieId
            }
        }
        return gegenstand
    }

    override fun findGegenstandById(id: GegenstandId): Gegenstand? =
        transaction(db) {
            GegenstandTable.selectAll()
                .where { GegenstandTable.id eq id }
                .singleOrNull()
                ?.toGegenstand()
        }

    override fun findGegenstandByInventarnummer(nr: String): Gegenstand? =
        transaction(db) {
            GegenstandTable.selectAll()
                .where { GegenstandTable.inventarnummer eq nr }
                .singleOrNull()
                ?.toGegenstand()
        }

    override fun findAllGegenstaende(statusFilter: GegenstandStatus?): List<Gegenstand> =
        transaction(db) {
            val query = if (statusFilter != null)
                GegenstandTable.selectAll().where { GegenstandTable.status eq statusFilter.name }
            else
                GegenstandTable.selectAll()
            query.map { it.toGegenstand() }
        }

    override fun updateGegenstand(gegenstand: Gegenstand): Gegenstand {
        transaction(db) {
            GegenstandTable.update({ GegenstandTable.id eq gegenstand.id }) {
                it[inventarnummer] = gegenstand.inventarnummer
                it[status] = gegenstand.status.name
                it[wiederbeschaffungswertEur] = gegenstand.wiederbeschaffungswertEur
                it[nutzungszaehler] = gegenstand.nutzungszaehler
                it[kategorieId] = gegenstand.kategorieId
            }
        }
        return gegenstand
    }

    // --- Row mappers ---

    private fun ResultRow.toKategorie() = Kategorie(
        id = this[KategorieTable.id],
        name = this[KategorieTable.name],
        leihdauerTage = this[KategorieTable.leihdauerTage],
        wartungsintervallAnzahl = this[KategorieTable.wartungsintervallAnzahl],
        einweisungspflichtig = this[KategorieTable.einweisungspflichtig]
    )

    private fun ResultRow.toGegenstand() = Gegenstand(
        id = this[GegenstandTable.id],
        inventarnummer = this[GegenstandTable.inventarnummer],
        status = GegenstandStatus.valueOf(this[GegenstandTable.status]),
        wiederbeschaffungswertEur = this[GegenstandTable.wiederbeschaffungswertEur],
        nutzungszaehler = this[GegenstandTable.nutzungszaehler],
        kategorieId = this[GegenstandTable.kategorieId]
    )
}

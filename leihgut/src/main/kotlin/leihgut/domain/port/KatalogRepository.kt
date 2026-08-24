package leihgut.domain.port

import leihgut.domain.model.*

interface KatalogRepository {
    fun saveKategorie(kategorie: Kategorie): Kategorie
    fun findKategorieById(id: KategorieId): Kategorie?
    fun findAllKategorien(): List<Kategorie>
    fun saveGegenstand(gegenstand: Gegenstand): Gegenstand
    fun findGegenstandById(id: GegenstandId): Gegenstand?
    fun findGegenstandByInventarnummer(nr: String): Gegenstand?
    fun findAllGegenstaende(statusFilter: GegenstandStatus? = null): List<Gegenstand>
    fun updateGegenstand(gegenstand: Gegenstand): Gegenstand
}

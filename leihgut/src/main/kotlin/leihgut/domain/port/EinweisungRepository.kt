package leihgut.domain.port

import leihgut.domain.model.*

interface EinweisungRepository {
    fun save(einweisung: Einweisung): Einweisung
    fun findByMitgliedAndKategorie(mitgliedId: MitgliedId, kategorieId: KategorieId): Einweisung?
}

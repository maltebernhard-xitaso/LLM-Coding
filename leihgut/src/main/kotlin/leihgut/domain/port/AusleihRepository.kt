package leihgut.domain.port

import leihgut.domain.model.*

interface AusleihRepository {
    fun save(ausleihe: Ausleihe): Ausleihe
    fun findById(id: AusleihId): Ausleihe?
    fun findActiveByMitglied(mitgliedId: MitgliedId): List<Ausleihe>
    fun findAllByMitglied(mitgliedId: MitgliedId): List<Ausleihe>
    fun update(ausleihe: Ausleihe): Ausleihe
    fun findOverdueByMitglied(mitgliedId: MitgliedId, today: java.time.LocalDate): List<Ausleihe>
}

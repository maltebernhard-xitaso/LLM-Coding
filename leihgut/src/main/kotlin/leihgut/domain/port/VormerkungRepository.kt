package leihgut.domain.port

import leihgut.domain.model.*

interface VormerkungRepository {
    fun saveVormerkung(v: Vormerkung): Vormerkung
    fun findQueueByKategorie(kategorieId: KategorieId): List<Vormerkung>  // ordered by eingangszeit
    fun findByMitglied(mitgliedId: MitgliedId): List<Vormerkung>
    fun deleteVormerkung(id: VormerkungId)
    fun saveReservierung(r: Reservierung): Reservierung
    fun findReservierungByGegenstand(gegenstandId: GegenstandId): Reservierung?
    fun findReservierungenByMitglied(mitgliedId: MitgliedId): List<Reservierung>
    fun deleteReservierung(id: ReservierungId)
}

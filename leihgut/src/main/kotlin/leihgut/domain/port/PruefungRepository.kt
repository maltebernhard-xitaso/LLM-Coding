package leihgut.domain.port

import leihgut.domain.model.*

interface PruefungRepository {
    fun savePruefprotokoll(p: Pruefprotokoll): Pruefprotokoll
    fun findLatestByGegenstand(gegenstandId: GegenstandId): Pruefprotokoll?
}

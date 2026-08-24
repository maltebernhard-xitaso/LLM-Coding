package leihgut.domain.port

import leihgut.domain.model.*

interface KautionRepository {
    fun save(bewegung: Kautionsbewegung): Kautionsbewegung
    fun findByAusleihe(ausleihId: AusleihId): List<Kautionsbewegung>
}

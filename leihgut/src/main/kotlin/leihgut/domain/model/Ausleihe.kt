package leihgut.domain.model

import java.util.UUID

enum class AusleihStatus { aktiv, zurueckgegeben, abgeschlossen }

data class Ausleihe(
    val id: AusleihId = UUID.randomUUID(),
    val gegenstandId: GegenstandId,
    val mitgliedId: MitgliedId,
    val ausgabeDatum: java.time.LocalDate,
    val rueckgabefrist: java.time.LocalDate,
    val kautionBetragEur: java.math.BigDecimal,
    val verlaengert: Boolean = false,
    val status: AusleihStatus = AusleihStatus.aktiv,
    val auffaelligkeiten: String? = null
)

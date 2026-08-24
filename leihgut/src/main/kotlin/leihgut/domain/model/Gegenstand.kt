package leihgut.domain.model

import java.util.UUID

enum class GegenstandStatus { verfuegbar, reserviert, in_ausleihe, in_pruefung, wartungsfaellig, ausgemustert }

data class Gegenstand(
    val id: GegenstandId = UUID.randomUUID(),
    val inventarnummer: String,
    val status: GegenstandStatus = GegenstandStatus.verfuegbar,
    val wiederbeschaffungswertEur: java.math.BigDecimal,
    val nutzungszaehler: Int = 0,
    val kategorieId: KategorieId
) {
    // BR-CAT-04: 20% of replacement value, rounded half-up to whole EUR, min 5, max 100
    fun kautionBetragEur(): java.math.BigDecimal {
        val raw = wiederbeschaffungswertEur
            .multiply(java.math.BigDecimal("0.20"))
            .setScale(0, java.math.RoundingMode.HALF_UP)
        return raw.coerceIn(java.math.BigDecimal("5"), java.math.BigDecimal("100"))
    }
}

fun java.math.BigDecimal.coerceIn(min: java.math.BigDecimal, max: java.math.BigDecimal) =
    if (this < min) min else if (this > max) max else this

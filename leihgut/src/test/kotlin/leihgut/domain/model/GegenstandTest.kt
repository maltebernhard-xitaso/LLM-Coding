package leihgut.domain.model

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.checkAll
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.arbitrary.double
import java.math.BigDecimal

// UC: N/A | BR-CAT-04
class GegenstandTest : FunSpec({
    fun gegenstand(wert: BigDecimal) = Gegenstand(
        inventarnummer = "INV-001",
        wiederbeschaffungswertEur = wert,
        kategorieId = java.util.UUID.randomUUID()
    )

    test("Kaution is 20% of replacement value rounded half-up") {
        gegenstand(BigDecimal("300")).kautionBetragEur() shouldBe BigDecimal("60")
    }
    test("Kaution minimum is 5 EUR") {
        gegenstand(BigDecimal("10")).kautionBetragEur() shouldBe BigDecimal("5")
    }
    test("Kaution maximum is 100 EUR") {
        gegenstand(BigDecimal("1000")).kautionBetragEur() shouldBe BigDecimal("100")
    }
    test("Kaution rounds half-up correctly") {
        // 13 * 0.20 = 2.6 → rounded = 3 → but min 5 → 5
        gegenstand(BigDecimal("13")).kautionBetragEur() shouldBe BigDecimal("5")
    }
    // Invariant: result always in [5, 100]
    test("Kaution invariant: always in range [5, 100]") {
        checkAll(PropTestConfig(iterations = 1000), Arb.double(0.01, 99999.0)) { raw ->
            val wert = BigDecimal(raw.toString())
            val kaution = gegenstand(wert).kautionBetragEur()
            (kaution >= BigDecimal("5") && kaution <= BigDecimal("100")) shouldBe true
        }
    }
})

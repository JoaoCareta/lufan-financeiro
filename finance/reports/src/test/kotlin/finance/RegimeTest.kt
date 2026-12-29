package finance

import finance.reports.domain.Regime
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

@Tag("unit")
class RegimeTest {
    @Test fun withoutARegimeTheReportIsAccrual() {
        assertEquals(listOf(Regime.ACCRUAL, Regime.ACCRUAL, Regime.CASH), listOf(null, "accrual", "cash").map(Regime::of))
        assertEquals(listOf("accrual", "cash"), Regime.entries.map { it.toString() })
        for (unknown in listOf("CASH", "")) {
            assertEquals("Regime desconhecido", assertThrows<DomainError.Invalid> { Regime.of(unknown) }.message)
        }
    }
}

package finance.reports.adapters.web

import finance.reports.domain.Regime
import org.springframework.context.annotation.Profile
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** Exemplos do `HarnessSelfTest`: o relatório que diz o regime, o que não diz, o que pode não dizer, o que o diz em texto e a lista solta. */
@Profile("harness-fixture")
@RestController
@RequestMapping("/api/reports-fixture")
class ReportsFixture {
    @GetMapping("/named")
    fun named() = NamedReportFixture(Regime.CASH)

    @GetMapping("/nameless")
    fun nameless() = NamelessReportFixture(0)

    @GetMapping("/nullable")
    fun nullable() = NullableReportFixture(null)

    @GetMapping("/text")
    fun text() = TextReportFixture("cash")

    @GetMapping("/list")
    fun list() = listOf(NamedReportFixture(Regime.CASH))
}

data class NamedReportFixture(val regime: Regime)

data class NamelessReportFixture(val total: Int)

data class NullableReportFixture(val regime: Regime?)

data class TextReportFixture(val regime: String)

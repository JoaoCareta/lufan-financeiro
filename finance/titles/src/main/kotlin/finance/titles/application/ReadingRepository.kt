package finance.titles.application

import finance.shared.kernel.CompanyId
import finance.titles.api.AccruedAmount
import finance.titles.api.OutstandingAmount
import finance.titles.api.ReceivedAmount
import finance.titles.api.SettledAmount
import java.time.LocalDate
import java.time.YearMonth

/** As somas que a porta `TitleReadings` publica, com o significado que ela dá a cada uma. */
interface ReadingRepository {
    fun accrued(company: CompanyId, from: YearMonth, until: YearMonth): List<AccruedAmount>

    fun settled(company: CompanyId, from: YearMonth, until: YearMonth): List<SettledAmount>

    fun received(company: CompanyId, month: YearMonth, limit: Int): List<ReceivedAmount>

    fun outstanding(company: CompanyId, until: LocalDate): List<OutstandingAmount>
}

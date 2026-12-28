package finance.titles.application

import finance.shared.kernel.CompanyId
import finance.titles.api.TitleReadings
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.time.YearMonth

/** As somas dos títulos para os relatórios. `MANDATORY`: o instante das leituras é o da consulta que as pede, e nunca o de cada uma. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
class PublishedTitles(private val readings: ReadingRepository) : TitleReadings {
    override fun accrued(company: CompanyId, from: YearMonth, until: YearMonth) = readings.accrued(company, from, until)

    override fun settled(company: CompanyId, from: YearMonth, until: YearMonth) = readings.settled(company, from, until)

    override fun received(company: CompanyId, month: YearMonth, limit: Int) = readings.received(company, month, limit)

    override fun outstanding(company: CompanyId, until: LocalDate) = readings.outstanding(company, until)
}

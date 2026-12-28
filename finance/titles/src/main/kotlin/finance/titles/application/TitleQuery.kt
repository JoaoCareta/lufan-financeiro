package finance.titles.application

import finance.access.api.CompanyAccess
import finance.access.api.CompanyDirectory
import finance.shared.kernel.notFound
import finance.titles.api.TitleId
import finance.titles.api.TitleKind
import finance.titles.domain.TitleFilter
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

/**
 * A lista e a ficha para a tela, com a consulta já conferida na concessão ([CompanyAccess]). As leituras de cada uma são do mesmo
 * instante: com `REPEATABLE_READ`, a página e os totais não discordam por causa de quem grava no meio, nem o
 * saldo da ficha e as liquidações dela.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class TitleQuery(
    private val calendar: CompanyDirectory,
    private val titles: TitleRepository,
    private val names: TitleNames,
    private val records: TitleRecords,
) {
    /** O [filter] chega como função do dia corrente da empresa, que decide o que está vencido. */
    fun page(access: CompanyAccess, kind: TitleKind, filter: (LocalDate) -> TitleFilter, after: String?): TitlePageView {
        val company = access.company
        val asked = filter(calendar.today(company))
        val page = titles.page(company, kind, asked, after)
        return TitlePageView(names.views(company, page.items), page.next, titles.totals(company, kind, asked))
    }

    fun title(access: CompanyAccess, kind: TitleKind, id: TitleId): TitleRecordView {
        val company = access.company
        val title = titles.find(company, kind, id) ?: notFound { TITLE_MISSING }
        return records.of(company, title)
    }
}

internal const val TITLE_MISSING = "Título não encontrado"

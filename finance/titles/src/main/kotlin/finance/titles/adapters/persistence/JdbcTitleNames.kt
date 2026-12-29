package finance.titles.adapters.persistence

import finance.access.api.RecordNames
import finance.shared.adapters.persistence.namesOf
import finance.shared.kernel.CompanyId
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.util.UUID

/**
 * Os títulos que o histórico cita, pela descrição, com o lugar da parcela quando há mais de uma. A liquidação não tem nome: vai a data
 * dela, que completa o detalhe gravado ("Liquidação de 20/11/2026").
 */
@Repository
class JdbcTitleNames(private val db: JdbcTemplate) : RecordNames {
    override fun names(company: CompanyId, ids: Set<UUID>): Map<UUID, String> = db.namesOf(company, ids, TITLE_NAMES, SETTLEMENT_NAMES)
}

private const val TITLE_NAMES =
    "select id,if(installments=1,description,concat(description,' (',installment,' de ',installments,')')) from title"

private const val SETTLEMENT_NAMES = "select id,date_format(settled_on,'de %d/%m/%Y') from title_settlement"

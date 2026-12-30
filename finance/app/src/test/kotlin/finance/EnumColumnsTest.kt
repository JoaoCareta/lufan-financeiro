package finance

import finance.access.domain.AUDIT_ALLOWED
import finance.access.domain.AUDIT_DENIED
import finance.access.domain.Decision
import finance.access.domain.PeopleSource
import finance.chart.api.Nature
import finance.parties.api.PartyRole
import finance.shared.kernel.Keyed
import finance.titles.api.TitleKind
import finance.titles.domain.PaymentMethod
import finance.treasury.domain.AccountKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate

/**
 * Cada coluna `enum(...)` do banco aceita exatamente as chaves do enum dela. Sem isso, a chave nova sem a migração dela só
 * apareceria na primeira gravação, como erro 500. A coluna é lida do banco migrado, depois de todo `alter table`.
 */
@SpringBootTest
class EnumColumnsTest @Autowired constructor(private val db: JdbcTemplate) {
    /** Uma coluna nova entra aqui com o enum dela. As duas do Acesso com texto fixo são preenchidas pelo SQL, sem enum no código. */
    private val expected = mapOf(
        "chart_group.nature" to keys(Nature.entries),
        "financial_account.kind" to keys(AccountKind.entries),
        "title.kind" to keys(TitleKind.entries),
        "title_settlement.method" to keys(PaymentMethod.entries),
        "party_role.role" to keys(PartyRole.entries),
        "tenant.people_source" to keys(PeopleSource.entries),
        "person_rule.decision" to keys(Decision.entries),
        "access_audit.result" to setOf(AUDIT_ALLOWED, AUDIT_DENIED),
        "removed_record.kind" to setOf("account", "profile"),
    )

    private fun keys(entries: List<Keyed>) = entries.map { it.key }.toSet()

    @Test fun everyEnumColumnHasTheKeysOfItsEnum() {
        val columns = db.queryForList(
            """select concat(table_name,'.',column_name,column_type) from information_schema.columns
                where table_schema=database() and data_type='enum'""",
            String::class.java,
        ).filterNotNull().associate { column ->
            column.substringBefore("enum(") to column.substringAfter("enum(").removeSuffix(")").split(',').map { it.trim('\'') }.toSet()
        }
        assertEquals(expected, columns, "a chave nova leva a migração da coluna, e a coluna nova entra aqui com o enum dela")
    }
}

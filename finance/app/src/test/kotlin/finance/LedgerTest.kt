package finance

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest

/**
 * A regra dos lançamentos, conferida no banco que as migrações deixaram. A tag `rule` a mantém na integração e a põe entre as que o
 * `everyRuleHasASelfTest` cobra.
 */
@Tag("rule")
@SpringBootTest
class LedgerTest {
    /** Quem lê é a dona do esquema, que enxerga a definição de tudo o que criou. */
    private val db = schemaOwner()

    @Test fun ledgersAreAppendOnly() {
        val triggers = db.query(
            """select trigger_name,lower(action_timing),lower(event_manipulation),event_object_table,action_statement
            from information_schema.triggers where trigger_schema=database()""",
        ) { row, _ -> Trigger(row.getString(1), row.getString(2), row.getString(3), row.getString(4), row.getString(5)) }
        val cascades = names(
            """select table_name from information_schema.referential_constraints where constraint_schema=database()
            and (delete_rule in ('CASCADE','SET NULL') or update_rule in ('CASCADE','SET NULL'))""",
        )
        val views = names("select table_name from information_schema.views where table_schema=database()")
        val tables = names(
            "select table_name from information_schema.tables where table_schema=database() and table_name not like 'flyway_history_%'",
        ) - views
        assertEquals(emptyList<String>(), ledgersAreAppendOnly(tables, views, triggers, cascades))
    }

    private fun names(sql: String): Set<String> = db.query(sql) { row, _ -> row.getString(1) }.toSet()

    /** Um gatilho do banco: dispara [timing] (`before`) do [event] (`update`) na [table], e executa o [body]. */
    class Trigger(val name: String, val timing: String, val event: String, val table: String, val body: String)

    companion object {
        /** Tabelas de [TableOwnershipTest.grows] em que a linha pode mudar, como a que tem um estado. As outras são lançamentos. */
        private val EDITABLE = setOf("party", "party_role", "title")

        /** O único gatilho que recusa sob condição: a negativa repetida soma na linha que já existe (`AuditTrailTest`). */
        private const val DENIAL_COUNTER = "access_audit_append_only_update"
        private val refusal = Regex("""signal\s+sqlstate\s+'45000'""")
        private val refusalFirst = Regex("""(?i)^(?:begin\s+)?$refusal""")

        /**
         * Lançamento só aceita inclusão: o banco recusa alterar e apagar, e o estorno é outra linha. É lançamento toda tabela que
         * cresce, fora de [EDITABLE], faça o código o que fizer com ela. Cada uma tem os dois gatilhos, que sempre recusam, e nenhuma
         * chave estrangeira em cascata, que mudaria a linha sem acionar gatilho.
         *
         * Toda tabela marcada, em [EDITABLE] ou em [bounded], existe no banco: com o esquema vazio, a regra passaria sem conferir nada. E
         * toda tabela do banco foi lida das migrações: a criada de um jeito que a leitura não conhece escaparia de todas as regras.
         */
        fun ledgersAreAppendOnly(
            tables: Set<String>,
            views: Set<String>,
            triggers: List<Trigger>,
            cascades: Set<String>,
            growing: Set<String> = TableOwnershipTest.grows,
            editable: Set<String> = EDITABLE,
            bounded: Set<String> = TableOwnershipTest.bounded,
        ): List<String> {
            val refusing = triggers.filter { (if (it.name == DENIAL_COUNTER) refusal else refusalFirst).containsMatchIn(it.body) }
                .map { listOf(it.name, it.timing, it.event, it.table) }
            val ledgers = (growing - editable) intersect tables
            val unguarded = ledgers.flatMap { table ->
                listOf("update", "delete").map { listOf("${table}_append_only_$it", "before", it, table) }.filter { it !in refusing }
                    .map { (trigger) ->
                        "$table cresce e não tem `$trigger` com `signal`: crie-o (modelo: `removed_record` na V3) ou, se a linha muda, " +
                            "marque em `EDITABLE`"
                    }
            }
            return (bounded + editable - tables - views).map { "$it marcada e não existe no banco" } +
                (tables + views - growing - bounded).map { "$it existe no banco, e a regra não a leu de nenhuma migração" } +
                unguarded +
                (ledgers intersect cascades).map { "$it muda em cascata, sem passar pelo gatilho" } +
                (editable - growing).map { "$it em EDITABLE, mas não em GROWS" }
        }
    }
}

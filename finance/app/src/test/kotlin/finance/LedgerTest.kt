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
            """select trigger_name,lower(concat(action_timing,' ',event_manipulation,' on ',event_object_table)),action_statement
            from information_schema.triggers where trigger_schema=database()""",
        ) { row, _ -> Trigger(row.getString(1), row.getString(2), row.getString(3)) }
        val cascades = names(
            """select table_name from information_schema.referential_constraints where constraint_schema=database()
            and (delete_rule in ('CASCADE','SET NULL') or update_rule in ('CASCADE','SET NULL'))""",
        )
        val tables = names("select table_name from information_schema.tables where table_schema=database() and table_type<>'VIEW'")
        assertEquals(emptyList<String>(), ledgersAreAppendOnly(tables, triggers, cascades))
    }

    private fun names(sql: String): Set<String> = db.query(sql) { row, _ -> row.getString(1) }.toSet()

    /** Um gatilho do banco. O [target] diz quando ele dispara e em que tabela: `before update on cash_movement`. */
    data class Trigger(val name: String, val target: String, val body: String)

    companion object {
        /** Tabelas de [TableOwnershipTest.grows] em que a linha pode mudar, como a que tem um estado. As outras são lançamentos. */
        private val EDITABLE = setOf("party", "party_role")

        /** O único gatilho que recusa sob condição: a negativa repetida soma na linha que já existe (`AuditTrailTest`). */
        private const val DENIAL_COUNTER = "access_audit_append_only_update"
        private val refusal = Regex("""signal\s+sqlstate\s+'45000'""")
        private val refusalFirst = Regex("""(?i)^(?:begin\s+)?$refusal""")

        /**
         * Lançamento só aceita inclusão: o banco recusa alterar e apagar, e o estorno é outra linha. É lançamento toda tabela que
         * cresce, fora de [EDITABLE], faça o código o que fizer com ela. Cada uma tem os dois gatilhos, que sempre recusam, e nenhuma
         * chave estrangeira em cascata, que mudaria a linha sem acionar gatilho.
         */
        fun ledgersAreAppendOnly(
            tables: Set<String>,
            triggers: List<Trigger>,
            cascades: Set<String>,
            growing: Set<String> = TableOwnershipTest.grows,
            editable: Set<String> = EDITABLE,
        ): List<String> {
            val refusing = triggers.filter { (if (it.name == DENIAL_COUNTER) refusal else refusalFirst).containsMatchIn(it.body) }
                .map { it.name to it.target }
            val ledgers = (growing - editable) intersect tables
            return ledgers.flatMap { table ->
                listOf("update", "delete").map { "${table}_append_only_$it" to "before $it on $table" }.filter { it !in refusing }
                    .map { (trigger, _) ->
                        "$table cresce e não tem `$trigger` com `signal`: crie-o (modelo: `removed_record` na V3) ou, se a linha muda, " +
                            "marque em `EDITABLE`"
                    }
            } + (ledgers intersect cascades).map { "$it muda em cascata, sem passar pelo gatilho" } +
                (editable - growing).map { "$it em EDITABLE, mas não em GROWS" }
        }
    }
}

package finance.harness

import finance.TableOwnershipTest
import finance.schemaOwner
import org.springframework.beans.factory.config.BeanPostProcessor
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.dao.DataAccessException
import org.springframework.test.context.ContextConfigurationAttributes
import org.springframework.test.context.ContextCustomizer
import org.springframework.test.context.ContextCustomizerFactory
import org.springframework.test.context.MergedContextConfiguration
import org.springframework.test.context.TestContext
import org.springframework.test.context.TestExecutionListener
import java.sql.PreparedStatement
import java.util.concurrent.ConcurrentHashMap
import javax.sql.DataSource

/**
 * As leituras limitadas, conferidas na integração. Todo contexto de teste do Spring ganha o
 * [QueryLog] no `DataSource` (`META-INF/spring.factories` do teste), e, ao fim de cada classe:
 * - `noQueryPerRow`: nenhuma requisição repete a mesma leitura mais de [QueryLog.REPEAT_MAX] vezes;
 * - `readsUseAKey`: o `EXPLAIN` de cada `select` novo não varre uma tabela que cresce (`grows` do [TableOwnershipTest]): nem a
 *   tabela inteira (`type=ALL`), nem o índice inteiro sem `limit` (`type=index`). O índice que serviria e não foi usado
 *   (`possible_keys`) não livra a leitura. Ela também não compara o cursor pela linha inteira (`(due,id)>(?,?)`): o MariaDB não usa o
 *   índice para isso, e cada página relê todas as anteriores.
 */
class QueryChecks :
    ContextCustomizerFactory,
    TestExecutionListener {
    override fun createContextCustomizer(testClass: Class<*>, attributes: List<ContextConfigurationAttributes>): ContextCustomizer =
        Customizer

    override fun afterTestClass(testContext: TestContext) {
        val repeated = QueryLog.repeated.sorted().also { QueryLog.repeated.removeAll(it.toSet()) }
        val unlimited = repeated + fullScans()
        if (unlimited.isNotEmpty()) throw AssertionError("$UNLIMITED:\n" + unlimited.joinToString("\n"))
    }

    private object Customizer : ContextCustomizer {
        override fun customizeContext(context: ConfigurableApplicationContext, merged: MergedContextConfiguration) =
            context.beanFactory.addBeanPostProcessor(Wrapper)
    }

    private object Wrapper : BeanPostProcessor {
        override fun postProcessAfterInitialization(bean: Any, beanName: String): Any =
            if (bean is DataSource) QueryLog.wrap(bean) else bean
    }

    companion object {
        private val explained: MutableSet<String> = ConcurrentHashMap.newKeySet()
        private val limited = Regex("""(?i)\blimit\s""")

        /**
         * Duas colunas ou mais entre parênteses, com ou sem `row`, maiores ou menores que outra linha. O parêntese de uma função não é
         * linha. Com `collate` fica de fora: é a ordem alfabética do `pageByName`, dos cadastros, que nenhum índice serve.
         */
        private val rowComparison =
            Regex("""(?i)(?:(?<!\w)|\brow\s*)\((?![^()]*\bcollate\b)[^()]*,[^()]*\)\s*[<>]=?\s*(?:row\s*)?\(""")

        /**
         * Com poucas linhas, o banco varre a tabela mesmo quando a chave serve, e o plano mudaria com os dados do teste. Com a
         * varredura no custo máximo, ele só varre quando não consegue usar chave nenhuma. Sem chave na tabela derivada, a que cresce é
         * sempre a procurada, e nunca a varrida para procurar na derivada.
         */
        private const val EXPLAIN =
            "set statement optimizer_scan_setup_cost=100000000,optimizer_switch='derived_with_keys=off' for explain "

        /** O `EXPLAIN` roda com a conta dona do esquema: a da API não enxerga a definição das visões. */
        private val owner by lazy { schemaOwner() }

        /** As varreduras dos `select` vistos desde a última classe: cada um passa pelo `EXPLAIN` uma vez só. */
        fun fullScans(): List<String> = QueryLog.selects.entries.filter { explained.add(it.key) }
            .flatMap { (sql, parameters) -> scans(sql, parameters) }.distinct().sorted()

        private fun scans(sql: String, parameters: List<Any?>): List<String> = try {
            val setter = { statement: PreparedStatement ->
                parameters.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
            }
            owner.query(EXPLAIN + sql, setter) { rows, _ ->
                Plan(rows.getString("table"), rows.getString("type"), rows.getString("possible_keys"))
            }
                .filter { scans(it, sql) }
                .map { plan ->
                    val unused = plan.keys?.takeIf { sweeps(plan, sql) }?.let { "(sem usar $it)" }
                    listOfNotNull("${plan.table}:", unused, rowComparison.find(sql)?.value, sql.take(SHOWN)).joinToString(" ")
                }
        } catch (e: DataAccessException) {
            listOf("sem EXPLAIN (${e.mostSpecificCause.message}): ${sql.take(SHOWN)}")
        }

        fun scans(plan: Plan, sql: String): Boolean = tables(plan, sql).any { it in TableOwnershipTest.grows } &&
            (sweeps(plan, sql) || rowComparison.containsMatchIn(sql))

        /** Lê a tabela inteira, ou o índice inteiro sem `limit`. */
        private fun sweeps(plan: Plan, sql: String) = plan.type == "ALL" || plan.type == "index" && !limited.containsMatchIn(sql)

        /**
         * O `EXPLAIN` dá o apelido da tabela (`from party p`): o nome dela está no próprio comando. O apelido usado para mais de
         * uma não diz de qual é a linha: valem todas.
         */
        private fun tables(plan: Plan, sql: String): List<String?> =
            Regex("""(?i)\b(?:from|join)\s+(\w+)\s+(?:as\s+)?${plan.table}\b""").findAll(sql).map { it.groupValues[1] }.toList()
                .ifEmpty { listOf(plan.table) }

        private const val SHOWN = 160
        private const val UNLIMITED =
            "Leitura sem limite (repetida por linha, sem usar índice, ou com o cursor comparado pela linha inteira, e não coluna a coluna)"
    }

    /** Uma linha do `EXPLAIN`: a tabela, o tipo de acesso, que diz se um índice foi usado, e os índices que serviriam. */
    data class Plan(val table: String?, val type: String?, val keys: String?)
}

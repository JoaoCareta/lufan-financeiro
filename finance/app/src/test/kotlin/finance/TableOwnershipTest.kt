package finance

import finance.harness.RepoFiles
import finance.harness.TableGuards
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Cada tabela (ou visão de leitura) pertence a um contexto, e só o adaptador de persistência desse contexto a cita em SQL.
 * Os demais contextos chegam aos dados pela `api` do dono.
 */
@Tag("architecture")
class TableOwnershipTest {
    @Test fun everyTableHasExactlyOneOwner() {
        assertEquals(emptyList<String>(), everyTableHasExactlyOneOwner(SQL))
    }

    @Test fun everyTableDeclaresItsGrowth() {
        assertEquals(emptyList<String>(), everyTableDeclaresItsGrowth(SQL))
    }

    @Test fun ledgersAreAppendOnly() {
        assertEquals(emptyList<String>(), ledgersAreAppendOnly(SQL))
    }

    @Test fun onlyTheOwnerQueriesItsTables() {
        assertEquals(emptyList<String>(), onlyTheOwnerQueriesItsTables(RepoFiles.kotlinMain()))
    }

    @Test fun eachModuleCreatesOnlyItsOwnTables() {
        val files = RepoFiles.migrationModules().flatMap { it.listFiles().orEmpty().toList() }
        assertEquals(emptyList<String>(), eachModuleCreatesOnlyItsOwnTables(files))
    }

    @Test fun viewsReadOtherContextsOnlyThroughPublishedViews() {
        val migrations = RepoFiles.migrationModules().flatMap { module ->
            module.listFiles().orEmpty().filter { it.name.startsWith("V") }
                .sortedBy { it.name.substringAfter('V').substringBefore("__").toInt() }
        }
        assertEquals(emptyList<String>(), viewsReadOtherContextsOnlyThroughPublishedViews(migrations))
    }

    companion object {
        private val owners = mapOf(
            "access" to setOf(
                "access_audit", "access_profile", "access_profile_right", "account", "account_display", "business_group", "company",
                "person_rule", "removed_record", "tenant", "user_policy",
            ),
        )

        /**
         * Visões publicadas: a linguagem que um contexto oferece ao banco dos outros, como a `api` faz no código.
         * Uma visão de outro contexto pode ler estas, e nunca as tabelas do dono.
         */
        private val published = setOf("account_display")

        private val SQL = RepoFiles.migrations()
        private val schema by lazy { schema(SQL) }

        private fun schema(files: List<File>) = files.flatMap {
            Regex("""create\s+(?:or\s+replace\s+)?(?:table|view)\s+(?:if\s+not\s+exists\s+)?`?(\w+)`?""", RegexOption.IGNORE_CASE)
                .findAll(it.readText()).map { match -> match.groupValues[1].lowercase() }
        }.toSet()

        fun everyTableHasExactlyOneOwner(files: List<File>, owned: List<String> = owners.values.flatten()): List<String> {
            val tables = schema(files)
            return owned.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.map { "$it tem mais de um dono" } +
                (tables - owned.toSet()).map { "$it sem dono" } + (owned.toSet() - tables).map { "$it tem dono e não existe" }
        }

        fun onlyTheOwnerQueriesItsTables(files: List<File>): List<String> = files.map { it to RepoFiles.packageOf(it) }
            .filter { (_, pkg) -> ".adapters" in pkg }
            .flatMap { (file, pkg) ->
                val context = pkg.split('.')[1]
                val sql = Regex("\"\"\"[\\s\\S]*?\"\"\"|\"(?:[^\"\\\\]|\\\\.)*\"").findAll(file.readText()).joinToString(" ") { it.value }
                schema.filter { table ->
                    Regex("""(?i)\b(from|join|into|update|exists)\s+$table\b""").containsMatchIn(sql) &&
                        table !in owners[context].orEmpty()
                }
                    .map { "${file.name} cita $it" }
            }

        /**
         * Cada módulo cria só as tabelas do seu dono: o Acesso em `db/platform`, e o resto fora dela. A plataforma nunca
         * aponta FK para uma tabela de outro contexto. O módulo de cada arquivo é a pasta onde ele está.
         */
        fun eachModuleCreatesOnlyItsOwnTables(files: List<File>): List<String> {
            val created = Regex("""create\s+(?:or\s+replace\s+)?(?:table|view)\s+`?(\w+)`?""", RegexOption.IGNORE_CASE)
            val violations = files.filter { it.extension == "sql" }.flatMap { file ->
                created.findAll(file.readText()).map { it.groupValues[1].lowercase() }
                    .filter { (it in owners.getValue("access")) != (file.parentFile.name == "platform") }
                    .map { "${file.name} cria $it" }
            }
            val platformReferences = files.filter { it.parentFile.name == "platform" }.flatMap { file ->
                Regex("""(?i)references\s+`?(\w+)`?""").findAll(file.readText()).map { it.groupValues[1].lowercase() }
                    .filter { it !in owners.getValue("access") }.map { "${file.name} aponta FK para $it" }
            }
            return violations + platformReferences
        }

        /**
         * Vale a definição mais recente de cada visão: migrações posteriores a substituem com `create or replace`. Os arquivos
         * chegam na ordem em que rodam.
         */
        fun viewsReadOtherContextsOnlyThroughPublishedViews(migrations: List<File>): List<String> {
            val definition = Regex("""create\s+(?:or\s+replace\s+)?view\s+(\w+)\s+as([\s\S]*?);""", RegexOption.IGNORE_CASE)
            val views = migrations
                .flatMap { file -> definition.findAll(file.readText()).map { it.groupValues[1].lowercase() to it.groupValues[2] } }
                .toMap()
            val ownerOf = owners.flatMap { (context, tables) -> tables.map { it to context } }.toMap()
            return views.flatMap { (view, body) ->
                Regex("""(?i)\b(?:from|join)\s+(\w+)""").findAll(body).map { it.groupValues[1].lowercase() }
                    .filter { it in schema && ownerOf[it] != ownerOf[view] && it !in published }
                    .map { "$view lê $it" }.toSet()
            }
        }

        /**
         * Tabelas (e visões) que crescem com o uso. O `EXPLAIN` de cada `select` da integração (QueryChecks) reprova a
         * leitura sem chave nelas. As demais são cadastros, `bounded`.
         */
        val grows = setOf("access_audit", "removed_record")
        val bounded = setOf(
            "access_profile", "access_profile_right", "account", "account_display", "business_group", "company", "person_rule",
            "tenant", "user_policy",
        )

        /** Toda tabela diz se cresce com o uso ou se é cadastro; tabela nova sem marcação reprova. */
        fun everyTableDeclaresItsGrowth(files: List<File>, growing: Set<String> = grows, registers: Set<String> = bounded): List<String> {
            val tables = schema(files)
            return (tables - growing - registers).map { "$it sem GROWS nem BOUNDED" } +
                (growing intersect registers).map { "$it em GROWS e BOUNDED" } +
                (growing + registers - tables).map { "$it marcada e não existe" }
        }

        /** Tabelas de [grows] em que a linha pode mudar, como a que tem um estado. As outras são lançamentos. */
        private val EDITABLE = emptySet<String>()

        /** O único gatilho que recusa sob condição: a negativa repetida soma na linha que já existe (`AuditTrailTest`). */
        private const val DENIAL_COUNTER = "access_audit_append_only_update"

        /**
         * Lançamento só aceita inclusão: o banco recusa alterar e apagar, e o estorno é outra linha. É lançamento toda tabela de
         * [grows] fora de [EDITABLE], faça o código o que fizer com ela. Cada uma tem os dois gatilhos, `<tabela>_append_only_update`
         * e `<tabela>_append_only_delete`, que sempre recusam, e nenhuma chave estrangeira em cascata.
         */
        fun ledgersAreAppendOnly(migrations: List<File>, growing: Set<String> = grows, editable: Set<String> = EDITABLE): List<String> {
            val guards = TableGuards(migrations, DENIAL_COUNTER)
            val ledgers = (growing - editable).filterNot(guards::isView)
            return ledgers.flatMap { table ->
                listOf("update", "delete").map { it to "${table}_append_only_$it" }
                    .filterNot { (event, trigger) -> guards.refuses(trigger, event, table) }
                    .map { (_, trigger) ->
                        "$table cresce e não tem `$trigger` com `signal`: crie-o (modelo: `removed_record` na V3) ou, se a linha muda, " +
                            "marque em `EDITABLE`"
                    }
            } + ledgers.filter(guards::cascades).map { "$it muda em cascata, sem passar pelo gatilho" } +
                (editable - growing).map { "$it em EDITABLE, mas não em GROWS" }
        }
    }
}

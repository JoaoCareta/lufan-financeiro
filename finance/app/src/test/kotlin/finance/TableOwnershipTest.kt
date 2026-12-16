package finance

import finance.harness.KotlinText
import finance.harness.RepoFiles
import finance.harness.SqlText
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
        assertEquals(emptyList<String>(), ledgersAreAppendOnly(SQL, RepoFiles.kotlinMain()))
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

        /** Os lançamentos de hoje. O novo é achado sozinho: pelo gatilho que já tem ou porque o código só inclui nele. */
        private val LEDGERS = setOf("access_audit", "removed_record")

        /** Tabelas em que o código por ora só inclui, mas que não são lançamento: a linha pode vir a mudar ou a sair. */
        private val EDITABLE = emptySet<String>()

        /**
         * Lançamento só aceita inclusão: o banco recusa alterar e apagar, e o estorno é outra linha. É lançamento a tabela de
         * [LEDGERS], a que tem um gatilho `_append_only_` e a que o código só inclui, se não estiver em [EDITABLE]. Cada uma tem
         * os dois gatilhos, `<tabela>_append_only_update` e `<tabela>_append_only_delete`, que recusam com `signal`, e nenhuma
         * chave estrangeira em cascata, porque a cascata não aciona gatilho.
         */
        fun ledgersAreAppendOnly(
            migrations: List<File>,
            production: List<File>,
            listed: Set<String> = LEDGERS,
            editable: Set<String> = EDITABLE,
        ): List<String> {
            val statements = migrations.flatMap { SqlText.code(it.readText()).lowercase().split(statementStart) }
            val triggers = mutableMapOf<String, String?>()
            for (statement in statements) {
                droppedTrigger.find(statement)?.let { triggers -= it.groupValues[1] }
                trigger.find(statement)?.let { triggers[it.groupValues[1]] = it.groupValues[2].takeIf { "signal sqlstate" in statement } }
            }
            val onlyInserted = onlyInserted(production)
            val guarded = triggers.keys.filter { "_append_only_" in it }.map { it.substringBefore("_append_only_") }
            val ledgers = listed + guarded + (onlyInserted - editable)
            val open = ledgers.flatMap { table ->
                listOf("update", "delete").filter { triggers["${table}_append_only_$it"] != "$it on $table" }
                    .map { "$table sem ${table}_append_only_$it que recuse: o lançamento não muda; se este muda, marque em EDITABLE" }
            }
            val cascades = statements.filter(cascade::containsMatchIn).mapNotNull { alteredTable.find(it)?.groupValues?.get(1) }
            return open + (ledgers intersect cascades.toSet()).map { "$it muda em cascata, sem passar pelo gatilho" } +
                (editable - onlyInserted).map { "$it em EDITABLE, mas o código não só inclui nela" }
        }

        /** As tabelas em que o código de produção inclui, sem nunca alterar nem apagar. */
        private fun onlyInserted(production: List<File>): Set<String> {
            val sql = production.flatMap { KotlinText.codeLiterals(it.readText()) }.joinToString("\n").lowercase()
            fun tables(command: Regex) = command.findAll(sql).map { it.groupValues[1] }.toSet()
            return tables(Regex("""\binsert\s+into\s+(\w+)""")) - tables(Regex("""\b(?:update|delete\s+from)\s+(\w+)"""))
        }

        private val statementStart = Regex("""(?=\b(?:create|alter|drop)\s+(?:or\s+replace\s+)?(?:table|trigger|view)\b)""")
        private val trigger = Regex("""^create\s+(?:or\s+replace\s+)?trigger\s+(\w+)\s+before\s+((?:update|delete) on \w+)""")
        private val droppedTrigger = Regex("""^drop\s+trigger\s+(?:if\s+exists\s+)?(\w+)""")
        private val alteredTable = Regex("""^(?:create|alter)\s+table\s+(\w+)""")
        private val cascade = Regex("""\bon\s+(?:update|delete)\s+(?:cascade|set\s+(?:null|default))\b""")
    }
}

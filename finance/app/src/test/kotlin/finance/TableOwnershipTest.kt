package finance

import finance.harness.RepoFiles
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

    @Test fun everyBoundedTableExists() {
        assertEquals(emptyList<String>(), everyBoundedTableExists(SQL))
    }

    @Test fun onlyTheOwnerQueriesItsTables() {
        assertEquals(emptyList<String>(), onlyTheOwnerQueriesItsTables(RepoFiles.kotlinMain()))
    }

    @Test fun onlyTheOwnerChangesItsTables() {
        assertEquals(emptyList<String>(), onlyTheOwnerChangesItsTables(RepoFiles.migrations() + SEED))
    }

    @Test fun eachModuleCreatesOnlyItsOwnTables() {
        assertEquals(emptyList<String>(), eachModuleCreatesOnlyItsOwnTables(SQL + SEED))
    }

    @Test fun viewsReadOtherContextsOnlyThroughPublishedViews() {
        assertEquals(emptyList<String>(), viewsReadOtherContextsOnlyThroughPublishedViews(SQL))
    }

    companion object {
        /**
         * Visões publicadas: a linguagem que um contexto oferece ao banco dos outros, como a `api` faz no código.
         * Uma visão de outro contexto pode ler estas, e nunca as tabelas do dono.
         */
        private val published = setOf("account_display")

        /** As migrações, na ordem em que rodam; o callback da collation, fora dos módulos, não cria tabela. */
        private val SQL = RepoFiles.migrations().filter { it.name.startsWith("V") }
        private val SEED = RepoFiles.migrations("seed")
        private val tables by lazy { tablesAfter(SQL) }
        private val schema by lazy { tables.map { it.name }.toSet() }

        private val ignored = Regex(
            """(?:--(?=\s|$)|#).*|/\*(?!M?!)[\s\S]*?\*/|`[^`]*`|"(?:[^"\\]++|\\[\s\S])*"|'(?:[^'\\]++|\\[\s\S])*'""",
        )
        private val runsText = Regex("""\b(?:prepare|execute)\b""")
        private val word = Regex("""\w+""")
        private val creation = Regex("""create\s+(?:or\s+replace\s+)?(?:table|view)\s+(?:if\s+not\s+exists\s+)?(\w+)""")
        private val trigger =
            Regex("""create\s+(?:or\s+replace\s+)?(?:definer\s*=\s*\S+\s+)?trigger\s+(?:if\s+not\s+exists\s+)?(\w+)""")
        private val removal = Regex("""^\s*drop\s+(?:table|view)\s([\s\S]*)""")
        private val change = Regex("""^\s*(?:alter|rename)\s+table\s""")
        private val rename = Regex("""(\w+)\s+(?:rename\s+)?to\s+(\w+)""")
        private val insertion = Regex("""insert\s+into\s+\w+""")
        private val reference = Regex("""references\s+(\w+)""")
        private val view = Regex("""create\s+(?:or\s+replace\s+)?view\s+(\w+)\s+as([\s\S]*?);""")

        /**
         * O SQL em minúsculas, só com os comandos e os nomes: sem comentário, sem texto e sem crase. Fica o que o banco executa: o
         * comentário aberto com `!`, e o texto no arquivo que roda texto (`prepare`, `execute immediate`).
         */
        private fun sql(file: File): String {
            fun keeping(quotes: String) =
                ignored.replace(file.readText()) { if (it.value.first() in quotes) it.value.drop(1).dropLast(1) else " " }.lowercase()
            return keeping("`").let { if (runsText in it) keeping("`'\"") else it }
        }

        /** Uma tabela, visão ou gatilho e o contexto que o criou. */
        private data class Owned(val name: String, val context: String)

        /**
         * O dono vem de quem cria: em `db/platform`, o Acesso; nas outras pastas, o contexto que abre o nome da migração
         * (`V1__parties_create_party.sql`).
         */
        private fun contextOf(migration: File) =
            if (migration.parentFile.name == "platform") "access" else migration.name.substringAfter("__").substringBefore('_')

        /** As tabelas e visões que ficam depois de rodar [files], nesta ordem: a excluída sai, e a renomeada segue com o dono. */
        private fun tablesAfter(files: List<File>) = files.fold(emptySet(), ::tablesAfter)

        /** O comando escrito de um jeito que isto não lê aparece no `LedgerTest`, que compara o resultado com o banco. */
        private fun tablesAfter(tables: Set<Owned>, file: File): Set<Owned> = sql(file).split(';').fold(tables) { before, command ->
            val created = creation.findAll(command).map { Owned(it.groupValues[1], contextOf(file)) }
            val dropped = removal.find(command)?.let { found -> word.findAll(found.groupValues[1]).map { it.value }.toSet() }.orEmpty()
            val renames = if (change in command) rename.findAll(command) else emptySequence()
            val renamed = renames.associate { it.groupValues[1] to it.groupValues[2] }
            before.filter { it.name !in dropped }.map { it.copy(name = renamed[it.name] ?: it.name) }.toSet() + created
        }

        /** O dono é um contexto do código, e dois deles não criam a mesma tabela. */
        fun everyTableHasExactlyOneOwner(files: List<File>, contexts: Set<String> = contextsOfTheCode()): List<String> {
            val shared = tablesAfter(files).groupBy { it.name }.filterValues { it.size > 1 }.keys
            return shared.map { "$it tem mais de um dono" } +
                files.filter { contextOf(it) !in contexts }.map { "${it.name} não é de nenhum contexto" }
        }

        private fun contextsOfTheCode() = RepoFiles.kotlinMain().mapNotNull { RepoFiles.packageOf(it).split('.').getOrNull(1) }.toSet()

        fun onlyTheOwnerQueriesItsTables(files: List<File>): List<String> = files.map { it to RepoFiles.packageOf(it) }
            .filter { (_, pkg) -> ".adapters" in pkg }
            .flatMap { (file, pkg) ->
                val context = pkg.split('.')[1]
                val sql = Regex("\"\"\"[\\s\\S]*?\"\"\"|\"(?:[^\"\\\\]|\\\\.)*\"").findAll(file.readText()).joinToString(" ") { it.value }
                schema.filter { table ->
                    Regex("""(?i)\b(from|join|into|update|exists)\s+$table\b""").containsMatchIn(sql) &&
                        Owned(table, context) !in tables
                }
                    .map { "${file.name} cita $it" }
            }

        /**
         * Uma migração só cita, fora de comentário e de texto, as tabelas, visões e gatilhos do próprio contexto. Vale o nome, e não o
         * comando: alterar, excluir, indexar, copiar e ler exigem todos citar. Por isso uma coluna não leva o nome da tabela de outro.
         *
         * Passa o que outra regra confere: o destino da chave estrangeira ([eachModuleCreatesOnlyItsOwnTables]) e o corpo da visão
         * ([viewsReadOtherContextsOnlyThroughPublishedViews]). A demonstração preenche as tabelas de todos, e nela passa só o destino
         * do `insert into`.
         */
        fun onlyTheOwnerChangesItsTables(files: List<File>): List<String> {
            val triggers = files.flatMap { file -> trigger.findAll(sql(file)).map { Owned(it.groupValues[1], contextOf(file)) } }
            // O nome que já saiu conta: a migração que o citou continua no repositório.
            val owners = (files.runningFold(emptySet(), ::tablesAfter).flatten() + triggers).groupBy({ it.name }, { it.context })
            return files.flatMap { file ->
                val text = if (file.parentFile.parentFile.name == "seed") {
                    sql(file).replace(insertion, " ")
                } else {
                    sql(file).replace(view, "$1 ").replace(reference, " ")
                }
                word.findAll(text).map { it.value }.distinct().filter { owners[it]?.contains(contextOf(file)) == false }
                    .map { "${file.name} cita $it, que é de ${owners.getValue(it).first()}" }
            }
        }

        /**
         * Cada módulo cria só as tabelas do seu dono: o Acesso em `db/platform`, e o resto fora dela. A plataforma nunca
         * aponta FK para uma tabela de outro contexto. O módulo de cada arquivo é a pasta onde ele está.
         */
        fun eachModuleCreatesOnlyItsOwnTables(files: List<File>): List<String> {
            val violations = files.filter { it.extension == "sql" && it.parentFile.name != "platform" && contextOf(it) == "access" }
                .flatMap { file -> creation.findAll(sql(file)).map { "${file.name} cria ${it.groupValues[1]}" } }
            val platformReferences = files.filter { it.parentFile.name == "platform" }.flatMap { file ->
                reference.findAll(sql(file)).map { it.groupValues[1] }.filter { Owned(it, "access") !in tables }
                    .map { "${file.name} aponta FK para $it" }
            }
            return violations + platformReferences
        }

        /**
         * Vale a definição mais recente de cada visão: migrações posteriores a substituem com `create or replace`. Os arquivos
         * chegam na ordem em que rodam.
         */
        fun viewsReadOtherContextsOnlyThroughPublishedViews(migrations: List<File>): List<String> {
            val views = migrations.flatMap { file -> view.findAll(sql(file)).map { it.groupValues[1] to it.groupValues[2] } }.toMap()
            val ownerOf = tables.associate { it.name to it.context }
            return views.flatMap { (view, body) ->
                word.findAll(body).map { it.value }.filter { it in schema && ownerOf[it] != ownerOf[view] && it !in published }
                    .map { "$view lê $it" }.toSet()
            }
        }

        /** Cadastros pequenos, que uma leitura pode varrer inteiros. */
        val bounded = setOf(
            "access_profile", "access_profile_right", "account", "account_display", "business_group", "company", "person_rule",
            "tenant", "user_policy",
        )

        /**
         * As demais crescem com o uso, e a tabela nova já nasce aqui: o `EXPLAIN` de cada `select` da integração (QueryChecks)
         * reprova a leitura sem chave nelas.
         */
        val grows by lazy { schema - bounded }

        fun everyBoundedTableExists(files: List<File>, registers: Set<String> = bounded): List<String> =
            (registers - tablesAfter(files).map { it.name }.toSet()).map { "$it marcada e não existe" }
    }
}

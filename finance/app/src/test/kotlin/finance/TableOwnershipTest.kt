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
        assertEquals(emptyList<String>(), onlyTheOwnerChangesItsTables(SQL))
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
        /**
         * Visões publicadas: a linguagem que um contexto oferece ao banco dos outros, como a `api` faz no código.
         * Uma visão de outro contexto pode ler estas, e nunca as tabelas do dono.
         */
        private val published = setOf("account_display")

        /** As migrações; o callback da collation, fora dos módulos, não cria tabela. */
        private val SQL = RepoFiles.migrations().filter { it.name.startsWith("V") }
        private val schema by lazy { SQL.flatMap(::created).toSet() }
        private val owners by lazy { owners(SQL) }

        private val creation =
            Regex("""create\s+(?:or\s+replace\s+)?(?:table|view)\s+(?:if\s+not\s+exists\s+)?`?(\w+)`?""", RegexOption.IGNORE_CASE)

        private fun created(migration: File) = creation.findAll(migration.readText()).map { it.groupValues[1].lowercase() }.toSet()

        /**
         * O dono de cada tabela e visão vem de quem a cria: em `db/platform`, o Acesso; nas outras pastas, o contexto que abre o
         * nome da migração (`V1__parties_create_party.sql`).
         */
        private fun contextOf(migration: File) =
            if (migration.parentFile.name == "platform") "access" else migration.name.substringAfter("__").substringBefore('_')

        private fun owners(files: List<File>): Map<String, Set<String>> =
            files.groupBy(::contextOf).mapValues { (_, migrations) -> migrations.flatMap(::created).toSet() }

        /** O dono é um contexto do código, e dois deles não criam a mesma tabela. */
        fun everyTableHasExactlyOneOwner(files: List<File>, contexts: Set<String> = contextsOfTheCode()): List<String> {
            val shared = owners(files).values.flatten().groupingBy { it }.eachCount().filterValues { it > 1 }.keys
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
                        table !in owners[context].orEmpty()
                }
                    .map { "${file.name} cita $it" }
            }

        /** O que muda uma tabela: `alter`, `drop` e `rename table`, que aceitam lista, e o `on` do gatilho e do índice. */
        private val change = Regex(
            """(?:alter|drop|rename)\s+table\s+(?:if\s+exists\s+)?([^;(]+)|""" +
                """create\s+(?:or\s+replace\s+)?(?:trigger|(?:unique\s+)?index)\s[^;]*?\son\s+(\S+)""",
            RegexOption.IGNORE_CASE,
        )
        private val name = Regex("""\w+""")

        /** A tabela só muda numa migração do contexto que a criou. */
        fun onlyTheOwnerChangesItsTables(files: List<File>): List<String> {
            val ownerOf = files.flatMap { file -> created(file).map { it to contextOf(file) } }.toMap()
            return files.flatMap { file ->
                change.findAll(file.readText()).flatMap { (it.groupValues[1] + it.groupValues[2]).split(',') }
                    .mapNotNull { name.find(it)?.value?.lowercase() }
                    .filter { ownerOf.getOrDefault(it, contextOf(file)) != contextOf(file) }
                    .map { "${file.name} muda $it, que é de ${ownerOf[it]}" }
            }
        }

        /**
         * Cada módulo cria só as tabelas do seu dono: o Acesso em `db/platform`, e o resto fora dela. A plataforma nunca
         * aponta FK para uma tabela de outro contexto. O módulo de cada arquivo é a pasta onde ele está.
         */
        fun eachModuleCreatesOnlyItsOwnTables(files: List<File>): List<String> {
            val violations = files.filter { it.extension == "sql" && it.parentFile.name != "platform" && contextOf(it) == "access" }
                .flatMap { file -> created(file).map { "${file.name} cria $it" } }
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
            (registers - files.flatMap(::created).toSet()).map { "$it marcada e não existe" }
    }
}

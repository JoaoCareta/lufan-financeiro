package finance

import finance.harness.KotlinText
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
        private val tables by lazy { created(SQL) }
        private val schema by lazy { tables.map { it.name }.toSet() }

        private val ignored = Regex(
            """(?:--(?=\s|$)|#).*|/\*(?!M?!)[\s\S]*?\*/|`[^`]*`|"(?:[^"\\]++|\\[\s\S])*"|'(?:[^'\\]++|\\[\s\S])*'""",
        )
        private val word = Regex("""\w+""")

        /** O texto do código que traz um comando, ou um pedaço de um, que cita tabela. */
        private val query = Regex("""\b(?:from|join|into|update|exists)\b""", RegexOption.IGNORE_CASE)

        /** O começo de todo `create`, o mesmo para [creation] e [view]: o que só uma das duas lesse ficaria sem dono. */
        private const val CREATE = """\bcreate\s+(?:or\s+replace\s+)?(?:algorithm\s*=\s*\w+\s+)?(?:definer\s*=\s*\S+\s+)?""" +
            """(?:sql\s+security\s+\w+\s+)?"""
        private const val NEW = """\s+(?:if\s+not\s+exists\s+)?"""
        private val creation = Regex("""(?:$CREATE(?:table|view|trigger)$NEW|rename\s+(?:table\s+\w+\s+)?to\s+)(\w+)""")
        private val insertion = Regex("""insert\s+into\s+\w+""")
        private val reference = Regex("""references\s+(\w+)""")
        private val view = Regex("""${CREATE}view$NEW((\w+)[^;]*?)\sas\b([^;]*)""")

        /**
         * O SQL em minúsculas, só com os comandos e os nomes: sem comentário (menos o aberto com `!`, que o banco executa), sem texto e
         * sem crase. O limite: o nome dentro do texto que `prepare` ou `execute immediate` executa não aparece.
         */
        private fun sql(file: File) =
            ignored.replace(file.readText()) { if (it.value.startsWith('`')) it.value.trim('`') else " " }.lowercase()

        /** Uma tabela, visão ou gatilho e o contexto que o criou. */
        private data class Owned(val name: String, val context: String)

        /**
         * O dono vem de quem cria: em `db/platform`, o Acesso; nas outras pastas, o contexto que abre o nome da migração
         * (`V1__parties_create_party.sql`).
         */
        private fun contextOf(migration: File) =
            if (migration.parentFile.name == "platform") "access" else migration.name.substringAfter("__").substringBefore('_')

        /**
         * O nome é para sempre do contexto que o criou, ou que renomeou algo para ele: excluir não o libera. O comando escrito de um
         * jeito que isto não lê aparece no `LedgerTest`, que compara o resultado com o banco.
         */
        private fun created(files: List<File>) =
            files.flatMap { file -> creation.findAll(sql(file)).map { Owned(it.groupValues[1], contextOf(file)) } }.toSet()

        /** O dono é um contexto do código, e dois deles não criam a mesma tabela. */
        fun everyTableHasExactlyOneOwner(files: List<File>, contexts: Set<String> = contextsOfTheCode()): List<String> {
            val shared = created(files).groupBy { it.name }.filterValues { it.size > 1 }.keys
            return shared.map { "$it tem mais de um dono" } +
                files.filter { contextOf(it) !in contexts }.map { "${it.name} não é de nenhum contexto" }
        }

        private fun contextsOfTheCode() = RepoFiles.kotlinMain().mapNotNull { RepoFiles.packageOf(it).split('.').getOrNull(1) }.toSet()

        /**
         * Vale o nome em qualquer lugar do comando: depois de vírgula, entre crases ou com o banco na frente, a tabela é a mesma.
         * A coluna com o nome exato de uma tabela de outro contexto também conta: dê a ela outro nome (`party_id`, e não `party`).
         */
        fun onlyTheOwnerQueriesItsTables(files: List<File>): List<String> = files.map { it to RepoFiles.packageOf(it) }
            .filter { (_, pkg) -> ".adapters" in pkg }
            .flatMap { (file, pkg) ->
                val cited = KotlinText.codeLiterals(file.readText()).filter(query::containsMatchIn)
                    .flatMap { sql -> word.findAll(sql.lowercase()).map { it.value } }.toSet()
                tables.filter { it.name in cited && Owned(it.name, pkg.split('.')[1]) !in tables }
                    .map { "${file.name} cita ${it.name}, que é de ${it.context}: peça o dado pela `api` de ${it.context}" }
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
            val owners = created(files).groupBy({ it.name }, { it.context })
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
                .flatMap { file -> created(listOf(file)).map { "${file.name} cria ${it.name}" } }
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
            val views = migrations.flatMap { file -> view.findAll(sql(file)).map { it.groupValues[2] to it.groupValues[3] } }.toMap()
            val ownerOf = created(migrations).associate { it.name to it.context }
            return views.flatMap { (view, body) ->
                word.findAll(body).map { it.value }.filter { it in ownerOf && ownerOf[it] != ownerOf[view] && it !in published }
                    .map { "$view lê $it" }.toSet()
            }
        }

        /** Cadastros pequenos, que uma leitura pode varrer inteiros. */
        val bounded = setOf(
            "access_profile", "access_profile_right", "account", "account_display", "business_group", "chart_account", "chart_group",
            "company", "financial_account", "person_rule", "tenant", "user_policy",
        )

        /**
         * As demais crescem com o uso, e a tabela nova já nasce aqui: o `EXPLAIN` de cada `select` da integração (QueryChecks)
         * reprova a leitura sem chave nelas.
         */
        val grows by lazy { schema - bounded }
    }
}

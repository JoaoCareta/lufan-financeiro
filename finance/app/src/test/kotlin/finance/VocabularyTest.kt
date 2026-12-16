package finance

import com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage
import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import finance.harness.KotlinText
import finance.harness.RepoFiles
import finance.shared.kernel.Keyed
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.io.File

/** As palavras que os nomes do código, do banco e dos estilos não usam. */
@Tag("architecture")
class VocabularyTest {
    @Test fun neutralVocabulary() {
        val files = RepoFiles.kotlinMain() + RepoFiles.migrations() + RepoFiles.frontSources(setOf("css"))
        assertEquals(emptyList<String>(), neutralVocabulary(files))
    }

    @Test fun overdueIsDerived() {
        val classes = ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages("finance")
        assertEquals(emptyList<String>(), overdueIsDerived(classes, RepoFiles.migrations()))
    }

    companion object {
        /** A lista é uma só: o ESLint a usa para os nomes do TypeScript (`frontend/eslint.config.js`). */
        private val factory by lazy {
            Regex("""\w+""").findAll(RepoFiles.root.resolve("frontend/factory-words.json").readText()).map { it.value }.toSet()
        }

        /** Uma palavra de um nome: `plantId`, `PLANT_ID` e `plant_id` têm `plant` e `id`, e `stockholder` é uma palavra só. */
        private val word = Regex("""\p{Lu}+(?!\p{Ll})|\p{Lu}?\p{Ll}+""")

        private fun words(text: String) = word.findAll(text).map { it.value.lowercase() }.toList()

        /**
         * O Financeiro serve a qualquer empresa: nenhum pacote, tipo, função, variável, tabela, coluna, classe ou variável de estilo
         * leva o nome da fábrica ou do sistema de origem. Vale a palavra inteira, no singular ou no plural, e não o que está num texto
         * ou num comentário.
         */
        fun neutralVocabulary(files: List<File>): List<String> = files.flatMap { file ->
            names(file).lines().flatMap { line ->
                words(line).filter { it in factory || it.removeSuffix("s") in factory }.map { "${file.name}: $it em ${line.trim()}" }
            }
        }

        private fun names(file: File): String = when (file.extension) {
            "kt" -> KotlinText.code(file.readText())
            "sql" -> sqlNoise.replace(file.readText(), "")
            else -> cssName.findAll(cssNoise.replace(file.readText(), "")).joinToString("\n") { it.value }
        }

        /** Os comentários e os endereços de arquivo do CSS, onde `.svg` não é classe. */
        private val cssNoise = Regex("""/\*[\s\S]*?\*/|url\([^)]*\)""")
        private val cssName = Regex("""(?:\.|--)[a-zA-Z][\w-]*""")

        /** Os comentários e os textos do SQL. */
        private val sqlNoise = Regex("""--[^\n]*|/\*[\s\S]*?\*/|'[^']*'""")
        private val sqlKey = Regex("""'\S*'""")

        /**
         * O vencido é conta, e não dado: depende do dia de hoje na empresa, e gravado ficaria errado no dia seguinte, ou obrigaria uma
         * consulta a corrigi-lo. Pode ser o booleano de uma resposta ou um filtro, calculado na leitura. Não é coluna, valor nem visão
         * das migrações, nem estado num enum do domínio ou da `api`, no nome ou na chave. A multa e os juros por atraso são valores de
         * verdade: `late_fee` e `late_payment_interest` passam.
         */
        fun overdueIsDerived(classes: JavaClasses, migrations: List<File>): List<String> {
            val stored = migrations.flatMap { file ->
                val names = sqlNoise.replace(file.readText()) { it.value.takeIf(sqlKey::matches).orEmpty() }
                identifier.findAll(names).map { it.value }.filter(::isOverdue).map { "${file.name}: $it" }
            }
            return stored + classes.filter { it.isEnum && language.test(it) }.flatMap { type ->
                type.reflect().enumConstants.filter { entry -> isOverdue("$entry") || entry is Keyed && isOverdue(entry.key) }
                    .map { "${type.simpleName}.$it" }
            }
        }

        private fun isOverdue(name: String) = overdue.containsMatchIn(words(name).joinToString("_"))

        private val overdue = Regex(
            """(?:^|_)(?:overdue|past_due|late(?!(?:_payment)?_(?:fees?|interest)(?:_|$))|arrears|delinquent|atraso|(?:vencid|atrasad)[oa]s?)(?:_|$)""",
        )
        private val identifier = Regex("""\w+""")
        private val language = resideInAnyPackage("finance.*.domain..", "finance.*.api..")
    }
}

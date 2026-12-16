package finance

import com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage
import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import finance.harness.KotlinText
import finance.harness.RepoFiles
import finance.harness.SqlText
import finance.shared.kernel.Keyed
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.io.File

/** As palavras que os nomes do código, do banco e do front não usam. */
@Tag("architecture")
class VocabularyTest {
    @Test fun neutralVocabulary() {
        val front = RepoFiles.frontSources() + RepoFiles.frontStyles()
        assertEquals(emptyList<String>(), neutralVocabulary(RepoFiles.kotlinMain() + RepoFiles.migrations() + front))
    }

    @Test fun overdueIsDerived() {
        val classes = ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages("finance")
        assertEquals(emptyList<String>(), overdueIsDerived(classes, RepoFiles.migrations()))
    }

    companion object {
        private val FACTORY = setOf("erp", "kanban", "machine", "plant", "production", "sector", "stock", "workbook")

        /** Uma palavra de um nome: `plantId`, `PLANT_ID` e `plant_id` têm `plant` e `id`, e `stockholder` é uma palavra só. */
        private val word = Regex("""\p{Lu}+(?!\p{Ll})|\p{Lu}?\p{Ll}+""")

        private fun words(text: String) = word.findAll(text).map { it.value.lowercase() }.toList()

        /**
         * O Financeiro serve a qualquer empresa: nenhum pacote, tipo, função, variável, tabela ou coluna leva o nome da fábrica ou do
         * sistema de origem, nem a classe ou a propriedade de uma folha de estilo. Vale a palavra inteira, no singular ou no plural. O
         * que está num texto, entre aspas ou entre as marcas da tela, ou num comentário não conta, menos o caminho de um `import` do
         * front.
         */
        fun neutralVocabulary(files: List<File>): List<String> = files.flatMap { file ->
            names(file).lines().flatMap { line ->
                words(line).filter { it in FACTORY || it.removeSuffix("s") in FACTORY }.map { "${file.name}: $it em ${line.trim()}" }
            }
        }

        private fun names(file: File): String = when (file.extension) {
            "kt" -> KotlinText.code(file.readText())
            "sql" -> SqlText.names(file.readText())
            "tsx" -> screenText.replace(frontText.replace(file.readText(), ""), "")
            else -> frontText.replace(file.readText(), "")
        }

        /** Os comentários e os textos entre aspas do front, menos o caminho de um `import`. */
        private val frontText =
            Regex("""/\*[\s\S]*?\*/|//[^\n]*|`[^`]*`|(?<!\bfrom |\bimport |\bimport\()(?:"[^"\n]*"|'[^'\n]*')""")

        /**
         * O texto entre as marcas da tela, sem o que está entre chaves. Antes de uma marca de fechamento, é sempre texto. Antes de uma
         * de abertura ou de uma chave, também pode ser código (`a > b && c < d`): ali a pontuação de código o mantém, e depois de um
         * `}` a linha nova também, porque costuma ser outra declaração.
         */
        private val screenText = Regex(
            """(?<=[>}])[^<>{}]*(?=</)|(?<=>)[^<>{}=;:?&|()\[\]]*(?=[<{])|(?<=\})[^<>{}=;:?&|()\[\]\n]*(?=[<{])""",
        )

        /**
         * O vencido é conta, e não dado: depende do dia de hoje na empresa, e gravado ficaria errado no dia seguinte, ou obrigaria uma
         * consulta a corrigi-lo. Pode ser o booleano de uma resposta ou um filtro, calculado na leitura. Não é coluna, valor nem visão
         * das migrações, nem estado num enum do domínio ou da `api`, no nome ou na chave. A multa e os juros por atraso são valores de
         * verdade: `late_fee` e `late_interest` passam.
         */
        fun overdueIsDerived(classes: JavaClasses, migrations: List<File>): List<String> {
            val stored = migrations.flatMap { file ->
                identifier.findAll(SqlText.code(file.readText())).map { it.value }.filter(::isOverdue).map { "${file.name}: $it" }
            }
            return stored + classes.filter { it.isEnum && language.test(it) }.flatMap { type ->
                type.reflect().enumConstants.filter { entry -> isOverdue("$entry") || entry is Keyed && isOverdue(entry.key) }
                    .map { "${type.simpleName}.$it" }
            }
        }

        private fun isOverdue(name: String) = overdue.containsMatchIn(words(name).joinToString("_"))

        private val overdue = Regex(
            """(?:^|_)(?:overdue|past_due|late(?!_(?:fee|interest))|arrears|delinquent|atraso|(?:vencid|atrasad)[oa]s?)(?:_|$)""",
        )
        private val identifier = Regex("""\w+""")
        private val language = resideInAnyPackage("finance.*.domain..", "finance.*.api..")
    }
}

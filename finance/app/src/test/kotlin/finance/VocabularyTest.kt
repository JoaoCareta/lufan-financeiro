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
    @Test fun neutralVocabulary() =
        assertEquals(emptyList<String>(), neutralVocabulary(RepoFiles.kotlinMain() + RepoFiles.migrations() + RepoFiles.frontSources()))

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
         * sistema de origem. Vale a palavra inteira, no singular ou no plural. O que está num texto ou num comentário não conta, menos
         * o caminho de um `import` do front.
         */
        fun neutralVocabulary(files: List<File>): List<String> = files.flatMap { file ->
            names(file).lines().flatMap { line ->
                words(line).filter { it in FACTORY || it.removeSuffix("s") in FACTORY }.map { "${file.name}: $it em ${line.trim()}" }
            }
        }

        private fun names(file: File): String = when (file.extension) {
            "kt" -> KotlinText.code(file.readText())
            "sql" -> SqlText.names(file.readText())
            else -> frontText.replace(file.readText(), "")
        }

        /** Os comentários e os textos do TypeScript, menos o caminho de um `import`. */
        private val frontText =
            Regex("""/\*[\s\S]*?\*/|//[^\n]*|`[^`]*`|(?<!\bfrom |\bimport |\bimport\()(?:"[^"\n]*"|'[^'\n]*')""")

        /**
         * O vencido é conta, e não dado: depende do dia de hoje na empresa, e gravado ficaria errado no dia seguinte, ou obrigaria uma
         * consulta a corrigi-lo. Pode ser o booleano de uma resposta ou um filtro, calculado na leitura. Não é coluna, valor nem visão
         * das migrações, nem estado num enum do domínio ou da `api`, no nome ou na chave. `late` só conta no fim do nome: `is_late` é
         * o estado, e `late_fee`, a multa.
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

        private fun isOverdue(name: String) = words(name).let { words -> words.any(overdue::matches) || words.lastOrNull() == "late" }

        private val overdue = Regex("""overdue|(?:vencid|atrasad)[oa]s?""")
        private val identifier = Regex("""\w+""")
        private val language = resideInAnyPackage("finance.*.domain..", "finance.*.api..")
    }
}

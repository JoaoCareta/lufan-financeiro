package finance

import finance.access.api.AuditedOperation
import finance.access.domain.AuditAction
import finance.access.domain.PermissionCatalog
import finance.harness.RepoFiles
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper
import java.io.File

/**
 * Toda chave de permissão escrita no back ou no front existe no catálogo. A chave é texto (vem do banco e da tela);
 * um erro de digitação compilaria e negaria o acesso calado, porque chave desconhecida vale como negada.
 */
@Tag("architecture")
class PermissionKeysTest {
    @Test fun everyPermissionLiteralIsInTheCatalog() {
        val files = RepoFiles.kotlinMain() + RepoFiles.frontSources()
        val found = literals(files).map { (_, key) -> key }.toSet()
        assertEquals(emptySet<String>(), PermissionCatalog.keys - found, "a busca não achou estas chaves")
        assertEquals(emptyList<String>(), everyPermissionLiteralIsInTheCatalog(files))
    }

    @Test fun aTypoIsCaught() {
        assertTrue(known("parties.write") && known("parties.data.contacts") && known("admin.grant") && known("parties.deactivate"))
        assertTrue(!known("parties.wirte") && !known("parties.data.contatcs") && !known("admin.gratn"))
    }

    companion object {
        private val MODULES = PermissionCatalog.modules.map { it.id }

        /** Um texto entre aspas que começa pelo nome de um módulo ou de um cadastro da administração. */
        private val LITERAL =
            Regex("[\"']((?:" + (MODULES + listOf("access", "people", "profiles")).joinToString("|") + ")\\.[a-zA-Z.]*)[\"']")

        private fun literals(files: List<File>) = files.filter { ".test." !in it.name }
            .flatMap { file -> LITERAL.findAll(file.readText()).map { file.name to it.groupValues[1] } }

        fun everyPermissionLiteralIsInTheCatalog(files: List<File>): List<String> =
            literals(files).filterNot { (_, key) -> known(key) }.map { (file, key) -> "$file: $key" }

        /** O front tipa as chaves pelo `docs/openapi.json`; o enum de lá é exatamente o que o back pode mandar. */
        fun theFrontTypesListEveryKeyTheBackSends(openapi: File): List<String> {
            val front = JsonMapper().readTree(openapi).at("/components/schemas/PermissionKey/enum").values()
                .map { it.stringValue() }.toSet()
            return (PermissionCatalog.keys - front).map { "falta $it no front" } +
                (front - PermissionCatalog.keys).map { "o back não manda $it" }
        }

        /** As ações do histórico têm a mesma forma de uma permissão. */
        private fun known(key: String) = key in PermissionCatalog.keys || AuditAction.entries.any { it.key == key } ||
            AuditedOperation.entries.any { it.key == key }
    }
}

package finance

import finance.access.api.AuditedOperation
import finance.access.domain.AuditAction
import finance.access.domain.PermissionCatalog
import finance.harness.RepoFiles
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper
import java.io.File

/**
 * Toda chave de permissão escrita no back ou no front existe no catálogo, e toda ação do histórico existe na lista dela. A
 * chave é texto (vem do banco e da tela); um erro de digitação compilaria e negaria o acesso calado, porque chave
 * desconhecida vale como negada.
 */
@Tag("architecture")
class PermissionKeysTest {
    @Test fun everyPermissionLiteralIsInTheCatalog() {
        val files = RepoFiles.kotlinMain() + RepoFiles.frontSources()
        val found = literals(files).map { (_, key) -> key }.toSet()
        assertEquals(emptySet<String>(), KEYS - found, "a busca não achou estas chaves")
        assertEquals(emptyList<String>(), everyPermissionLiteralIsInTheCatalog(files))
    }

    @Test fun theFrontTypesListEveryKeyTheBackSends() =
        assertEquals(emptyList<String>(), theFrontTypesListEveryKeyTheBackSends(RepoFiles.doc("openapi.json")))

    companion object {
        /** As ações do histórico têm a mesma forma de uma permissão. */
        private val KEYS = PermissionCatalog.keys + (AuditAction.entries + AuditedOperation.entries).map { it.key }

        /** Um texto entre aspas que começa como uma das [KEYS]. */
        private val LITERAL =
            Regex("[\"']((?:" + KEYS.map { it.substringBefore('.') }.toSet().joinToString("|") + ")\\.[a-zA-Z.]*)[\"']")

        private fun literals(files: List<File>) = files.filter { ".test." !in it.name }
            .flatMap { file -> LITERAL.findAll(file.readText()).map { file.name to it.groupValues[1] } }

        fun everyPermissionLiteralIsInTheCatalog(files: List<File>): List<String> =
            literals(files).filterNot { (_, key) -> key in KEYS }.map { (file, key) -> "$file: $key" }

        /** O front tipa as chaves pelo `docs/openapi.json`; o enum de lá é exatamente o que o back pode mandar. */
        fun theFrontTypesListEveryKeyTheBackSends(openapi: File): List<String> {
            val front = JsonMapper().readTree(openapi).at("/components/schemas/PermissionKey/enum").values()
                .map { it.stringValue() }.toSet()
            return (PermissionCatalog.keys - front).map { "falta $it no front" } +
                (front - PermissionCatalog.keys).map { "o back não manda $it" }
        }
    }
}

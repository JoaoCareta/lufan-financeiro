package finance

import finance.parties.api.PartyRole
import finance.parties.domain.PartyFilter
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** O que a busca da lista de parceiros procura, e para quem. */
@Tag("unit")
class PartyFilterTest {
    private fun filter(search: String? = null, role: String? = null, active: Boolean? = null, seesDocuments: Boolean = true) =
        PartyFilter.of(search, role, active, seesDocuments)

    /** O documento é procurado como está gravado: sem pontuação e em maiúsculas. */
    @Test fun aSearchLooksAtTheNameAndAtTheDocument() {
        val filter = filter(" 12.abc.345/01 ")
        assertEquals("12.abc.345/01" to "12ABC34501", filter.name to filter.document)
        assertEquals("529", filter("529").document)
    }

    /** Achar um parceiro pelo documento revelaria o documento a quem não pode vê-lo. */
    @Test fun whoDoesNotSeeDocumentsNeverSearchesThem() {
        val filter = filter("529.982", seesDocuments = false)
        assertEquals("529.982", filter.name)
        assertNull(filter.document)
    }

    /** Sem um algarismo, ou com o que um documento nunca tem, a busca é só pelo nome. */
    @Test fun aSearchThatCannotBeADocumentIsOnlyByName() {
        for (text in listOf("Ana", "Café 24h", "10%", "./-")) assertNull(filter(text).document, text)
        for (blank in listOf(null, "", " ")) assertEquals(null to null, filter(blank).name to filter(blank).document)
    }

    @Test fun aSearchHasALimit() {
        assertEquals("Busque com até 100 caracteres", assertThrows<DomainError.Invalid> { filter("a".repeat(101)) }.message)
    }

    @Test fun theRoleComesAsItsKey() {
        assertEquals(PartyRole.SUPPLIER, filter(role = "supplier").role)
        assertNull(filter().role)
        for (unknown in listOf("", "SUPPLIER", "fornecedor")) {
            assertEquals("Papel desconhecido", assertThrows<DomainError.Invalid> { filter(role = unknown) }.message, unknown)
        }
    }

    @Test fun theSituationIsOptional() = assertEquals(
        listOf(null, true, false),
        listOf(null, true, false).map {
            filter(active = it).active
        },
    )
}

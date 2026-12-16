package finance

import finance.parties.api.PartyId
import finance.parties.api.PartyRole
import finance.parties.domain.Contacts
import finance.parties.domain.Party
import finance.parties.domain.PartyDetails
import finance.parties.domain.PartyEdit
import finance.parties.domain.PartyName
import finance.parties.domain.PartyRoles
import finance.parties.domain.TaxDocument
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID

/** O parceiro: o que o cadastro aceita e como ele muda. */
@Tag("unit")
class PartyTest {
    private val id = PartyId(UUID(0, 1))
    private val details = details("Papelaria Central")
    private val registered = Party.register(id, details)

    private fun details(name: String, document: String? = "11222333000181", vararg roles: PartyRole = arrayOf(PartyRole.SUPPLIER)) =
        PartyDetails(PartyName.of(name), PartyRoles.of(roles.asList()), TaxDocument.optional(document), Contacts.of(null, null, null))

    private fun refusal(block: () -> Unit) = assertThrows<DomainError.Invalid>(block).message

    private fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

    @Test fun theNameHasUpTo160Characters() {
        assertEquals("Ana Souza", PartyName.of(" Ana Souza\u200B ").text)
        assertEquals(160, PartyName.of("a".repeat(160)).text.length)
        for (bad in listOf("", "  ", "a".repeat(161))) {
            assertEquals("Informe um nome de até 160 caracteres", refusal { PartyName.of(bad) }, bad)
        }
    }

    @Test fun aPartyHasAtLeastOneRoleAndRepeatingOneIsTheSame() {
        assertEquals("Escolha ao menos um papel", refusal { PartyRoles.of(emptyList()) })
        val roles = PartyRoles.of(listOf(PartyRole.EMPLOYEE, PartyRole.CUSTOMER, PartyRole.EMPLOYEE))
        assertEquals(listOf(PartyRole.CUSTOMER, PartyRole.EMPLOYEE), roles.all.toList())
        assertEquals(PartyRoles.of(PartyRole.entries), PartyRoles.of(PartyRole.entries.reversed()))
    }

    @Test fun contactsAreOptionalAndLimited() {
        val contacts = Contacts.of(" ana@empresa.example ", " (11) 5555-0100 ", " Rua das Flores, 10 ")
        assertEquals(
            listOf("ana@empresa.example", "(11) 5555-0100", "Rua das Flores, 10"),
            listOf(contacts.email, contacts.phone, contacts.address),
        )
        assertEquals(Contacts.of(null, null, null), Contacts.of("", " ", "\u200B"))
        assertEquals("E-mail inválido", refusal { Contacts.of("ana", null, null) })
        assertEquals(40, Contacts.of(null, "1".repeat(40), null).phone?.length)
        assertEquals("Informe um telefone de até 40 caracteres", refusal { Contacts.of(null, "1".repeat(41), null) })
        assertEquals(255, Contacts.of(null, null, "a".repeat(255)).address?.length)
        assertEquals("Informe um endereço de até 255 caracteres", refusal { Contacts.of(null, null, "a".repeat(256)) })
    }

    @Test fun aRegisteredPartyIsActiveInItsFirstRevision() {
        assertEquals(listOf(id, details, true, 1), state(registered))
        assertEquals(state(registered), state(Party.stored(id, details, active = true, revision = 1)))
    }

    /** Uma edição leva o cadastro inteiro, com a situação, e conta uma revisão. */
    @Test fun anEditReplacesTheDetailsAndTheSituation() {
        val other = details("Papelaria do Centro", null, PartyRole.CUSTOMER, PartyRole.SUPPLIER)
        val inactive = registered.change(PartyEdit(other, active = false, revision = 1))
        assertEquals(listOf(id, other, false, 2), state(inactive))
        val again = inactive.change(PartyEdit(details, active = true, revision = 2))
        assertEquals(listOf(id, details, true, 3), state(again))
    }

    @Test fun anEditOfAnotherRevisionIsRefused() {
        val stored = Party.stored(id, details, active = true, revision = 3)
        for (read in listOf(2, 4)) {
            assertEquals(
                "Este cadastro mudou; recarregue antes de salvar",
                conflict { stored.change(PartyEdit(details, active = true, revision = read)) },
            )
        }
    }

    /** Só a passagem de ativo para inativo é inativação; editar quem já está inativo não é outra. */
    @Test fun onlyAnActivePartyIsDeactivated() {
        val inactive = registered.change(PartyEdit(details, active = false, revision = 1))
        assertTrue(registered.deactivatedBy(inactive))
        assertFalse(registered.deactivatedBy(registered.change(PartyEdit(details, active = true, revision = 1))))
        assertFalse(inactive.deactivatedBy(inactive.change(PartyEdit(details, active = false, revision = 2))))
        assertFalse(inactive.deactivatedBy(inactive.change(PartyEdit(details, active = true, revision = 2))))
    }

    /** O pedido repetido é o mesmo enquanto o cadastro é o que ele criou: depois de uma edição, repetir a desfaria em silêncio. */
    @Test fun aRepeatedRegistrationIsTheOneThatWasNeverEdited() {
        assertTrue(registered.replays(details("Papelaria Central")))
        assertFalse(registered.replays(details("Papelaria")))
        assertFalse(registered.change(PartyEdit(details, active = true, revision = 1)).replays(details))
    }

    /** O cadastro e a situação: a inativação repetida não se confunde com a edição dos mesmos dados. */
    @Test fun aRepeatedEditAsksForWhatThePartyAlreadyIs() {
        val inactive = registered.change(PartyEdit(details, active = false, revision = 1))
        assertTrue(inactive.replays(PartyEdit(details("Papelaria Central"), active = false, revision = 1)))
        assertFalse(inactive.replays(PartyEdit(details, active = true, revision = 1)))
        assertFalse(inactive.replays(PartyEdit(details("Papelaria"), active = false, revision = 1)))
    }

    @Test fun aDocumentBelongsToOnePartyOfTheCompany() {
        registered.requireOwnDocument(holder = null)
        registered.requireOwnDocument(holder = id)
        assertEquals(
            "Já existe um parceiro com este documento",
            conflict { registered.requireOwnDocument(holder = PartyId(UUID(0, 2))) },
        )
    }

    private fun state(party: Party) = listOf(party.id, party.details, party.active, party.revision)
}

package finance

import finance.access.api.CompanyModule
import finance.access.api.Permission
import finance.access.domain.Authority
import finance.access.domain.Decision
import finance.access.domain.EffectiveModule
import finance.access.domain.PersonRule
import finance.shared.kernel.DomainError
import finance.shared.kernel.GroupId
import finance.shared.kernel.Shown
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.UUID

/** O que uma conta alcança numa empresa: o papel de administrador, o perfil e a regra pessoal. */
@Tag("unit")
class AuthorityTest {
    private val nobody = Authority(UUID(0, 1), GroupId("grupo"), administrator = false, personal = emptyList(), profile = emptySet())
    private val administrator = nobody.copy(administrator = true)

    private fun profile(vararg rights: Permission) = nobody.copy(profile = rights.map { it.key }.toSet())

    private fun allow(permission: Permission) = PersonRule(permission.key, Decision.ALLOW)

    private fun deny(permission: Permission) = PersonRule(permission.key, Decision.DENY)

    @Test fun theAdministratorReachesEverything() {
        for (person in listOf(administrator, administrator.copy(personal = Permission.entries.map(::deny)))) {
            assertEquals(Permission.entries, person.advertised())
            for (action in Permission.entries) assertTrue(person.scope(action).granted, action.key)
            assertTrue(person.scope(Permission.PARTIES_OPEN).allowsField(Permission.PARTIES_CONTACTS))
        }
        assertEquals(GroupId("grupo"), administrator.scope(Permission.ADMIN_OPEN).group)
    }

    @Test fun nobodyElseReachesTheAdministrationNotEvenByAPersonalRule() {
        val claimed = profile(Permission.ADMIN_OPEN).copy(personal = listOf(allow(Permission.ADMIN_OPEN)))
        assertFalse(claimed.scope(Permission.ADMIN_OPEN).granted)
        assertEquals(emptyList<Permission>(), claimed.advertised())
    }

    @Test fun thePersonalRuleBeatsTheProfileToAllowAndToDeny() {
        val reader = profile(Permission.PARTIES_OPEN)
        assertEquals(listOf(Permission.PARTIES_OPEN), reader.advertised())
        assertEquals(emptyList<Permission>(), reader.copy(personal = listOf(deny(Permission.PARTIES_OPEN))).advertised())
        assertEquals(listOf(Permission.PARTIES_OPEN), nobody.copy(personal = listOf(allow(Permission.PARTIES_OPEN))).advertised())
        assertEquals(
            listOf(Permission.PARTIES_OPEN, Permission.PARTIES_CONTACTS),
            reader.copy(personal = listOf(allow(Permission.PARTIES_CONTACTS))).advertised(),
        )
    }

    /** Quem grava vê o cadastro completo: sem a consulta ou sem os contatos, a ação não vale. */
    @Test fun writingNeedsTheConsultationAndTheContacts() {
        val writer = profile(Permission.PARTIES_OPEN, Permission.PARTIES_WRITE, Permission.PARTIES_CONTACTS)
        assertTrue(writer.scope(Permission.PARTIES_WRITE).granted)
        assertFalse(profile(Permission.PARTIES_WRITE).scope(Permission.PARTIES_WRITE).granted)
        assertFalse(profile(Permission.PARTIES_WRITE, Permission.PARTIES_CONTACTS).scope(Permission.PARTIES_WRITE).granted)
        val withoutContacts = writer.copy(personal = listOf(deny(Permission.PARTIES_CONTACTS)))
        assertFalse(withoutContacts.scope(Permission.PARTIES_WRITE).granted)
        assertEquals(listOf(Permission.PARTIES_OPEN), withoutContacts.advertised())
    }

    @Test fun theContactsFieldDoesNotShowWithoutTheConsultation() {
        val blind = profile(Permission.PARTIES_CONTACTS)
        assertEquals(emptyList<Permission>(), blind.advertised())
        assertFalse(blind.scope(Permission.PARTIES_OPEN).allowsField(Permission.PARTIES_CONTACTS))
        assertFalse(profile(Permission.PARTIES_OPEN).scope(Permission.PARTIES_OPEN).allowsField(Permission.PARTIES_CONTACTS))
        val reader = profile(Permission.PARTIES_OPEN, Permission.PARTIES_CONTACTS)
        assertTrue(reader.scope(Permission.PARTIES_OPEN).allowsField(Permission.PARTIES_CONTACTS))
        // O campo vale pela ação: quem vê os contatos na consulta não os tem numa gravação que lhe falta.
        assertFalse(reader.scope(Permission.PARTIES_WRITE).allowsField(Permission.PARTIES_CONTACTS))
    }

    /** O escopo só responde pelos campos protegidos do módulo da ação. */
    @Test fun aScopeAnswersOnlyForTheFieldsOfItsOwnModule() {
        assertFalse(administrator.scope(Permission.ADMIN_OPEN).allowsField(Permission.PARTIES_CONTACTS))
        assertFalse(administrator.scope(Permission.PARTIES_OPEN).allowsField(Permission.PARTIES_WRITE))
    }

    @Test fun anUnknownKeyGrantsNothing() {
        val typo = nobody.copy(personal = listOf(PersonRule("parties.opne", Decision.ALLOW)), profile = setOf("parties", "partes.open", ""))
        assertEquals(emptyList<Permission>(), typo.advertised())
        for (action in Permission.entries) assertFalse(typo.scope(action).granted, action.key)
    }

    /** A rota que pede várias ações nega pela primeira que falta, na ordem em que as declara. */
    @Test fun theFirstMissingActionIsTheDenial() {
        val reader = profile(Permission.PARTIES_OPEN)
        assertNull(reader.denied(listOf(Permission.PARTIES_OPEN)))
        assertEquals(
            Permission.PARTIES_WRITE,
            reader.denied(listOf(Permission.PARTIES_OPEN, Permission.PARTIES_WRITE, Permission.ADMIN_OPEN)),
        )
        assertEquals("Rota sem ação", assertThrows<IllegalStateException> { administrator.denied(emptyList()) }.message)
    }

    /** A rota que devolve registros completos diz a primeira permissão que falta; sem módulo declarado, falha fechada. */
    @Test fun aWholeRecordRouteNeedsTheModuleWithEveryField() {
        val reader = profile(Permission.PARTIES_OPEN)
        assertEquals(Permission.PARTIES_OPEN, nobody.wholeRecordsDenial(CompanyModule.PARTIES))
        assertEquals(Permission.PARTIES_CONTACTS, reader.wholeRecordsDenial(CompanyModule.PARTIES))
        assertNull(profile(Permission.PARTIES_OPEN, Permission.PARTIES_CONTACTS).wholeRecordsDenial(CompanyModule.PARTIES))
        assertEquals(Permission.ADMIN_OPEN, reader.wholeRecordsDenial(CompanyModule.ADMINISTRATION))
        for (module in CompanyModule.entries) assertNull(administrator.wholeRecordsDenial(module), module.key)
        assertThrows<DomainError.Forbidden> { administrator.wholeRecordsDenial(null) }
    }

    /** O cadastro só promete a ação que vale: "Cadastrar e alterar" sem os contatos não aparece. */
    @Test fun theSummaryNamesEachModuleWithTheActionsThatHold() {
        val contactless = profile(Permission.PARTIES_OPEN, Permission.PARTIES_WRITE)
        assertEquals(
            listOf(
                EffectiveModule("parties", Shown.Granted(listOf("Consultar"))),
                EffectiveModule("chart", Shown.Granted(emptyList())),
                EffectiveModule("treasury", Shown.Granted(emptyList())),
                EffectiveModule("payables", Shown.Granted(emptyList())),
                EffectiveModule("receivables", Shown.Granted(emptyList())),
                EffectiveModule("reports", Shown.Granted(emptyList())),
                EffectiveModule("admin", Shown.Granted(emptyList())),
            ),
            contactless.summary(),
        )
        assertEquals(
            List(2) { listOf("Consultar", "Cadastrar e alterar") } +
                listOf(listOf("Consultar", "Cadastrar e alterar contas", "Transferir e estornar")) +
                List(2) { listOf("Consultar", "Lançar, alterar e cancelar", "Liquidar e estornar") } +
                listOf(listOf("Consultar os relatórios e os totais de contas a pagar e a receber"), listOf("Administrar pessoas")),
            administrator.summary().map { it.access.actions },
        )
        assertEquals(listOf(true) + List(6) { false }, contactless.summary().map { it.granted })
    }
}

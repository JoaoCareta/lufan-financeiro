package finance

import finance.access.api.CompanyModule
import finance.access.api.Permission
import finance.access.application.AuthorizationService
import finance.access.application.WorkContextQuery
import finance.shared.kernel.CompanyId
import finance.shared.kernel.DomainError
import finance.shared.kernel.GroupId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** O que as tabelas de acesso decidem, lido de novo a cada chamada: o token não carrega direito nenhum. */
@SpringBootTest
@Transactional
class AccessDecisionsTest @Autowired constructor(
    private val access: AuthorizationService,
    private val contexts: WorkContextQuery,
    private val db: JdbcTemplate,
) {
    private val company = CompanyId("decisoes-${UUID.randomUUID()}")
    private val group = GroupId(Demo.GROUP)

    /** Dentro da transação do teste: criada no construtor, a empresa ficaria gravada. */
    @BeforeEach fun company() = db.createCompany(company.value)

    private fun person(vararg rights: Permission, administrator: Boolean = false) =
        db.createAccount(name = "Ana").also { db.join(company.value, it, *rights, administrator = administrator) }

    private fun denied(call: () -> Unit) {
        assertThrows<DomainError.Forbidden> { call() }
    }

    @Test fun wholeRecordsNeedEveryProtectedFieldOfTheirOwnModule() {
        val id = person(Permission.PARTIES_OPEN)
        val actor = Demo.actor(id)
        val granted = access.require(actor, Permission.PARTIES_OPEN, company)
        assertEquals(listOf(group, "Ana"), listOf(granted.group, granted.actorName))
        assertFalse(access.scope(actor, Permission.PARTIES_OPEN, company).allowsField(Permission.PARTIES_CONTACTS))
        denied { access.requireWholeRecords(actor, company, CompanyModule.PARTIES) }
        db.allow(company.value, id, Permission.PARTIES_CONTACTS)
        assertTrue(access.scope(actor, Permission.PARTIES_OPEN, company).allowsField(Permission.PARTIES_CONTACTS))
        access.requireWholeRecords(actor, company, CompanyModule.PARTIES)
        denied { access.requireWholeRecords(actor, company, CompanyModule.ADMINISTRATION) }
        denied { access.requireWholeRecords(actor, company, null) }
    }

    @Test fun theAdministratorReachesEverythingOnlyInTheirOwnCompany() {
        val actor = Demo.actor(person(administrator = true))
        assertEquals(group, access.requireAdmin(actor, company))
        CompanyModule.entries.forEach { access.requireWholeRecords(actor, company, it) }
        denied { access.requireAdmin(actor, CompanyId(Demo.COMPANY)) }
        denied { access.requireAdmin(actor, listOf(company, CompanyId(Demo.COMPANY))) }
    }

    @Test fun anUnknownAccountOrOneOutsideTheCompanyIsRefused() {
        val unknown = Demo.actor(UUID.randomUUID())
        denied { contexts.context(unknown) }
        denied { access.availableScope(unknown, Permission.PARTIES_OPEN, company) }
        val outsider = Demo.actor(db.createAccount())
        assertEquals(emptyList<Any>(), contexts.context(outsider).companies)
        denied { access.availableScope(outsider, Permission.PARTIES_OPEN, company) }
        val ungranted = Demo.actor(person())
        assertFalse(access.availableScope(ungranted, Permission.PARTIES_OPEN, company).granted)
        denied { access.scope(ungranted, Permission.PARTIES_OPEN, company) }
    }

    @Test fun theAdvertisedActionsFollowEachChangeWithTheSameToken() {
        val id = person(Permission.PARTIES_WRITE)
        fun actions() = contexts.context(Demo.actor(id)).companies.single().actions
        assertEquals(emptyList<Permission>(), actions())
        db.allow(company.value, id, Permission.PARTIES_OPEN)
        assertEquals(listOf(Permission.PARTIES_OPEN), actions())

        val profile = UUID.randomUUID()
        db.update("insert into access_profile(id,company_id,name) values(?,?,'Cadastro')", profile, company.value)
        db.update("insert into access_profile_right(profile_id,permission_key) values(?,?)", profile, Permission.PARTIES_CONTACTS.key)
        db.update("update user_policy set profile_id=? where company_id=? and account_id=?", profile, company.value, id)
        assertEquals(listOf(Permission.PARTIES_OPEN, Permission.PARTIES_WRITE, Permission.PARTIES_CONTACTS), actions())

        // A regra pessoal vence o perfil.
        db.allow(company.value, id, Permission.PARTIES_CONTACTS)
        db.update("update person_rule set decision='deny' where account_id=? and permission_key=?", id, Permission.PARTIES_CONTACTS.key)
        assertEquals(listOf(Permission.PARTIES_OPEN), actions())
        db.update("update user_policy set administrator=true where company_id=? and account_id=?", company.value, id)
        assertEquals(Permission.entries, actions())
    }
}

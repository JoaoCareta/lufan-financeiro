package finance

import finance.access.application.DirectoryIdentity
import finance.access.domain.personId
import finance.harness.Command
import finance.harness.Races
import finance.harness.race
import finance.shared.adapters.persistence.one
import finance.shared.kernel.GroupId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpMethod
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.convention.TestBean
import org.springframework.test.web.servlet.MockMvc
import tools.jackson.databind.ObjectMapper
import java.util.UUID

/**
 * Cada comando corre contra uma repetição ou um rival, e a empresa fica coerente. Cada teste abre um grupo e uma empresa só
 * seus e grava de verdade, então as corridas não disputam nada com os outros testes.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CommandRacesTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    @TestBean(methodName = FAKE_DIRECTORY)
    lateinit var identity: DirectoryIdentity

    private val admin = UUID.randomUUID()
    private val company = "corrida-$admin"
    private val path = "/api/companies/$company/administration"
    private val login = "corrida-${admin.toString().take(8)}"

    @BeforeEach fun company() {
        db.createGroup(company)
        db.createCompany(company, company)
        db.createAccount(company, "Administração", admin)
        db.join(company, admin, administrator = true)
    }

    private fun command(method: HttpMethod, path: String, body: Any? = null, by: UUID = admin) =
        Command(method, path, body?.let(json::writeValueAsString), Demo.token(by))

    private fun posting(path: String, body: Any) = command(HttpMethod.POST, path, body)
    private fun putting(path: String, body: Any) = command(HttpMethod.PUT, path, body)
    private fun deleting(path: String, by: UUID = admin) = command(HttpMethod.DELETE, path, by = by)
    private fun race(vararg commands: Command) = mvc.race(Demo.token(admin), *commands)
    private fun count(sql: String, vararg args: Any) = db.one(sql, Int::class.java, *args)
    private fun removals(action: String) = count("select count(*) from access_audit where company_id=? and action=?", company, action)

    @Test
    @Tag("concurrency")
    @Races(
        "POST /api/companies/{company}/administration/profiles",
        "PUT /api/companies/{company}/administration/profiles/{id}",
        "DELETE /api/companies/{company}/administration/profiles/{id}",
    )
    fun profilesRaceToOneNameOneRevisionAndOneRemoval() {
        val ids = List(2) { UUID.randomUUID() }
        val form = mapOf("name" to "Consulta", "description" to "", "rights" to listOf("parties.open"))
        val created = ids.map { posting("$path/profiles", form + mapOf("id" to it)) }
        assertEquals(listOf(200, 409), race(*created.toTypedArray()))
        val id = ids.single { count("select count(*) from access_profile where id=?", it) == 1 }
        val edits = listOf("Consulta A", "Consulta B").map { putting("$path/profiles/$id", form + mapOf("name" to it, "revision" to 1)) }
        assertEquals(listOf(200, 409), race(*edits.toTypedArray()))
        val removal = deleting("$path/profiles/$id?revision=2")
        assertEquals(listOf(204, 204), race(removal, removal))
        assertEquals(1, removals("profile.remove"))
    }

    @Test
    @Tag("concurrency")
    @Races(
        "POST /api/companies/{company}/administration/people",
        "PUT /api/companies/{company}/administration/people/{id}",
        "DELETE /api/companies/{company}/administration/people/{id}",
    )
    fun peopleRaceToOneLoginOneRevisionAndOneRemoval() {
        val keys = List(2) { UUID.randomUUID() }
        val form = mapOf("name" to "Maria", "login" to login)
        val created = keys.map { posting("$path/people", form + mapOf("id" to it, "temporaryPassword" to "temporaria-local-1234")) }
        assertEquals(listOf(200, 409), race(*created.toTypedArray()))
        val id = keys.map { personId(GroupId(company), it) }.single { count("select count(*) from account where id=?", it) == 1 }
        val edits = listOf("Maria A", "Maria B").map { putting("$path/people/$id", personEdit(it, login, 1)) }
        assertEquals(listOf(200, 409), race(*edits.toTypedArray()))
        val removal = deleting("$path/people/$id?revision=2")
        assertEquals(listOf(204, 204), race(removal, removal))
        assertEquals(1, removals("account.remove"))
    }

    /** A mesma criação enviada duas vezes ao mesmo tempo, como em dois cliques, deixa uma pessoa só. */
    @Test
    @Tag("concurrency")
    @Races("POST /api/companies/{company}/administration/people")
    fun oneCreationSentTwiceLeavesOnePerson() {
        val form = mapOf(
            "id" to UUID.randomUUID(),
            "name" to "Maria",
            "login" to login,
            "temporaryPassword" to "temporaria-local-1234",
        )
        val creation = posting("$path/people", form)
        assertEquals(listOf(200, 200), race(creation, creation))
        assertEquals(1, count("select count(*) from account where group_id=? and directory_login=?", company, login))
        assertEquals(1, count("select count(*) from access_audit where company_id=? and action='account.create'", company))
    }

    /** Cada um conta com o outro para deixar o papel: a trava do grupo faz o segundo ver que ficou sozinho. */
    @Test
    @Tag("concurrency")
    @Races("PUT /api/companies/{company}/administration/people/{id}", "DELETE /api/companies/{company}/administration/people/{id}")
    fun twoAdministratorsLeavingTogetherKeepOne() {
        val other = db.createAccount(company, "Outra")
        db.join(company, other, administrator = true)
        val drop = putting("$path/people/$admin", personEdit("Administração", "login-$admin", 1))
        val leave = deleting("$path/people/$other?revision=1", by = other)
        val statuses = race(drop, leave)
        assertEquals(409, statuses.last())
        assertEquals(1, count("select count(*) from user_policy where company_id=? and administrator", company))
    }
}

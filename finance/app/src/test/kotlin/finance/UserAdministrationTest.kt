package finance

import finance.access.api.AdministrationChanged
import finance.access.api.Permission
import finance.access.application.DirectoryIdentity
import finance.access.domain.DirectoryPerson
import finance.access.domain.personId
import finance.shared.adapters.persistence.one
import finance.shared.kernel.DomainError
import finance.shared.kernel.GroupId
import org.hamcrest.Matchers.contains
import org.hamcrest.Matchers.hasItem
import org.hamcrest.Matchers.hasSize
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType.APPLICATION_JSON
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.convention.TestBean
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.request
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.util.UUID

private const val PASSWORD = "temporaria-local-1234"
private const val STALE = "Este cadastro mudou; recarregue antes de salvar."

/** A administração de pessoas e perfis pela rota. Cada teste abre um grupo com uma empresa, administrada por [admin]. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@RecordApplicationEvents
class UserAdministrationTest @Autowired constructor(val mvc: MockMvc, val db: JdbcTemplate, val json: ObjectMapper) {
    @TestBean(methodName = FAKE_DIRECTORY)
    lateinit var identity: DirectoryIdentity
    private val directory get() = identity as FakeDirectory

    private val company = "pessoas-${UUID.randomUUID()}"
    private val path = "/api/companies/$company/administration"
    private val admin = UUID.randomUUID()

    @BeforeEach fun company() {
        directory.calls.clear()
        directory.people.clear()
        directory.refusal = null
        db.createGroup(company)
        db.createCompany(company, company)
        db.createAccount(company, "Administração", admin)
        db.join(company, admin, administrator = true)
    }

    private fun call(method: HttpMethod, url: String, by: UUID, body: Map<String, Any?>?) = mvc.request(method, url) {
        with(Demo.token(by))
        if (body != null) {
            contentType = APPLICATION_JSON
            content = json.writeValueAsString(body)
        }
    }

    private fun get(url: String, by: UUID = admin) = call(HttpMethod.GET, url, by, null)
    private fun post(url: String, body: Map<String, Any?>, by: UUID = admin) = call(HttpMethod.POST, url, by, body)
    private fun put(url: String, body: Map<String, Any?>, by: UUID = admin) = call(HttpMethod.PUT, url, by, body)
    private fun delete(url: String, by: UUID = admin) = call(HttpMethod.DELETE, url, by, null)

    private fun ResultActionsDsl.answers(status: Int, error: String? = null): ResultActionsDsl = andExpect {
        status { isEqualTo(status) }
        if (error != null) jsonPath("$.error") { value(error) }
    }

    private fun ResultActionsDsl.body(): JsonNode = json.readTree(answers(200).andReturn().response.getContentAsString(Charsets.UTF_8))

    /** Os dados de uma pessoa nova, com [changes] por cima. */
    private fun person(key: UUID, login: String, vararg changes: Pair<String, Any?>) =
        mapOf("id" to key, "name" to "Maria", "login" to login, "temporaryPassword" to PASSWORD) + changes

    private fun createPerson(login: String, vararg changes: Pair<String, Any?>): UUID =
        UUID.fromString(post("$path/people", person(UUID.randomUUID(), login, *changes)).body()["id"].stringValue())

    private fun rule(right: Permission, decision: String = "allow") = mapOf("key" to right.key, "decision" to decision)

    private fun actions(account: UUID) =
        get("/api/me/context", account).body()["companies"].single()["actions"].values().map { it.stringValue() }

    /** As operações do histórico da empresa, sem as linhas de cada regra e de cada perfil que elas mudam. */
    private fun operations() = db.queryForList(
        "select action from access_audit where company_id=? and action not like 'access.%' and result='allowed' order by id",
        String::class.java,
        company,
    )

    private fun revision(account: UUID, company: String = this.company) =
        db.one("select revision from user_policy where company_id=? and account_id=?", Int::class.java, company, account)

    /** O administrador lê o histórico da própria empresa e dos acessos sem empresa do grupo, do mais novo ao mais antigo. */
    @Test fun historyShowsOnlyThisCompanyAndTheGroupNewestFirstInPages() {
        fun audit(group: String, company: String?, target: String) = db.update(
            """insert into access_audit(actor,issuer,actor_name,group_id,company_id,action,target,result,reason,ip,correlation)
            values(?,?,'Administração',?,?,'ensaio',?,'allowed','Ensaio','203.0.113.7',?)""",
            admin,
            Demo.issuer,
            group,
            company,
            target,
            UUID.randomUUID(),
        )
        repeat(51) { audit(company, company, "$company/$it") }
        audit(company, null, "login")
        audit(Demo.OTHER_GROUP, Demo.OTHER_COMPANY, "empresa alheia")
        audit(Demo.OTHER_GROUP, null, "login alheio")
        val cited = db.createAccount(company, "Ana")
        audit(company, company, "$company/$cited")
        val party = db.addParty(company, "Papelaria", "supplier")
        audit(company, company, "$company/$party")

        val first = get("$path/history").andExpect {
            jsonPath("$.entries.length()") { value(50) }
            jsonPath("$.entries[0].target") { value("$company/$party") }
            jsonPath("$.entries[1].target") { value("$company/$cited") }
            jsonPath("$.entries[1].actorName") { value("Administração") }
            jsonPath("$.entries[1].ip") { value("203.0.113.7") }
            jsonPath("$.entries[2].target") { value("login") }
            jsonPath("$.entries[3].target") { value("$company/50") }
            // O nome da pessoa e do registro que o alvo cita pelo id vem junto, para a tela mostrar o nome.
            jsonPath("$.names['$cited']") { value("Ana") }
            jsonPath("$.names['$party']") { value("Papelaria") }
        }.body()
        assertFalse(first["entries"].any { "alhei" in it["target"].stringValue() })
        get("$path/history?before=${first["next"].longValue()}").andExpect {
            jsonPath("$.entries[*].target") { value(contains("$company/3", "$company/2", "$company/1", "$company/0")) }
            jsonPath("$.next") { value(null) }
        }
    }

    @Test fun managementRequiresAnAdministratorInTheChosenCompany() {
        val member = db.createAccount(company).also { db.join(company, it, Permission.PARTIES_OPEN) }
        for (route in listOf("", "/history", "/people", "/people/$member")) {
            get("$path$route", member).answers(403)
            for (other in listOf(Demo.OTHER_COMPANY, "inexistente")) get("/api/companies/$other/administration$route").answers(403)
        }
        for (other in listOf(Demo.OTHER_COMPANY, "inexistente")) {
            post("/api/companies/$other/administration/people", person(UUID.randomUUID(), "maria")).answers(403)
        }
        get(path).answers(200).andExpect {
            jsonPath("$.modules[*].id") { value(contains("parties", "chart", "treasury", "payables", "receivables", "reports", "admin")) }
            jsonPath("$.people") { doesNotExist() }
        }
        get("$path/people").andExpect { jsonPath("$.items[?(@.id == '$admin' && @.administrator == true)]") { isNotEmpty() } }
        assertEquals(emptyList<String>(), directory.calls)
    }

    @Test fun peopleListIsPagedSearchedAndEachPersonIsReadAlone() {
        // Nomes com o separador do cursor e acima da página de 100: o cursor leva o nome em Base64.
        val ids = (1..101).map { index ->
            db.createAccount(company, "Zz~Página %03d".format(index)).also { db.join(company, it) }
        }
        val first = get("$path/people?q=zz~p").body()
        assertEquals(ids.take(100).map { it.toString() }, first["items"].values().map { it["id"].stringValue() })
        get("$path/people?q=zz~p&after=${first["next"].stringValue()}").andExpect {
            jsonPath("$.items[*].id") { value(contains(ids.last().toString())) }
            jsonPath("$.next") { value(null) }
        }
        // A busca não diferencia acento: "pagina" acha "Página".
        get("$path/people?q=zz~pagina 001").andExpect { jsonPath("$.items[*].id") { value(contains(ids.first().toString())) } }
        get("$path/people?q=ninguem").andExpect { jsonPath("$.items") { isEmpty() } }
        get("$path/people?after=x").answers(400)
        get("$path/people/${ids.first()}").answers(200).andExpect {
            jsonPath("$.name") { value("Zz~Página 001") }
            jsonPath("$.effective[?(@.access == 'Sem acesso' && @.granted == false)]") { value(hasSize<Any>(7)) }
            jsonPath("$.effective") { value(hasSize<Any>(7)) }
        }
        get("$path/people/${UUID.randomUUID()}").answers(404, "Pessoa não encontrada.")
    }

    /** A ordem ignora acento e caixa, como numa lista de nomes, e continua de uma página para a outra sem pular nem repetir ninguém. */
    @Test fun peopleAreAlphabeticalAcrossPagesWhateverTheAccent() {
        // Três a três, os nomes só diferem no acento ou na caixa: as duas viradas de página caem no meio de um trio, e o id desempata.
        val spellings = listOf("Érica", "erica", "ERICA", "èrica")
        val people = (0..<204).associate { index ->
            val id = db.createAccount(company, "Zz ${spellings[index % spellings.size]} %03d".format(index / 3)).also {
                db.join(company, it)
            }
            id.toString() to index / 3
        }
        val pages = generateSequence(get("$path/people?q=zz").body()) { page ->
            page["next"].takeUnless { it.isNull }?.let { get("$path/people?q=zz&after=${it.stringValue()}").body() }
        }.map { page -> page["items"].values().map { it["id"].stringValue() } }.toList()
        assertEquals(listOf(100, 100, 4), pages.map { it.size })
        assertEquals(people.keys, pages.flatten().toSet())
        assertEquals(people.values.toList(), pages.flatten().map(people::getValue))
    }

    /** O token continua válido depois da promoção, da renúncia e da remoção: o que vale é o cadastro lido a cada pedido. */
    @Test fun promotionRenunciationAndRemovalTakeEffectOnTheNextRequest() {
        val maria = createPerson("maria", "rules" to listOf(rule(Permission.PARTIES_OPEN)))
        assertEquals(listOf("parties.open"), actions(maria))
        get(path, maria).answers(403)
        fun edit(revision: Int) = personEdit("Maria", "maria", revision, "rules" to listOf(rule(Permission.PARTIES_OPEN)))
        put("$path/people/$maria", edit(1) + ("administrator" to true)).answers(200)
        get(path, maria).answers(200)
        put("$path/people/$maria", edit(1)).answers(409, STALE)
        put("$path/people/$maria", edit(2), by = maria).answers(200)
        get(path, maria).answers(403)
        assertEquals(listOf("parties.open"), actions(maria))

        delete("$path/people/$maria?revision=3").answers(204)
        get("/api/me/context", maria).answers(403)
        get(path, maria).answers(403)
        assertEquals(listOf("cria maria", "desativa $maria"), directory.calls)
        // O cadastro removido fica guardado como estava, e o login dele volta a ficar livre.
        fun archived(field: String) = db.one(
            "select json_value(snapshot,?) from removed_record where kind='account' and record_id=?",
            String::class.java,
            "$.$field",
            maria,
        )
        assertEquals(
            listOf("Maria", "maria", company, "parties.open"),
            listOf("name", "login", "policies[0].company", "rules[0].permission").map(::archived),
        )
        createPerson("maria")
        get("$path/history").andExpect {
            jsonPath("$.names['$maria']") { value("Maria (Removido)") }
            jsonPath("$.entries[?(@.action=='admin.revoke')].actorName") { value(hasItem("Maria (Removido)")) }
            jsonPath("$.entries[?(@.action=='account.update')].reason") {
                value(contains("administrator=true → false", "administrator=false → true"))
            }
        }
    }

    @Test fun profilesGrantWhatTheyHoldAndFollowEveryEdit(events: ApplicationEvents) {
        val profile = UUID.randomUUID()
        fun form(name: String, vararg rights: Permission) =
            mapOf("id" to profile, "name" to name, "description" to "Só leitura", "rights" to rights.map { it.key })
        // O reenvio do mesmo pedido devolve o perfil; o mesmo id com outro conteúdo é um cadastro alterado.
        repeat(2) { post("$path/profiles", form("Consulta", Permission.PARTIES_OPEN)).answers(200) }
        post("$path/profiles", form("Outro", Permission.PARTIES_OPEN)).answers(409, STALE)
        val another = mapOf("id" to UUID.randomUUID())
        post("$path/profiles", form(" CONSÚLTA ", Permission.PARTIES_OPEN) + another).answers(409, "Já existe um perfil com esse nome.")
        for (rights in listOf(emptyArray(), arrayOf(Permission.ADMIN_OPEN), arrayOf(Permission.PARTIES_WRITE))) {
            post("$path/profiles", form("Recusado", *rights) + another).answers(400)
        }

        val maria = createPerson("maria", "profileId" to profile)
        assertEquals(listOf("parties.open"), actions(maria))
        get(path).andExpect { jsonPath("$.profiles[0].members") { value(1) } }
        val wider = form("Consulta", Permission.PARTIES_OPEN, Permission.PARTIES_CONTACTS) - "id" + ("description" to "Com contatos")
        assertEquals("Com contatos", put("$path/profiles/$profile", wider + mapOf("revision" to 1)).body()["description"].stringValue())
        // A resposta se perdeu e a tela reenvia: o perfil volta como está. Com outro conteúdo, é um cadastro alterado.
        assertEquals(2, put("$path/profiles/$profile", wider + mapOf("revision" to 1)).body()["revision"].intValue())
        put("$path/profiles/$profile", wider + mapOf("name" to "Outro", "revision" to 1)).answers(409, STALE)
        assertEquals(listOf("parties.open", "parties.data.contacts"), actions(maria))

        // A revisão vai no endereço, e sem ela nada é excluído. Excluir de novo responde como a primeira vez.
        delete("$path/profiles/$profile").answers(400, "Dados inválidos.")
        repeat(2) { delete("$path/profiles/$profile?revision=2").answers(204) }
        assertEquals(emptyList<String>(), actions(maria))
        get("$path/history").andExpect { jsonPath("$.names['$profile']") { value("Consulta") } }
        // Perfil criado, pessoa criada, perfil alterado e perfil excluído: a repetição e as recusas não publicam nem entram no histórico.
        assertEquals(4, events.stream(AdministrationChanged::class.java).count())
        assertEquals(listOf("profile.create", "account.create", "profile.update", "profile.remove"), operations())

        put("$path/profiles/$profile", wider + mapOf("revision" to 2)).answers(404, "Perfil não encontrado.")
        delete("$path/profiles/${UUID.randomUUID()}?revision=2").answers(404, "Perfil não encontrado.")
        put(
            "$path/people/$maria",
            personEdit("Maria", "maria", revision(maria), "profileId" to profile),
        ).answers(404, "Perfil não encontrado.")
    }

    /**
     * A edição reenviada depois da resposta perdida devolve a pessoa como está, e a exclusão reenviada responde como a primeira: sem
     * outra linha no histórico, outro fato nem outro pedido ao diretório.
     */
    @Test fun aRepeatedEditOrRemovalAnswersLikeTheFirst(events: ApplicationEvents) {
        val maria = createPerson("maria")
        val rules = listOf(rule(Permission.PARTIES_WRITE), rule(Permission.PARTIES_CONTACTS), rule(Permission.PARTIES_OPEN))
        val edit = personEdit("Maria Silva", "maria.silva", 1, "email" to "maria@empresa.example", "rules" to rules)
        val saved = put("$path/people/$maria", edit).body()
        assertEquals(saved, put("$path/people/$maria", edit + ("rules" to rules.reversed())).body())
        for (change in listOf(
            "name" to "Maria",
            "login" to "maria",
            "email" to "",
            "administrator" to true,
            "rules" to emptyList<Any>(),
            // A senha não se compara: confirmar diria que vale uma que talvez outra pessoa já tenha trocado.
            "temporaryPassword" to PASSWORD,
        )) {
            put("$path/people/$maria", edit + change).answers(409, STALE)
        }
        repeat(2) { delete("$path/people/$maria?revision=2").answers(204) }
        assertEquals(listOf("account.create", "account.update", "account.remove"), operations())
        assertEquals(3, events.stream(AdministrationChanged::class.java).count())
        val calls =
            listOf("cria maria", "muda $maria {login=maria.silva, nome=Maria Silva, e-mail=maria@empresa.example}", "desativa $maria")
        assertEquals(calls, directory.calls)
    }

    /** O reenvio só vale para quem excluiu, e na empresa dele: o resto é o mesmo 404 do id que nunca existiu. */
    @Test fun onlyWhoRemovedIsAnsweredLikeTheFirstTime() {
        val other = createPerson("outra", "administrator" to true)
        val maria = createPerson("maria")
        val profile = UUID.randomUUID()
        post("$path/profiles", mapOf("id" to profile, "name" to "Consulta", "rights" to listOf("parties.open"))).answers(200)
        val missing = mapOf("people/$maria" to "Pessoa não encontrada.", "profiles/$profile" to "Perfil não encontrado.")
        val elsewhere = "/api/companies/${Demo.OTHER_COMPANY}/administration"
        for ((record, error) in missing) {
            delete("$path/$record?revision=1").answers(204)
            delete("$path/$record?revision=1", by = other).answers(404, error)
            delete("$elsewhere/$record?revision=1", by = Demo.otherAdministrator).answers(404, error)
            delete("$path/${record.substringBefore('/')}/${UUID.randomUUID()}?revision=1").answers(404, error)
        }
    }

    @Test fun rulesOfThePersonWinOverTheProfile() {
        val profile = UUID.randomUUID()
        val rights = listOf(Permission.PARTIES_OPEN, Permission.PARTIES_CONTACTS).map { it.key }
        post("$path/profiles", mapOf("id" to profile, "name" to "Cadastro", "rights" to rights)).answers(200)
        val maria = createPerson("maria", "profileId" to profile)
        fun edit(vararg rules: Map<String, String>) =
            put("$path/people/$maria", personEdit("Maria", "maria", revision(maria), "profileId" to profile, "rules" to rules))
        edit(rule(Permission.PARTIES_CONTACTS, "deny")).answers(200)
        assertEquals(listOf("parties.open"), actions(maria))
        edit(rule(Permission.PARTIES_WRITE)).answers(200)
        assertEquals(listOf("parties.open", "parties.write", "parties.data.contacts"), actions(maria))
        edit(rule(Permission.PARTIES_WRITE), rule(Permission.PARTIES_CONTACTS, "deny")).answers(400)
        assertEquals(listOf("cria maria"), directory.calls)
    }

    @Test fun refusedInputNeverReachesTheDirectory() {
        val member = db.createAccount(company).also { db.join(company, it, Permission.PARTIES_OPEN) }
        val key = UUID.randomUUID()
        post("$path/people", person(key, "maria"), by = member).answers(403)
        for (change in listOf(
            "login" to "",
            "login" to "a b",
            "name" to " ",
            "name" to "a".repeat(129),
            "email" to "sem-arroba",
            "rules" to listOf(rule(Permission.ADMIN_OPEN)),
            "rules" to listOf(rule(Permission.PARTIES_OPEN, "maybe")),
            "rules" to listOf(rule(Permission.PARTIES_OPEN), rule(Permission.PARTIES_OPEN, "deny")),
            "rules" to listOf(mapOf("key" to "missing.open", "decision" to "allow")),
            // A ação sem o que ela exige não valeria para ninguém.
            "rules" to listOf(rule(Permission.PARTIES_WRITE)),
        )) {
            assertEquals(400, post("$path/people", person(key, "maria", change)).andReturn().response.status, change.toString())
        }
        for ((password, refusal) in listOf(
            null to "Informe uma senha temporária entre 12 e 128 caracteres.",
            "curta" to "Use de 12 a 128 caracteres na senha temporária.",
            "x".repeat(129) to "Use de 12 a 128 caracteres na senha temporária.",
        )) {
            post("$path/people", person(key, "maria", "temporaryPassword" to password)).answers(400, refusal)
        }
        post("$path/people", person(key, "maria", "profileId" to UUID.randomUUID())).answers(404, "Perfil não encontrado.")
        assertEquals(emptyList<String>(), directory.calls)
    }

    /** Com as pessoas no ERP, elas entram e saem daqui sem nada se gravar no login; quem saiu volta numa conta nova. */
    @Test fun peopleOfTheOtherSystemComeAndGoWithoutTouchingTheirLogin() {
        db.update("update tenant set people_source='shared' where group_id=?", company)
        directory.people["maria"] = DirectoryPerson("assunto-$company", "maria", "Maria do ERP", "maria@erp.example")
        get(path).andExpect { jsonPath("$.peopleSource") { value("shared") } }
        fun include(login: String) = post("$path/people", mapOf("id" to UUID.randomUUID(), "login" to login))
        include("joana").answers(404, "Login não encontrado no ERP.")
        val first = include("maria").body()
        assertEquals("Maria do ERP" to "maria@erp.example", first["name"].stringValue() to first["email"].stringValue())
        val old = first["id"].stringValue()
        val access = "rules" to listOf(rule(Permission.PARTIES_OPEN))
        fun edit(name: String) = personEdit(name, "maria", 1, "email" to "maria@erp.example", access)
        put("$path/people/$old", edit("Outra")).answers(409, "Os dados de login são mantidos no ERP.")
        put("$path/people/$old", edit("Maria do ERP")).answers(200)
        include("maria").answers(409, "Login já cadastrado.")
        delete("$path/people/$old?revision=2").answers(204)
        val back = include("maria").body()["id"].stringValue()
        assertNotEquals(old, back)
        val holder = db.one("select id from account where issuer=? and subject=?", String::class.java, Demo.issuer, "assunto-$company")
        assertEquals(back, holder)
        assertEquals(emptyList<String>(), directory.calls)
    }

    @Test fun aRepeatedCreationReturnsThePersonAndAChangedOneIsStale() {
        val key = UUID.randomUUID()
        val first = post("$path/people", person(key, "maria")).body()
        assertEquals(first, post("$path/people", person(key, "maria")).body())
        assertNull(first["temporaryPassword"])
        assertEquals(listOf("cria maria"), directory.calls)
        for (change in listOf(
            "name" to "Outra",
            "login" to "outra",
            "administrator" to true,
            "rules" to listOf(rule(Permission.PARTIES_OPEN)),
        )) {
            post("$path/people", person(key, "maria", change)).answers(409, STALE)
        }
        post("$path/people", person(UUID.randomUUID(), "maria")).answers(409, "Login já cadastrado.")
        val id = first["id"].stringValue()
        put("$path/people/$id", personEdit("Maria", "maria", 1)).answers(200)
        post("$path/people", person(key, "maria")).answers(409, STALE)
        put("$path/people/${UUID.randomUUID()}", personEdit("Maria", "maria", 1)).answers(404, "Pessoa não encontrada.")
        assertEquals(listOf("cria maria"), directory.calls)
    }

    /** A chave da tela em outro grupo não esbarra na pessoa deste: vira outra pessoa, com outro id. */
    @Test fun theServerChoosesTheIdSoAKeyFromAnotherGroupRevealsNothing() {
        val key = UUID.randomUUID()
        val mine = post("$path/people", person(key, "maria")).body()["id"].stringValue()
        val others = "/api/companies/${Demo.OTHER_COMPANY}/administration/people"
        val other = post(others, person(key, "maria-$key"), by = Demo.otherAdministrator).body()["id"].stringValue()
        assertEquals(personId(GroupId(company), key).toString(), mine)
        assertNotEquals(mine, other)
        get("$others/$mine", Demo.otherAdministrator).answers(404)
    }

    /** O id que já existe em outra empresa responde como cadastro alterado, sem dizer onde ele existe. */
    @Test fun anIdTakenInAnotherCompanyIsAStaleRecordThatDoesNotSayWhere() {
        val profile = UUID.randomUUID()
        db.update("insert into access_profile(id,company_id,name) values(?,?,'Alheio')", profile, Demo.OTHER_COMPANY)
        post("$path/profiles", mapOf("id" to profile, "name" to "Alheio", "rights" to listOf("parties.open"))).answers(409, STALE)
        val key = UUID.randomUUID()
        db.createAccount(company, "Maria", personId(GroupId(company), key))
        post("$path/people", person(key, "maria")).answers(409, STALE)
        assertEquals(emptyList<String>(), directory.calls)
    }

    @Test fun nameLoginPasswordAndEmailGoToTheDirectoryOnlyWhenTheyChange() {
        val maria = createPerson("maria", "email" to " maria@empresa.example ")
        fun edit(name: String, login: String, vararg changes: Pair<String, Any?>) =
            put("$path/people/$maria", personEdit(name, login, revision(maria), "email" to "maria@empresa.example", *changes)).body()
        assertEquals("maria@empresa.example", edit("Maria", "maria")["email"].stringValue())
        assertEquals("maria.silva", edit("Maria Silva", "maria.silva")["login"].stringValue())
        edit("Maria Silva", "maria.silva", "temporaryPassword" to "outra-temporaria-123")
        assertEquals("", edit("Maria Silva", "maria.silva", "email" to "")["email"].stringValue())
        assertEquals(
            listOf(
                "cria maria maria@empresa.example",
                "muda $maria {login=maria.silva, nome=Maria Silva}",
                "muda $maria {senha=outra-temporaria-123}",
                "muda $maria {e-mail=}",
            ),
            directory.calls,
        )
        assertNull(db.queryForObject("select email from account where id=?", String::class.java, maria))
        val reset = "select group_concat(reason) from access_audit where action='account.password.reset' and target=?"
        assertEquals("Administração de acessos", db.one(reset, String::class.java, "$company/$maria"))
    }

    /** Quem definisse a senha ou o e-mail de outro administrador entraria como ele. */
    @Test fun anAdministratorCannotTakeOverTheAccountOfAnother() {
        val other = createPerson("outra", "administrator" to true)
        directory.calls.clear()
        fun edit(by: UUID, vararg changes: Pair<String, Any?>) =
            put("$path/people/$other", personEdit("Maria", "outra", revision(other), "administrator" to true, *changes), by)
        for ((change, refused) in mapOf(
            ("temporaryPassword" to "nova-temporaria-123") to "redefine a senha",
            ("login" to "tomada") to "altera o login",
            ("email" to "tomada@empresa.example") to "altera o e-mail",
        )) {
            edit(admin, change).answers(409, "Um administrador não $refused de outro administrador.")
        }
        edit(admin, "administrator" to false).answers(409, "Um administrador não tira o papel de outro administrador.")
        assertEquals(emptyList<String>(), directory.calls)
        edit(other, "temporaryPassword" to "nova-temporaria-123").answers(200)
        edit(other, "administrator" to false).answers(200)
        edit(admin, "administrator" to false, "login" to "corrigida").answers(200)
        assertEquals(listOf("muda $other {senha=nova-temporaria-123}", "muda $other {login=corrigida}"), directory.calls)
    }

    /** Sem administrador, ninguém mais mudaria os acessos da empresa. */
    @Test fun theLastAdministratorNeitherLeavesNorDropsTheRole() {
        val alone = "A empresa precisa de ao menos um administrador."
        fun drop() = put("$path/people/$admin", personEdit("Administração", "login-$admin", revision(admin)))
        drop().answers(409, alone)
        delete("$path/people/$admin?revision=1").answers(409, alone)
        get(path).answers(200)
        // A conta removida não administra nada, mesmo que a linha dela na empresa tenha ficado.
        val removed = createPerson("removida", "administrator" to true)
        db.update("update account set removed_at=utc_timestamp(6),directory_login=null where id=?", removed)
        drop().answers(409, alone)
        createPerson("outra", "administrator" to true)
        drop().answers(200)
        get(path).answers(403)
    }

    @Test fun changingOrRemovingASharedLoginRequiresAuthorityInAllItsCompanies() {
        val second = "$company-b"
        db.createCompany(second, company)
        val maria = createPerson("maria")
        db.join(second, maria)
        directory.calls.clear()
        fun edit(vararg changes: Pair<String, Any?>) = put("$path/people/$maria", personEdit("Maria", "maria", revision(maria), *changes))
        for (change in listOf("name" to "Outra", "login" to "outra", "email" to "outra@empresa.example", "temporaryPassword" to PASSWORD)) {
            edit(change).answers(403)
        }
        delete("$path/people/$maria?revision=1").answers(403)
        assertEquals(emptyList<String>(), directory.calls)
        edit("rules" to listOf(rule(Permission.PARTIES_OPEN))).answers(200)
        assertEquals(1, revision(maria, second))

        // Administrando as duas, a mudança vale nas duas, e a tela aberta na outra precisa reler o cadastro.
        db.join(second, admin, administrator = true)
        edit("name" to "Maria Silva").answers(200)
        val elsewhere = "/api/companies/$second/administration/people/$maria"
        put(elsewhere, personEdit("Maria", "maria", 1)).answers(409, STALE)
        get(elsewhere).andExpect {
            jsonPath("$.name") { value("Maria Silva") }
            jsonPath("$.revision") { value(2) }
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun aRefusalOfTheDirectoryUndoesTheWholeCommand() {
        // Este teste grava de verdade: o login precisa ser só dele.
        val login = "recusa-${admin.toString().take(8)}"
        val maria = createPerson(login)
        fun stored() = db.queryForMap(
            """select a.name,p.administrator,p.revision,a.removed_at,(select count(*) from access_audit h where h.company_id=p.company_id)
                from account a join user_policy p on p.account_id=a.id where a.id=?""",
            maria,
        )
        val before = stored()
        directory.refusal = DomainError.Invalid("Cadastro recusado pelo diretório")
        val edit = personEdit("Outra", login, 1, "administrator" to true, "temporaryPassword" to "recusada-local-123")
        put("$path/people/$maria", edit).answers(400, "Cadastro recusado pelo diretório.")
        delete("$path/people/$maria?revision=1").answers(400)
        post("$path/people", person(UUID.randomUUID(), "joana")).answers(400)
        assertEquals(before, stored())
        assertEquals(2, db.one("select count(*) from account where group_id=?", Int::class.java, company))
        assertTrue(directory.calls.single().startsWith("cria"))
    }
}

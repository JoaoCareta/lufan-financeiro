package finance

import finance.access.api.Permission
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

/** Grupo novo dos testes: um cliente ativo com o emissor dos tokens de teste. */
fun JdbcTemplate.createGroup(id: String) {
    update("insert into business_group(id,name) values(?,?)", id, id)
    update(
        "insert into tenant(group_id,issuer,jwks_uri,realm) values(?,?,'http://chaves.invalid/certs',?)",
        id,
        Demo.issuer,
        Demo.REALM,
    )
}

fun JdbcTemplate.createCompany(id: String, group: String = Demo.GROUP) {
    update("insert into company(id,group_id,name) values(?,?,?)", id, group, id)
}

/** Conta nova no [group], com o próprio id como assunto do token. */
fun JdbcTemplate.createAccount(group: String = Demo.GROUP, name: String = "Pessoa do ensaio", id: UUID = UUID.randomUUID()): UUID {
    update(
        "insert into account(id,group_id,issuer,subject,name,directory_login) values(?,?,?,?,?,?)",
        id,
        group,
        Demo.issuer,
        id.toString(),
        name,
        "login-$id",
    )
    return id
}

/** A conta passa a participar da [company], com as [rights] como regras pessoais. */
fun JdbcTemplate.join(company: String, account: UUID, vararg rights: Permission, administrator: Boolean = false) {
    update(
        "insert into user_policy(company_id,account_id,group_id,administrator) select id,?,group_id,? from company where id=?",
        account,
        administrator,
        company,
    )
    rights.forEach { allow(company, account, it) }
}

fun JdbcTemplate.allow(company: String, account: UUID, right: Permission) {
    update(
        "insert into person_rule(company_id,account_id,permission_key,decision) values(?,?,?,'allow')",
        company,
        account,
        right.key,
    )
}

/** O corpo de uma edição de pessoa, inteiro como a rota o exige, com [changes] por cima. */
fun personEdit(name: String, login: String, revision: Int, vararg changes: Pair<String, Any?>): Map<String, Any?> = mapOf(
    "name" to name,
    "login" to login,
    "email" to "",
    "temporaryPassword" to null,
    "administrator" to false,
    "profileId" to null,
    "rules" to emptyList<Any>(),
    "revision" to revision,
) + changes

/** Parceiro novo da [company], ativo, com os [roles] pela chave deles. */
fun JdbcTemplate.addParty(company: String, name: String, vararg roles: String): UUID {
    val id = UUID.randomUUID()
    update("insert into party(company_id,id,name,active,revision,request_id) values(?,?,?,true,1,?)", company, id, name, id)
    for (role in roles) update("insert into party_role(company_id,party_id,role) values(?,?,?)", company, id, role)
    return id
}

/** Grupo novo no plano da [company], com a [nature] pela chave. */
fun JdbcTemplate.addChartGroup(company: String, nature: String, name: String): UUID {
    val id = UUID.randomUUID()
    update(
        "insert into chart_group(company_id,id,nature,name,active,revision,request_id) values(?,?,?,?,true,1,?)",
        company,
        id,
        nature,
        name,
        id,
    )
    return id
}

/** Conta nova no plano da [company], no [group] ou, sem ele, num grupo só dela com a mesma [nature]. */
fun JdbcTemplate.addChartAccount(
    company: String,
    nature: String,
    name: String,
    code: String? = null,
    group: UUID = addChartGroup(company, nature, "Grupo $name"),
): UUID {
    val id = UUID.randomUUID()
    update(
        "insert into chart_account(company_id,id,group_id,code,name,active,revision,request_id) values(?,?,?,?,?,true,1,?)",
        company,
        id,
        group,
        code,
        name,
        id,
    )
    return id
}

/** Conta financeira nova da [company], em dinheiro, aberta no dia [opened] com o saldo inicial [opening]. */
fun JdbcTemplate.openFinancialAccount(
    company: String,
    name: String,
    opening: String = "0.00",
    active: Boolean = true,
    opened: String = "2026-01-10",
): UUID {
    val id = UUID.randomUUID()
    update(
        """insert into financial_account(company_id,id,name,kind,opened_on,opening,active,revision,request_id)
            values(?,?,?,'cash',?,?,?,1,?)""",
        company,
        id,
        name,
        opened,
        opening,
        active,
        id,
    )
    return id
}

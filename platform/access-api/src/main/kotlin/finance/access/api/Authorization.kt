package finance.access.api

import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyEvent
import finance.shared.kernel.CompanyId
import finance.shared.kernel.GroupId
import finance.shared.kernel.Keyed
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * Exige as ações informadas na empresa da rota `{company}` antes de executar o handler, que recebe a concessão por um
 * parâmetro do tipo [CompanyAccess].
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class RequiresAction(vararg val actions: Permission)

/** Concessão vigente da conta na empresa. */
data class CompanyAccess(val company: CompanyId, val group: GroupId, val actor: Actor)

/**
 * Handler que projeta cada campo devolvido pelo [RecordScope] da pessoa.
 * Rotas de empresa sem esta marca devolvem registros completos e exigem todos os campos do módulo.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class ScopedProjection

/** Módulo dono dos registros de uma rota de empresa: o módulo do catálogo de permissões ou a administração. */
enum class CompanyModule(override val key: String) : Keyed {
    ADMINISTRATION("administration"),
    PARTIES("parties"),
    CHART("chart"),
    TREASURY("treasury"),
    PAYABLES("payables"),
    RECEIVABLES("receivables"),
    REPORTS("reports"),
    ;

    override fun toString() = key
}

/** Declara, no controller, o módulo das rotas `/api/companies/{company}/...`. Uma rota de empresa sem a marca falha fechada. */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class CompanyRoutes(val module: CompanyModule)

/** O que uma ação alcança na empresa: se ela vale ([granted]) e quais campos protegidos do módulo a pessoa vê. */
class RecordScope(val group: GroupId, val granted: Boolean, private val fieldPermission: (String) -> Boolean) {
    fun allowsField(field: Permission): Boolean = granted && fieldPermission(field.key)
}

/**
 * Verificações feitas pelos handlers e casos de uso além de [RequiresAction]. Toda negativa interrompe o comando; a borda da
 * rota a grava na auditoria e responde 403.
 */
interface Authorizer {
    /** Exige a ação na empresa. */
    fun require(actor: Actor, action: Permission, company: CompanyId): CompanyAccess

    /** Escopo da ação; nega quando ela não vale. */
    fun scope(actor: Actor, action: Permission, company: CompanyId): RecordScope

    /** Escopo da ação, possivelmente sem concessão, para quem participa da empresa. Usado por leituras que combinam módulos. */
    fun availableScope(actor: Actor, action: Permission, company: CompanyId): RecordScope
}

/** Operação de negócio sensível, gravada na auditoria do Acesso com quem fez, onde e o quê. */
enum class AuditedOperation(override val key: String) : Keyed {
    PARTY_DEACTIVATE("parties.deactivate"),
    CHART_GROUP_DEACTIVATE("chart.group.deactivate"),
    CHART_ACCOUNT_DEACTIVATE("chart.account.deactivate"),
    TREASURY_ACCOUNT_DEACTIVATE("treasury.account.deactivate"),
    TREASURY_OPENING_CHANGE("treasury.opening.change"),
    TREASURY_TRANSFER_CREATE("treasury.transfer.create"),
    TREASURY_TRANSFER_REVERSE("treasury.transfer.reverse"),
    TITLE_ISSUE("titles.issue"),
    TITLE_EDIT("titles.edit"),
    TITLE_CANCEL("titles.cancel"),
    TITLE_SETTLE("titles.settle"),
    TITLE_SETTLEMENT_REVERSE("titles.settlement.reverse"),
    ;

    override fun toString() = key
}

/** Grava a operação na auditoria da empresa, na mesma transação do comando. O `id` é o do registro tocado. */
fun interface OperationAudit {
    fun record(actor: Actor, operation: AuditedOperation, company: CompanyId, id: UUID, detail: String)
}

/**
 * O detalhe `chave=antes → depois;...` dos [fields] que mudaram, cada um com a chave, o valor de antes e o de depois. O `%` e o `;` do
 * texto vão codificados. Vazio quando nenhum mudou. A tela do histórico põe o rótulo da chave e o formato do valor.
 */
fun changedFields(fields: List<Triple<String, Any, Any>>): String = fields.filter { (_, before, after) -> before != after }
    .joinToString(";") { (key, before, after) -> "$key=${encoded(before)} → ${encoded(after)}" }

private fun encoded(value: Any) = value.toString().replace("%", "%25").replace(";", "%3B")

/**
 * O nome dos registros de um contexto, para o histórico, que guarda só o id. O contexto que audita uma operação implementa esta porta e
 * responde a todos os [names] de uma página numa consulta só. O id que não é dele, ou que é de outra empresa, fica fora da resposta.
 */
fun interface RecordNames {
    fun names(company: CompanyId, ids: Set<UUID>): Map<UUID, String>
}

/** Bloqueio da linha da empresa, que serializa comandos sem outra linha natural para bloquear (como a chave de um pedido). */
fun interface CompanyLock {
    fun lock(company: CompanyId)
}

/** Calendário da empresa. */
interface CompanyDirectory {
    fun timeZone(company: CompanyId): ZoneId

    /** Dia corrente no fuso da empresa, limite das datas de negócio. */
    fun today(company: CompanyId): LocalDate
}

/** Um administrador alterou pessoas ou perfis da empresa. */
data class AdministrationChanged(override val company: CompanyId) : CompanyEvent

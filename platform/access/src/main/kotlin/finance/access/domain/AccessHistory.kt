package finance.access.domain

import finance.shared.kernel.CompanyId
import finance.shared.kernel.Shown
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** Uma linha que a administração grava no histórico: a ação, o que mudou e, numa regra, a permissão que ela concede ou nega. */
data class AccessChange(val action: AuditAction, val detail: String = "", val permission: String? = null) {
    /** O motivo gravado; a operação que não diz o que mudou leva o nome da tela. */
    val reason get() = detail.ifEmpty { "Administração de acessos" }

    /** O alvo começa pela empresa, segue com o [id] do cadastro e termina com a permissão da regra. */
    fun target(company: CompanyId, id: UUID) = listOfNotNull(company, id, permission).joinToString("/")
}

/** Uma linha por regra que muda. */
internal fun ruleHistory(before: List<PersonRule>, after: List<PersonRule>): List<AccessChange> =
    ruleChanges(before, after).map { (key, change) -> AccessChange(AuditAction.ACCESS_RULE, change, key) }

/** Negativas repetidas da mesma pessoa, ação e alvo dentro desta janela somam numa linha só do histórico. */
val DENIAL_WINDOW: Duration = Duration.ofMinutes(1)

/** Linha do histórico de acessos. Negativas repetidas no mesmo minuto somam em [occurrences] até [lastAt]. */
data class AuditEntry(
    val id: Long,
    val at: Instant,
    /** Quem fez, com "(Removido)" quando a conta já foi removida. */
    val actorName: Shown.Account?,
    val action: String,
    val target: String,
    val result: String,
    val reason: String,
    val ip: String?,
    val occurrences: Int,
    val lastAt: Instant?,
)

/**
 * Página do histórico, da mais recente para a mais antiga; [next] pede a seguinte. [names] dá o nome das pessoas e dos registros que
 * o alvo ou o motivo citam pelo id, inclusive das pessoas removidas, e o dos perfis já excluídos, que a tela não acha mais no diretório.
 */
data class AuditPage(val entries: List<AuditEntry>, val next: Long?, val names: Map<UUID, Shown> = emptyMap()) {
    companion object {
        const val ENTRIES = 50

        /** A página das [rows], lidas com uma linha a mais que [ENTRIES]: se ela vier, há outra página. */
        fun of(rows: List<AuditEntry>): AuditPage {
            val entries = rows.take(ENTRIES)
            return AuditPage(entries, if (rows.size > ENTRIES) entries.last().id else null)
        }
    }
}

private val CITED_ID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

/** Os ids citados no alvo e no motivo das [entries]. */
fun citedIds(entries: List<AuditEntry>): Set<UUID> =
    entries.flatMap { entry -> CITED_ID.findAll(entry.target + " " + entry.reason).map { UUID.fromString(it.value) } }.toSet()

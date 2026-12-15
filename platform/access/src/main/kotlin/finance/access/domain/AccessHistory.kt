package finance.access.domain

import finance.shared.kernel.Shown
import java.time.Instant
import java.util.UUID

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
 * Página do histórico, da mais recente para a mais antiga; [next] pede a seguinte. [names] dá o nome das pessoas que o alvo
 * ou o motivo citam pelo id, inclusive as removidas, e o dos perfis já excluídos, que a tela não acha mais no diretório.
 */
data class AuditPage(val entries: List<AuditEntry>, val next: Long?, val names: Map<String, Shown> = emptyMap())

private val CITED_ID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

/** Os ids citados no alvo e no motivo das [entries]. */
fun citedIds(entries: List<AuditEntry>): Set<UUID> =
    entries.flatMap { entry -> CITED_ID.findAll(entry.target + " " + entry.reason).map { UUID.fromString(it.value) } }.toSet()

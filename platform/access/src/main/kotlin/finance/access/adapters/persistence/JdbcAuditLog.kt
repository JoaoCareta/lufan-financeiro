package finance.access.adapters.persistence

import finance.access.application.AuditLog
import finance.access.domain.AuditEntry
import finance.shared.adapters.persistence.IN_CHUNK
import finance.shared.adapters.persistence.one
import finance.shared.adapters.persistence.placeholders
import finance.shared.kernel.Actor
import finance.shared.kernel.CompanyId
import finance.shared.kernel.GroupId
import finance.shared.kernel.Keyed
import finance.shared.kernel.Shown
import finance.shared.web.ClientAddress
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

@Repository
class JdbcAuditLog(private val db: JdbcTemplate) : AuditLog {
    private val copy = LoggerFactory.getLogger("finance.audit")

    /**
     * O grupo é o da empresa do alvo e, sem empresa, o da conta. A empresa que não existe fica só no texto do alvo. O nome só
     * entra quando a conta é do mesmo grupo: a negativa de alguém de outro cliente não mostra a esta empresa quem ele é.
     */
    override fun record(actor: Actor, action: Keyed, target: String, result: String, reason: String) {
        val correlation = UUID.randomUUID()
        db.update(
            """insert into access_audit(actor,issuer,actor_name,group_id,company_id,action,target,result,reason,ip,correlation)
                select ?,?,if(a.group_id=coalesce(c.group_id,a.group_id),a.name,null),coalesce(c.group_id,a.group_id),c.id,?,?,?,?,?,?
                from (select 1) one left join account a on a.issuer=? and a.subject=?
                left join company c on c.id=substring_index(?,'/',1)""",
            actor.subject,
            actor.issuer,
            action.key,
            target,
            result,
            reason,
            ClientAddress.current(),
            correlation,
            actor.issuer,
            actor.subject,
            target,
        )
        // O log pode sair do servidor e aponta a linha pela correlação. Nenhum texto do pedido entra nele: uma quebra de
        // linha digitada viraria uma linha falsa.
        copy.info("audit correlation={} action={} result={}", correlation, action.key, result)
    }

    /** Lê só as linhas do [actor], pelo índice do autor, e só quando o cadastro a excluir não está mais na empresa. */
    override fun recorded(actor: Actor, action: Keyed, target: String) = db.one(
        "select exists(select 1 from access_audit where actor=? and issuer=? and action=? and target=? and result='allowed')",
        Boolean::class.java,
        actor.subject,
        actor.issuer,
        action.key,
        target,
    )

    /**
     * A busca não bloqueia, porque outro comando pode ter linhas do histórico ainda abertas.
     * ponytail: duas negativas simultâneas podem abrir duas linhas na mesma janela; a soma só evita a enxurrada.
     */
    override fun countDenial(actor: Actor, action: Keyed, target: String, window: Duration): Boolean {
        val latest = db.query(
            """select id from access_audit where actor=? and occurred_at>=utc_timestamp(6)-interval ? second
                and result='denied' and issuer=? and action=? and target=? order by id desc limit 1""",
            { row, _ -> row.getLong(1) },
            actor.subject,
            window.seconds,
            actor.issuer,
            action.key,
            target,
        ).firstOrNull() ?: return false
        return db.update("update access_audit set occurrences=occurrences+1,last_at=utc_timestamp(6) where id=?", latest) == 1
    }

    /** Duas buscas, a da empresa e a do grupo sem empresa, cada uma no próprio índice e só até o limite; a página sai das duas. */
    override fun history(group: GroupId, company: CompanyId, before: Long?, limit: Int): List<AuditEntry> {
        val below = before ?: Long.MAX_VALUE
        return db.query(
            """select e.id,e.occurred_at,e.last_at,e.actor_name,coalesce(d.removed,false) as removed,e.action,e.target,e.result,e.reason,
                e.ip,e.occurrences from (
                    (select id from access_audit where company_id=? and id<? order by id desc limit ?)
                    union all
                    (select id from access_audit where group_id=? and company_id is null and id<? order by id desc limit ?)
                    order by id desc limit ?
                ) page join access_audit e on e.id=page.id
                left join account_display d on d.issuer=e.issuer and d.subject=e.actor order by e.id desc""",
            { row, _ ->
                AuditEntry(
                    row.getLong("id"),
                    row.getObject("occurred_at", LocalDateTime::class.java).toInstant(ZoneOffset.UTC),
                    row.getString("actor_name")?.let { Shown.Account(it, row.getBoolean("removed")) },
                    row.getString("action"),
                    row.getString("target"),
                    row.getString("result"),
                    row.getString("reason"),
                    row.getString("ip"),
                    row.getInt("occurrences"),
                    row.getObject("last_at", LocalDateTime::class.java)?.toInstant(ZoneOffset.UTC),
                )
            },
            company.value,
            below,
            limit,
            group.value,
            below,
            limit,
            limit,
        )
    }

    override fun removedProfiles(company: CompanyId, ids: Set<UUID>): Map<UUID, String> = ids.chunked(IN_CHUNK).flatMap { chunk ->
        db.query(
            """select record_id,json_value(snapshot,'$.name') from removed_record
                where company_id=? and kind='profile' and record_id in (${placeholders(chunk)})""",
            { row, _ -> row.getObject(1, UUID::class.java) to row.getString(2) },
            company.value,
            *chunk.toTypedArray(),
        )
    }.toMap()
}

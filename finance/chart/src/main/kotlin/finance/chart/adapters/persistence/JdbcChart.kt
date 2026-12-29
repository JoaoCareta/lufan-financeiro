package finance.chart.adapters.persistence

import finance.chart.api.ChartAccountId
import finance.chart.application.ChartRepository
import finance.chart.domain.AccountDetails
import finance.chart.domain.Chart
import finance.chart.domain.ChartAccount
import finance.chart.domain.ChartCode
import finance.chart.domain.ChartGroup
import finance.chart.domain.ChartName
import finance.shared.adapters.persistence.ALPHABETICAL
import finance.shared.adapters.persistence.rehydrated
import finance.shared.kernel.CompanyId
import finance.shared.kernel.stored
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
class JdbcChart(private val db: JdbcTemplate) : ChartRepository {
    /** As contas antes dos grupos: nenhum grupo é excluído, e assim o de toda conta lida está entre eles, mesmo sem a trava. */
    override fun chart(company: CompanyId): Chart {
        val accounts = db.query("$ACCOUNTS order by code is null,code,name $ALPHABETICAL,id", ACCOUNT, company.value)
        val groups = db.query("$GROUPS order by nature,name $ALPHABETICAL,id", GROUP, company.value)
        return Chart(groups, accounts)
    }

    override fun groupCreatedBy(company: CompanyId, request: UUID): ChartGroup? =
        db.query("$GROUPS and request_id=?", GROUP, company.value, request).firstOrNull()

    override fun accountCreatedBy(company: CompanyId, request: UUID): ChartAccount? =
        db.query("$ACCOUNTS and request_id=?", ACCOUNT, company.value, request).firstOrNull()

    override fun create(company: CompanyId, group: ChartGroup, request: UUID) {
        db.update(
            "insert into chart_group(company_id,id,nature,name,active,revision,request_id) values(?,?,?,?,?,?,?)",
            company.value,
            group.id,
            group.nature.key,
            group.name.text,
            group.active,
            group.revision,
            request,
        )
    }

    override fun create(company: CompanyId, account: ChartAccount, request: UUID) {
        db.update(
            "insert into chart_account(company_id,id,group_id,code,name,active,revision,request_id) values(?,?,?,?,?,?,?,?)",
            company.value,
            account.id.value,
            account.group,
            account.code?.text,
            account.name.text,
            account.active,
            account.revision,
            request,
        )
    }

    override fun update(company: CompanyId, group: ChartGroup) {
        db.update(
            "update chart_group set name=?,active=?,revision=? where company_id=? and id=?",
            group.name.text,
            group.active,
            group.revision,
            company.value,
            group.id,
        )
    }

    override fun update(company: CompanyId, account: ChartAccount) {
        db.update(
            "update chart_account set group_id=?,code=?,name=?,active=?,revision=? where company_id=? and id=?",
            account.group,
            account.code?.text,
            account.name.text,
            account.active,
            account.revision,
            company.value,
            account.id.value,
        )
    }
}

private const val GROUPS = "select id,nature,name,active,revision from chart_group where company_id=?"

private const val ACCOUNTS = "select id,group_id,code,name,active,revision from chart_account where company_id=?"

private val GROUP = RowMapper { row, _ ->
    val id = row.getObject(1, UUID::class.java)
    rehydrated(id) {
        ChartGroup.stored(id, stored(row.getString(2)), ChartName.of(row.getString(3)), row.getBoolean(4), row.getInt(5))
    }
}

private val ACCOUNT = RowMapper { row, _ ->
    val id = row.getObject(1, UUID::class.java)
    rehydrated(id) {
        ChartAccount.stored(
            ChartAccountId(id),
            AccountDetails(row.getObject(2, UUID::class.java), ChartCode.optional(row.getString(3)), ChartName.of(row.getString(4))),
            row.getBoolean(5),
            row.getInt(6),
        )
    }
}

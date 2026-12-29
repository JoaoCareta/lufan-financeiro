package finance.chart.adapters.web

import finance.access.api.CompanyAccess
import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.api.Permission
import finance.access.api.RequiresAction
import finance.chart.api.ChartAccountId
import finance.chart.application.ChartAccountView
import finance.chart.application.ChartCommands
import finance.chart.application.ChartGroupView
import finance.chart.application.ChartQuery
import finance.chart.application.ChartView
import finance.chart.domain.ChartName
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** O plano de contas da empresa. Nenhum grupo e nenhuma conta são excluídos: o que deixa de ser usado fica inativo. */
@RestController
@RequestMapping("/api/companies/{company}/chart")
@CompanyRoutes(CompanyModule.CHART)
class ChartController(private val query: ChartQuery, private val commands: ChartCommands) {
    @RequiresAction(Permission.CHART_OPEN)
    @GetMapping
    fun chart(access: CompanyAccess): ChartView = query.chart(access)

    @RequiresAction(Permission.CHART_WRITE)
    @PostMapping("/groups")
    fun registerGroup(access: CompanyAccess, @RequestBody body: NewGroup): ChartGroupView =
        commands.registerGroup(access, body.requestId, body.nature, ChartName.of(body.name))

    @RequiresAction(Permission.CHART_WRITE)
    @PutMapping("/groups/{id}")
    fun editGroup(access: CompanyAccess, @PathVariable id: UUID, @RequestBody body: EditedGroup): ChartGroupView =
        commands.editGroup(access, id, body.edit())

    @RequiresAction(Permission.CHART_WRITE)
    @PostMapping("/accounts")
    fun registerAccount(access: CompanyAccess, @RequestBody body: NewAccount): ChartAccountView =
        commands.registerAccount(access, body.requestId, body.details())

    @RequiresAction(Permission.CHART_WRITE)
    @PutMapping("/accounts/{id}")
    fun editAccount(access: CompanyAccess, @PathVariable id: UUID, @RequestBody body: EditedAccount): ChartAccountView =
        commands.editAccount(access, ChartAccountId(id), body.edit())
}

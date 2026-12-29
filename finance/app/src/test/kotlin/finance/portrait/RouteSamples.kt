package finance.portrait

import finance.Demo
import java.util.UUID

/** O que cada rota que aponta um registro precisa para ser chamada, vindo do `seed/demo`. */
object RouteSamples {
    /** Uma empresa de cada grupo: os retratos mostram também a negativa entre os dois clientes. */
    val companies = listOf(Demo.COMPANY, Demo.OTHER_COMPANY)

    /** Rotas fora da varredura, com o motivo. */
    val skipped = mapOf(
        "* /error" to "página de erro do Spring Boot: o servlet encaminha a falha para ela, ninguém a chama direto",
    )

    /**
     * O valor de cada variável do caminho, menos a empresa: um registro de [Demo.COMPANY], que responde 200 a quem pode ver. A
     * rota que grava tem também o [body], que a validação aceita, com o campo protegido preenchido, quando há um.
     */
    private class Sample(val values: Map<String, String>, val body: String? = null)

    private val samples = mapOf(
        "/api/companies/{company}/administration/people/{id}" to Sample(
            mapOf("id" to Demo.reader.toString()),
            """{"name":"Intrusa","login":"intrusa","email":"","temporaryPassword":null,"administrator":false,"profileId":null,""" +
                """"rules":[],"revision":1}""",
        ),
        "/api/companies/{company}/administration/profiles/{id}" to Sample(
            mapOf("id" to Demo.profile.toString()),
            """{"name":"Intruso","description":"","rights":["parties.open"],"revision":1}""",
        ),
        "/api/companies/{company}/parties" to Sample(
            emptyMap(),
            """{"requestId":"00000000-0000-4000-8000-000000000299","name":"Intrusa","roles":["customer"],"document":null,""" +
                """"email":"intrusa@exemplo.test","phone":null,"address":null}""",
        ),
        "/api/companies/{company}/parties/{id}" to Sample(
            mapOf("id" to Demo.party.toString()),
            """{"name":"Intrusa","roles":["customer"],"document":null,""" +
                """"email":"intrusa@exemplo.test","phone":null,"address":null,"active":true,"revision":1}""",
        ),
        "/api/companies/{company}/chart" to Sample(emptyMap()),
        "/api/companies/{company}/chart/groups" to Sample(
            emptyMap(),
            """{"requestId":"00000000-0000-4000-8000-000000000399","nature":"expense","name":"Intruso"}""",
        ),
        "/api/companies/{company}/chart/groups/{id}" to Sample(
            mapOf("id" to Demo.chartGroup.toString()),
            """{"name":"Intruso","active":true,"revision":1}""",
        ),
        "/api/companies/{company}/chart/accounts" to Sample(
            emptyMap(),
            """{"requestId":"00000000-0000-4000-8000-000000000399","groupId":"${Demo.chartGroup}","code":null,"name":"Intrusa"}""",
        ),
        "/api/companies/{company}/chart/accounts/{id}" to Sample(
            mapOf("id" to Demo.chartAccount.toString()),
            """{"groupId":"${Demo.chartGroup}","code":"INT-1","name":"Intrusa","active":true,"revision":1}""",
        ),
        "/api/companies/{company}/treasury/accounts" to Sample(
            emptyMap(),
            """{"requestId":"00000000-0000-4000-8000-000000000499","name":"Intrusa","kind":"cash","bank":null,"branch":null,""" +
                """"accountNumber":null,"openedOn":"2026-10-01","opening":"10.00","overdrawn":false}""",
        ),
        "/api/companies/{company}/treasury/accounts/{id}" to Sample(
            mapOf("id" to Demo.financialAccount.toString()),
            """{"name":"Conta Intrusa","kind":"bank","bank":"Banco Intruso","branch":null,"accountNumber":null,"openedOn":"2026-10-01",""" +
                """"opening":"10.00","overdrawn":true,"active":true,"revision":1}""",
        ),
        "/api/companies/{company}/treasury/accounts/{id}/statement" to Sample(mapOf("id" to Demo.financialAccount.toString())),
        "/api/companies/{company}/treasury/transfers" to Sample(
            emptyMap(),
            """{"requestId":"00000000-0000-4000-8000-000000000499","fromAccountId":"${Demo.financialAccount}",""" +
                """"toAccountId":"${Demo.cashAccount}","date":"2026-11-28","amount":"10.00","description":"Intrusa"}""",
        ),
        "/api/companies/{company}/treasury/transfers/{id}/reversal" to Sample(
            mapOf("id" to Demo.transfer.toString()),
            """{"requestId":"00000000-0000-4000-8000-000000000498","date":"2026-11-28"}""",
        ),
        "/api/companies/{company}/reports/income-statement" to Sample(emptyMap()),
        "/api/companies/{company}/reports/cash-flow" to Sample(emptyMap()),
        "/api/companies/{company}/reports/dashboard" to Sample(emptyMap()),
    ) + titles("payables", Demo.payable, Demo.party, Demo.expenseAccount) +
        titles("receivables", Demo.receivable, Demo.customer, Demo.chartAccount) +
        settlements("payables", Demo.payable, Demo.settledPayable, Demo.payableSettlement) +
        settlements("receivables", Demo.receivable, Demo.settledReceivable, Demo.receivableSettlement)

    /** As rotas de títulos são as mesmas nas duas naturezas: muda o que cada uma cita. */
    private fun titles(module: String, title: UUID, party: UUID, account: UUID): Map<String, Sample> {
        val path = "/api/companies/{company}/$module"
        val id = mapOf("id" to title.toString())
        val details = """"partyId":"$party","accountId":"$account","description":"Intruso","document":null,"note":null,""" +
            """"competence":"2026-11","dueDate":"2026-11-30","amount":"10.00""""
        return mapOf(
            path to Sample(emptyMap(), """{"requestId":"00000000-0000-4000-8000-000000000599","installments":1,$details}"""),
            "$path/{id}" to Sample(id, """{$details,"revision":1}"""),
            "$path/{id}/cancellation" to Sample(id, """{"reason":"Intruso","revision":1}"""),
        )
    }

    /** Liquidar o título [open] e estornar a liquidação [settlement], que é do [settled]. */
    private fun settlements(module: String, open: UUID, settled: UUID, settlement: UUID): Map<String, Sample> {
        val path = "/api/companies/{company}/$module/{id}/settlements"
        return mapOf(
            path to Sample(
                mapOf("id" to open.toString()),
                """{"requestId":"00000000-0000-4000-8000-000000000598","date":"2026-11-30","principal":"10.00","interest":"0",""" +
                    """"fine":"0","discount":"0","accountId":"${Demo.financialAccount}","method":"pix"}""",
            ),
            "$path/{settlement}/reversal" to Sample(
                mapOf("id" to settled.toString(), "settlement" to settlement.toString()),
                """{"requestId":"00000000-0000-4000-8000-000000000597","date":"2026-11-28","reason":"Intruso"}""",
            ),
        )
    }

    private val variable = Regex("""\{(\w+)}""")

    private fun variables(path: String) = variable.findAll(path).map { it.groupValues[1] }.filter { it != "company" }.toSet()

    /** Se o caminho tem variável além da empresa, ou seja, se aponta um registro. */
    fun pointsToARecord(path: String) = variables(path).isNotEmpty()

    /** Os caminhos que não têm aqui exatamente as variáveis deles: uma rota nova pede a amostra dela, com qualquer nome de variável. */
    fun missing(paths: Collection<String>): List<String> =
        paths.filter { variables(it) != samples[it]?.values.orEmpty().keys } + (samples.keys - paths.toSet())

    /** O corpo de exemplo da rota que grava; a que só lê ou exclui não tem corpo. */
    fun body(method: String, path: String): String? = if (method !in setOf("POST", "PUT", "PATCH")) {
        null
    } else {
        checkNotNull(samples[path]?.body) { "$method $path grava: dê em RouteSamples um corpo que a validação aceite" }
    }

    /** O caminho com a [company] e as amostras no lugar das variáveis. Com [id], ele fica no lugar do registro de exemplo. */
    fun fill(path: String, company: String?, id: String? = null): String = variable.replace(path) { match ->
        val name = match.groupValues[1]
        if (name == "company") checkNotNull(company) else id.takeIf { name == "id" } ?: samples.getValue(path).values.getValue(name)
    }
}

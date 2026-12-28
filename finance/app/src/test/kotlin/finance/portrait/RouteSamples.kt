package finance.portrait

import finance.Demo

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
    )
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

    /** O caminho com a [company] e as amostras no lugar das variáveis. */
    fun fill(path: String, company: String?): String = variable.replace(path) { match ->
        val name = match.groupValues[1]
        if (name == "company") checkNotNull(company) else samples.getValue(path).values.getValue(name)
    }
}

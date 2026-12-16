package finance.portrait

import finance.Demo

/** Valores das variáveis de caminho das rotas, vindos do `seed/demo`. */
object RouteSamples {
    /** Uma empresa de cada grupo: os retratos mostram também a negativa entre os dois clientes. */
    val companies = listOf(Demo.COMPANY, Demo.OTHER_COMPANY)

    /** Rotas fora da varredura, com o motivo. */
    val skipped = mapOf(
        "* /error" to "página de erro do Spring Boot: o servlet encaminha a falha para ela, ninguém a chama direto",
    )

    /** O valor de cada variável de cada caminho, menos a empresa: registros de [Demo.COMPANY], que respondem 200 a quem pode ver. */
    private val values = mapOf(
        "/api/companies/{company}/administration/people/{id}" to mapOf("id" to Demo.reader.toString()),
        "/api/companies/{company}/administration/profiles/{id}" to mapOf("id" to Demo.profile.toString()),
        "/api/companies/{company}/parties/{id}" to mapOf("id" to Demo.party.toString()),
    )
    private val variable = Regex("""\{(\w+)}""")

    private fun variables(path: String) = variable.findAll(path).map { it.groupValues[1] }.filter { it != "company" }.toSet()

    /** Se o caminho tem variável além da empresa, ou seja, se aponta um registro. */
    fun pointsToARecord(path: String) = variables(path).isNotEmpty()

    /** Os caminhos que não têm aqui exatamente as variáveis deles: uma rota nova pede a amostra dela, com qualquer nome de variável. */
    fun missing(paths: Collection<String>): List<String> =
        paths.filter { variables(it) != values[it].orEmpty().keys } + (values.keys - paths.toSet())

    /** O caminho com a [company] e as amostras no lugar das variáveis. */
    fun fill(path: String, company: String?): String = variable.replace(path) { match ->
        val name = match.groupValues[1]
        if (name == "company") checkNotNull(company) else values.getValue(path).getValue(name)
    }
}

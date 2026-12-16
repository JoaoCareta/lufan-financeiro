package finance.portrait

import finance.Demo

/** Valores das variáveis de caminho da varredura HTTP, vindos do `seed/demo`. */
object RouteSamples {
    /** Uma empresa de cada grupo: os retratos mostram também a negativa entre os dois clientes. */
    val companies = listOf(Demo.COMPANY, Demo.OTHER_COMPANY)

    /** Nas rotas de pessoa, a conta que só consulta; nas de perfil, um id sem registro. */
    val values = mapOf("id" to Demo.reader.toString())

    /** Rotas fora da varredura, com o motivo. */
    val skipped = mapOf(
        "* /error" to "página de erro do Spring Boot: o servlet encaminha a falha para ela, ninguém a chama direto",
    )
}

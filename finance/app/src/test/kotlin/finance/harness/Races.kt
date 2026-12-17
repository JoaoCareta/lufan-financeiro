package finance.harness

/**
 * As rotas de comando que um teste `@Tag("concurrency")` faz correr juntas, escritas como no `openapi.json`
 * (`PUT /api/companies/{company}/administration/people/{id}`). Toda rota de comando precisa de uma.
 */
@Target(AnnotationTarget.FUNCTION)
annotation class Races(vararg val routes: String)

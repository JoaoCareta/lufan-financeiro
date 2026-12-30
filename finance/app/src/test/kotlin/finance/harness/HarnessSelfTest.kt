package finance.harness

import com.tngtech.archunit.core.importer.ClassFileImporter
import finance.BoundariesTest
import finance.LedgerTest
import finance.MigrationLayoutTest
import finance.PermissionKeysTest
import finance.ProtectedFieldsTest
import finance.RecentUpgradeTest
import finance.TableOwnershipTest
import finance.VocabularyTest
import finance.access.adapters.persistence.JdbcLoopFixture
import finance.access.api.CycleBackFixture
import finance.access.application.AdministrationFixture
import finance.access.application.JdbcFixture
import finance.access.application.LoopFixture
import finance.access.application.RouteFixture
import finance.access.domain.TransactionalFixture
import finance.access.domain.UnkeyedFixture
import finance.access.domain.WholeTransactionalFixture
import finance.reports.adapters.web.ReportsFixture
import finance.sample.LooseFixture
import finance.sample.adapters.persistence.JdbcReadFixture
import finance.sample.adapters.web.ReadsFixture
import finance.sample.adapters.web.WritingInterceptorFixture
import finance.sample.api.ReceiptStatusFixture
import finance.sample.application.CycleFixture
import finance.sample.application.LeakFixture
import finance.sample.application.ReadQueriesFixture
import finance.sample.application.ReadRepositoryFixture
import finance.sample.application.WholeReadQueriesFixture
import finance.sample.domain.SettlementPartFixture
import finance.sample.domain.TitleStatusFixture
import finance.shared.adapters.persistence.SchemaModule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * Prova negativa de cada regra do harness: a regra recebe um exemplo ruim e precisa reprová-lo, citando o exemplo. Uma
 * regra que passa calada sobre o que deveria barrar (filtro errado, pacote que mudou) aparece aqui, não em produção.
 * As classes `*Fixture` ficam em `src/test`, fora da varredura do código real (`DoNotIncludeTests`).
 */
@Tag("architecture")
class HarnessSelfTest {
    @TempDir lateinit var dir: File

    private fun classes(vararg types: Class<*>) = ClassFileImporter().importClasses(types.toList())

    private fun file(name: String, text: String) = dir.resolve(name).apply {
        parentFile.mkdirs()
        writeText(text)
    }

    private fun assertCites(example: String, violations: List<String>) =
        assertTrue(violations.any { example in it }, "A regra não citou $example: $violations")

    /** Nenhuma lista cita o contexto `sample`: a regra o descobre pelo pacote, esteja a classe numa camada ou solta. */
    @Test fun contextsSeeEachOtherOnlyThroughTheirApi() {
        val violations = BoundariesTest.contextsSeeEachOtherOnlyThroughTheirApi(
            classes(LeakFixture::class.java, LooseFixture::class.java),
        )
        assertCites("LeakFixture", violations)
        assertCites("LooseFixture", violations)
    }

    @Test fun contextsHaveNoCycles() = assertCites(
        "CycleBackFixture",
        BoundariesTest.contextsHaveNoCycles(classes(CycleFixture::class.java, CycleBackFixture::class.java)),
    )

    /** Um exemplo por camada (domínio, aplicação e `api`), e a classe que não está em nenhuma. */
    @Test fun layersPointInward() {
        val violations = BoundariesTest.layersPointInward(
            classes(
                TransactionalFixture::class.java,
                JdbcFixture::class.java,
                CycleBackFixture::class.java,
                LooseFixture::class.java,
            ),
        )
        for (example in listOf("TransactionalFixture", "JdbcFixture", "CycleBackFixture", "LooseFixture")) assertCites(example, violations)
    }

    @Test fun transactionsBelongToUseCases() {
        val violations = BoundariesTest.transactionsBelongToUseCases(
            classes(TransactionalFixture::class.java, WholeTransactionalFixture::class.java),
        )
        assertCites(".TransactionalFixture.run()", violations)
        assertCites(".WholeTransactionalFixture", violations)
    }

    @Test fun aRequestHoldsOneConnection() {
        val text = """
            package finance.access.application

            /** Citar `REQUIRES_NEW` no KDoc não conta. */
            @Transactional(propagation = Propagation.REQUIRES_NEW)
            fun own() = Unit
            @Transactional(propagation = Propagation.NESTED)
            fun part() = Unit
            @Transactional(propagation = Propagation.NOT_SUPPORTED)
            fun outside() = Unit
            val template = TransactionDefinition.PROPAGATION_REQUIRES_NEW
            @Transactional(propagation = Propagation.MANDATORY)
            fun joined() = Unit
        """.trimIndent()
        val why = "um pedido nunca segura uma conexão enquanto pede outra"
        assertEquals(
            listOf(
                "ConnectionFixture.kt: @Transactional(propagation = Propagation.REQUIRES_NEW): $why",
                "ConnectionFixture.kt: @Transactional(propagation = Propagation.NESTED): $why",
                "ConnectionFixture.kt: @Transactional(propagation = Propagation.NOT_SUPPORTED): $why",
                "ConnectionFixture.kt: val template = TransactionDefinition.PROPAGATION_REQUIRES_NEW: $why",
            ),
            BoundariesTest.aRequestHoldsOneConnection(listOf(file("ConnectionFixture.kt", text))),
        )
    }

    @Test fun sqlStaysInPersistenceAdapters() =
        assertCites("JdbcFixture", BoundariesTest.sqlStaysInPersistenceAdapters(classes(JdbcFixture::class.java)))

    /** Um exemplo por parte: o controller fora do adaptador web, a resposta HTTP lançada e o token lido. */
    @Test fun httpStaysInWebAdapters() {
        val violations = BoundariesTest.httpStaysInWebAdapters(classes(RouteFixture::class.java))
        for (part in listOf(
            "RouteFixture> does not reside",
            "ResponseStatusException",
            "security.oauth2.jwt.Jwt",
        )) {
            assertCites(part, violations)
        }
    }

    @Test fun enumsCarryAStableKey() = assertCites(
        "UnkeyedFixture",
        BoundariesTest.enumsCarryAStableKey(classes(UnkeyedFixture::class.java)),
    )

    @Test fun routesReceiveEnumKeysAsText() =
        assertCites("RouteFixture", BoundariesTest.routesReceiveEnumKeysAsText(classes(RouteFixture::class.java)))

    /** O comando é achado pela transação, com a classe de qualquer nome; sem achar nenhum, a regra também reprova. */
    @Test fun administrationCommandsCloseThroughTheGate() {
        val violations = BoundariesTest.administrationCommandsCloseThroughTheGate(
            classes(AdministrationFixture.UngatedFixture::class.java, AdministrationFixture.WholeUngatedFixture::class.java),
        )
        assertCites("\$UngatedFixture.rename()", violations)
        assertCites("\$WholeUngatedFixture.rename()", violations)
        assertCites("Nenhum comando", BoundariesTest.administrationCommandsCloseThroughTheGate(classes(JdbcFixture::class.java)))
    }

    @Test fun onlyTheGatePublishesAccessFacts() = assertCites(
        "PublisherFixture",
        BoundariesTest.onlyTheGatePublishesAccessFacts(classes(AdministrationFixture.PublisherFixture::class.java)),
    )

    @Test fun everyRouteDeclaresItsAuthorization() {
        val violations = BoundariesTest.everyRouteDeclaresItsAuthorization(classes(RouteFixture::class.java))
        assertCites("RouteFixture.list(finance.access.domain.UnkeyedFixture) sem autorização: ponha `@RequiresAction`", violations)
        assertTrue(violations.none { "gated" in it }, "A autorização dentro de uma lambda não foi vista: $violations")
        assertCites("rotas públicas []; permitAll", violations)
    }

    /** O tipo sem o campo, o campo que pode ser nulo, o em texto e a lista solta são citados; o relatório que diz o regime e a rota de outro contexto, não. */
    @Test fun reportsNameTheirRegime() {
        val violations = BoundariesTest.reportsNameTheirRegime(classes(ReportsFixture::class.java, ReadsFixture::class.java))
        val why = "a resposta de um relatório diz o regime: `regime: Regime`"
        val fixture = "finance.reports.adapters.web.ReportsFixture"
        assertEquals(listOf("list", "nameless", "nullable", "text").map { "$fixture.$it(): $why" }, violations.sorted())
    }

    @Test fun companyRoutesDeclareTheirModule() {
        assertCites("RouteFixture", BoundariesTest.companyRoutesDeclareTheirModule(classes(RouteFixture::class.java)))
        assertCites("módulo parties", BoundariesTest.companyRoutesDeclareTheirModule(classes(JdbcFixture::class.java), emptyList()))
    }

    @Test fun companyTravelsAsCompanyId() {
        val text = "fun load(company: String) = company\ndata class WorkCompany(val id: String)\nfun publish(actor: String) = actor\n" +
            "data class CompanyTotals(\n    val name: String,\n    val id: String,\n)\ninterface AnyCompany {\n    val id: String?\n}\n" +
            "data class CompanyRow(val id: CompanyId, val label: String)\ndata class Person(val id: String)\n"
        val violations = BoundariesTest.companyTravelsAsCompanyId(listOf(file("CompanyFixture.kt", text)))
        assertCites("CompanyFixture.kt:1", violations)
        assertEquals(
            listOf("WorkCompany", "CompanyTotals", "AnyCompany").map { "CompanyFixture.kt: $it.id é String" },
            violations.filter { ".id é" in it },
        )
        assertCites("CompanyFixture.kt: fun publish(actor: String)", violations)
    }

    @Test fun screenTextStaysOutOfTheBack() {
        val text = """
            package finance.access.domain

            /** Um rótulo " (Removido)" citado no KDoc não conta. */
            val cap = "até R$ 1 bilhão"
            val rate = "${'$'}{points}% ao mês"
            val gone = name + " (Removido)"
            val series = names.joinToString(", ")
            val link = "https://example.com/a%20b"
            val field = Shown.Plain("Vencimento")
            val name = Shown.Plain(party.name)
        """.trimIndent()
        assertEquals(
            listOf(
                "ScreenFixture.kt: \"até R$ 1 bilhão\"",
                "ScreenFixture.kt: \"${'$'}{points}% ao mês\"",
                "ScreenFixture.kt: \" (Removido)\"",
                "ScreenFixture.kt: val field = Shown.Plain(\"Vencimento\")",
                "ScreenFixture.kt: val series = names.joinToString(\", \")",
            ),
            BoundariesTest.screenTextStaysOutOfTheBack(listOf(file("ScreenFixture.kt", text))),
        )
    }

    /** Um contrato sem nada errado, num repositório dentro de outro `src`: as regras dos contratos reprovam sem achar nenhum. */
    private fun plainContract() = file("src/finance/plain-api/src/main/kotlin/Plain.kt", "package finance.plain.api\n")

    @Test fun moneyTravelsTypedInContracts() {
        val text = "data class Terms(val total: BigDecimal?, val fine: Long?, val openBalance: String, val parts: Long)\n"
        val violations = BoundariesTest.moneyTravelsTypedInContracts(listOf(file("finance/sample-api/src/main/kotlin/Terms.kt", text)))
        assertEquals(listOf("Terms.kt: ${text.trim()}"), violations)
        val domain = file("finance/sample/src/main/kotlin/T.kt", "package finance.sample.domain\n\n$text")
        assertEquals(listOf("T.kt: ${text.trim()}"), BoundariesTest.moneyTravelsTypedInContracts(listOf(domain, plainContract())))
        // O corpo de requisição traz o texto digitado, que o domínio confere.
        val settlement =
            "package finance.sample.domain\n\ndata class Settlement(\n    val interest: String,\n    val discount: String?,\n" +
                "    val total: Money,\n)\n\ndata class Typed(\n    val amount: String,\n    val fine: String = \"0\",\n)\n"
        val web = "package finance.sample.adapters.web\n\nfun settle(@RequestBody input: Typed) = input\n"
        assertEquals(
            listOf("Settlement.kt: val interest: String,", "Settlement.kt: val discount: String?,"),
            BoundariesTest.moneyTravelsTypedInContracts(
                listOf(
                    file("finance/sample/src/main/kotlin/Settlement.kt", settlement),
                    file("finance/sample/src/main/kotlin/Web.kt", web),
                    plainContract(),
                ),
            ),
        )
        val result = "interface Balances {\n    fun openBalance(party: UUID): BigDecimal?\n" +
            "    fun balances(ids: Set<UUID>): Map<UUID, Money>\n}\n"
        assertEquals(
            listOf("Balances.kt: fun openBalance(party: UUID): BigDecimal?"),
            BoundariesTest.moneyTravelsTypedInContracts(listOf(file("finance/sample-api/src/main/kotlin/Balances.kt", result))),
        )
        val response = "package finance.sample.application\n\ndata class Terms(val amount: String?, val parts: Long?)\n" +
            "fun close(totalAmount: String?) = 1\n"
        assertEquals(
            listOf("Terms.kt: data class Terms(val amount: String?, val parts: Long?)"),
            BoundariesTest.moneyTravelsTypedInContracts(listOf(file("finance/sample/src/main/kotlin/Terms.kt", response), plainContract())),
        )
    }

    /** No contrato, nenhum `BigDecimal`, nem dentro de um genérico. */
    @Test fun decimalsTravelTypedInContracts() {
        val text = "data class Share(val part: BigDecimal)\n" +
            "fun interface Shares {\n    fun shares(ids: Set<UUID>): Map<UUID, BigDecimal>\n}\n" +
            "data class Window(val totals: Map<UUID, Money>, val days: Int)\n"
        val violations = listOf(
            "Line.kt: data class Share(val part: BigDecimal)",
            "Line.kt: fun shares(ids: Set<UUID>): Map<UUID, BigDecimal>",
        )
        val contract = listOf(file("finance/sample-api/src/main/kotlin/Line.kt", text))
        assertEquals(violations, BoundariesTest.decimalsTravelTypedInContracts(contract))
        // Dentro do módulo, fora do contrato, a conta continua em BigDecimal.
        val inside = file("finance/sample/src/main/kotlin/Line.kt", text)
        assertEquals(emptyList<String>(), BoundariesTest.decimalsTravelTypedInContracts(listOf(inside, plainContract())))
        assertThrows<IllegalStateException> { BoundariesTest.decimalsTravelTypedInContracts(listOf(inside)) }
    }

    @Test fun moneyTextLivesInTheKernel() = assertCites(
        "MoneyFixture.kt",
        BoundariesTest.moneyTextLivesInTheKernel(listOf(file("MoneyFixture.kt", """val money = Regex("\\d+(\\.\\d{1,2})?")"""))),
    )

    @Test fun moneyIsRoundedInTheKernel() {
        val text = "fun a(x: BigDecimal) = x.setScale(2, HALF_UP)\n" +
            "fun b(x: BigDecimal, q: BigDecimal) = x.divide(q, 2, RoundingMode.HALF_UP)\n" +
            "fun c(x: BigDecimal) = x.setScale(6, HALF_UP)\n" +
            "fun d(x: BigDecimal, q: BigDecimal) = x.divide(q, 0, RoundingMode.HALF_UP).longValueExact()\n" +
            "fun e(x: BigDecimal, q: BigDecimal) = x.divide(q, 12, HALF_UP)\n"
        assertEquals(
            listOf(
                "Cents.kt: fun a(x: BigDecimal) = x.setScale(2, HALF_UP)",
                "Cents.kt: fun b(x: BigDecimal, q: BigDecimal) = x.divide(q, 2, RoundingMode.HALF_UP)",
                "Cents.kt: fun d(x: BigDecimal, q: BigDecimal) = x.divide(q, 0, RoundingMode.HALF_UP).longValueExact()",
            ),
            BoundariesTest.moneyIsRoundedInTheKernel(listOf(file("finance/sample/src/main/kotlin/Cents.kt", text))),
        )
        val kernel = file("platform/kernel/src/main/kotlin/Values.kt", text)
        assertEquals(emptyList<String>(), BoundariesTest.moneyIsRoundedInTheKernel(listOf(kernel)))
    }

    /** O texto do exemplo é montado aqui: o próprio teste não pode conter o operador que a regra proíbe. */
    @Test fun noNotNullAssertion() {
        val text = listOf("x", "x()", "x[0]", "x { it }").joinToString("") { "val y = $it" + "!".repeat(2) + "\n" }
        assertEquals(
            (1..4).map { "BangFixture.kt:$it: troque o `!!` por `checkNotNull`, com a mensagem, ou por `one(...)` numa consulta" },
            BoundariesTest.noNotNullAssertion(listOf(file("BangFixture.kt", text + "val z = !ready\n"))),
        )
    }

    /** Nenhum motivo libera a anotação, nem o aviso do compilador; citá-la num comentário ou num texto não conta. */
    @Test fun lintIsNeverSilenced() {
        val silenced = listOf(
            "@Suppress(\"CyclomaticComplexMethod\")",
            "@file:Suppress(\"ktlint:standard:max-line-length\")",
            "@Suppress(\"unused\")",
            "@Suppress(\"UNCHECKED_CAST\")",
            "@Suppress(\"NOTHING_TO_INLINE\")",
            "@Suppress(names = [\"all\"])",
            "@SuppressWarnings(\"unchecked\")",
        )
        val text = silenced.joinToString("\n") + "\n// @Suppress(\"unused\")\nval cited = \"@Suppress(1)\"\n"
        val violations = BoundariesTest.lintIsNeverSilenced(listOf(file("LintFixture.kt", text)))
        assertEquals(silenced.size, violations.size, violations.toString())
    }

    /** Reprova a regra sem autoteste, a que tem um de mesmo nome que não a chama e a que o `AGENTS.md` não cita pelo nome inteiro. */
    @Test fun everyRuleHasASelfTest() {
        val rules = """
            @Tag("architecture")
            class RuleTest {
                @Test fun proven() = Unit

                @Test
                @Slow
                fun unproven() = Unit

                @Test fun uncalled() = Unit

                @Test fun unlisted() = Unit
            }
        """.trimIndent()
        val proofs = """
            @Tag("architecture")
            class HarnessSelfTest {
                @Test fun proven() = check(RuleTest.proven(1))

                // RuleTest.uncalled(1)
                @Test fun uncalled() = Unit

                @Test fun unlisted() = check(RuleTest.unlisted(1))
            }
        """.trimIndent()
        val schema = "@Tag(\"rule\")\n@SpringBootTest\nclass SchemaTest {\n    @Test fun unseen() = Unit\n}\n"
        val piece = "@Tag(\"unit\")\nclass PieceTest {\n    @Test fun piece() = Unit\n}\n"
        val guide = "- `proven`: a.\n- `unproven`: b.\n- `uncalled`: c.\n- `unlistedToo` e unlisted.\n"
        assertEquals(
            listOf("RuleTest.kt: unproven", "RuleTest.kt: uncalled", "SchemaTest.kt: unseen") +
                listOf("AGENTS.md não cita unlisted", "AGENTS.md não cita unseen"),
            BoundariesTest.everyRuleHasASelfTest(
                listOf(
                    file("RuleTest.kt", rules),
                    file("SchemaTest.kt", schema),
                    file("HarnessSelfTest.kt", proofs),
                    file("PieceTest.kt", piece),
                ),
                guide,
            ),
        )
    }

    /** A rota que vaza o campo responde igual sem a permissão; a que muda sozinha e a que ninguém alcança não provam nada. */
    @Test fun everyProtectedFieldChangesTheAnswer() {
        val balances = "sem sample.data.balances"
        val violations = ProtectedFieldsTest.everyProtectedFieldChangesTheAnswer(
            listOf(
                ProtectedFieldsTest.Answers("GET /open $balances", """200 {"balance":"1.00"}""", """200 {"balance":"1.00"}""", "200 {}"),
                ProtectedFieldsTest.Answers("GET /denied $balances", "200 {}", "200 {}", "403 "),
                ProtectedFieldsTest.Answers("GET /leak $balances", "200 [1]", "200 [1]", "200 [1]"),
                ProtectedFieldsTest.Answers("GET /clock $balances", "200 [1]", "200 [2]", "200 [3]"),
                ProtectedFieldsTest.Answers("POST /broken $balances", "400 ", "400 ", "403 "),
            ),
        )
        assertEquals(listOf("GET /leak", "GET /clock", "POST /broken"), violations.map { it.substringBefore(" $balances") })
    }

    @Test fun springFreeTestsAreTagged() = assertCites(
        "UntaggedFixture.kt",
        BoundariesTest.springFreeTestsAreTagged(
            listOf(file("UntaggedFixture.kt", "class UntaggedFixture {\n    @Test fun x() = Unit\n}\n")),
        ),
    )

    @Test fun batchesUseInChunk() {
        val text = "package finance.access.adapters.persistence\n\nconst val CHUNK = 500\nval x = ids.chunked(250)\n"
        val violations = BoundariesTest.batchesUseInChunk(listOf(file("ChunkFixture.kt", text)))
        assertCites("ChunkFixture.kt: const val CHUNK", violations)
        assertCites("ChunkFixture.kt: val x = ids.chunked(250)", violations)
    }

    @Test fun noQueryInALoop() {
        val violations = BoundariesTest.noQueryInALoop(classes(LoopFixture::class.java))
        assertCites("LoopFixture.direct lê PersonPolicyRepository.companiesOf num laço", violations)
        assertCites("LoopFixture.indirect lê AccountRepository.person num laço", violations)
        assertCites("LoopFixture.participle lê AuditLog.removedProfiles num laço", violations)
        assertTrue(violations.none { "writes" in it }, "gravar em laço não é leitura: $violations")
    }

    /** No repositório, a leitura JDBC por elemento reprova com qualquer número de linhas; o lote do `chunked` não. */
    @Test fun noQueryInALoopInTheRepository() {
        val violations = BoundariesTest.noQueryInALoop(classes(JdbcLoopFixture::class.java))
        assertCites("JdbcLoopFixture.perRow lê JdbcTemplate.queryForList num laço", violations)
        assertCites("JdbcLoopFixture.counted lê JdbcKt.one num laço", violations)
        assertTrue(violations.none { "batched" in it }, "o lote do IN_CHUNK lê um lote por volta: $violations")
    }

    /** O `@Races` que cita uma rota que o teste nunca chamou reprova, mesmo com a outra rota chamada. */
    @Test fun racesCallTheirRoutes() = assertEquals(
        listOf("DELETE /api/companies/{company}/administration/people/{id}"),
        RaceRoutes.uncalled(
            arrayOf(
                "PUT /api/companies/{company}/administration/people/{id}",
                "DELETE /api/companies/{company}/administration/people/{id}",
            ),
            setOf("PUT /api/companies/{company}/administration/people/{id}", "GET /api/companies/{company}/administration/people/{id}"),
        ),
    )

    /** O comentário de documentação seguido de linha em branco ou de outro reprova; o comum e o colado na declaração, não. */
    @Test fun docsSitOnTheirDeclaration() = assertEquals(
        listOf("DocFixture.kt: Órfão.", "DocFixture.kt: Empilhado.", "DocFixture.kt: Empilhado de novo."),
        BoundariesTest.docsSitOnTheirDeclaration(
            listOf(
                file(
                    "DocFixture.kt",
                    "/* Arquivo. */\r\n\r\n/** Órfão. */\r\n\r\n/** Empilhado. */\n" +
                        "/**\n * Empilhado de novo.\n */\n/** Certo. */\nfun a() = 1\n",
                ),
            ),
        ),
    )

    /** O erro que o kernel já lança, escrito à mão, reprova fora do kernel; o `Invalid` e o próprio kernel, não. */
    @Test fun kernelHelpersAreReused() {
        val text = "package finance.access.application\n\n" +
            "fun a(): Nothing = throw DomainError.NotFound(\"x\")\n" +
            "fun c(): Nothing = throw DomainError.Invalid(\"y\")\n"
        val kernel = "package finance.shared.kernel\n\n" +
            "inline fun notFound(message: () -> String): Nothing = throw DomainError.NotFound(message())\n"
        assertEquals(
            listOf("HelperFixture.kt: fun a(): Nothing = throw DomainError.NotFound(\"x\")"),
            BoundariesTest.kernelHelpersAreReused(listOf(file("HelperFixture.kt", text), file("KernelFixture.kt", kernel))),
        )
    }

    /** A rota que a thread do próprio teste chama (preparação, conferência) não conta como corrida; a de outra thread conta. */
    @Test fun racesCountOnlyOtherThreads() {
        RaceRoutes.begin()
        RaceRoutes.heard("GET /api/companies/{company}/administration/people/{id}")
        Thread { RaceRoutes.heard("PUT /api/companies/{company}/administration/people/{id}") }.apply { start() }.join()
        assertEquals(setOf("PUT /api/companies/{company}/administration/people/{id}"), RaceRoutes.raced)
        RaceRoutes.begin()
    }

    @Test fun refusalsAreBornInTheDomain() {
        val text = "package finance.access.application\n\nfun a(x: Int) = ensure(x > 0) { \"x\" }\nfun b() = conflict { \"y\" }\n"
        val violations = BoundariesTest.refusalsAreBornInTheDomain(listOf(file("RefusalFixture.kt", text)))
        assertCites("RefusalFixture.kt: fun a(x: Int) = ensure(x > 0)", violations)
        assertCites("RefusalFixture.kt: fun b() = conflict", violations)
        val contract = "package finance.sample.api\n\nfun c(days: Int) = ensure(days < 60) { \"prazo\" }\n"
        assertCites(
            "ContractFixture.kt: fun c(days: Int) = ensure(days < 60)",
            BoundariesTest.refusalsAreBornInTheDomain(listOf(file("ContractFixture.kt", contract))),
        )
        val adapter = "package finance.access.adapters.web\n\nfun d(text: String) = ensureNotNull(keyed<Kind>(text)) { \"tipo\" }\n"
        assertCites(
            "AdapterFixture.kt: fun d(text: String) = ensureNotNull(",
            BoundariesTest.refusalsAreBornInTheDomain(listOf(file("AdapterFixture.kt", adapter))),
        )
        val shape = "package finance.shared.web\n\nfun e(node: JsonNode) = ensure(node.isString) { \"texto\" }\n"
        assertEquals(emptyList<String>(), BoundariesTest.refusalsAreBornInTheDomain(listOf(file("ShapeFixture.kt", shape))))
    }

    @Test fun balancesAreCountedInTheDomain() {
        val text = "package finance.access.application\n\nfun a(b: Balance) = b.total - b.paid\nfun c(page: Int) = page - 1\n" +
            "fun d(t: Title) = t.principal - t.discount\nfun e(t: Title) = t.totalReceived.minus(t.reversed)\n" +
            "fun f(t: Title) = t.parts.sumOf { it.value } - t.done\n"
        assertEquals(
            listOf(
                "BalanceFixture.kt: fun a(b: Balance) = b.total - b.paid",
                "BalanceFixture.kt: fun d(t: Title) = t.principal - t.discount",
                "BalanceFixture.kt: fun e(t: Title) = t.totalReceived.minus(t.reversed)",
                "BalanceFixture.kt: fun f(t: Title) = t.parts.sumOf { it.value } - t.done",
            ),
            BoundariesTest.balancesAreCountedInTheDomain(listOf(file("BalanceFixture.kt", text))),
        )
    }

    @Test fun sqlNumbersHaveNames() {
        val text = """
            package finance.access.adapters.persistence

            val a = "select left(name,160) from account where id<coalesce(?,9223372036854775807) limit 1"
            val b = "delete from audit where at<utc_timestamp(6)-interval 1 minute"
            val c = "select id from t where id=? limit ${'$'}{Caps.ROWS} offset ${'$'}offset"
            val d = "Informe até 100 itens"
            val e = "select id from t limit " +
                "50"
        """.trimIndent()
        assertEquals(
            listOf("SqlFixture.kt: 160", "SqlFixture.kt: 9223372036854775807", "SqlFixture.kt: interval 1", "SqlFixture.kt: 50"),
            BoundariesTest.sqlNumbersHaveNames(listOf(file("SqlFixture.kt", text))),
        )
    }

    @Test fun mappersOnlyReadColumns() {
        val text = """
            package finance.sample.adapters.persistence

            private val title = RowMapper { row, _ ->
                val status = when { row.getBoolean("settled") -> 1 else -> 2 }
                val amount = if (row.getObject("a") == null) null else 1
                Title(status, amount, row.getLong("n").takeUnless { row.wasNull() })
            }

            private fun head(row: ResultSet) = Head(if (row.getInt("n") > 0) "a" else "b")
        """.trimIndent()
        val violations = BoundariesTest.mappersOnlyReadColumns(listOf(file("MapperFixture.kt", text)))
        assertEquals(
            listOf(
                "MapperFixture.kt: val status = when { row.getBoolean(\"\") -> 1 else -> 2 }",
                "MapperFixture.kt: private fun head(row: ResultSet) = Head(if (row.getInt(\"\") > 0) \"\" else \"\")",
            ),
            violations,
        )
    }

    @Test fun controllersOnlyConvert() {
        val text = """
            package finance.sample.adapters.web

            fun terms(kind: String?, months: Int, limit: Int) = Terms(
                kind?.let(::parse) ?: Terms.DEFAULT,
                months * 30,
                if (limit > 0) limit else null,
                kind in setOf("a", "b"),
            )
        """.trimIndent()
        val violations = BoundariesTest.controllersOnlyConvert(listOf(file("WebFixture.kt", text)))
        assertEquals(
            listOf(
                "WebFixture.kt: if (limit > 0) limit else null,",
                "WebFixture.kt: months * 30,",
                "WebFixture.kt: kind in setOf(\"\", \"\"),",
            ),
            violations,
        )
    }

    @Test fun debitsHaveACeiling() {
        val text = """
            package finance.sample.adapters.persistence

            fun ceilingless(db: JdbcTemplate) = db.update("update title set pending=pending-? where company_id=?", 1, "p")

            fun unchecked(db: JdbcTemplate) = db.update(
                "update title set pending = pending - ? where company_id=? and pending >= ?",
                1,
                "p",
                1,
            )

            fun right(db: JdbcTemplate) = db.update("update title set pending=pending-? where id=? and pending>=?", 1, 2, 1) == 1

            fun split(db: JdbcTemplate) = db.update(
                "update title set " +
                    "parts=parts-? where id=?",
                1,
                2,
            ) == 1

            fun joined(db: JdbcTemplate) = db.update(
                "update title set parts=parts-? " +
                    "where id=? and parts>=?",
                1,
                2,
                1,
            ) == 1

            fun cut(db: JdbcTemplate) = db.update("update " + TABLE + " set parts=parts-? where code=?", 1, "c") == 1

            fun neighbour(db: JdbcTemplate) = db.update("update title set parts=parts-? where line=?", 1, "and parts>=?") == 1

            fun shift(db: JdbcTemplate, delta: Int, paidChange: Long) =
                db.update("update title set parts=parts+?,paid=paid+? where id=?", delta, paidChange, 1)
        """.trimIndent()
        assertEquals(
            listOf(
                "DebitFixture.kt: \"update title set pending=pending-? where company_id=?\"",
                "DebitFixture.kt: \"update title set pending = pending - ? where company_id=? and pending >= ?\"",
                "DebitFixture.kt: \"update title set parts=parts-? where id=?\"",
                "DebitFixture.kt: \" set parts=parts-? where code=?\"",
                "DebitFixture.kt: \"update title set parts=parts-? where line=?\"",
                "DebitFixture.kt: shift recebe delta com sinal",
            ),
            BoundariesTest.debitsHaveACeiling(listOf(file("DebitFixture.kt", text))),
        )
    }

    /** A regra casa a anotação inteira: uma configuração de teste do Spring sem nenhum teste não é teste sem tag. */
    @Test fun springFreeTestsAreTaggedIgnoresATestConfiguration() = assertEquals(
        emptyList<String>(),
        BoundariesTest.springFreeTestsAreTagged(listOf(file("ConfigFixture.kt", "@TestConfiguration\nclass ConfigFixture\n"))),
    )

    @Test fun everyTableHasExactlyOneOwner() {
        val migrations = listOf(
            file("titles/V1__sample_owners.sql", "create table own (id int);\ncreate table shared (id int);\n"),
            file("titles/V2__other_owners.sql", "create table shared (id int);\n"),
            file("titles/V3__misspelled_owners.sql", "create view misspelled as select 1;\n"),
            file("titles/V4__sample_drop.sql", "create table gone (id int);\ncreate trigger guard before insert on own for each row x;\n"),
            // Excluir e criar de novo não passa o nome adiante, nem renomear para ele.
            file("titles/V5__other_takes.sql", "drop table gone;\ncreate table gone (id int);\ndrop trigger guard;\n"),
            file("titles/V6__other_takes.sql", "create definer=dono@localhost trigger guard before insert on shared for each row x;\n"),
            file("titles/V7__other_takes.sql", "create table mine (id int);\nalter table mine add a int, rename to own;\n"),
        )
        assertEquals(
            listOf("own", "shared", "gone", "guard").map { "$it tem mais de um dono" } +
                "V3__misspelled_owners.sql não é de nenhum contexto",
            TableOwnershipTest.everyTableHasExactlyOneOwner(migrations, setOf("sample", "other")),
        )
    }

    /**
     * Um exemplo por parte: o comando, o caso de uso sem transação (numa lambda), o que não abre uma, o repositório chamado
     * pela porta e o interceptador. As duas leituras boas e o comando do `POST` passam.
     */
    @Test fun readsNeverWrite() {
        val violations = BoundariesTest.readsNeverWrite(
            classes(
                ReadsFixture::class.java,
                WritingInterceptorFixture::class.java,
                ReadQueriesFixture::class.java,
                WholeReadQueriesFixture::class.java,
                ReadRepositoryFixture::class.java,
                JdbcReadFixture::class.java,
            ),
        )
        val sample = "finance.sample"
        assertEquals(
            setOf(
                "$sample.adapters.web.ReadsFixture.readsByCommand() chama $sample.application.ReadQueriesFixture.command()",
                "$sample.adapters.web.ReadsFixture.readsInLambda() chama $sample.application.ReadQueriesFixture.loose()",
                "$sample.adapters.web.ReadsFixture.readsUnopened() chama $sample.application.ReadQueriesFixture.unopened()",
                "$sample.adapters.web.ReadsFixture.readsByRepository() chama $sample.adapters.persistence.JdbcReadFixture.settle()",
                "$sample.adapters.web.WritingInterceptorFixture.preHandle(${listOf(
                    "jakarta.servlet.http.HttpServletRequest",
                    "jakarta.servlet.http.HttpServletResponse",
                    "java.lang.Object",
                ).joinToString()}) chama $sample.application.ReadQueriesFixture.command()",
            ).map { "$it sem readOnly = true" }.toSet(),
            violations.toSet(),
        )
    }

    /**
     * As linhas que o banco devolveria, um caso por tabela: `gone` e `old` têm marca e não existem nele. Passam `dropped`, excluída pelo
     * dono, `good`, `title`, que está em EDITABLE, a visão `statement` e `access_audit`, o único gatilho que pode recusar sob condição, e
     * mesmo ele precisa recusar.
     */
    @Test fun ledgersAreAppendOnly() {
        val refusal = "signal sqlstate '45000' set message_text = 'Só aceita inclusão'"
        val condition = "begin if new.id <> old.id then $refusal; end if; end"

        fun guards(table: String, body: String = refusal, on: String = table, timing: String = "before", event: String = "update") = listOf(
            LedgerTest.Trigger("${table}_append_only_update", timing, event, on, body),
            LedgerTest.Trigger("${table}_append_only_delete", "before", "delete", on, "BEGIN\n  ${refusal.uppercase()}; END"),
        )
        val triggers = guards("half").drop(1) + guards("swapped", on = "good") + guards("tardy", timing = "after") +
            guards("crossed", event = "delete") + guards("warned", "signal sqlstate '01000'") + guards("doubtful", condition) +
            guards("busy", "begin set @seen = 1; $refusal; end") + guards("child") + guards("good") + guards("access_audit", condition)
        val tables = "cash_movement half swapped tardy crossed warned doubtful busy child good access_audit title".split(" ").toSet()
        assertEquals(
            listOf("gone marcada e não existe no banco", "old marcada e não existe no banco") +
                listOf("person existe no banco, e a regra não a leu de nenhuma migração") +
                listOf("cash_movement update", "cash_movement delete", "half update", "swapped update", "swapped delete", "tardy update")
                    .plus(listOf("crossed update", "warned update", "doubtful update", "busy update")).map { it.split(" ") }
                    .map { (table, event) -> "$table cresce e não tem `${table}_append_only_$event`" } +
                "child muda em cascata, sem passar pelo gatilho" + "company em EDITABLE, mas não em GROWS",
            LedgerTest.ledgersAreAppendOnly(
                tables + "person" + "company",
                setOf("statement"),
                triggers,
                setOf("child", "title"),
                tables + "statement" + "dropped" + "old",
                setOf("title", "company", "old"),
                setOf("company", "gone"),
            ).map { it.substringBefore(" com `signal`") },
        )
        val silent = guards("access_audit", "set @seen = 1")
        assertCites(
            "access_audit cresce e não tem `access_audit_append_only_update`",
            LedgerTest.ledgersAreAppendOnly(setOf("access_audit"), emptySet(), silent, emptySet()),
        )
        assertCites(
            "company marcada e não existe no banco",
            LedgerTest.ledgersAreAppendOnly(emptySet(), emptySet(), emptyList(), emptySet()),
        )
    }

    /** Palavra inteira de um identificador, no singular ou no plural: `stockholder` passa, e o que está num texto também. */
    @Test fun neutralVocabulary() {
        val kotlin = """
            package finance.sample

            import erp.stock.Item

            val sector = "corte"
            val PLANT_IDS = 1
            class CuttingMachine
            val stockholder = "stock" // workbook
            val implantation = reproduction + interpreter
        """.trimIndent()
        val sql = """
            -- kanban
            /* plant */
            create table stock_item (
              production_at date,
              kind enum('machine'),
              note varchar(9) default 'a plant'
            );
        """.trimIndent()
        val style = """
            /* Veio da .plant-list
               e da .kanban */
            .stock-list { color: var(--sector); margin: 0.5rem; }
            .b::after { content: "kanban"; background: url("img/sheet.machine.svg"); }
        """.trimIndent()
        val violations = VocabularyTest.neutralVocabulary(
            listOf(file("Word.kt", kotlin), file("V1__sample_word.sql", sql), file("word.css", style)),
        )
        assertEquals(
            listOf("Word.kt: erp", "Word.kt: stock", "Word.kt: sector", "Word.kt: plant", "Word.kt: machine") +
                listOf("V1__sample_word.sql: stock", "V1__sample_word.sql: production") +
                listOf("word.css: stock", "word.css: sector"),
            violations.map { it.substringBefore(" em ") },
        )
    }

    /**
     * Na coluna, no valor e na chave, com a constante de outro nome. A multa e os juros por atraso (`late_fee`, `late_interest`) não
     * são o estado, e a frase de um gatilho ou de um comentário não é coluna.
     */
    @Test fun overdueIsDerived() {
        val sql = """
            -- overdue
            create table title (
              status enum('open', 'overdue') not null,
              is_late boolean,
              vencido boolean,
              contas_atrasadas int,
              past_due boolean,
              late_since date,
              late_days int,
              late_since_interest_date date,
              late_feedback varchar(9),
              in_arrears boolean,
              delinquent boolean,
              em_atraso boolean,
              late_fee decimal(15,2),
              late_interest_rate decimal(9,4),
              late_payment_fee decimal(15,2),
              due_date date,
              translate varchar(9),
              latest date
            );
            signal sqlstate '45000' set message_text = 'Título vencido';
        """.trimIndent()
        assertEquals(
            "overdue is_late vencido contas_atrasadas past_due late_since late_days late_since_interest_date late_feedback".split(" ")
                .plus(listOf("in_arrears", "delinquent", "em_atraso")).map { "V1__sample_title.sql: $it" } +
                listOf("TitleStatusFixture.OVERDUE", "TitleStatusFixture.CLOSED_LATE", "ReceiptStatusFixture.PENDING"),
            VocabularyTest.overdueIsDerived(
                classes(TitleStatusFixture::class.java, SettlementPartFixture::class.java, ReceiptStatusFixture::class.java),
                listOf(file("V1__sample_title.sql", sql)),
            ),
        )
    }

    @Test fun noQueryPerRow() {
        val perRow = (1..3).flatMap {
            listOf(QueryLog.Query("select a from t where id = ?", listOf(it)), QueryLog.Query("update t", listOf(it)))
        }
        assertEquals(listOf("GET /x repete select a from t where id = ?"), QueryLog.repeatedReads("GET /x", perRow))
        assertEquals(emptyList<String>(), QueryLog.repeatedReads("GET /x", perRow.take(2 * QueryLog.REPEAT_MAX)))
        val same = List(5) { QueryLog.Query("select a from t where id = ?", listOf(1)) }
        assertEquals(emptyList<String>(), QueryLog.repeatedReads("GET /x", same))
    }

    @Test fun readsUseAKey() {
        val sql = "select * from access_audit"
        assertTrue(QueryChecks.scans(QueryChecks.Plan("access_audit", "ALL", null), sql))
        assertTrue(QueryChecks.scans(QueryChecks.Plan("access_audit", "index", null), sql))
        assertFalse(QueryChecks.scans(QueryChecks.Plan("access_audit", "index", null), "$sql order by id limit 50"))
        // A chave que serviria e não foi usada não livra a leitura: ela varre a tabela do mesmo jeito.
        assertTrue(QueryChecks.scans(QueryChecks.Plan("access_audit", "ALL", "company_id"), sql))
        assertTrue(QueryChecks.scans(QueryChecks.Plan("access_audit", "index", "company_id"), sql))
        assertFalse(QueryChecks.scans(QueryChecks.Plan("access_audit", "index", "company_id"), "$sql order by id limit 50"))
        assertFalse(QueryChecks.scans(QueryChecks.Plan("access_audit", "ref", "company_id"), sql))
        assertFalse(QueryChecks.scans(QueryChecks.Plan("account", "ALL", null), "select * from account"))
        assertTrue(QueryChecks.scans(QueryChecks.Plan("h", "ALL", null), "select h.id from access_audit h where h.reason=?"))
        assertFalse(QueryChecks.scans(QueryChecks.Plan("a", "ALL", null), "select a.id from account a"))
        val reused = "select a.id from account a where exists (select 1 from access_audit a where a.reason=?)"
        assertTrue(QueryChecks.scans(QueryChecks.Plan("a", "ALL", null), reused))
        fun paged(cursor: String, table: String = "title") = QueryChecks.scans(
            QueryChecks.Plan("t", "ref", "ix_title"),
            "select t.id from $table t where t.company_id=? and $cursor limit ?",
        )
        val byRow = listOf("(t.due_date,t.id)>(?,?)", "(t.due_date, t.id) <= (?, ?)", "row(t.due_date,t.id)>row(?,?)")
        assertEquals(emptyList<String>(), byRow.filterNot { paged(it) })
        assertFalse(paged(byRow.first(), table = "chart_account"))
        val byColumn = listOf("t.due_date>=? and (t.due_date>? or t.id>?)", "(t.due_date,t.id)=(?,?)", "coalesce(t.balance,0)>(select 1)")
        val byName = "(t.description collate utf8mb4_uca1400_ai_ci,t.id)>(?,?)"
        assertEquals(emptyList<String>(), (byColumn + byName).filter { paged(it) })
    }

    /**
     * Vale o nome em qualquer lugar do comando: depois de vírgula, entre crases, com o banco na frente e no texto partido pelo `+`.
     * A mensagem com verbo de SQL e nome de tabela alheia reprova de propósito: mensagem do sistema é em português.
     */
    @Test fun onlyTheOwnerQueriesItsTables() {
        fun violations(code: String) = TableOwnershipTest.onlyTheOwnerQueriesItsTables(
            listOf(file("QueryFixture.kt", "package finance.parties.adapters.persistence\n\n$code\n")),
        )
        val whole = listOf(
            "select id from account",
            "select p.id from party p,account a where a.id=p.id",
            "select id from `account`",
            "select id from finance.Account",
            " left join account a on a.id=p.id",
            "delete from account where id=?",
            "cannot update account",
        ).map { "\"$it\"" }
        val raw = "\"".repeat(3)
        val split = listOf(
            "\"select id from \" + \"account\"",
            "\"select id from \" +\n    \"account where id=?\"",
            "\"select id from \" + // A conta.\n    \"account\"",
            "${raw}select id from $raw + ${raw}account$raw",
        )
        val refusal = listOf("QueryFixture.kt cita account, que é de access: peça o dado pela `api` de access")
        assertEquals(emptyList<String>(), (whole + split).filter { violations("val sql = $it") != refusal })
        val own = "/** Como `select id from account`. */\nval sql = \"select account_id from party\"\nval key = \"account\""
        assertEquals(emptyList<String>(), violations(own))
    }

    /** Vale o nome, e não o comando: a lista abaixo só mostra famílias. Passam a chave estrangeira, a visão e o `insert` da demonstração. */
    @Test fun onlyTheOwnerChangesItsTables() {
        val party = "create table party (id int);\ncreate trigger party_guard before update on party for each row set new.id = 1;\n"
        val known = listOf(
            file("platform/V1__platform_tables.sql", "create table company (id int);\n"),
            file("finance/V1__parties_create.sql", party),
            file(
                "finance/V2__parties_change.sql",
                "alter table party add name int;\ndrop trigger party_guard;\nrename table party to person;\n",
            ),
        )

        fun violations(sql: String, path: String = "finance/V4__titles_x.sql") =
            TableOwnershipTest.onlyTheOwnerChangesItsTables(known + file(path, sql))
        listOf(
            "alter table party add title int",
            "alter table finance.party add title int",
            "ALTER ONLINE TABLE IF EXISTS `PARTY` add title int",
            "drop table title, finance.party",
            "drop temporary table party",
            "truncate table party",
            "rename table title to old_title, party to old_party",
            "create definer=dono@localhost trigger title_guard before insert on finance.party for each row set new.id = 1",
            "create trigger title_guard after insert on title for each row update party set id = 1",
            "create fulltext index ix_name on party (name)",
            "drop index ix_name on party",
            "insert into title select id from party",
            "create table title like party",
            "create table title (review text) as select * from party",
            "create view title_view (party) as select 1",
            "create table title (id int references finance.party (id))",
            "/*!50000 alter table party add title int */",
        ).forEach { sql ->
            assertEquals(listOf("V4__titles_x.sql cita party, que é de parties"), violations("$sql;\n"), sql)
        }
        assertEquals(listOf("V4__titles_x.sql cita party_guard, que é de parties"), violations("drop trigger party_guard;\n"))
        assertEquals(listOf("V4__titles_x.sql cita person, que é de parties"), violations("drop table person;\n"))
        listOf(
            "-- alter table party\n# party\n/* party */ create table title (party_id int, foreign key (party_id) references party (id));",
            "create table title (note varchar(9) default 'a -- \\' party', `it's` int default 1);\n-- d'água\nalter table title add due int;",
            "create view title_view as select id from party;\ncreate view title_party (id) as select id from party",
        ).forEach { sql ->
            assertEquals(emptyList<String>(), violations(sql), sql)
        }
        val seed = "seed/demo/V3__demo_titles.sql"
        assertEquals(
            emptyList<String>(),
            violations("insert into company (id) values ('party');\ninsert into party (id) values (1);\n", seed),
        )
        assertEquals(
            listOf("V3__demo_titles.sql cita company, que é de access", "V3__demo_titles.sql cita party, que é de parties"),
            violations("insert into person select id from company;\nupdate party set id = 1;\n", seed),
        )
    }

    @Test fun eachModuleCreatesOnlyItsOwnTables() {
        val text = "create table sample_fixture (id int references sample_parent(id));\n"
        val files = listOf(file("platform/V1__platform_fixture.sql", text), file("titles/V1__access_fixture.sql", text))
        assertEquals(
            listOf("V1__access_fixture.sql cria sample_fixture", "V1__platform_fixture.sql aponta FK para sample_parent"),
            TableOwnershipTest.eachModuleCreatesOnlyItsOwnTables(files),
        )
    }

    @Test fun viewsReadOtherContextsOnlyThroughPublishedViews() {
        val owned = "create table account (id int);\ncreate view account_display as select id from account;\n"
        val migrations = listOf(
            file("platform/V1__platform_tables.sql", owned),
            file("platform/V2__platform_views.sql", "drop view account_display;\ncreate view account_label as select id from account;\n"),
            // O cabeçalho completo da visão: a dona é a mesma com qualquer um deles.
            file("platform/V3__platform_merge.sql", "create algorithm=merge view account_merge as select id from account;\n"),
            file(
                "platform/V4__platform_secure.sql",
                "create or replace definer=a@b sql security definer view if not exists account_secure as select id from account;\n",
            ),
            file("finance/V1__parties_author.sql", "create view party_author (id) as select id from account_display"),
            file(
                "finance/V2__parties_view.sql",
                "create view party_view (id) as select d.id from account_display d, finance.account a -- tenant\n",
            ),
        )
        assertEquals(
            listOf("party_view lê account"),
            TableOwnershipTest.viewsReadOtherContextsOnlyThroughPublishedViews(migrations),
        )
    }

    @Test fun everyModuleNumbersItsMigrationsWithoutGapsOrRepeats() {
        val module = dir.resolve("sample")
        listOf("V1__sample_first.sql", "V3__sample_third.sql", "v2-fixture.sql").forEach { file("sample/$it", "select 1;\n") }
        val violations = MigrationLayoutTest.everyModuleNumbersItsMigrationsWithoutGapsOrRepeats(listOf(module))
        assertCites("v2-fixture.sql", violations)
        assertCites("Numeração de $module", violations)
    }

    @Test fun everyMigrationFolderIsRegistered() {
        val registered = listOf(SchemaModule("platform", "db/platform", order = 10, baseline = false))
        val folders = listOf("db/platform", "db/titles", "seed/platform").map(dir::resolve)
        assertEquals(
            listOf("db/titles sem SchemaModule", "seed/platform sem SchemaModule"),
            MigrationLayoutTest.everyMigrationFolderIsRegistered(folders, registered),
        )
    }

    @Test fun theCollationCallbackIsTheOnlyFileOutsideTheModules() {
        file("db/loose_fixture.sql", "select 1;\n")
        file("db/callback/afterMigrate.sql", "select 1;\n")
        val violations = MigrationLayoutTest.theCollationCallbackIsTheOnlyFileOutsideTheModules(listOf(dir.resolve("db")))
        assertCites("loose_fixture.sql", violations)
        assertCites("afterMigrate.sql", violations)
    }

    /** Um repositório de mentira: o `settings.gradle.kts` inclui cada módulo, e cada um ganha o `build.gradle.kts` dado. */
    private fun graph(vararg modules: Pair<String, String>): List<ModuleGraphTest.Module> {
        file("settings.gradle.kts", modules.joinToString("") { "include(\"${it.first}\")\n" })
        modules.forEach { (path, build) -> file(path.trim(':').replace(':', '/') + "/build.gradle.kts", build) }
        return ModuleGraphTest.graph(dir)
    }

    @Test fun platformNeverDependsOnFinance() = assertCites(
        ":platform:x depende de :finance:parties",
        ModuleGraphTest.platformNeverDependsOnFinance(
            graph(":platform:x" to "dependencies { implementation(project(\":finance:parties\")) }\n", ":finance:parties" to ""),
        ),
    )

    @Test fun contextsMeetOnlyThroughTheirApi() = assertCites(
        ":finance:titles depende de :finance:parties",
        ModuleGraphTest.contextsMeetOnlyThroughTheirApi(
            graph(":finance:titles" to "dependencies { implementation(project(\":finance:parties\")) }\n", ":finance:parties" to ""),
        ),
    )

    /** Um exemplo por parte: a dependência, o plugin e o `import`. */
    @Test fun apiModulesStayPlain() {
        val modules = graph(
            ":finance:parties-api" to "plugins { id(\"finance.spring\") }\ndependencies { implementation(project(\":platform:web\")) }\n",
            ":platform:web" to "",
        )
        file(
            "finance/parties-api/src/main/kotlin/Bean.kt",
            "package finance.parties.api\n\nimport org.springframework.stereotype.Service\n",
        )
        assertEquals(
            listOf("depende de :platform:web", "aplica Spring no build", "importa Spring em Bean.kt").map { ":finance:parties-api $it" },
            ModuleGraphTest.apiModulesStayPlain(modules),
        )
    }

    @Test fun onlyTheAppDependsOnImplementations() {
        val onParties = "dependencies { implementation(project(\":finance:parties\")) }\n"
        val modules = graph(":finance:app" to onParties, ":finance:titles-api" to onParties, ":finance:parties" to "")
        assertEquals(
            listOf(":finance:titles-api depende da implementação :finance:parties"),
            ModuleGraphTest.onlyTheAppDependsOnImplementations(modules),
        )
    }

    @Test fun everyModuleHoldsCodeOfItsOwnPackages() {
        val modules = graph(":finance:titles" to "", ":finance:parties" to "")
        file("finance/titles/src/main/kotlin/Party.kt", "package finance.parties.domain\n")
        assertEquals(
            listOf(
                ":finance:titles guarda finance.parties.domain (Party.kt), que é de :finance:parties",
                ":finance:parties sem código em src/main/kotlin",
            ),
            ModuleGraphTest.everyModuleHoldsCodeOfItsOwnPackages(modules),
        )
    }

    @Test fun declaredDependenciesAreTheImportedOnes() {
        val app = "dependencies { implementation(project(\":finance:titles\")); implementation(project(\":finance:parties-api\")) }\n"
        val modules = graph(":finance:app" to app, ":finance:titles" to "", ":finance:parties-api" to "", ":finance:parties" to "")
        file("finance/titles/src/main/kotlin/Title.kt", "package finance.titles.domain\n\nimport finance.parties.api.PartyId\n")
        assertEquals(
            listOf(
                ":finance:app declara :finance:parties-api sem importar",
                ":finance:app não junta :finance:parties",
                ":finance:titles importa :finance:parties-api sem declarar",
            ),
            ModuleGraphTest.declaredDependenciesAreTheImportedOnes(modules),
        )
    }

    @Test fun contractsAndFilesStaySmall() {
        val code = { lines: Int -> (1..lines).joinToString("\n") { "val v$it = $it" } }
        val modules = graph(":finance:parties-api" to "", ":finance:titles" to "")
        file("finance/parties-api/src/main/kotlin/A.kt", code(130))
        file("finance/parties-api/src/main/kotlin/B.kt", code(130))
        file("finance/titles/src/main/kotlin/Long.kt", code(251))
        file("finance/titles/src/main/kotlin/Quiet.kt", "/*\n" + "\n".repeat(300) + "*/\n// nada\n" + code(250))
        assertEquals(
            listOf(":finance:parties-api tem 260 linhas", "Long.kt tem 251 linhas"),
            ModuleGraphTest.contractsAndFilesStaySmall(modules).sorted(),
        )
    }

    /** O ensaio aceita o direito novo, e só ele: o que some, o trocado por outro e a tabela com outra contagem reprovam. */
    @Test fun theUpgradeOnlyAddsRights() {
        val open = "access_profile_right {profile_id=1, permission_key=parties.open}"
        val contacts = "access_profile_right {profile_id=1, permission_key=parties.data.contacts}"
        val added = "access_profile_right {profile_id=1, permission_key=chart.open}"
        val before = listOf("party=10", open, contacts)
        assertEquals(emptyList<String>(), RecentUpgradeTest.changed(before, listOf("party=10", "chart_group=7", open, added, contacts)))
        assertEquals(listOf(contacts), RecentUpgradeTest.changed(before, listOf("party=10", open)))
        assertEquals(listOf(contacts), RecentUpgradeTest.changed(before, listOf("party=10", open, added)))
        for (rows in listOf("party=9", "party=11")) {
            assertEquals(listOf("party=10"), RecentUpgradeTest.changed(before, listOf(rows, open, contacts)))
        }
        // O direito que já existia, dado a mais um perfil ou a uma pessoa, alarga o acesso de quem não o tinha.
        for (widened in listOf(contacts.replace("profile_id=1", "profile_id=2"), "person_rule {permission_key=parties.open}")) {
            assertEquals(listOf(widened), RecentUpgradeTest.changed(before, before + added + widened))
        }
    }

    /** Vale para a permissão e para a ação do histórico, de qualquer prefixo que o back conhece. */
    @Test fun everyPermissionLiteralIsInTheCatalog() {
        val wrong = listOf("parties.opne", "parties.data.contatcs", "admin.gratn", "account.craete", "profile.updat", "context.raed")
        val right = listOf("parties.write", "parties.data.contacts", "parties.deactivate", "admin.grant", "account.create", "context.read")
        val text = (wrong + right).joinToString("") { "const key = \"$it\";\n" }
        assertEquals(
            wrong.map { "KeyFixture.ts: $it" },
            PermissionKeysTest.everyPermissionLiteralIsInTheCatalog(listOf(file("KeyFixture.ts", text))),
        )
    }

    @Test fun theFrontTypesListEveryKeyTheBackSends() {
        val openapi = file("openapi.json", """{"components":{"schemas":{"PermissionKey":{"enum":["fixture.extra"]}}}}""")
        assertCites("o back não manda fixture.extra", PermissionKeysTest.theFrontTypesListEveryKeyTheBackSends(openapi))
        assertCites("falta parties.open no front", PermissionKeysTest.theFrontTypesListEveryKeyTheBackSends(openapi))
    }
}

package finance

import com.tngtech.archunit.base.DescribedPredicate.describe
import com.tngtech.archunit.core.domain.Dependency
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage
import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.domain.JavaCodeUnit
import com.tngtech.archunit.core.domain.JavaMethod
import com.tngtech.archunit.core.domain.JavaModifier
import com.tngtech.archunit.core.domain.properties.HasAnnotations
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.ArchCondition
import com.tngtech.archunit.lang.ArchRule
import com.tngtech.archunit.lang.ConditionEvents
import com.tngtech.archunit.lang.SimpleConditionEvent
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices
import finance.access.api.Authorizer
import finance.access.api.CompanyModule
import finance.access.api.CompanyRoutes
import finance.access.api.RequiresAction
import finance.access.api.ScopedProjection
import finance.access.application.AdministrationGate
import finance.access.application.AuthorizationService
import finance.access.application.DenialAudit
import finance.access.domain.PermissionCatalog
import finance.harness.KotlinText
import finance.harness.LoopCalls
import finance.harness.RepoFiles
import finance.reports.domain.Regime
import finance.shared.kernel.Keyed
import finance.shared.web.PUBLIC_ROUTES
import finance.shared.web.PublicRoute
import finance.shared.web.SignedInRoute
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.context.ApplicationEventPublisher
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestMethod
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.HandlerInterceptor
import java.io.File
import kotlin.reflect.full.memberProperties
import kotlin.reflect.typeOf

/**
 * Regras da arquitetura: cada contexto tem `api` (linguagem publicada), `domain`, `application` (casos de uso e portas) e
 * `adapters` (web e persistência). Outro contexto só enxerga a `api`; o domínio não conhece framework nem adaptadores.
 * Cada regra é uma função que devolve as violações; o `HarnessSelfTest` prova que cada uma reprova um exemplo ruim.
 */
@Tag("architecture")
class BoundariesTest {
    private val classes = ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages("finance")

    @Test fun contextsSeeEachOtherOnlyThroughTheirApi() {
        assertEquals(emptyList<String>(), contextsSeeEachOtherOnlyThroughTheirApi(classes))
    }

    @Test fun contextsHaveNoCycles() {
        assertEquals(emptyList<String>(), contextsHaveNoCycles(classes))
    }

    @Test fun layersPointInward() {
        assertEquals(emptyList<String>(), layersPointInward(classes))
    }

    @Test fun transactionsBelongToUseCases() {
        assertEquals(emptyList<String>(), transactionsBelongToUseCases(classes))
    }

    @Test fun aRequestHoldsOneConnection() = assertEquals(emptyList<String>(), aRequestHoldsOneConnection(RepoFiles.kotlinMain()))

    @Test fun readsNeverWrite() = assertEquals(emptyList<String>(), readsNeverWrite(classes))

    @Test fun sqlStaysInPersistenceAdapters() {
        assertEquals(emptyList<String>(), sqlStaysInPersistenceAdapters(classes))
    }

    @Test fun httpStaysInWebAdapters() {
        assertEquals(emptyList<String>(), httpStaysInWebAdapters(classes))
    }

    @Test fun enumsCarryAStableKey() {
        assertEquals(emptyList<String>(), enumsCarryAStableKey(classes))
    }

    @Test fun routesReceiveEnumKeysAsText() {
        assertEquals(emptyList<String>(), routesReceiveEnumKeysAsText(classes))
    }

    @Test fun administrationCommandsCloseThroughTheGate() {
        assertEquals(emptyList<String>(), administrationCommandsCloseThroughTheGate(classes))
    }

    @Test fun onlyTheGatePublishesAccessFacts() {
        assertEquals(emptyList<String>(), onlyTheGatePublishesAccessFacts(classes))
    }

    @Test fun everyRouteDeclaresItsAuthorization() {
        assertTrue(handlers(classes).size > 10)
        assertEquals(emptyList<String>(), everyRouteDeclaresItsAuthorization(classes))
    }

    @Test fun companyRoutesDeclareTheirModule() {
        assertEquals(emptyList<String>(), companyRoutesDeclareTheirModule(classes))
    }

    @Test fun reportsNameTheirRegime() {
        assertTrue(reportRoutes(classes).isNotEmpty())
        assertEquals(emptyList<String>(), reportsNameTheirRegime(classes))
    }

    @Test fun companyTravelsAsCompanyId() = assertEquals(emptyList<String>(), companyTravelsAsCompanyId(RepoFiles.kotlinMain()))

    @Test fun screenTextStaysOutOfTheBack() = assertEquals(
        emptyList<String>(),
        screenTextStaysOutOfTheBack(RepoFiles.kotlinMain()),
    )

    @Test fun moneyTravelsTypedInContracts() = assertEquals(
        emptyList<String>(),
        moneyTravelsTypedInContracts(RepoFiles.kotlinMain()),
    )

    @Test fun decimalsTravelTypedInContracts() = assertEquals(
        emptyList<String>(),
        decimalsTravelTypedInContracts(RepoFiles.kotlinMain()),
    )

    @Test fun lintIsNeverSilenced() = assertEquals(
        emptyList<String>(),
        lintIsNeverSilenced(RepoFiles.kotlinMain() + RepoFiles.kotlinTest()),
    )

    @Test fun docsSitOnTheirDeclaration() = assertEquals(
        emptyList<String>(),
        docsSitOnTheirDeclaration(RepoFiles.kotlinMain() + RepoFiles.kotlinTest()),
    )

    @Test fun moneyIsRoundedInTheKernel() = assertEquals(emptyList<String>(), moneyIsRoundedInTheKernel(RepoFiles.kotlinMain()))

    @Test fun moneyTextLivesInTheKernel() {
        assertEquals(emptyList<String>(), moneyTextLivesInTheKernel(RepoFiles.kotlinMain()))
    }

    @Test fun noNotNullAssertion() {
        assertEquals(emptyList<String>(), noNotNullAssertion(RepoFiles.kotlinMain() + RepoFiles.kotlinTest()))
    }

    @Test fun springFreeTestsAreTagged() {
        assertEquals(emptyList<String>(), springFreeTestsAreTagged(RepoFiles.kotlinTest()))
    }

    @Test fun batchesUseInChunk() = assertEquals(emptyList<String>(), batchesUseInChunk(RepoFiles.kotlinMain()))

    @Test fun noQueryInALoop() = assertEquals(emptyList<String>(), noQueryInALoop(classes))

    @Test fun mappersOnlyReadColumns() = assertEquals(emptyList<String>(), mappersOnlyReadColumns(RepoFiles.kotlinMain()))

    @Test fun sqlNumbersHaveNames() = assertEquals(emptyList<String>(), sqlNumbersHaveNames(RepoFiles.kotlinMain()))

    @Test fun controllersOnlyConvert() = assertEquals(emptyList<String>(), controllersOnlyConvert(RepoFiles.kotlinMain()))

    @Test fun debitsHaveACeiling() = assertEquals(emptyList<String>(), debitsHaveACeiling(RepoFiles.kotlinMain()))

    @Test fun refusalsAreBornInTheDomain() = assertEquals(emptyList<String>(), refusalsAreBornInTheDomain(RepoFiles.kotlinMain()))

    @Test fun kernelHelpersAreReused() = assertEquals(emptyList<String>(), kernelHelpersAreReused(RepoFiles.kotlinMain()))

    @Test fun balancesAreCountedInTheDomain() = assertEquals(emptyList<String>(), balancesAreCountedInTheDomain(RepoFiles.kotlinMain()))

    @Test fun everyRuleHasASelfTest() = assertEquals(
        emptyList<String>(),
        everyRuleHasASelfTest(RepoFiles.kotlinTest(), RepoFiles.root.resolve("AGENTS.md").readText()),
    )

    companion object {
        /** Todo pacote abaixo de `finance`, menos o `shared`, é um contexto: um novo é conferido sem entrar em lista nenhuma. */
        private val contextPackage = Regex("""finance\.(?!shared\b)(\w+).*""")

        private fun JavaClass.context() = contextPackage.matchEntire(packageName)?.groupValues?.get(1)

        private fun JavaClass.layer() = packageName.split('.').getOrNull(2)

        private fun ArchRule.violations(classes: JavaClasses): List<String> = evaluate(classes).failureReport.details

        fun contextsSeeEachOtherOnlyThroughTheirApi(classes: JavaClasses): List<String> =
            classes().should(object : ArchCondition<JavaClass>("depender de outro contexto somente pela api") {
                override fun check(item: JavaClass, events: ConditionEvents) {
                    val origin = item.context() ?: return
                    item.directDependenciesFromSelf.forEach { dependency: Dependency ->
                        val target = dependency.targetClass
                        val other = target.context()
                        if (other != null && other != origin && target.layer() != "api") {
                            events.add(SimpleConditionEvent.violated(dependency, dependency.description))
                        }
                    }
                }
            }).violations(classes)

        fun contextsHaveNoCycles(classes: JavaClasses): List<String> =
            slices().matching("finance.(*)..").should().beFreeOfCycles().violations(classes)

        /** Toda classe de um contexto mora numa das quatro camadas: fora delas, as regras de cada camada não a veriam. */
        fun layersPointInward(classes: JavaClasses): List<String> = listOf(
            classes().that(describe("são de um contexto") { it: JavaClass -> it.context() != null }).should()
                .resideInAnyPackage("finance.*.api..", "finance.*.domain..", "finance.*.application..", "finance.*.adapters.."),
            noClasses().that().resideInAPackage("finance.*.domain..").should().dependOnClassesThat()
                .resideInAnyPackage(
                    "org.springframework..",
                    "java.sql..",
                    "finance.*.application..",
                    "finance.*.adapters..",
                    "tools.jackson..",
                    "jakarta..",
                ),
            noClasses().that().resideInAPackage("finance.*.application..").should().dependOnClassesThat()
                .resideInAnyPackage("finance.*.adapters..", "org.springframework.jdbc..", "org.springframework.web..", "jakarta.servlet.."),
            noClasses().that().resideInAPackage("finance.*.api..").should().dependOnClassesThat()
                .resideInAnyPackage("finance.*.application..", "finance.*.adapters..", "org.springframework.."),
        ).flatMap { it.violations(classes) }

        fun transactionsBelongToUseCases(classes: JavaClasses): List<String> = listOf(
            noClasses().that().resideOutsideOfPackage("finance.*.application..").should().beAnnotatedWith(Transactional::class.java),
            methods().that().areAnnotatedWith(Transactional::class.java).should().beDeclaredInClassesThat()
                .resideInAPackage("finance.*.application.."),
        ).flatMap { it.violations(classes) }

        /**
         * Um pedido nunca segura uma conexão enquanto pede outra: tantos pedidos assim quantas as conexões do pool esperam uns
         * pelos outros, e a API para. `REQUIRES_NEW` e `NOT_SUPPORTED` suspendem a transação aberta, com a conexão dela, e usam
         * uma segunda. `NESTED` fica na mesma conexão, mas desfaz só um pedaço, e um comando grava tudo ou nada. O que precisa
         * sobreviver ao comando desfeito é gravado depois que ele termina, como a negativa em `DeniedRoutes`.
         */
        fun aRequestHoldsOneConnection(files: List<File>): List<String> =
            codeCases(files, secondConnection).map { "$it: um pedido nunca segura uma conexão enquanto pede outra" }

        private val secondConnection = Regex("""\b(?:PROPAGATION_)?(?:REQUIRES_NEW|NESTED|NOT_SUPPORTED)\b""")

        /**
         * Consulta não grava: todo caso de uso que um `GET` chama tem `@Transactional(readOnly = true)`, e aí é o banco que recusa a
         * gravação, por mais fundo que ela esteja (`ReadOnlyTransactionTest`). Vale também para o que um interceptador chama antes
         * da rota e para o repositório chamado direto do controller. A negativa de acesso não é exceção: `DeniedRoutes` a grava na
         * borda da rota, depois que a transação da consulta terminou.
         */
        fun readsNeverWrite(classes: JavaClasses): List<String> {
            val interceptors = classes.filter { it.isAssignableTo(HandlerInterceptor::class.java) }.flatMap { it.methods }
            return (handlers(classes).filter(::answersGet) + interceptors).flatMap { route ->
                useCasesOf(route).filterNot { opensAReadOnlyTransaction(it) }
                    .map { "${route.fullName} chama ${it.fullName} sem readOnly = true" }
            }
        }

        private fun opensAReadOnlyTransaction(useCase: JavaMethod) =
            transactionOf(useCase)?.let { it.readOnly && it.propagation == Propagation.REQUIRED } ?: false

        private fun answersGet(handler: JavaMethod): Boolean {
            val methods = AnnotatedElementUtils.findMergedAnnotation(handler.reflect(), RequestMapping::class.java)?.method.orEmpty()
            return methods.isEmpty() || RequestMethod.GET in methods
        }

        /** Os casos de uso e repositórios que [method] chama, direto, por outro método, numa lambda ou por uma porta. */
        private fun useCasesOf(method: JavaCodeUnit, seen: MutableSet<JavaCodeUnit> = mutableSetOf()): List<JavaMethod> {
            if (!seen.add(method)) return emptyList()
            return (method.methodCallsFromSelf + method.methodReferencesFromSelf)
                .mapNotNull { it.target.resolveMember().orElse(null) as? JavaMethod }
                .filter { it.owner.packageName.startsWith("finance.") }
                .flatMap { target -> listOf(target) + implementationsOf(target) }
                .flatMap { if (isUseCase(it)) listOf(it) else useCasesOf(it, seen) }
        }

        private fun implementationsOf(port: JavaMethod) = port.owner.allSubclasses.mapNotNull { type ->
            type.tryGetMethod(port.name, *port.rawParameterTypes.map { it.name }.toTypedArray()).orElse(null)
        }

        /**
         * O método sintético (o de um argumento com valor padrão) só repassa a chamada. A base comum (`finance.shared`) não é um
         * contexto e não tem caso de uso.
         */
        private fun isUseCase(method: JavaMethod) = JavaModifier.SYNTHETIC !in method.modifiers && method.owner.context() != null &&
            behindTheRoute.test(method.owner) && method.owner.isMetaAnnotatedWith(Component::class.java)

        private val behindTheRoute = resideInAnyPackage("finance.*.application..", "finance.*.adapters.persistence..")

        fun sqlStaysInPersistenceAdapters(classes: JavaClasses): List<String> =
            noClasses().that().resideOutsideOfPackage("finance.*.adapters.persistence..").should().dependOnClassesThat()
                .resideInAPackage("org.springframework.jdbc..").violations(classes)

        fun httpStaysInWebAdapters(classes: JavaClasses): List<String> = listOf(
            classes().that().areAnnotatedWith(RestController::class.java).should()
                .resideInAnyPackage("finance.*.adapters.web..", "finance.shared.web.."),
            noClasses().should().dependOnClassesThat().haveFullyQualifiedName(
                "org.springframework.web.server.ResponseStatusException",
            ),
            noClasses().that().resideOutsideOfPackages("finance.*.adapters.web..", "finance.shared.web..", "finance.access.adapters..")
                .should().dependOnClassesThat().resideInAPackage("org.springframework.security.."),
        ).flatMap { it.violations(classes) }

        /** Enums trafegam pela chave: o nome Kotlin em maiúsculas nunca chega ao JSON, às rotas ou ao banco. */
        fun enumsCarryAStableKey(classes: JavaClasses): List<String> =
            classes().that().areEnums().should().implement(Keyed::class.java).violations(classes)

        /** A conversão do Spring aceita também o nome da constante (`PARTIES_OPEN`): a rota recebe o texto e o lê com `keyed`. */
        fun routesReceiveEnumKeysAsText(classes: JavaClasses): List<String> =
            classes.filter { it.isAnnotatedWith(RestController::class.java) }.flatMap { it.methods }
                .filter { method -> method.rawParameterTypes.any { it.isEnum } }.map { it.fullName }

        /**
         * Todo comando da administração termina em `AdministrationGate.done`, que audita a ação e publica o fato juntos:
         * esquecer o fato num comando novo exigiria esquecer também a auditoria, e este teste falha antes. Comando é a
         * transação de `access.application` que grava, em qualquer classe. A negativa ([DenialAudit]) é a exceção: é só
         * histórico, sem fato.
         */
        fun administrationCommandsCloseThroughTheGate(classes: JavaClasses): List<String> {
            val commands = classes.filter { it.packageName.startsWith("finance.access.application") }
                .filterNot { it.isEquivalentTo(DenialAudit::class.java) }.flatMap { it.methods }.filter(::isCommand)
            if (commands.isEmpty()) return listOf("Nenhum comando em finance.access.application")
            return commands.filterNot { reachesDone(it) }.map { it.fullName }
        }

        /** A transação que grava. A de `MANDATORY` fica de fora: só entra na transação de um comando que já começou. */
        private fun isCommand(method: JavaMethod): Boolean =
            transactionOf(method)?.let { !it.readOnly && it.propagation != Propagation.MANDATORY } ?: false

        /** A transação do método, anotada nele ou na classe, que vale para os métodos públicos. */
        private fun transactionOf(method: JavaMethod): Transactional? {
            val byClass = JavaModifier.PUBLIC in method.modifiers && JavaModifier.SYNTHETIC !in method.modifiers
            return listOfNotNull<HasAnnotations<*>>(method, method.owner.takeIf { byClass })
                .firstNotNullOfOrNull { it.tryGetAnnotationOfType(Transactional::class.java).orElse(null) }
        }

        private fun reachesDone(method: JavaMethod, seen: MutableSet<JavaMethod> = mutableSetOf()): Boolean = seen.add(method) &&
            method.methodCallsFromSelf.any { call ->
                if (call.targetOwner.isEquivalentTo(AdministrationGate::class.java)) {
                    call.name.substringBefore('-') == "done" // `CompanyId` é value class: o nome JVM leva um sufixo.
                } else {
                    call.targetOwner == method.owner && call.target.resolveMember().map { reachesDone(it, seen) }.orElse(false)
                }
            }

        /** Na administração de acesso, só o portão publica fatos: um comando que publicasse à mão poderia esquecer a auditoria. */
        fun onlyTheGatePublishesAccessFacts(classes: JavaClasses): List<String> =
            classes.filter { it.packageName.startsWith("finance.access") && !it.isEquivalentTo(AdministrationGate::class.java) }
                .flatMap { it.methodCallsFromSelf }
                .filter { it.targetOwner.isAssignableTo(ApplicationEventPublisher::class.java) }
                .map { it.originOwner.simpleName }.distinct()

        private fun handlers(classes: JavaClasses) = classes.filter { it.isAnnotatedWith(RestController::class.java) }
            .flatMap { it.methods }
            .filter { method -> routeAnnotations.any { method.isAnnotatedWith(it) } }

        /**
         * Toda rota declara a autorização: `@RequiresAction`, uma chamada ao `Authorizer` alcançável a partir do handler
         * (no controller ou no serviço), `@SignedInRoute` (só a própria conta) ou `@PublicRoute`. Sem nada disso, o
         * interceptador deixa passar qualquer token válido. As rotas públicas são exatamente as do `permitAll`.
         */
        fun everyRouteDeclaresItsAuthorization(classes: JavaClasses): List<String> {
            val handlers = handlers(classes)
            val open = handlers.filterNot { method ->
                method.isAnnotatedWith(RequiresAction::class.java) || method.isAnnotatedWith(PublicRoute::class.java) ||
                    method.isAnnotatedWith(SignedInRoute::class.java) || authorizes(method)
            }
            val public = handlers.filter { it.isAnnotatedWith(PublicRoute::class.java) }.map { method ->
                method.getAnnotationOfType(GetMapping::class.java).value.single()
            }.sorted()
            val permitAll = "rotas públicas $public; permitAll $PUBLIC_ROUTES".takeIf { public != PUBLIC_ROUTES.sorted() }
            return open.map { "${it.fullName} sem autorização: ponha `@RequiresAction`, ou chame o `Authorizer` no caso de uso" } +
                listOfNotNull(permitAll)
        }

        /**
         * Rota de empresa sem `@ScopedProjection` fica num controller que declara o módulo com `@CompanyRoutes`: é por ele que o
         * `CompanyProjectionGuard` exige o módulo inteiro. O módulo existe no catálogo de permissões ([catalog]).
         */
        fun companyRoutesDeclareTheirModule(
            classes: JavaClasses,
            catalog: List<String> = PermissionCatalog.modules.map { it.id },
        ): List<String> {
            val unmarked = classes.filter {
                it.isAnnotatedWith(RestController::class.java) && !it.isAnnotatedWith(CompanyRoutes::class.java)
            }
                .flatMap { it.methods }
                .filter { method -> !method.isAnnotatedWith(ScopedProjection::class.java) && path(method).startsWith("/api/companies/") }
                .map { it.fullName }
            return unmarked + CompanyModule.entries.filter { it != CompanyModule.ADMINISTRATION && it.key !in catalog }.map { "módulo $it" }
        }

        /**
         * O mesmo mês tem um número por competência e outro por caixa: toda resposta de uma rota de `finance.reports` é um tipo que
         * diz em qual conta, no campo `regime`, que nunca é nulo. A lista solta não tem onde dizer.
         */
        fun reportsNameTheirRegime(classes: JavaClasses): List<String> = reportRoutes(classes).filterNot { route ->
            route.rawReturnType.reflect().kotlin.memberProperties.any { it.name == "regime" && it.returnType == typeOf<Regime>() }
        }.map { "${it.fullName}: a resposta de um relatório diz o regime: `regime: Regime`" }

        private fun reportRoutes(classes: JavaClasses) = handlers(classes).filter { it.owner.context() == "reports" }

        private fun path(method: JavaMethod): String {
            val reflected = method.reflect()
            val route = AnnotatedElementUtils.findMergedAnnotation(reflected, RequestMapping::class.java) ?: return ""
            val base = AnnotatedElementUtils.findMergedAnnotation(reflected.declaringClass, RequestMapping::class.java)?.path?.firstOrNull()
            return base.orEmpty() + route.path.firstOrNull().orEmpty()
        }

        private val routeAnnotations = listOf(
            GetMapping::class.java,
            PostMapping::class.java,
            PutMapping::class.java,
            PatchMapping::class.java,
            DeleteMapping::class.java,
            RequestMapping::class.java,
        )

        private val authorizers = listOf(Authorizer::class.java, AuthorizationService::class.java)

        /** Segue também as referências: o corpo de uma lambda do Kotlin é um método à parte, que a chamada só referencia. */
        private fun authorizes(method: JavaCodeUnit, seen: MutableSet<JavaCodeUnit> = mutableSetOf()): Boolean = seen.add(method) &&
            (method.methodCallsFromSelf + method.methodReferencesFromSelf).any { access ->
                val owner = access.targetOwner
                authorizers.any { owner.isAssignableTo(it) } ||
                    owner.packageName.startsWith("finance.") && access.target.resolveMember().map { authorizes(it, seen) }.orElse(false)
            }

        private fun lines(files: List<File>, pattern: Regex) = files.flatMap { file ->
            file.readLines().withIndex().filter { pattern.containsMatchIn(it.value) }.map { "${file.name}:${it.index + 1}" }
        }

        /**
         * A empresa trafega como `CompanyId`: o texto só existe no `@PathVariable` do adaptador web e no parâmetro do SQL. O
         * mesmo vale para o `id` de todo tipo com `Company` no nome (`CompanyEntry`, `WorkCompany`) e para quem age: o `Actor`
         * chega inteiro, nunca desmontado num parâmetro `actor: String`.
         */
        fun companyTravelsAsCompanyId(files: List<File>): List<String> = lines(files, Regex("""(?<!@PathVariable )\bcompany: String\b""")) +
            files.flatMap { file ->
                val code = KotlinText.code(file.readText())
                companyType.findAll(code).filter { textId.containsMatchIn(KotlinText.declaration(code, it.range.first)) }
                    .map { "${file.name}: ${it.groupValues[1]}.id é String" } +
                    cases(listOf(file), Regex("""(?<!val |var )\bactor: String\b"""))
            }

        /**
         * Texto de tela (`R$`, percentual, o rótulo `" (Removido)"`, lista juntada com `", "`) não é montado em `domain` nem em
         * `application` de um contexto: sai pelo `Shown`/`ValueJson` do kernel e da web, ou pelo front. Um teto citado numa
         * mensagem vem do kernel (`Caps`), que escreve o valor. `Shown.Plain` embrulha o que uma pessoa digitou, nunca um
         * texto fixo.
         */
        fun screenTextStaysOutOfTheBack(files: List<File>): List<String> {
            val core = files.filter { contextCore.matches(RepoFiles.packageOf(it)) }
            return core.flatMap { file ->
                KotlinText.codeLiterals(file.readText()).filter { screenText.containsMatchIn(it) }.map { "${file.name}: $it" }
            }.distinct() + cases(core, fixedPlainText) + cases(core, joinedList)
        }

        private val fixedPlainText = Regex("""\bPlain\(\s*["]""")

        private val joinedList = Regex("""\bjoinToString\(\s*["], ["]""")

        private val contextCore = Regex("""finance\.\w+\.(domain|application)""")
        private val screenText = Regex("""R\$|[\d}]%|\(Removido\)""")

        private val companyType = Regex("""\b(?:class|interface) (\w*Company\w*)""")
        private val textId = Regex("""\bva[lr] id: String\b""")

        /**
         * Nos contratos (`-api`), dinheiro trafega como `Money`, e taxa, com um tipo próprio: um campo ou parâmetro (`total`,
         * `amount`, `balance`, `interest`, `fine`, `discount`, `rate`...), ou o retorno de uma função de dinheiro
         * (`openBalance()`), não é `String`, `BigDecimal`, `Long` nem `Double`. Em `application` e no `domain` de um contexto, o
         * dinheiro de uma resposta ou de um tipo do domínio também é `Money`, que sai no JSON como texto com duas casas, nunca
         * `String`. Fica de fora o corpo de requisição (`@RequestBody`), que traz o texto digitado para o `moneyText` validar.
         */
        fun moneyTravelsTypedInContracts(files: List<File>): List<String> {
            val contracts = contractsIn(files)
            val core = (files - contracts.toSet()).filter { contextCore.matches(RepoFiles.packageOf(it)) }
            val bodies = files.flatMap { file -> requestBody.findAll(file.readText()).map { it.groupValues[1] } }.toSet()
            return cases(contracts, untypedMoney) + cases(contracts, untypedMoneyResult) + core.flatMap { moneyAsTextIn(it, bodies) }
        }

        /** As linhas de [file] com dinheiro em texto, fora do construtor de um corpo de requisição ([bodies]). */
        private fun moneyAsTextIn(file: File, bodies: Set<String>): List<String> {
            val text = bodies.fold(file.readText()) { text, body -> text.replace(Regex("""\bclass $body\([^)]*\)"""), "") }
            return text.lines().filter { moneyAsText.containsMatchIn(it) }.map { "${file.name}: ${it.trim()}" }
        }

        private val requestBody = Regex("""@RequestBody\s+\w+\s*:\s*(\w+)""")

        private val untypedMoneyResult = Regex(
            """\bfun\s+\w*(?:[pP]rice|[cC]ost|[tT]otal|[aA]mount|[vV]alue|[bB]alance|[iI]nterest|[fF]ine|[dD]iscount)""" +
                """\s*\([^)]*\)\s*:\s*(?:String|BigDecimal|Long|Double)\b""",
        )

        private val moneyAsText = Regex(
            """\b(?:val|var)\s+(?:\w*(?:Total|Price|Cost|Amount|Value|Fee|Balance|Interest|Fine|Discount|Principal)|total|price|""" +
                """cost|amount|value|fee|balance|interest|fine|discount|principal)\s*:\s*String\b""",
        )

        /** Sem nenhum contrato, as regras deles passariam caladas. */
        private fun contractsIn(files: List<File>) = files
            .filter { it.invariantSeparatorsPath.substringBeforeLast("/src/").endsWith("-api") }
            .also { check(it.isNotEmpty()) { "Nenhum arquivo de módulo -api" } }

        /**
         * Nos contratos (`-api`), decimal viaja tipado: `BigDecimal` não aparece em posição nenhuma (campo, parâmetro,
         * retorno, dentro de um genérico como `Map<UUID, BigDecimal>`). Dentro do módulo, a conta pode seguir em `BigDecimal`.
         */
        fun decimalsTravelTypedInContracts(files: List<File>): List<String> = cases(contractsIn(files), untypedDecimal)

        private val untypedDecimal = Regex("""\bBigDecimal\b""")

        private val untypedMoney = Regex(
            """\b(?:\w*(?:Total|Price|Cost|Amount|Rate|Value|Fee|Tax|Payment|Balance|Interest|Fine|Discount|Principal)|total|""" +
                """price|cost|amount|rate|value|fee|tax|payment|balance|interest|fine|discount|principal)s?""" +
                """\s*:\s*(?:String|BigDecimal|Long|Double)\b""",
        )

        /**
         * Arredondar a centavos (`setScale(2, ...)` ou uma divisão com duas casas, ou ao centavo inteiro, com zero) é do
         * kernel: `Money.of` arredonda e `Money.split` divide. Uma cópia fora dele pode escolher outro modo de arredondar.
         */
        fun moneyIsRoundedInTheKernel(files: List<File>): List<String> =
            cases(files.filter { "platform/kernel/" !in it.invariantSeparatorsPath }, centsRounding)

        private val centsRounding = Regex("""setScale\(\s*2\b|,\s*[02]\s*,\s*(?:RoundingMode\.)?HALF_UP""")

        /** Dinheiro digitado tem duas casas e passa por `isMoneyText`/`moneyText` do kernel; uma cópia do regex diverge no teto. */
        fun moneyTextLivesInTheKernel(files: List<File>): List<String> {
            val copy = Regex("""\\d\{1,2\}\)\?""")
            return files.filter { it.name != "Inputs.kt" }.filter { copy.containsMatchIn(it.readText()) }.map { it.name }
        }

        /**
         * Nenhum `@Suppress` cala o detekt, o ktlint ou o compilador: a regra que atrapalha muda por ADR, e o código que ela
         * reprova muda de forma.
         */
        fun lintIsNeverSilenced(files: List<File>): List<String> = codeCases(files, Regex("""\bSuppress(?:Warnings)?\("""))

        /**
         * O comentário de documentação descreve a declaração logo abaixo dele. Seguido de linha em branco ou de outro
         * comentário de documentação, ficou órfão: a declaração mudou de lugar ou um teste novo entrou no meio. O comentário
         * comum, de uma estrela só, pode ficar solto (o cabeçalho de um arquivo).
         */
        fun docsSitOnTheirDeclaration(files: List<File>): List<String> = files.flatMap { file ->
            orphanDoc.findAll(file.readText().replace("\r\n", "\n")).map { "${file.name}: ${firstLine(it.value)}" }.toList()
        }

        private val orphanDoc = Regex("""/\*\*(?:(?!\*/)[\s\S])*\*/[ \t]*\n[ \t]*(?=\n|/\*\*)""")

        private fun firstLine(doc: String) = doc.lineSequence()
            .map { it.trim().removePrefix("/**").removePrefix("*").removeSuffix("*/").trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()

        /** O projeto não usa `!!`: nulo impossível vira `checkNotNull` com mensagem, ou `one(...)` nas consultas JDBC. */
        fun noNotNullAssertion(files: List<File>): List<String> = lines(files, Regex("""[\w)\]}]""" + "!".repeat(2)))
            .map { "$it: troque o `!!` por `checkNotNull`, com a mensagem, ou por `one(...)` numa consulta" }

        /**
         * Teste sem contexto Spring roda na suíte unitária e entra na mutação; esquecer a tag o esconde de ambas. Casa a
         * anotação inteira: `@TestConfiguration` não é teste (ver `HarnessSelfTest`).
         */
        fun springFreeTestsAreTagged(files: List<File>): List<String> = files.filter { file ->
            val text = file.readText()
            junitTest.containsMatchIn(text) && "@SpringBootTest" !in text && "@Tag(" !in text
        }.map { it.name }

        private val junitTest = Regex("""@Test\b""")

        /** A linha de [files] que casa com [pattern], sem número: o caso continua o mesmo quando o arquivo muda acima dele. */
        private fun cases(files: List<File>, pattern: Regex) = files.flatMap { file ->
            file.readLines().filter { pattern.containsMatchIn(it) }.map { "${file.name}: ${it.trim()}" }
        }

        /** Como [cases], só no código: o que está num comentário ou entre aspas não conta, e as aspas saem vazias. */
        private fun codeCases(files: List<File>, pattern: Regex) = files.flatMap { file ->
            KotlinText.code(file.readText()).lines().filter(pattern::containsMatchIn).map { "${file.name}: ${it.trim()}" }
        }

        /**
         * Toda regra (cada `@Test` de uma classe com a tag `architecture`, ou `rule`, a das que leem o banco) tem no
         * `HarnessSelfTest` um teste de mesmo nome, com o exemplo que ela reprova, é chamada nele (`Classe.regra(`) e aparece no
         * [guide], o `AGENTS.md`. O teste de uma peça do harness, como o `RepoFilesTest`, leva a tag `unit`.
         */
        fun everyRuleHasASelfTest(files: List<File>, guide: String): List<String> {
            val (proofs, rules) = files.filter { ruleTag in it.readText() }.partition { it.name == "HarnessSelfTest.kt" }
            val proven = proofs.flatMap(::testNames).toSet()
            val calls = proofs.joinToString("\n") { KotlinText.code(it.readText()) }
            return rules.flatMap { file ->
                testNames(file).filter { it !in proven || "${file.nameWithoutExtension}.$it(" !in calls }.map { "${file.name}: $it" }
            } + rules.flatMap(::testNames).filter { "`$it`" !in guide }.map { "AGENTS.md não cita $it" }
        }

        private fun testNames(file: File) = testName.findAll(KotlinText.code(file.readText())).map { it.groupValues[1] }.toList()

        private val ruleTag = Regex("""@Tag\("(?:architecture|rule)"\)""")
        private val testName = Regex("""@Test\b[\s\S]*?\bfun (\w+)""")

        private fun outside(owner: String, files: List<File>) = files.filter { RepoFiles.packageOf(it) != owner }

        /**
         * O kernel já tem o atalho: `notFound` e `conflict` lançam o erro do domínio. Fora dele, o `throw` escrito à mão é um
         * segundo jeito de fazer o mesmo.
         */
        fun kernelHelpersAreReused(files: List<File>): List<String> =
            cases(outside("finance.shared.kernel", files), Regex("""throw DomainError\.(?:NotFound|Conflict)\b"""))

        /** Lote de ids num `in (...)` usa o `IN_CHUNK` da persistência: um tamanho à mão, ou outra constante, diverge dele. */
        fun batchesUseInChunk(files: List<File>): List<String> = cases(
            outside("finance.shared.adapters.persistence", files),
            Regex("""\.chunked\(\s*\d|const val \w*CHUNK"""),
        )

        /**
         * Leitura dentro de laço é N+1: a consulta roda uma vez por elemento. Reprova, em `application`, a chamada a uma
         * porta (interface de `application` ou da `api` de um contexto) e, nos `adapters`, a leitura do `JdbcTemplate` ou o
         * `one`, dentro de `for`, `forEach` ou `map`, direta ou por outro método da classe ([LoopCalls]). Vale com uma linha
         * só, onde o teto do `noQueryPerRow` não alcança. Gravar e travar em laço não são leituras, e o laço sobre os lotes
         * de um `chunked` lê um lote inteiro por volta: ficam fora.
         */
        fun noQueryInALoop(classes: JavaClasses): List<String> = classes
            .filter { type -> listOf(useCases, adapters).any { it.matches(type.packageName) } }
            .flatMap { type ->
                LoopCalls.of(type.reflect(), ::isRead).map { call ->
                    "${type.name.substringAfterLast('.')}.${call.method} lê ${call.owner.substringAfterLast('/')}.${call.name} num laço"
                }
            }

        /**
         * A recusa de uma regra de negócio (`ensure`, `ensureNoConflict`, `ensureNotNull`, `conflict`, `throw DomainError`)
         * nasce no domínio: em `application`, o serviço só carrega, chama a regra e grava; o contrato `api` só descreve o
         * que o contexto publica; e o adaptador (`adapters`) só traduz HTTP, SQL ou a resposta do diretório e chama a regra
         * com nome. A forma da entrada JSON (tipo, campos aceitos) mora nos conversores de `platform/web` (`finance.shared.web`),
         * fora destes pacotes. `notFound` e a negativa ficam: são o resultado da carga e da autorização, não uma regra.
         */
        fun refusalsAreBornInTheDomain(files: List<File>): List<String> = cases(
            files.filter { RepoFiles.packageOf(it).let { name -> listOf(useCases, contracts, adapters).any { it.matches(name) } } },
            refusal,
        )

        private val contracts = Regex("""finance\.\w+\.api""")

        private val adapters = Regex("""finance\.\w+\.adapters(?:\.\w+)*""")

        /**
         * A conta de saldo (total, pago, recebido, em aberto, desconto...) é regra de negócio: em `application`, o serviço não
         * subtrai valores, chama a regra com nome do domínio ou do tipo da `api`. Vale também o nome com prefixo ou sufixo
         * (`totalPaid`, `paidAmount`), o `minus` escrito por extenso e a soma (`sumOf { }`) seguida de subtração.
         */
        fun balancesAreCountedInTheDomain(files: List<File>): List<String> =
            cases(files.filter { useCases.matches(RepoFiles.packageOf(it)) }, balanceArithmetic)

        private val balanceArithmetic = Regex(
            """(?:total|amount|balance|principal|paid|received|settled|reversed|discount|interest|fine|opening|remaining|""" +
                """pending|credit|debit)\w*\)?\s*(?:-\s*[\w(]|\.minus\()|\bsumOf\s*\{[^{}]*}\s*-\s*[\w(]""",
            RegexOption.IGNORE_CASE,
        )

        private val refusal = Regex("""\bensure(NoConflict|NotNull)?\s*\(|throw DomainError\.(Invalid|Conflict)\b|\bconflict\s*[({]""")

        /**
         * Número dentro do SQL é número mágico que o detekt não vê: um tamanho, um teto ou uma janela de tempo vai como
         * parâmetro (`?`) ou como constante com nome interpolada. Ficam de fora os de um dígito (`limit 1`, `select 1`,
         * `utc_timestamp(6)`), menos o de um `interval`.
         */
        fun sqlNumbersHaveNames(files: List<File>): List<String> =
            files.filter { ".adapters.persistence" in RepoFiles.packageOf(it) }.flatMap { file ->
                KotlinText.codeLiterals(file.readText()).filter { sqlCommand.containsMatchIn(it) }.flatMap { sql ->
                    looseNumber.findAll(sql.replace(interpolation, "")).map { "${file.name}: ${it.value}" }
                }
            }

        private val sqlCommand = Regex("""\b(?:select|insert|update|delete)\b""", RegexOption.IGNORE_CASE)
        private val interpolation = Regex("""\$\{[^}]*}|\$\w+""")
        private val looseNumber = Regex("""(?<![\w$.])\d{2,}(?!\w)|\binterval\s+\d+""", RegexOption.IGNORE_CASE)

        /**
         * O repositório só lê colunas: o corpo de um `RowMapper` (a lambda cujo parâmetro chama um `get…` do `ResultSet`)
         * ou de uma função que recebe `ResultSet` não decide com `when`, `if` ou `takeIf`, a não ser para tratar coluna
         * nula. A decisão (status, tipo) mora no domínio, que recebe as colunas.
         */
        fun mappersOnlyReadColumns(files: List<File>): List<String> = files.filter { ".adapters.persistence" in RepoFiles.packageOf(it) }
            .flatMap { file ->
                mappers(KotlinText.code(file.readText())).flatMap(KotlinText::decisions).distinct().map { "${file.name}: $it" }
            }

        private val lambdaHead = Regex("""\{\s*(\w+)\s*(?:,\s*\w+\s*)?->""")
        private val resultSetFunction = Regex("""fun\s+(?:ResultSet\.\w+|\w+\s*\([^)]*\bResultSet\b)""")

        private fun mappers(code: String): List<String> {
            val lambdas = lambdaHead.findAll(code).mapNotNull { head ->
                KotlinText.enclosed(code, head.range.first).takeIf { Regex("""\b${head.groupValues[1]}\.get[A-Z]\w*\(""") in it }
            }
            val functions = resultSetFunction.findAll(code).map { KotlinText.declaration(code, it.range.first) }
            return (lambdas + functions).toList()
        }

        /**
         * O controller só converte e repassa: em `adapters/web`, nenhum `if` além da conversão de nulo, nenhum `when`,
         * nenhuma comparação (`<`, `<=`, `in setOf`, faixa `a..b`) e nenhuma conta (`*`, `/`, `%`, `+`/`-` com número).
         * O que decide ou calcula (um limite, um prazo em dias) mora no domínio.
         */
        fun controllersOnlyConvert(files: List<File>): List<String> = files.filter { ".adapters.web" in RepoFiles.packageOf(it) }
            .flatMap { file ->
                val code = KotlinText.code(file.readText())
                val reckoning = reckonings.findAll(code).map { KotlinText.lineAt(code, it.range.first) }
                (KotlinText.decisions(code) + reckoning).distinct().map { "${file.name}: $it" }
            }

        private val reckonings = Regex(
            """\s(?:<|<=|>|>=)\s|!?\bin\s+(?:setOf|listOf|arrayOf)\b|!?\bin\s+[\w.()]+\s*\.\.|\s[*/%]\s|\s[+-]\s*\d|\d\s*[+-]\s""",
        )

        /**
         * Saldo baixa com teto: dois comandos juntos não tiram mais do que há. Todo `x = x - ?` tem `x >= ?` no mesmo texto, mesmo
         * que um valor o separe do `update`, e a chamada que o executa confere a contagem (`db.update(...) == 1`): sem a
         * conferência, a baixa recusada pelo teto passaria calada. Nem baixa disfarçada de soma: a função do adaptador não recebe
         * delta com sinal (`delta`, `…Change`), que somado (`x = x + ?`) tiraria saldo sem teto; quem tira chama a baixa.
         */
        fun debitsHaveACeiling(files: List<File>): List<String> = files.filter { ".adapters.persistence" in RepoFiles.packageOf(it) }
            .flatMap { file ->
                val text = file.readText().replace("\r\n", "\n")
                KotlinText.joinedLiterals(text).flatMap { (sql, at) ->
                    debit.findAll(sql).map { it.groupValues[1] }.filter { column ->
                        !Regex("""\b$column\s*>=\s*\?""").containsMatchIn(sql) || !counted(text, at)
                    }.map { "${file.name}: ${sql.lines().first().trim()}" }
                }.distinct() + signedDelta.findAll(text).map { "${file.name}: ${it.groupValues[1]} recebe delta com sinal" }
            }

        private val debit = Regex("""\b(\w+)\s*=\s*\1\s*-\s*\?""")
        private val signedDelta = Regex("""fun (\w+)\([^)]*\b(?:delta|\w+Change)\s*:\s*(?:Int|Long|BigDecimal)\b""")

        /** A chamada `.update(` que contém a posição [at] é comparada com 1 logo depois de fechar. */
        private fun counted(text: String, at: Int): Boolean {
            val call = text.lastIndexOf(".update(", at)
            if (call < 0) return false
            val open = call + ".update".length
            val end = open + KotlinText.enclosed(text, open).length + 1
            return Regex("""^\s*==\s*1\b""").containsMatchIn(text.substring(end + 1))
        }

        private val useCases = Regex("""finance\.\w+\.application""")
        private val port = Regex("""finance/\w+/(application|api)/\w+""")

        /**
         * O verbo de gravação inteiro, no começo do nome: `remove` e `removeAll` gravam; `removedProfiles`, `stored` e `opened`
         * são leituras e entram na regra.
         */
        private val writes = Regex(
            """^(insert|save|record|store|update|delete|remove|add|append|write|lock|open|publish|create|mark|replace|register|""" +
                """rename|close|cancel|reverse|settle|advance|provision|disable|changed|notify)(?![a-z])""",
        )

        /** Leitura é a chamada a uma porta que devolve algo e cujo nome não é de gravação nem de trava. */
        private fun isRead(owner: String, name: String, descriptor: String) = isReadPort(owner, name, descriptor) ||
            owner.startsWith("org/springframework/jdbc/core/") && name.startsWith("query") ||
            owner == "finance/shared/adapters/persistence/JdbcKt" && name == "one"

        private fun isReadPort(owner: String, name: String, descriptor: String) = port.matches(owner) && !descriptor.endsWith(")V") &&
            !writes.containsMatchIn(name) && runCatching { Class.forName(owner.replace('/', '.')).isInterface }.getOrDefault(false)
    }
}

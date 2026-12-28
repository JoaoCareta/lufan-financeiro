package finance

import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import finance.harness.RepoFiles
import finance.shared.kernel.Money
import finance.shared.web.ValueJson
import finance.shared.web.keyedEnums
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.web.bind.annotation.RestController
import tools.jackson.databind.json.JsonMapper
import tools.jackson.module.kotlin.KotlinModule
import java.lang.reflect.InvocationTargetException
import java.math.BigDecimal
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import kotlin.reflect.KClass
import kotlin.reflect.KClassifier
import kotlin.reflect.KType
import kotlin.reflect.KVisibility
import kotlin.reflect.full.declaredFunctions
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.full.starProjectedType
import kotlin.reflect.jvm.isAccessible

/**
 * Retrato do JSON de cada tipo que uma rota devolve, com tudo o que ele contém, montado duas vezes com valores de exemplo
 * (booleanos verdadeiros e depois falsos). Uma propriedade renomeada, removida ou calculada de outro jeito muda o retrato: a mudança
 * de contrato tem de ser intencional. Para aceitar a nova forma, apague `contract/domain-json.txt` e rode o teste de novo. O corpo que
 * uma rota lê é conferido com o contrato, no `ContractTest`.
 */
@Tag("unit")
class DomainJsonContractTest {
    private val json = JsonMapper.builder().addModule(KotlinModule.Builder().build()).addModule(ValueJson().kernelValues())
        .keyedEnums().build()

    /** A prontidão devolve só um mapa de valores simples: não tem classe do sistema para retratar. */
    private val responses = ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages("finance")
        .filter { it.isAnnotatedWith(RestController::class.java) }
        .flatMap { it.reflect().kotlin.declaredFunctions }
        .filter { it.visibility == KVisibility.PUBLIC && "finance." in it.returnType.toString() }
        .map { it.returnType }.distinct().sortedBy { it.toString() }

    /** O que falta retratar: as respostas e, achadas ao montá-las, as formas de cada tipo fechado. No exemplo só aparece a primeira. */
    private val pending = ArrayDeque(responses)

    @Test fun domainJsonMatchesTheRecordedContract() {
        val current = generateSequence {
            pending.removeFirstOrNull()
        }.distinct().joinToString("\n") { "$it\n  ${render(it, true)}\n  ${render(it, false)}" }
        val recorded = javaClass.getResource("/contract/domain-json.txt")?.readText()
        if (recorded == null) {
            val file = RepoFiles.root.resolve("finance/app/src/test/resources/contract/domain-json.txt").toPath()
            Files.createDirectories(file.parent)
            Files.writeString(file, current + "\n")
            fail<Nothing>("Retrato criado em $file; revise e rode de novo")
        }
        assertEquals(recorded.replace("\r\n", "\n").trim(), current)
    }

    /** Um exemplo que não monta é falha do teste, nunca uma linha do retrato: a resposta ficaria sem contrato conferido. */
    private fun render(type: KType, flag: Boolean): String = try {
        json.writeValueAsString(Sample(flag, pending::addAll).of(type, "", 0, emptyMap()))
    } catch (e: Exception) {
        val cause = generateSequence<Throwable>(e) { it.cause }.firstOrNull { it !is InvocationTargetException } ?: e
        fail("Sem exemplo para $type: ensine o tipo a Sample", cause)
    }

    private companion object {
        /** Classes dentro de classes além disto são, quase sempre, um tipo que se contém. */
        const val DEPTH_MAX = 6
    }

    /** Valores determinísticos: [flag] alterna booleanos, números, datas e constantes de enum entre as duas montagens. */
    private class Sample(private val flag: Boolean, private val alsoPortray: (List<KType>) -> Unit) {
        /** [bound] liga os parâmetros de tipo da classe aos argumentos de quem a usa (`Page<PersonEntry>`). */
        private fun build(type: KClass<*>, depth: Int, bound: Map<KClassifier, KType> = emptyMap()): Any {
            check(depth < DEPTH_MAX) { "aninhamento profundo demais em ${type.simpleName}" }
            type.objectInstance?.let { return it }
            if (type.isSealed) {
                alsoPortray(type.sealedSubclasses.map { it.starProjectedType })
                return build(type.sealedSubclasses.first(), depth + 1)
            }
            val constructor = type.primaryConstructor ?: error("sem construtor primário em ${type.simpleName}")
            constructor.isAccessible = true
            return constructor.callBy(
                constructor.parameters.associateWith { of(it.type, it.name.orEmpty(), depth, bound) },
            )
        }

        private fun argument(type: KType, index: Int, name: String, depth: Int, bound: Map<KClassifier, KType>) =
            of(type.arguments[index].type ?: error("projeção estrela em $name"), name, depth, bound)

        /** Os dois exemplos de cada tipo simples, pelo nome do parâmetro: o primeiro na montagem verdadeira. */
        private val scalars: Map<KClass<*>, (String) -> Pair<Any, Any>> = mapOf(
            String::class to { name -> "$name-a" to "$name-b" },
            Int::class to { _ -> 7 to 3 },
            Long::class to { _ -> 7L to 3L },
            Double::class to { _ -> 7.5 to 3.5 },
            Boolean::class to { _ -> true to false },
            BigDecimal::class to { _ -> BigDecimal("7.25") to BigDecimal("3.50") },
            Money::class to { _ -> Money.of(BigDecimal("7.25")) to Money.of(BigDecimal("3.50")) },
            UUID::class to { name -> uuid("${name}true") to uuid("${name}false") },
            LocalDate::class to { _ -> LocalDate.of(2026, 11, 20) to LocalDate.of(2026, 11, 21) },
            YearMonth::class to { _ -> YearMonth.of(2026, 11) to YearMonth.of(2026, 12) },
            LocalDateTime::class to { _ -> LocalDateTime.of(2026, 11, 20, 8, 30) to LocalDateTime.of(2026, 11, 21, 8, 30) },
            Instant::class to { _ -> Instant.parse("2026-11-20T11:30:00Z") to Instant.parse("2026-11-21T11:30:00Z") },
            ZoneId::class to { _ -> ZoneOffset.ofHours(-3) to ZoneOffset.ofHours(0) },
        )

        private fun uuid(seed: String) = UUID.nameUUIDFromBytes(seed.toByteArray())

        /** [bound] vale também dentro dos argumentos: o `List<T>` de um `Page<PersonEntry>` é uma lista de `PersonEntry`. */
        fun of(declared: KType, name: String, depth: Int, bound: Map<KClassifier, KType>): Any? {
            val type = bound[declared.classifier] ?: declared
            val kind = type.classifier as? KClass<*> ?: error("parâmetro de tipo sem argumento em $name")
            scalars[kind]?.let { sample -> return sample(name).let { (yes, no) -> if (flag) yes else no } }
            return when {
                kind.java.isEnum -> kind.java.enumConstants.let { if (flag) it.first() else it.last() }
                kind == List::class || kind == Collection::class -> listOf(argument(type, 0, name, depth, bound))
                kind == Set::class -> setOf(argument(type, 0, name, depth, bound))
                kind == Map::class -> mapOf(argument(type, 0, name, depth, bound) to argument(type, 1, name, depth, bound))
                kind == Pair::class -> argument(type, 0, name, depth, bound) to argument(type, 1, name, depth, bound)
                else -> build(kind, depth + 1, kind.typeParameters.zip(type.arguments.mapNotNull { it.type }).toMap())
            }
        }
    }
}

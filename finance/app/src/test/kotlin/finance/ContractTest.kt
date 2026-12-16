package finance

import com.fasterxml.jackson.annotation.JsonProperty
import finance.harness.RepoFiles
import finance.portrait.routes
import finance.shared.web.PUBLIC_ROUTES
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import kotlin.reflect.KClass
import kotlin.reflect.KParameter
import kotlin.reflect.KType
import kotlin.reflect.full.findAnnotation
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.full.starProjectedType

/** O `docs/openapi.json`, de onde a tela tira os tipos, descreve as rotas que a API tem. */
@SpringBootTest
class ContractTest @Autowired constructor(
    @param:Qualifier("requestMappingHandlerMapping") val mappings: RequestMappingHandlerMapping,
    val json: ObjectMapper,
) {
    private val contract = json.readTree(RepoFiles.doc("openapi.json"))

    @Test fun openApiMatchesHandlers() {
        for (ref in contract.findValues("\$ref")) {
            assertFalse(contract.at(ref.stringValue().removePrefix("#")).isMissingNode, "Referência OpenAPI ausente: $ref")
        }
        val paths = contract["paths"]
        val expected = paths.propertyNames().flatMap { path -> paths[path].propertyNames().map { "$it $path" } }.toSet()
        val actual = mappings.handlerMethods.keys.flatMap { info ->
            info.patternValues.filter { it.startsWith("/api/") }.flatMap { path ->
                info.methodsCondition.methods.map { "${it.name.lowercase()} $path" }
            }
        }.toSet()
        assertEquals(expected, actual)
    }

    /**
     * O corpo que a rota lê tem os campos do contrato, com os mesmos obrigatórios e os mesmos que aceitam nulo, e cada objeto dentro
     * dele também. O campo que só a classe conhecesse chegaria sempre vazio, e numa edição o cliente o apagaria sem saber.
     */
    @Test fun everyRequestBodyHasTheFieldsOfItsClass() {
        val bodies = mappings.routes().mapNotNull { route ->
            val body = route.handler.methodParameters.firstOrNull { it.hasParameterAnnotation(RequestBody::class.java) }
            body?.let { "${route.method.lowercase()} ${route.path}" to it.parameterType.kotlin.starProjectedType }
        }.toMap()
        val forms = contract["paths"].properties().flatMap { (path, operations) ->
            operations.properties().filter { (_, operation) -> operation.has("requestBody") }
                .map { (method, operation) -> "$method $path" to operation.at("/requestBody/content/application~1json/schema") }
        }.toMap()
        assertEquals(forms.keys, bodies.keys)
        for ((route, form) in forms) assertSameFields(route, form, bodies.getValue(route))
    }

    private fun resolved(node: JsonNode) = node["\$ref"]?.let { contract.at(it.stringValue().removePrefix("#")) } ?: node

    private fun assertSameFields(where: String, schema: JsonNode, type: KType) {
        val form = resolved(schema)
        if (form.has("items")) return assertSameFields(where, form["items"], checkNotNull(type.arguments.single().type))
        val fields = form["properties"]
            ?: return assertNotEquals("object", form.path("type").asString("object"), "$where: o esquema não diz os campos de $type")
        val parameters = checkNotNull((type.classifier as KClass<*>).primaryConstructor).parameters.associateBy { checkNotNull(it.name) }
        assertEquals(fields.propertyNames().toSet(), parameters.keys, "$where: os campos do contrato e os de $type")
        val required = form.path("required").values().map { it.stringValue() }.toSet()
        assertEquals(required, parameters.filterValues(::required).keys, "$where: os obrigatórios do contrato e os de $type")
        for ((name, field) in fields.properties()) {
            val accepted = parameters.getValue(name).type
            assertEquals(
                accepted.isMarkedNullable,
                field.path("nullable").asBoolean(false),
                "$where, $name: o `nullable` do contrato e o de $type",
            )
            assertSameFields("$where, $name", field, accepted)
        }
    }

    /** Sem o campo, a leitura do corpo recusa: ele não tem valor padrão nem aceita nulo, ou a anotação o exige. */
    private fun required(field: KParameter) = !field.isOptional &&
        (!field.type.isMarkedNullable || field.findAnnotation<JsonProperty>()?.required == true)

    /** Estas rotas declaram só as respostas que produzem, e toda a que pede login, a recusa do token e a falta do login. */
    @Test fun declaredResponsesAreTheOnesTheRoutesProduce() {
        fun codes(path: String) = contract["paths"][path]["get"]["responses"].propertyNames().toSet()
        assertEquals(setOf("200", "404"), codes("/api/tenant"))
        assertEquals(setOf("200", "401", "403", "503"), codes("/api/me/context"))
        assertEquals(setOf("200", "503"), codes("/api/ready"))
        assertEquals(setOf("200", "401", "503"), codes("/api/ready/detail"))
        val silent = contract["paths"].properties().filter { (path, _) -> path !in PUBLIC_ROUTES }.flatMap { (path, operations) ->
            operations.properties().filter { (_, it) -> !it["responses"].propertyNames().containsAll(listOf("401", "503")) }
                .map { (method, _) -> "$method $path" }
        }
        assertEquals(emptyList<String>(), silent)
    }

    /** A tela lê a mensagem de todo erro no mesmo corpo. Só a prontidão é diferente: o 503 dela é a própria resposta. */
    @Test fun everyErrorHasTheSameBody() {
        val schema = "/content/application~1json/schema/\$ref"
        val bodies = contract["paths"].properties().flatMap { (path, operations) ->
            operations.properties().flatMap { (method, operation) ->
                operation["responses"].properties().filter { (code, _) -> code in listOf("400", "404", "409", "503") }
                    .map { (code, response) -> "$method $path $code" to resolved(response).at(schema).asString() }
            }
        }
        assertTrue(bodies.isNotEmpty())
        assertEquals(
            listOf("get /api/ready 503" to "#/components/schemas/Readiness"),
            bodies.filter { (_, body) -> body != "#/components/schemas/ErrorBody" },
        )
    }

    /** A senha temporária entra e nunca volta. */
    @Test fun theTemporaryPasswordIsOnlyWritten() {
        val schemas = contract["components"]["schemas"]
        for (form in listOf("CreateDirectoryPerson", "UpdateDirectoryPerson")) {
            val password = schemas[form]["properties"]["temporaryPassword"]
            assertTrue(password["writeOnly"].booleanValue(), form)
            assertEquals(listOf(12, 128), listOf("minLength", "maxLength").map { password[it].intValue() }, form)
        }
        // Na edição ela vai nula para não mudar: todo campo vai.
        assertTrue(schemas["UpdateDirectoryPerson"]["properties"]["temporaryPassword"]["nullable"].booleanValue())
        assertNull(schemas["DirectoryPerson"]["properties"]["temporaryPassword"])
    }
}

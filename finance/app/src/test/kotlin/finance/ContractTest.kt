package finance

import finance.harness.RepoFiles
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import tools.jackson.databind.ObjectMapper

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

    /** Estas rotas declaram só as respostas que produzem. */
    @Test fun declaredResponsesAreTheOnesTheRoutesProduce() {
        fun codes(path: String) = contract["paths"][path]["get"]["responses"].propertyNames().toSet()
        assertEquals(setOf("200", "404"), codes("/api/tenant"))
        assertEquals(setOf("200", "401", "403"), codes("/api/me/context"))
        assertEquals(setOf("200", "503"), codes("/api/ready"))
        assertEquals(setOf("200", "401"), codes("/api/ready/detail"))
    }

    /** A tela lê a mensagem de todo erro no mesmo corpo. Só a prontidão é diferente: o 503 dela é a própria resposta. */
    @Test fun everyErrorHasTheSameBody() {
        val bodies = contract["paths"].properties().flatMap { (path, operations) ->
            operations.properties().flatMap { (method, operation) ->
                operation["responses"].properties().filter { (code, _) -> code in listOf("400", "404", "409", "503") }
                    .map { (code, response) -> "$method $path $code" to response.at("/content/application~1json/schema/\$ref").asString() }
            }
        }
        assertTrue(bodies.isNotEmpty())
        assertEquals(
            listOf("get /api/ready 503" to "#/components/schemas/Readiness"),
            bodies.filter { (_, schema) -> schema != "#/components/schemas/ErrorBody" },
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
        assertFalse(schemas["UpdateDirectoryPerson"]["required"].any { it.stringValue() == "temporaryPassword" })
        assertNull(schemas["DirectoryPerson"]["properties"]["temporaryPassword"])
    }

    @Test fun theFrontKnowsEveryPermissionTheBackSends() {
        assertEquals(emptyList<String>(), PermissionKeysTest.theFrontTypesListEveryKeyTheBackSends(RepoFiles.doc("openapi.json")))
    }
}

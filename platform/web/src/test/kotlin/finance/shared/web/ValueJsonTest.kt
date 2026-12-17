package finance.shared.web

import finance.shared.kernel.Keyed
import finance.shared.kernel.Money
import finance.shared.kernel.Shown
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import tools.jackson.core.exc.StreamConstraintsException
import tools.jackson.core.json.JsonFactory
import tools.jackson.databind.DatabindException
import tools.jackson.databind.json.JsonMapper

/** Valores do núcleo no JSON e no texto mostrado, e os limites da leitura do JSON. */
@Tag("unit")
class ValueJsonTest {
    private val json = JsonMapper.builder().addModule(ValueJson().kernelValues()).build()

    @Test fun moneyTravelsAsDecimalText() {
        assertEquals("""{"amount":"10.00"}""", json.writeValueAsString(mapOf("amount" to Money.ofCents(1000))))
    }

    @Test fun shownTextIsWrittenInPortugueseByTheWebLayer() {
        val shown = mapOf(
            "\"texto\"" to Shown.Plain("texto"),
            "\"Ana (Removido)\"" to Shown.Account("Ana", removed = true),
            "\"Ana\"" to Shown.Account("Ana", removed = false),
            "\"Consultar, Cadastrar e alterar\"" to Shown.Granted(listOf("Consultar", "Cadastrar e alterar")),
            "\"Sem acesso\"" to Shown.Granted(emptyList()),
        )
        shown.forEach { (text, value) -> assertEquals(text, json.writeValueAsString(value)) }
    }

    /** A posição na lista muda com uma reordenação: aceita, trocaria em silêncio o que o cliente pediu. */
    @Test fun anEnumIsReadByItsKeyAndNeverByItsPosition() {
        val mapper = JsonMapper.builder().keyedEnums().build()
        assertEquals(Side.RIGHT, mapper.readValue("\"direita\"", Side::class.java))
        for (position in listOf("0", "1", "\"0\"", "\"1\"", "\"RIGHT\"")) {
            assertThrows<DatabindException>(position) { mapper.readValue(position, Side::class.java) }
        }
    }

    private enum class Side(override val key: String) : Keyed {
        LEFT("esquerda"),
        RIGHT("direita"),
        ;

        override fun toString() = key
    }

    @Test fun jsonReadingHasLimits() {
        val mapper = JsonMapper.builder(JsonFactory.builder().streamReadConstraints(READ_LIMITS).build()).build()
        assertThrows<StreamConstraintsException> { mapper.readTree("[".repeat(65) + "]".repeat(65)) }
        assertThrows<StreamConstraintsException> { mapper.readTree("1" + "0".repeat(40)) }
    }
}

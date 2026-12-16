package finance

import finance.parties.domain.TaxDocument
import finance.shared.kernel.DomainError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** CPF e CNPJ, com e sem letras: o que o dígito verificador aceita e como o documento fica gravado. */
@Tag("unit")
class TaxDocumentTest {
    /** O exemplo da Receita Federal para o CNPJ com letras. */
    @Test fun acceptsTheAlphanumericCnpj() = assertEquals("12ABC34501DE35", TaxDocument.of("12.abc.345/01de-35").text)

    @Test fun acceptsTheNumericCnpj() = assertEquals("11222333000181", TaxDocument.of("11.222.333/0001-81").text)

    @Test fun acceptsTheCpf() = assertEquals("52998224725", TaxDocument.of("529.982.247-25").text)

    /** O resto 0 ou 1 da divisão dá dígito 0, no primeiro e no segundo dígito; o resto 2 dá 9. */
    @Test fun acceptsEveryCheckDigit() {
        for (text in listOf(
            "10000000604",
            "12345678909",
            "10000000280",
            "10000002810",
            "10000000000307",
            "10000000000900",
            "00000000000191",
        )) {
            assertEquals(text, TaxDocument.of(" $text ").text)
        }
    }

    /** Repetidos, trocados, curtos, longos, com letra fora do lugar ou com dígitos de outro alfabeto. */
    @Test fun refusesAnInvalidDocument() {
        for (raw in listOf(
            "111.111.111-11", "529.982.247-26", "12.ABC.345/01DE-36", "123",
            "", "00000000000", "00000000000000", "52998224735", "11222333000191", "5299822472", "529982247255", "1122233300018",
            "112223330001811", "5299822472A", "12ABC34501DE3A", "12ABC345*1DE35", "١٢٣٤٥٦٧٨٩٠٩",
        )) {
            assertEquals("CPF ou CNPJ inválido", assertThrows<DomainError.Invalid>(raw) { TaxDocument.of(raw) }.message, raw)
        }
    }

    /** O documento é opcional: em branco é a falta dele, e não um documento inválido. */
    @Test fun aBlankDocumentIsTheLackOfOne() {
        for (blank in listOf(null, "", "  ", "\u200B")) assertNull(TaxDocument.optional(blank))
        assertEquals(TaxDocument.of("52998224725"), TaxDocument.optional("529.982.247-25"))
    }
}

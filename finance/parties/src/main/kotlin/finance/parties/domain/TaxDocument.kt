package finance.parties.domain

import finance.shared.kernel.Text
import finance.shared.kernel.ensure
import java.util.Locale

/**
 * CPF ou CNPJ, com ou sem letras, só com os caracteres do documento e em maiúsculas. A conta do dígito verificador está em
 * `docs/adr/0021-cnpj-com-letras.md`.
 */
@JvmInline
value class TaxDocument private constructor(val text: String) {
    companion object {
        private val CPF = Regex("""\d{11}""")
        private val CNPJ = Regex("""[0-9A-Z]{12}\d{2}""")

        /** A pontuação do documento, com qualquer traço: um PDF e uma planilha trocam o hífen por outro. */
        private val PUNCTUATION = Regex("""[./\s\p{Pd}\u2212]""")

        /** Pesos de cada conta, do 2 em diante a partir da direita; no CNPJ eles recomeçam depois do 9. */
        private const val CPF_WEIGHTS = 10
        private const val CNPJ_WEIGHTS = 8
        private const val MODULUS = 11

        fun of(raw: String): TaxDocument {
            val text = unpunctuated(raw)
            val valid = (CPF.matches(text) && closes(text, CPF_WEIGHTS)) || (CNPJ.matches(text) && closes(text, CNPJ_WEIGHTS))
            // Todos iguais também fecham a conta (000.000.000-00), mas são só preenchimento.
            ensure(valid && text.toSet().size > 1) { "CPF ou CNPJ inválido" }
            return TaxDocument(text)
        }

        /** O documento é opcional no cadastro: em branco é a falta dele. */
        fun optional(raw: String?): TaxDocument? = Text.optional(raw)?.let(::of)

        /** O texto como um documento é gravado, sem conferir se é um. */
        internal fun unpunctuated(raw: String) = Text.clean(raw).replace(PUNCTUATION, "").uppercase(Locale.ROOT)

        private fun closes(text: String, weights: Int): Boolean {
            val first = text.dropLast(2).let { it + checkDigit(it, weights) }
            return text == first + checkDigit(first, weights)
        }

        /** Cada caractere vale o seu código ASCII menos o do zero: o algarismo vale ele mesmo, e o A vale 17. */
        private fun checkDigit(text: String, weights: Int): Int {
            val rest = text.reversed().withIndex().sumOf { (place, char) -> (char - '0') * (2 + place % weights) } % MODULUS
            return if (rest < 2) 0 else MODULUS - rest
        }
    }
}

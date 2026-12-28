package finance.chart.domain

import finance.shared.kernel.Text
import finance.shared.kernel.ensure
import java.util.Locale

/** Nome de um grupo ou de uma conta do plano. */
@JvmInline
value class ChartName private constructor(val text: String) {
    /** O mesmo nome para quem lê: sem diferenciar caixa nem acento. */
    fun matches(other: ChartName) = Text.key(text) == Text.key(other.text)

    companion object {
        fun of(raw: String) = ChartName(Text.name(raw))
    }
}

/** Código que a empresa dá à conta, em maiúsculas (`REC-01`, `3.1.02`). */
@JvmInline
value class ChartCode private constructor(val text: String) {
    companion object {
        private const val LONGEST = 20
        private val PATTERN = Regex("""[0-9A-Z.-]{1,$LONGEST}""")

        /** O código é opcional: em branco é a falta dele. */
        fun optional(raw: String?): ChartCode? = Text.optional(raw)?.uppercase(Locale.ROOT)?.let { text ->
            ensure(PATTERN.matches(text)) { "Informe um código de até $LONGEST letras, números, pontos ou hífens" }
            ChartCode(text)
        }
    }
}

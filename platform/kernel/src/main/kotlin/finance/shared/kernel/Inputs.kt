package finance.shared.kernel

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.Normalizer
import java.time.LocalDate
import java.util.Locale

/** Tetos de negócio para o que uma pessoa digita. Acima deles o valor é quase certamente um erro de digitação. */
object Caps {
    /** Valor total de um documento em reais. */
    val DOCUMENT = BigDecimal("100000000000")

    /** O teto [cap] como a tela escreve um valor em reais ("R$ 1.000.000.000,00"): a recusa diz o mesmo teto que a tela. */
    fun amount(cap: BigDecimal): String =
        "R$ " + DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.forLanguageTag("pt-BR"))).format(cap)
}

/** Data de um fato já ocorrido, como uma liquidação: entre [FIRST] e o dia corrente no fuso da empresa. Vencimento é [DueDate]. */
object BusinessDate {
    val FIRST: LocalDate = LocalDate.of(2000, 1, 1)

    /** Fim de período aceito em consultas; evita estouro em `plusDays` e períodos sem sentido. */
    val LAST_QUERY: LocalDate = LocalDate.of(2100, 12, 31)

    fun of(date: LocalDate, today: LocalDate): LocalDate {
        ensure(date in FIRST..today) { "Informe uma data entre 01/01/2000 e hoje" }
        return date
    }

    /** Período de consulta dentro da faixa suportada e de no máximo 1 ano, para que um relatório não varra o histórico inteiro. */
    fun period(from: LocalDate, until: LocalDate) {
        ensure(from in FIRST..LAST_QUERY && until in FIRST..LAST_QUERY) { "Informe um período entre 2000 e 2100" }
        ensure(!until.isAfter(from.plusYears(1))) { "O período máximo é de 1 ano" }
    }

    /** O início não passa do fim; sem uma das datas, não há o que conferir. */
    fun ordered(from: LocalDate?, until: LocalDate?) =
        ensure(from == null || until == null || from <= until) { "A data inicial não pode ser posterior à data final" }
}

/**
 * Texto digitado por uma pessoa: NFKC, sem caracteres de controle ou invisíveis e sem espaços nas pontas. O "ª" e o "º" ficam
 * como digitados ("2ª via"): o NFKC os trocaria por "a" e "o".
 */
object Text {
    private const val LONGEST_NAME = 160
    private const val LONGEST_DESCRIPTION = 160
    private val invisible = Regex("""[\p{Cc}\p{Cf}]""")
    private val outsideOrdinals = Regex("[^ªº]+")

    fun clean(raw: String): String =
        raw.replace(outsideOrdinals) { Normalizer.normalize(it.value, Normalizer.Form.NFKC) }.replace(invisible, "").trim()

    /** Texto obrigatório de até [max] caracteres. */
    fun of(raw: String, max: Int, message: () -> String): String {
        val text = clean(raw)
        ensure(text.length in 1..max, message)
        return text
    }

    /** Nome de um cadastro. */
    fun name(raw: String): String = of(raw, LONGEST_NAME) { "Informe um nome de até $LONGEST_NAME caracteres" }

    /** O que um lançamento é, numa linha. */
    fun description(raw: String): String = of(raw, LONGEST_DESCRIPTION) { "Informe uma descrição de até $LONGEST_DESCRIPTION caracteres" }

    /** Texto opcional já limpo: em branco, ou só com o que ninguém vê, é um campo sem valor. */
    fun optional(raw: String?): String? = raw?.let(::clean)?.ifEmpty { null }

    /** A recusa como frase da tela, com ponto final; a que já termina com pontuação fica como está. */
    fun sentence(text: String): String = if (text.endsWith('.') || text.endsWith('!') || text.endsWith('?')) text else "$text."

    /** A lista de uma mensagem como a frase a escreve: "a", "a e b", "a, b e c". */
    fun series(items: List<String>): String =
        if (items.size > 1) items.dropLast(1).joinToString(", ") + " e " + items.last() else items.joinToString()

    /** Chave de comparação sem caixa e sem acento, para unicidade de códigos e nomes; "2ª" e "2a" dão a mesma chave. */
    fun key(text: String): String =
        Normalizer.normalize(clean(text), Normalizer.Form.NFKD).replace(Regex("""\p{M}+"""), "").lowercase(Locale.ROOT)
}

/** Login do diretório: só minúsculas sem acento, dígitos, ponto, sublinhado e hífen. */
object Login {
    const val MIN = 3
    const val MAX = 64
    private val pattern = Regex("""[a-z0-9._-]{$MIN,$MAX}""")

    fun valid(login: String) = pattern.matches(login)
}

/** Endereço de e-mail digitado por uma pessoa. */
object Email {
    private const val MAX = 254
    private val pattern = Regex("""[^\s@]+@[^\s@]+\.[^\s@]+""")

    fun valid(email: String) = email.length <= MAX && pattern.matches(email)

    fun of(raw: String): String {
        val text = Text.clean(raw)
        ensure(valid(text)) { "E-mail inválido" }
        return text
    }
}

/** O texto é um valor em reais com até duas casas, de zero até [max]: a única forma de dinheiro digitado no sistema. */
fun isMoneyText(text: String, max: BigDecimal) = MONEY.matches(text) && text.toBigDecimal() <= max

/** Valor em reais com até duas casas, de zero até [max]. */
fun moneyText(text: String, max: BigDecimal, message: () -> String): Money {
    ensure(isMoneyText(text, max), message)
    return Money.of(text.toBigDecimal())
}

private val MONEY = Regex("""\d{1,13}(\.\d{1,2})?""")

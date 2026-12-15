package finance.shared.kernel

import java.math.BigDecimal
import java.math.RoundingMode

/** Empresa onde a operação acontece. Lançamentos, saldos e históricos pertencem a uma empresa. */
@JvmInline
value class CompanyId(val value: String) {
    override fun toString() = value
}

/** Grupo empresarial: reúne as empresas de um mesmo dono e as pessoas que trabalham nelas. */
@JvmInline
value class GroupId(val value: String) {
    override fun toString() = value
}

/** Conta autenticada pelo provedor de identidade, identificada pelo emissor e pelo assunto do token. */
data class Actor(val issuer: String, val subject: String)

/** Motivo informado por uma pessoa para uma decisão registrada no histórico. */
@JvmInline
value class Reason private constructor(val text: String) {
    companion object {
        const val MAX_LENGTH = 500

        /** Limpa como qualquer texto digitado ([Text.clean]): motivo feito só de caracteres invisíveis é recusado. */
        fun of(text: String): Reason = Reason(Text.of(text, MAX_LENGTH) { "Informe um motivo de até $MAX_LENGTH caracteres" })
    }
}

/** Limites de texto e de escala decimal comuns aos contratos e às colunas do banco. */
object Limits {
    /** Nome de um cadastro ou da pessoa na auditoria, VARCHAR(160). */
    const val NAME = 160

    /** Casas de qualquer decimal que uma pessoa digita. */
    const val TYPED_SCALE = 2
}

/** A recusa única do decimal digitado com mais de [Limits.TYPED_SCALE] casas; a tela mostra o mesmo texto. */
const val TYPED_DECIMALS_REFUSAL = "Informe no máximo ${Limits.TYPED_SCALE} casas decimais"

/**
 * O decimal digitado trafega como texto com até 12 inteiros, sem arredondamento. Fora do formato, a recusa é a do chamador;
 * com mais de [Limits.TYPED_SCALE] casas, a mensagem única [TYPED_DECIMALS_REFUSAL].
 */
object DecimalText {
    private val pattern = Regex("""\d{1,12}(\.\d+)?""")

    fun matches(text: String) = pattern.matches(text)

    /** Converte um decimal não negativo com até duas casas, contadas pelo valor (`1.100` é `1.1`). */
    fun parse(text: String, message: () -> String): BigDecimal {
        ensure(matches(text), message)
        val value = text.toBigDecimal()
        ensure(value.stripTrailingZeros().scale() <= Limits.TYPED_SCALE) { TYPED_DECIMALS_REFUSAL }
        return value
    }
}

/** Representação decimal canônica usada nos contratos: sem zeros à direita e sem notação científica. */
fun BigDecimal.plain(): String = stripTrailingZeros().toPlainString()

/** Valor em reais com centavos. Iguais pelo valor; no contrato, texto com duas casas. */
class Money private constructor(val amount: BigDecimal) : Comparable<Money> {
    operator fun plus(other: Money) = Money(amount + other.amount)

    operator fun minus(other: Money) = Money(amount - other.amount)

    operator fun times(factor: Int) = Money(amount * factor.toBigDecimal())

    /** Divide em [parts] parcelas que somam exatamente este valor; a diferença dos centavos fica na última. */
    fun split(parts: Int): List<Money> {
        ensure(parts >= 1) { "Informe ao menos uma parcela" }
        ensure(cents >= parts) { "O valor não alcança um centavo por parcela" }
        val part = cents / parts
        return List(parts - 1) { ofCents(part) } + ofCents(part + cents % parts)
    }

    override fun compareTo(other: Money) = amount.compareTo(other.amount)

    override fun equals(other: Any?) = other is Money && amount.compareTo(other.amount) == 0

    override fun hashCode() = amount.stripTrailingZeros().hashCode()

    override fun toString(): String = amount.toPlainString()

    /** O valor em centavos, exato porque o dinheiro tem sempre duas casas. */
    val cents: Long get() = amount.movePointRight(2).longValueExact()

    companion object {
        val ZERO = of(BigDecimal.ZERO)

        fun of(value: BigDecimal) = Money(value.setScale(2, RoundingMode.HALF_UP))

        fun ofCents(cents: Long) = Money(BigDecimal.valueOf(cents, 2))
    }
}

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

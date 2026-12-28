package finance.treasury.domain

import finance.shared.kernel.BusinessDate
import finance.shared.kernel.Money
import finance.shared.kernel.ensure
import finance.shared.kernel.pageCursor
import finance.treasury.api.MovementId
import java.time.LocalDate

/** Onde o extrato está: o dia e, dentro dele, o último lançamento já contado. */
data class Position(val date: LocalDate, val entry: Long) {
    /** As partes do cursor da página que começa depois desta posição. */
    val key: List<Any> get() = listOf(date, entry)

    companion object {
        /** Depois de todo lançamento que a conta tem. */
        val LAST = endOf(BusinessDate.LAST_QUERY)

        fun startOf(date: LocalDate) = Position(date, 0)

        fun endOf(date: LocalDate) = Position(date, Long.MAX_VALUE)

        /** A posição que o cursor da página anterior guarda; sem ele, nula. */
        fun of(cursor: String?): Position? = pageCursor(cursor, 2) { Position(LocalDate.parse(it[0]), it[1].toLong()) }
    }
}

/** O período de um extrato, já com o começo que vale: antes do saldo inicial não há saldo. */
class StatementPeriod private constructor(val from: LocalDate, val until: LocalDate) {
    val start: Position get() = Position.startOf(from)
    val end: Position get() = Position.endOf(until)

    /** Onde a página começa: depois do [cursor] da anterior ou, sem ele, no começo do período. O cursor de outro período não serve. */
    fun after(cursor: String?): Position {
        val position = Position.of(cursor) ?: return start
        ensure(position.date in from..until) { "Página inválida" }
        return position
    }

    companion object {
        /** Sem o fim, vai até hoje; sem o começo, começa no primeiro dia do mês do fim. */
        fun of(from: LocalDate?, until: LocalDate?, today: LocalDate, opening: Opening): StatementPeriod {
            val end = until ?: today
            val start = from ?: end.withDayOfMonth(1)
            BusinessDate.ordered(start, end)
            BusinessDate.period(start, end)
            ensure(end >= opening.date) { "O período é anterior ao saldo inicial da conta" }
            return StatementPeriod(maxOf(start, opening.date), end)
        }
    }
}

/** Uma linha do extrato: o lançamento, a ordem de chegada dele ([number]) e o que o desfez, se algum desfez. */
data class StatementEntry(val movement: Movement, val number: Long, val reversedBy: MovementId?) {
    val position: Position get() = Position(movement.date, number)
}

/** O saldo depois de cada um dos [movements], a partir do [previous]. */
fun runningBalance(previous: Money, movements: List<Movement>): List<Money> =
    movements.runningFold(previous) { balance, movement -> balance + movement.signed }.drop(1)

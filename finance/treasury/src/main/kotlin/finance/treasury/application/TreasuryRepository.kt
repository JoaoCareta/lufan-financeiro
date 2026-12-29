package finance.treasury.application

import finance.shared.kernel.CompanyId
import finance.shared.kernel.Money
import finance.shared.kernel.Page
import finance.treasury.api.DailyCash
import finance.treasury.api.FinancialAccountId
import finance.treasury.api.MovementId
import finance.treasury.domain.FinancialAccount
import finance.treasury.domain.Movement
import finance.treasury.domain.Position
import finance.treasury.domain.StatementEntry
import finance.treasury.domain.Transfer
import java.time.LocalDate
import java.util.UUID

/** As contas financeiras gravadas. Tudo é da empresa informada: a conta de outra não existe aqui. */
interface AccountRepository {
    /** Todas, com as inativas, em ordem alfabética. São poucas. */
    fun all(company: CompanyId): List<FinancialAccount>

    fun find(company: CompanyId, id: FinancialAccountId): FinancialAccount?

    /** A conta que o pedido de chave [request] criou. */
    fun createdBy(company: CompanyId, request: UUID): FinancialAccount?

    fun create(company: CompanyId, account: FinancialAccount, request: UUID)

    fun update(company: CompanyId, account: FinancialAccount)
}

/** O caixa gravado, que só aceita inclusão: os lançamentos e as transferências. */
interface CashRepository {
    /** A soma dos lançamentos da conta até a posição [until], inclusive ela. */
    fun sum(company: CompanyId, account: FinancialAccountId, until: Position): Money

    /** A soma dos lançamentos de cada conta que tem algum até o dia [until], inclusive ele. */
    fun sums(company: CompanyId, until: LocalDate): Map<FinancialAccountId, Money>

    /** O que entrou e o que saiu em cada dia do período, sem as transferências nem os estornos delas. */
    fun daily(company: CompanyId, from: LocalDate, until: LocalDate): List<DailyCash>

    /** O dia do primeiro lançamento da conta. */
    fun firstMovement(company: CompanyId, account: FinancialAccountId): LocalDate?

    /** Uma página dos lançamentos da conta depois de [after] e até o dia [until], na ordem do extrato. */
    fun page(company: CompanyId, account: FinancialAccountId, after: Position, until: LocalDate): Page<StatementEntry>

    /** O lançamento, com o que o desfez, se algum desfez. */
    fun movement(company: CompanyId, id: MovementId): StatementEntry?

    /** Os dois lançamentos da [transfer]. */
    fun movementsOf(company: CompanyId, transfer: UUID): List<Movement>

    fun transfer(company: CompanyId, id: UUID): Transfer?

    /** A transferência que o pedido de chave [request] fez, também quando é um estorno. */
    fun transferredBy(company: CompanyId, request: UUID): Transfer?

    /** Se a transferência já foi estornada. */
    fun reversed(company: CompanyId, transfer: UUID): Boolean

    fun create(company: CompanyId, transfer: Transfer, request: UUID)

    fun create(company: CompanyId, movements: List<Movement>)
}

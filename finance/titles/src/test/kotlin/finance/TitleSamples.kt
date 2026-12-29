package finance

import finance.chart.api.ChartAccountId
import finance.parties.api.PartyId
import finance.shared.kernel.DomainError
import finance.shared.kernel.Money
import finance.titles.api.TitleId
import finance.titles.api.TitleKind
import finance.titles.domain.Installment
import finance.titles.domain.Title
import finance.titles.domain.TitleDetails
import finance.titles.domain.TitleText
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

// O que os testes de títulos montam: um título a pagar de 100,00, com vencimento em 31/01/2027.
internal val party = PartyId(UUID(0, 1))
internal val account = ChartAccountId(UUID(0, 2))
internal val plan = UUID(0, 3)
internal val due: LocalDate = LocalDate.of(2027, 1, 31)
internal val january: YearMonth = YearMonth.of(2027, 1)

internal fun money(text: String) = Money.of(text.toBigDecimal())

internal fun text(description: String = "Aluguel", document: String? = "NF 10", note: String? = null) =
    TitleText.of(description, document, note)

internal fun details(
    party: PartyId? = finance.party,
    account: ChartAccountId = finance.account,
    text: TitleText = text(),
    competence: YearMonth = january,
    dueDate: LocalDate = due,
    amount: String = "100",
) = TitleDetails.of(party, account, text, competence, dueDate, money(amount))

/** O título como foi gravado: em aberto e inteiro, se nada mais for dito. */
internal fun title(
    details: TitleDetails = details(),
    balance: Money = details.amount,
    cancellation: String? = null,
    installment: Installment = Installment(plan, 1, 1),
    revision: Int = 1,
    kind: TitleKind = TitleKind.PAYABLE,
) = Title.stored(TitleId(UUID(1, 1)), kind, installment, details, balance, cancellation, revision)

internal fun refusal(block: () -> Unit) = assertThrows<DomainError.Invalid>(block).message

internal fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

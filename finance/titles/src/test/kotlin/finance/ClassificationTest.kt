package finance

import finance.chart.api.ChartAccountId
import finance.chart.api.ChartAccountSummary
import finance.chart.api.Nature
import finance.parties.api.PartyId
import finance.parties.api.PartyRole
import finance.parties.api.PartySummary
import finance.titles.api.TitleKind
import finance.titles.domain.Classification
import finance.titles.domain.TitleDetails
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.util.UUID

private const val NO_CUSTOMER = "Escolha um cliente"
private const val NO_SUPPLIER = "Escolha um parceiro que seja fornecedor ou colaborador"
private const val NO_PARTY = "Escolha um parceiro ativo"
private const val NO_ACCOUNT = "Escolha uma conta ativa do plano"

/** De quem é o título e em que conta do plano ele entra. */
@Tag("unit")
class ClassificationTest {
    private val expense = summary(Nature.EXPENSE)
    private val revenue = summary(Nature.REVENUE)

    private fun summary(nature: Nature, usable: Boolean = true) = ChartAccountSummary(account, "1.01", "Conta", "Grupo", nature, usable)

    private fun partner(vararg roles: PartyRole, active: Boolean = true) = PartySummary(party, "Parceiro", roles.toSet(), active)

    private fun payable(party: PartySummary?, account: ChartAccountSummary? = expense, prior: TitleDetails? = null) =
        Classification.require(TitleKind.PAYABLE, details(), party, account, prior)

    private fun receivable(party: PartySummary?, account: ChartAccountSummary? = revenue) =
        Classification.require(TitleKind.RECEIVABLE, details(), party, account, null)

    @Test fun aReceivableNeedsACustomer() {
        receivable(partner(PartyRole.CUSTOMER, PartyRole.SUPPLIER))
        assertEquals(NO_CUSTOMER, refusal { receivable(partner(PartyRole.SUPPLIER, PartyRole.EMPLOYEE)) })
        assertEquals(NO_CUSTOMER, refusal { Classification.require(TitleKind.RECEIVABLE, details(party = null), null, revenue, null) })
    }

    @Test fun aPayableTakesNobodyASupplierOrAnEmployee() {
        Classification.require(TitleKind.PAYABLE, details(party = null), null, expense, null)
        payable(partner(PartyRole.SUPPLIER))
        payable(partner(PartyRole.EMPLOYEE, PartyRole.CUSTOMER))
        assertEquals(NO_SUPPLIER, refusal { payable(partner(PartyRole.CUSTOMER)) })
    }

    @Test fun thePartyIsAnActiveOneOfTheCompany() {
        for (bad in listOf(null, partner(PartyRole.SUPPLIER, PartyRole.CUSTOMER, active = false))) {
            assertEquals(NO_PARTY, refusal { payable(bad) })
            assertEquals(NO_PARTY, refusal { receivable(bad) })
        }
    }

    @Test fun theAccountIsAUsableOneOfTheSameNature() {
        val customer = partner(PartyRole.CUSTOMER)
        for (bad in listOf(null, summary(Nature.REVENUE, usable = false))) {
            assertEquals(NO_ACCOUNT, refusal { receivable(customer, bad) })
        }
        assertEquals("Escolha uma conta de receita", refusal { receivable(customer, expense) })
        assertEquals("Escolha uma conta de despesa", refusal { payable(partner(PartyRole.SUPPLIER), revenue) })
    }

    @Test fun whatTheTitleAlreadyCitesStaysAccepted() {
        val inactive = partner(PartyRole.SUPPLIER, active = false)
        val closed = summary(Nature.EXPENSE, usable = false)
        payable(inactive, closed, prior = details())
        val otherParty = details(party = PartyId(UUID(9, 9)))
        assertEquals(NO_PARTY, refusal { payable(inactive, expense, prior = otherParty) })
        val otherAccount = details(account = ChartAccountId(UUID(9, 9)))
        assertEquals(NO_ACCOUNT, refusal { payable(inactive, closed, prior = otherAccount) })
        val nobody = details(party = null)
        assertEquals(NO_CUSTOMER, refusal { Classification.require(TitleKind.RECEIVABLE, nobody, null, revenue, nobody) })
    }
}

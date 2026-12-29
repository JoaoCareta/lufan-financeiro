package finance

import finance.shared.kernel.Actor
import finance.treasury.api.MovementId
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.test.web.servlet.request.RequestPostProcessor
import java.util.UUID

/**
 * O que o `seed/demo` grava e os testes usam: dois grupos que entram pelo mesmo realm, para o isolamento não depender do
 * emissor, e uma conta para cada acesso.
 */
object Demo {
    const val GROUP = "grupo-demo"
    const val COMPANY = "matriz"
    const val BRANCH = "filial"

    const val OTHER_GROUP = "outro-grupo"
    const val OTHER_COMPANY = "outra"

    const val REALM = "demonstracao"

    /** Administra [COMPANY] e [BRANCH]. */
    val administrator = account(1)

    /** Consulta [COMPANY], com os contatos dos parceiros e os saldos. */
    val reader = account(2)

    /** Consulta [COMPANY], sem os contatos dos parceiros nem os saldos. */
    val restricted = account(3)

    /** Participa de [COMPANY] sem nenhuma permissão. */
    val ungranted = account(4)

    /** Administra [OTHER_COMPANY], do outro grupo. */
    val otherAdministrator = account(5)

    /** O perfil de [COMPANY] que a [reader] e a [restricted] usam. */
    val profile: UUID = UUID.fromString("00000000-0000-4000-8000-000000000101")

    /** Um fornecedor de [COMPANY], com documento e contatos. */
    val party: UUID = UUID.fromString("00000000-0000-4000-8000-000000000201")

    /** Um grupo de receitas de [COMPANY] com contas. */
    val chartGroup: UUID = UUID.fromString("00000000-0000-4000-8000-000000000301")

    /** Uma conta do [chartGroup]. */
    val chartAccount: UUID = UUID.fromString("00000000-0000-4000-8000-000000000311")

    /** Uma conta em banco de [COMPANY], de onde saiu a [transfer]. */
    val financialAccount: UUID = UUID.fromString("00000000-0000-4000-8000-000000000401")

    /** O dinheiro em caixa de [COMPANY], onde a [transfer] entrou. */
    val cashAccount: UUID = UUID.fromString("00000000-0000-4000-8000-000000000402")

    /** Uma transferência de [COMPANY] que ninguém estornou. */
    val transfer: UUID = UUID.fromString("00000000-0000-4000-8000-000000000431")

    /** A saída da [transfer] na [financialAccount]. */
    val transferMovement = MovementId(UUID.fromString("00000000-0000-4000-8000-000000000441"))

    /** Um cliente de [COMPANY]. */
    val customer: UUID = UUID.fromString("00000000-0000-4000-8000-000000000202")

    /** Uma conta de despesa do plano de [COMPANY]. */
    val expenseAccount: UUID = UUID.fromString("00000000-0000-4000-8000-000000000315")

    /** Um título a pagar de [COMPANY], à [party], que venceu na véspera do dia dos retratos. */
    val payable: UUID = UUID.fromString("00000000-0000-4000-8000-000000000501")

    /** A primeira das três parcelas que o [customer] deve a [COMPANY]. */
    val receivable: UUID = UUID.fromString("00000000-0000-4000-8000-000000000503")

    /** Um título a pagar de [COMPANY] liquidado em parte, pela [payableSettlement]. */
    val settledPayable: UUID = UUID.fromString("00000000-0000-4000-8000-000000000506")
    val payableSettlement: UUID = UUID.fromString("00000000-0000-4000-8000-000000000521")

    /** Um título a receber de [COMPANY] liquidado inteiro, pela [receivableSettlement]. */
    val settledReceivable: UUID = UUID.fromString("00000000-0000-4000-8000-000000000507")
    val receivableSettlement: UUID = UUID.fromString("00000000-0000-4000-8000-000000000522")

    /** O emissor dos dois grupos, o mesmo que a aplicação recebe. */
    val issuer: String by lazy { checkNotNull(System.getenv("FINANCE_DEMO_ISSUER")) { "FINANCE_DEMO_ISSUER ausente" } }

    fun actor(account: UUID) = Actor(issuer, account.toString())

    /** O token da conta, que no realm da demonstração tem o id dela como assunto. */
    fun token(account: UUID): RequestPostProcessor = jwt().jwt { it.subject(account.toString()).issuer(issuer) }

    private fun account(number: Int) = UUID.fromString("00000000-0000-4000-8000-00000000000$number")
}

package finance

import finance.shared.kernel.Actor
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

    /** Consulta os parceiros de [COMPANY] com os contatos. */
    val reader = account(2)

    /** Consulta os parceiros de [COMPANY] sem os contatos. */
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

    /** O emissor dos dois grupos, o mesmo que a aplicação recebe. */
    val issuer: String by lazy { checkNotNull(System.getenv("FINANCE_DEMO_ISSUER")) { "FINANCE_DEMO_ISSUER ausente" } }

    fun actor(account: UUID) = Actor(issuer, account.toString())

    /** O token da conta, que no realm da demonstração tem o id dela como assunto. */
    fun token(account: UUID): RequestPostProcessor = jwt().jwt { it.subject(account.toString()).issuer(issuer) }

    private fun account(number: Int) = UUID.fromString("00000000-0000-4000-8000-00000000000$number")
}

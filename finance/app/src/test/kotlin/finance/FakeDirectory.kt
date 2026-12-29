package finance

import finance.access.application.DirectoryIdentity
import finance.access.domain.DirectoryPerson
import finance.access.domain.IdentityChange
import finance.access.domain.PersonInput
import finance.shared.kernel.Actor
import finance.shared.kernel.DomainError
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * O diretório de identidades dos testes: o assunto é o id da conta, cada pedido de gravação fica em [calls] e, com [refusal], é
 * recusado. A consulta só acha quem está em [people], pelo login.
 */
class FakeDirectory : DirectoryIdentity {
    val calls = CopyOnWriteArrayList<String>()
    val people = ConcurrentHashMap<String, DirectoryPerson>()
    var refusal: DomainError? = null

    override fun provision(issuer: String, account: UUID, input: PersonInput): String {
        call("cria ${input.trimmedLogin} ${input.trimmedEmail}".trim())
        return account.toString()
    }

    override fun find(issuer: String, login: String) = people[login]

    override fun update(identity: Actor, change: IdentityChange) {
        val fields = mapOf("login" to change.newLogin, "nome" to change.newName, "e-mail" to change.newEmail, "senha" to change.password)
        call("muda ${identity.subject} ${fields.filterValues { it != null }}")
    }

    override fun disable(identity: Actor) = call("desativa ${identity.subject}")

    private fun call(text: String) {
        refusal?.let { throw it }
        calls += text
    }
}

/** O método com que o `@TestBean` põe o [FakeDirectory] no lugar do Keycloak. */
const val FAKE_DIRECTORY = "finance.FakeDirectoryKt#fakeDirectory"

fun fakeDirectory(): DirectoryIdentity = FakeDirectory()

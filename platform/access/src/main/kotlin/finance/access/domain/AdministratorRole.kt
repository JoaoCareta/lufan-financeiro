package finance.access.domain

import finance.shared.kernel.CompanyId
import finance.shared.kernel.ensureNoConflict
import java.util.UUID

/**
 * O papel de administrador só sai numa edição pela mão do próprio titular ([own]): quem rebaixasse outro administrador
 * poderia, na edição seguinte, trocar a senha dele e tomar a conta ([IdentityChange.requireOwner]). Nem o titular o larga
 * quando a empresa ficaria sem administrador ([requireAnotherAdministrator]).
 */
fun AdminPerson.requireRoleKept(input: PersonInput, own: () -> Boolean, administrators: () -> Map<CompanyId, Set<UUID>>) {
    if (!administrator || input.administrator) return
    ensureNoConflict(own()) { "Um administrador não tira o papel de outro administrador" }
    requireAnotherAdministrator(id, administrators())
}

/**
 * Toda empresa mantém um administrador: sem ele, ninguém mais mudaria os acessos dela. A [person] só deixa de administrar
 * quando sobra outro em cada empresa tocada; [administrators] é quem administra cada uma, lido com o grupo travado, senão
 * dois administradores que saíssem ao mesmo tempo contariam um com o outro.
 */
fun requireAnotherAdministrator(person: UUID, administrators: Map<CompanyId, Set<UUID>>) =
    ensureNoConflict(administrators.values.none { it == setOf(person) }) { "A empresa precisa de ao menos um administrador" }

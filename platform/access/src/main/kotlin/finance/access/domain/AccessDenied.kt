package finance.access.domain

import finance.shared.kernel.Actor
import finance.shared.kernel.DomainError
import finance.shared.kernel.Keyed

/**
 * A negativa de acesso, com o que o histórico guarda dela: quem pediu, a ação que faltou e onde. Ela desfaz a transação do
 * comando e só é gravada depois, na borda da rota.
 */
class AccessDenied(val actor: Actor, val action: Keyed, val target: String) : DomainError.Forbidden()

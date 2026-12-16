package finance.sample.application

import finance.access.domain.PermissionCatalog

/** Exemplo ruim do `HarnessSelfTest`: o contexto de exemplo usa o domínio do Acesso sem passar pela `api`. */
class LeakFixture {
    fun modules() = PermissionCatalog.modules
}

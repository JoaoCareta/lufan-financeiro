package finance.sample

import finance.access.application.WorkContextQuery

/** Exemplo ruim do `HarnessSelfTest`: classe de um contexto fora das quatro camadas, que usa o Acesso sem passar pela `api`. */
class LooseFixture(val contexts: WorkContextQuery)

package finance.sample.application

import finance.access.api.CycleBackFixture

/** Exemplo ruim do `HarnessSelfTest`: metade de um ciclo entre o contexto de exemplo (`sample`) e o Acesso. */
class CycleFixture(val back: CycleBackFixture?)

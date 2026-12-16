package finance.access.api

import finance.sample.application.CycleFixture

/** Exemplo ruim do `HarnessSelfTest`: a outra metade do ciclo de `CycleFixture`. */
class CycleBackFixture(val there: CycleFixture?)

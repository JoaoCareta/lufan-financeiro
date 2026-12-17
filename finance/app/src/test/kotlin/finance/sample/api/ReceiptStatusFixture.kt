package finance.sample.api

import finance.shared.kernel.Keyed

/** Exemplo ruim do `HarnessSelfTest`: o vencido publicado como estado, só na chave. */
enum class ReceiptStatusFixture(override val key: String) : Keyed { PENDING("vencido"), }

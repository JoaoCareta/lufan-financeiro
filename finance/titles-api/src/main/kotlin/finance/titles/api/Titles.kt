package finance.titles.api

import finance.shared.kernel.CompanyEvent
import finance.shared.kernel.CompanyId
import finance.shared.kernel.Keyed
import java.util.UUID

/** Um título da empresa: uma parcela a pagar ou a receber. O id sozinho não basta para achá-lo. */
@JvmInline
value class TitleId(val value: UUID)

/** A natureza do título: o que a empresa deve ou o que devem a ela. */
enum class TitleKind(override val key: String) : Keyed {
    PAYABLE("payable"),
    RECEIVABLE("receivable"),
    ;

    override fun toString() = key
}

/** Um título da empresa foi lançado, alterado, cancelado ou liquidado, ou teve uma liquidação estornada. */
data class TitlesChanged(override val company: CompanyId) : CompanyEvent

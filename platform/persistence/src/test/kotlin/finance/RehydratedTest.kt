package finance

import finance.shared.adapters.persistence.rehydrated
import finance.shared.kernel.DomainError
import finance.shared.kernel.Email
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** O registro gravado volta pelas fábricas do domínio, e a recusa de uma delas é falha do servidor, e não de quem lê. */
@Tag("unit")
class RehydratedTest {
    @Test fun aStoredRecordOutsideTheRuleIsAServerFailure() {
        assertEquals("ana@empresa.example", rehydrated { Email.of("ana@empresa.example") })
        val failure = assertThrows<IllegalStateException> { rehydrated { Email.of("ana") } }
        assertTrue(failure.cause is DomainError.Invalid)
    }
}

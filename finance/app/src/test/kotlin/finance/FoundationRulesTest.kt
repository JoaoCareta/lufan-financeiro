package finance

import finance.shared.web.ClientAddress
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes
import java.time.ZoneOffset

/** Regras da aplicação e da borda web que não precisam de banco. */
@Tag("unit")
class FoundationRulesTest {
    @Test fun applicationClockIsUtc() {
        assertEquals(ZoneOffset.UTC, Application().clock().zone)
    }

    /** A auditoria grava o endereço do pedido em curso, com até 45 caracteres, e nada fora de um pedido. */
    @Test fun clientAddressIsTheCurrentRequestAddressUpTo45Characters() {
        assertNull(ClientAddress.current())
        val request = MockHttpServletRequest()
        RequestContextHolder.setRequestAttributes(ServletRequestAttributes(request))
        try {
            request.remoteAddr = "203.0.113.7"
            assertEquals("203.0.113.7", ClientAddress.current())
            request.remoteAddr = "2001:db8:".padEnd(60, '1')
            assertEquals("2001:db8:".padEnd(45, '1'), ClientAddress.current())
        } finally {
            RequestContextHolder.resetRequestAttributes()
        }
    }
}

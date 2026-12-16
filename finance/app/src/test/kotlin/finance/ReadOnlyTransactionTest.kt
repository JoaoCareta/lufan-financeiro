package finance

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate

/**
 * O que sustenta a regra `readsNeverWrite`: dentro de `readOnly = true`, o banco recusa a gravação. Quem avisa o banco é o driver, e
 * uma versão ou uma opção dele que deixasse de avisar tornaria a anotação só um enfeite.
 */
@SpringBootTest
class ReadOnlyTransactionTest @Autowired constructor(transactions: PlatformTransactionManager, private val db: JdbcTemplate) {
    private val reads = TransactionTemplate(transactions).apply { isReadOnly = true }

    @Test fun theDatabaseRefusesAWriteInsideARead() {
        val refusal = assertThrows<DataAccessException> { reads.executeWithoutResult { db.createGroup("leitura-que-grava") } }
        assertTrue("READ ONLY transaction" in refusal.mostSpecificCause.message.orEmpty(), refusal.toString())
    }
}

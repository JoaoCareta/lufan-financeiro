package finance

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.dao.DuplicateKeyException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** O que o próprio banco garante em Parceiros, mesmo que a aplicação erre. */
@SpringBootTest
@Transactional
class PartiesSchemaTest @Autowired constructor(private val db: JdbcTemplate) {
    private val company = "esquema-${UUID.randomUUID()}"

    @BeforeEach fun company() = db.createCompany(company)

    private fun insert(document: String? = null, request: UUID = UUID.randomUUID(), company: String = this.company) =
        UUID.randomUUID().also {
            db.update(
                "insert into party(company_id,id,name,document,active,revision,request_id) values(?,?,'Papelaria',?,true,1,?)",
                company,
                it,
                document,
                request,
            )
        }

    @Test fun oneDocumentAndOneRequestForEachCompany() {
        val request = UUID.randomUUID()
        insert("52998224725", request)
        assertThrows<DuplicateKeyException> { insert("52998224725") }
        assertThrows<DuplicateKeyException> { insert(request = request) }
        insert("52998224725", request, Demo.COMPANY)
        repeat(2) { insert() }
    }

    /** Com pontuação ou minúsculas, a chave única deixaria o mesmo documento entrar duas vezes. */
    @Test fun aDocumentHasOneWriting() {
        for (other in listOf("12abc34501de35", "12.ABC.345/01DE-35", "529.982.247-25", "123", "")) {
            assertThrows<DataIntegrityViolationException>(other) { insert(other) }
        }
        for (document in listOf("12ABC34501DE35", "52998224725")) insert(document)
    }

    @Test fun aRoleBelongsToAPartyOfTheSameCompany() {
        val party = insert()
        fun give(role: String, company: String = this.company) =
            db.update("insert into party_role(company_id,party_id,role) values(?,?,?)", company, party, role)
        assertEquals(1, give("customer"))
        assertThrows<DuplicateKeyException> { give("customer") }
        assertThrows<DataIntegrityViolationException> { give("supplier", Demo.COMPANY) }
        assertThrows<DataIntegrityViolationException> { give("chefe") }
    }
}

package finance

import finance.shared.kernel.DomainError
import finance.shared.kernel.replayedCreation
import finance.shared.kernel.replayedEdit
import finance.shared.kernel.requireRevision
import finance.shared.kernel.staleRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** A edição concorrente e a criação repetida de qualquer cadastro. */
@Tag("unit")
class RevisionTest {
    private val message = "Este cadastro mudou; recarregue antes de salvar"

    private fun conflict(block: () -> Unit) = assertThrows<DomainError.Conflict>(block).message

    @Test fun staleRevisionsAreConflicts() {
        requireRevision(3, 3)
        assertEquals(message, conflict { requireRevision(3, 2) })
        assertEquals(message, conflict { staleRecord() })
    }

    /** A criação repetida devolve o cadastro gravado; o id em uso com outro conteúdo, onde for, recusa. */
    @Test fun aCreationReplaysTheSavedRecordAndRefusesAnIdTakenElsewhere() {
        assertEquals("gravada", replayedCreation("gravada") { it == "gravada" })
        assertNull(replayedCreation<String>(null) { true })
        assertEquals(message, conflict { replayedCreation("gravada") { false } })
        assertEquals(message, conflict { replayedCreation<String>(null, taken = true) { true } })
    }

    /** A edição repetida leu a revisão anterior e já encontra gravado o que pede; o resto segue para a conferência da revisão. */
    @Test fun anEditReplaysOnlyTheNextRevisionThatAlreadyHoldsIt() {
        fun replayed(actual: Int, read: Int, asked: String = "gravada") = replayedEdit("gravada", actual, read) { it == asked }
        assertEquals("gravada", replayed(actual = 3, read = 2))
        assertNull(replayed(actual = 3, read = 2, asked = "outra"))
        for (read in listOf(1, 3, 4)) assertNull(replayed(actual = 3, read = read))
    }
}

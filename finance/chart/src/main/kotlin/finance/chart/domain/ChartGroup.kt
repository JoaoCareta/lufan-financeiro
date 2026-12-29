package finance.chart.domain

import finance.chart.api.Nature
import finance.shared.kernel.FIRST_REVISION
import finance.shared.kernel.requireRevision
import java.util.UUID

/**
 * Grupo de contas: a linha do DRE em que as contas dele se somam, e a natureza delas, que não muda. Cada comportamento devolve o
 * grupo que ele passa a ser. O que depende dos vizinhos é conferido pelo [Chart].
 */
class ChartGroup private constructor(val id: UUID, val nature: Nature, val name: ChartName, val active: Boolean, val revision: Int) {
    internal fun change(edit: GroupEdit): ChartGroup {
        requireRevision(revision, edit.revision)
        return ChartGroup(id, nature, edit.name, edit.active, revision + 1)
    }

    /** A edição para [next] tira o grupo de uso. Só essa entra no histórico. */
    fun deactivatedBy(next: ChartGroup) = active && !next.active

    /** Um pedido repetido com os mesmos dados devolve o grupo já criado, desde que ele ainda não tenha sido editado. */
    fun replays(nature: Nature, name: ChartName) = revision == FIRST_REVISION && this.nature == nature && this.name == name

    /** O nome e a situação que a edição pede já são os deste grupo. */
    fun replays(edit: GroupEdit) = name == edit.name && active == edit.active

    companion object {
        internal fun register(id: UUID, nature: Nature, name: ChartName) = ChartGroup(id, nature, name, active = true, FIRST_REVISION)

        /** O grupo como foi gravado. */
        fun stored(id: UUID, nature: Nature, name: ChartName, active: Boolean, revision: Int) =
            ChartGroup(id, nature, name, active, revision)
    }
}

/** A edição de quem leu a [revision] do grupo. A natureza não se edita: ela mudaria o sinal do que já foi lançado. */
data class GroupEdit(val name: ChartName, val active: Boolean, val revision: Int)

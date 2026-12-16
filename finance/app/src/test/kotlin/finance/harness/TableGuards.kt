package finance.harness

import java.io.File

/**
 * O que as migrações, rodadas na ordem, deixam no banco sobre quem pode mudar a linha de uma tabela: os gatilhos que recusam e as
 * chaves estrangeiras em cascata, que a mudam sem acionar gatilho. A tabela apagada leva os dois; a renomeada os carrega. Só o
 * gatilho de [conditional] pode recusar sob condição: nos outros, o `signal` é o primeiro comando.
 */
class TableGuards(migrations: List<File>, private val conditional: String) {
    private data class Trigger(val table: String, val event: String, val refuses: Boolean)

    private val triggers = mutableMapOf<String, Trigger>()
    private val cascades = mutableMapOf<String, String>()
    private val views = mutableSetOf<String>()

    init {
        migrations.flatMap { SqlText.code(it.readText()).replace("`", "").lowercase().split(start) }.forEach(::run)
    }

    fun refuses(trigger: String, event: String, table: String) = triggers[trigger] == Trigger(table, event, refuses = true)

    fun cascades(table: String) = table in cascades.values

    /** O banco não aceita gatilho numa visão. */
    fun isView(table: String) = table in views

    private fun run(statement: String) {
        view.find(statement)?.let { views += it.groupValues[1] }
        droppedTable.find(statement)?.let { match ->
            val tables = match.groupValues[1].split(",").map(String::trim)
            triggers.values.removeAll { it.table in tables }
            cascades.values.removeAll(tables)
        }
        droppedTrigger.find(statement)?.let { triggers -= it.groupValues[1] }
        trigger.find(statement)?.destructured?.let { (kept, name, event, table, body) ->
            val refuses = refusal.containsMatchIn(body) || name == conditional && "signal sqlstate '45000'" in body
            if (kept.isEmpty() || name !in triggers) triggers[name] = Trigger(table, event, refuses)
        }
        changedTable.find(statement)?.let { changeKeys(it.groupValues[1], statement) }
        val renames = if (statement.startsWith("rename")) renamedPair.findAll(statement) else alterRename.findAll(statement)
        renames.forEach { rename(it.groupValues[1], it.groupValues[2]) }
    }

    private fun changeKeys(table: String, statement: String) {
        droppedKey.findAll(statement).forEach { cascades -= it.groupValues[1] }
        cascade.findAll(statement).forEach { cascades[it.groupValues[1].ifEmpty { "$table, sem nome" }] = table }
    }

    private fun rename(from: String, to: String) {
        triggers.replaceAll { _, trigger -> if (trigger.table == from) trigger.copy(table = to) else trigger }
        cascades.replaceAll { _, table -> if (table == from) to else table }
    }

    private companion object {
        val start = Regex("""(?=\b(?:create|alter|drop|rename)\s+(?:or\s+replace\s+)?(?:table|trigger|view)\b)""")
        val view = Regex("""^create\s+(?:or\s+replace\s+)?view\s+(\w+)""")
        val droppedTable = Regex("""^(?:drop|create\s+or\s+replace)\s+table\s+(?:if\s+exists\s+)?([\w\s,]+)""")
        val droppedTrigger = Regex("""^drop\s+trigger\s+(?:if\s+exists\s+)?(\w+)""")
        val trigger = Regex(
            """^create\s+(?:or\s+replace\s+)?trigger\s+(if\s+not\s+exists\s+)?(\w+)\s+before\s+(update|delete)\s+on\s+(\w+)""" +
                """\s+for\s+each\s+row\s+([\s\S]*)""",
        )
        val refusal = Regex("""^(?:begin\s+)?signal\s+sqlstate\s+'45000'""")
        val changedTable = Regex("""^(?:create|alter)\s+(?:or\s+replace\s+)?table\s+(?:if\s+(?:not\s+)?exists\s+)?(\w+)""")
        val droppedKey = Regex("""\bdrop\s+(?:foreign\s+key|constraint)\s+(?:if\s+exists\s+)?(\w+)""")
        val cascade = Regex(
            """(?:\bconstraint\s+(\w+)\s+foreign\s+key[^()]*\([^)]*\)\s*)?\breferences\s+\w+\s*\([^)]*\)""" +
                """(?:\s+on\s+(?:update|delete)\s+(?:restrict|no\s+action))?\s+on\s+(?:update|delete)\s+(?:cascade|set\s+null)\b""",
        )
        val renamedPair = Regex("""\b(\w+)\s+to\s+(\w+)""")
        val alterRename = Regex("""^alter\s+table\s+(\w+)\s[^;]*?\brename\s+(?:to\s+|as\s+)?(?!column\b|index\b|key\b)(\w+)""")
    }
}

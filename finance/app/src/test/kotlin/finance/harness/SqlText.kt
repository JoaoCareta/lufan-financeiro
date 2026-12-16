package finance.harness

/** Leitura das migrações como texto, para as regras do harness. */
object SqlText {
    private val noise = Regex("""--[^\n]*|/\*[\s\S]*?\*/|'[^']*'""")
    private val key = Regex("""'[^'\s]*'""")

    /** O SQL sem comentários e com as frases (a mensagem de um gatilho) vazias; a chave entre aspas, como a de um `enum`, fica. */
    fun code(text: String): String =
        noise.replace(text) { match -> match.value.takeIf(key::matches) ?: if (match.value.startsWith("'")) "''" else "" }

    /** Só os nomes: o [code] sem as chaves. */
    fun names(text: String): String = key.replace(code(text), "''")
}

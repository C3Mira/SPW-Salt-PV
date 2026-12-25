package io.saltpv

/** 极小的 JSON 解析器：对象、数组、字符串、数字(Double)、布尔、null。 */
class Json(private val s: String) {
    private var i = 0
    private fun skip() { while (i < s.length && (s[i].isWhitespace() || s[i] == ',' || s[i] == ':')) i++ }

    fun value(depth: Int = 0): Any? {
        require(depth < 64)
        skip()
        return when (s[i]) {
            '{' -> {
                i++
                val map = HashMap<String, Any?>()
                while (true) {
                    skip()
                    if (s[i] == '}') break
                    val key = value(depth + 1) as String
                    map[key] = value(depth + 1)
                }
                i++
                map
            }
            '[' -> {
                i++
                val list = ArrayList<Any?>()
                while (true) {
                    skip()
                    if (s[i] == ']') break
                    list.add(value(depth + 1))
                }
                i++
                list
            }
            '"' -> string()
            else -> {
                val start = i
                while (i < s.length && s[i] !in ",]} \n\r\t") i++
                when (val word = s.substring(start, i)) {
                    "true" -> true
                    "false" -> false
                    "null" -> null
                    else -> word.toDouble()
                }
            }
        }
    }

    private fun string(): String {
        val out = StringBuilder()
        i++
        while (s[i] != '"') {
            var c = s[i++]
            if (c == '\\') {
                c = when (val e = s[i++]) {
                    'n' -> '\n'
                    't' -> '\t'
                    'r' -> '\r'
                    'b' -> '\b'
                    'f' -> 12.toChar()
                    'u' -> s.substring(i, i + 4).toInt(16).toChar().also { i += 4 }
                    else -> e
                }
            }
            out.append(c)
        }
        i++
        return out.toString()
    }
}

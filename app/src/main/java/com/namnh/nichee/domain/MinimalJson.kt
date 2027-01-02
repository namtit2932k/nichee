package com.namnh.nichee.domain

/**
 * Lightweight, zero-dependency, pure-Kotlin RFC 8259 JSON AST, parser, and pretty-printer.
 * Used for offline JSON backup/restore so serialization is 100% JVM unit-testable without
 * Android org.json stubs or adding external serialization libraries.
 */
sealed interface JsonValue {
    data class Obj(val fields: Map<String, JsonValue>) : JsonValue
    data class Arr(val items: List<JsonValue>) : JsonValue
    data class Str(val value: String) : JsonValue
    data class Num(val value: Double, val raw: String = value.toString()) : JsonValue
    data class Bool(val value: Boolean) : JsonValue
    data object Null : JsonValue
}

object MinimalJson {

    private const val MAX_NESTING_DEPTH = 32

    fun parse(input: String): JsonValue {
        val parser = Parser(input)
        val value = parser.parseValue(depth = 0)
        parser.skipWhitespace()
        if (!parser.isAtEnd()) {
            throw IllegalArgumentException("Unexpected trailing character at index ${parser.pos}")
        }
        return value
    }

    fun stringify(value: JsonValue, indentStep: Int = 2, pretty: Boolean = true): String {
        val sb = StringBuilder(512)
        writeValue(sb, value, indent = 0, indentStep = indentStep, pretty = pretty)
        if (pretty) sb.append('\n')
        return sb.toString()
    }

    private fun writeValue(sb: StringBuilder, value: JsonValue, indent: Int, indentStep: Int, pretty: Boolean) {
        when (value) {
            is JsonValue.Null -> sb.append("null")
            is JsonValue.Bool -> sb.append(if (value.value) "true" else "false")
            is JsonValue.Num -> {
                if (value.value.isFinite()) {
                    sb.append(value.raw)
                } else {
                    sb.append("0")
                }
            }
            is JsonValue.Str -> writeEscapedString(sb, value.value)
            is JsonValue.Arr -> {
                if (value.items.isEmpty()) {
                    sb.append("[]")
                    return
                }
                if (!pretty) {
                    sb.append('[')
                    for (idx in value.items.indices) {
                        if (idx > 0) sb.append(',')
                        writeValue(sb, value.items[idx], indent = 0, indentStep = 0, pretty = false)
                    }
                    sb.append(']')
                    return
                }
                sb.append("[\n")
                val childIndent = indent + indentStep
                value.items.forEachIndexed { idx, item ->
                    appendIndent(sb, childIndent)
                    writeValue(sb, item, childIndent, indentStep, pretty = true)
                    if (idx < value.items.lastIndex) sb.append(',')
                    sb.append('\n')
                }
                appendIndent(sb, indent)
                sb.append(']')
            }
            is JsonValue.Obj -> {
                if (value.fields.isEmpty()) {
                    sb.append("{}")
                    return
                }
                if (!pretty) {
                    sb.append('{')
                    var first = true
                    for ((k, v) in value.fields) {
                        if (!first) sb.append(',')
                        first = false
                        writeEscapedString(sb, k)
                        sb.append(':')
                        writeValue(sb, v, indent = 0, indentStep = 0, pretty = false)
                    }
                    sb.append('}')
                    return
                }
                sb.append("{\n")
                val childIndent = indent + indentStep
                var remaining = value.fields.size
                for ((k, v) in value.fields) {
                    remaining--
                    appendIndent(sb, childIndent)
                    writeEscapedString(sb, k)
                    sb.append(": ")
                    writeValue(sb, v, childIndent, indentStep, pretty = true)
                    if (remaining > 0) sb.append(',')
                    sb.append('\n')
                }
                appendIndent(sb, indent)
                sb.append('}')
            }
        }
    }

    private fun appendIndent(sb: StringBuilder, spaces: Int) {
        repeat(spaces) { sb.append(' ') }
    }

    private fun writeEscapedString(sb: StringBuilder, text: String) {
        sb.append('"')
        for (ch in text) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u")
                        sb.append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    private class Parser(private val text: String) {
        var pos: Int = 0

        fun isAtEnd(): Boolean = pos >= text.length

        fun skipWhitespace() {
            while (pos < text.length) {
                when (text[pos]) {
                    ' ', '\t', '\r', '\n' -> pos++
                    else -> return
                }
            }
        }

        fun parseValue(depth: Int): JsonValue {
            if (depth > MAX_NESTING_DEPTH) {
                throw IllegalArgumentException("JSON nesting exceeds limit of $MAX_NESTING_DEPTH")
            }
            skipWhitespace()
            if (isAtEnd()) throw IllegalArgumentException("Unexpected end of JSON")
            return when (text[pos]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> JsonValue.Str(parseString())
                't' -> parseLiteral("true", JsonValue.Bool(true))
                'f' -> parseLiteral("false", JsonValue.Bool(false))
                'n' -> parseLiteral("null", JsonValue.Null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character '${text[pos]}' at index $pos")
            }
        }

        private fun parseObject(depth: Int): JsonValue.Obj {
            pos++ // consume '{'
            skipWhitespace()
            val fields = LinkedHashMap<String, JsonValue>()
            if (!isAtEnd() && text[pos] == '}') {
                pos++
                return JsonValue.Obj(fields)
            }
            while (true) {
                skipWhitespace()
                if (isAtEnd() || text[pos] != '"') {
                    throw IllegalArgumentException("Expected string key at index $pos")
                }
                val key = parseString()
                skipWhitespace()
                if (isAtEnd() || text[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' at index $pos")
                }
                pos++
                fields[key] = parseValue(depth)
                skipWhitespace()
                if (isAtEnd()) throw IllegalArgumentException("Unterminated JSON object")
                when (text[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return JsonValue.Obj(fields)
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at index $pos")
                }
            }
        }

        private fun parseArray(depth: Int): JsonValue.Arr {
            pos++ // consume '['
            skipWhitespace()
            val items = ArrayList<JsonValue>()
            if (!isAtEnd() && text[pos] == ']') {
                pos++
                return JsonValue.Arr(items)
            }
            while (true) {
                items.add(parseValue(depth))
                skipWhitespace()
                if (isAtEnd()) throw IllegalArgumentException("Unterminated JSON array")
                when (text[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return JsonValue.Arr(items)
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at index $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // consume opening '"'
            val sb = StringBuilder()
            while (pos < text.length) {
                val ch = text[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (isAtEnd()) throw IllegalArgumentException("Unterminated escape sequence")
                        when (val esc = text[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > text.length) {
                                    throw IllegalArgumentException("Truncated unicode escape at index $pos")
                                }
                                val hex = text.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Invalid unicode escape \\u$hex")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                        }
                    }
                    else -> {
                        if (ch.code < 0x20) {
                            throw IllegalArgumentException("Unescaped control character at index ${pos - 1}")
                        }
                        sb.append(ch)
                    }
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun parseNumber(): JsonValue.Num {
            val start = pos
            if (text[pos] == '-') pos++
            if (isAtEnd() || text[pos] !in '0'..'9') {
                throw IllegalArgumentException("Invalid number at index $start")
            }
            if (text[pos] == '0') {
                pos++
            } else {
                while (pos < text.length && text[pos] in '0'..'9') pos++
            }
            if (pos < text.length && text[pos] == '.') {
                pos++
                if (isAtEnd() || text[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid fractional number at index $start")
                }
                while (pos < text.length && text[pos] in '0'..'9') pos++
            }
            if (pos < text.length && (text[pos] == 'e' || text[pos] == 'E')) {
                pos++
                if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) pos++
                if (isAtEnd() || text[pos] !in '0'..'9') {
                    throw IllegalArgumentException("Invalid exponent at index $start")
                }
                while (pos < text.length && text[pos] in '0'..'9') pos++
            }
            val raw = text.substring(start, pos)
            val parsed = raw.toDoubleOrNull()
                ?: throw IllegalArgumentException("Malformed number '$raw'")
            return JsonValue.Num(parsed, raw)
        }

        private fun parseLiteral(expected: String, result: JsonValue): JsonValue {
            if (!text.startsWith(expected, startIndex = pos)) {
                throw IllegalArgumentException("Expected '$expected' at index $pos")
            }
            pos += expected.length
            return result
        }
    }
}

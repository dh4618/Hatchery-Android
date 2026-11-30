package io.github.dh4618.hatchery.core

// JSON as plain Kotlin values — null, Boolean, Long, Double, String, List<Any?> and
// Map<String, Any?> — which is also how Firestore hands documents to Android, so a cloud
// document and a backup are read by the same code.
//
// Reading stored data is forgiving, as it is everywhere in the app: a field of the wrong
// type is treated as absent, and a list keeps the elements it can read. The rules for what
// counts as absent are the prototype's, which the parity fixtures hold the port to.

typealias JsonObject = Map<String, Any?>

object Json {
    fun parse(text: String): Any? = Parser(text).run {
        val value = readValue()
        skipSpace()
        if (pos != text.length) throw IllegalArgumentException("trailing characters at $pos")
        value
    }

    /** Parses, or null for anything that is not JSON. */
    fun parseOrNull(text: String): Any? = try { parse(text) } catch (e: IllegalArgumentException) { null }

    fun write(value: Any?, pretty: Boolean = false, sortKeys: Boolean = false): String =
        StringBuilder().also { write(value, it, pretty, sortKeys, 0) }.toString()

    private fun write(v: Any?, out: StringBuilder, pretty: Boolean, sort: Boolean, depth: Int) {
        when (v) {
            null -> out.append("null")
            is Boolean -> out.append(v)
            is Int, is Long, is Short, is Byte -> out.append(v)
            is Double -> out.append(number(v))
            is Float -> out.append(number(v.toDouble()))
            is String -> string(v, out)
            is Map<*, *> -> {
                if (v.isEmpty()) { out.append("{}"); return }
                val keys = v.keys.map { it.toString() }.let { if (sort) it.sorted() else it }
                out.append('{')
                keys.forEachIndexed { i, k ->
                    if (i > 0) out.append(',')
                    if (pretty) newline(out, depth + 1)
                    string(k, out)
                    out.append(if (pretty) " : " else ":")
                    write(v[k], out, pretty, sort, depth + 1)
                }
                if (pretty) newline(out, depth)
                out.append('}')
            }
            is Iterable<*> -> {
                val items = v.toList()
                if (items.isEmpty()) { out.append("[]"); return }
                out.append('[')
                items.forEachIndexed { i, item ->
                    if (i > 0) out.append(',')
                    if (pretty) newline(out, depth + 1)
                    write(item, out, pretty, sort, depth + 1)
                }
                if (pretty) newline(out, depth)
                out.append(']')
            }
            else -> string(v.toString(), out)
        }
    }

    /** Whole numbers without a decimal point, as JavaScript and the iOS app write them. */
    private fun number(d: Double): String = when {
        d.isNaN() || d.isInfinite() -> "null"
        d == Math.rint(d) && Math.abs(d) < 1e15 -> d.toLong().toString()
        else -> d.toString()
    }

    private fun newline(out: StringBuilder, depth: Int) {
        out.append('\n')
        repeat(depth) { out.append("  ") }
    }

    private fun string(s: String, out: StringBuilder) {
        out.append('"')
        for (c in s) {
            when (c) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                else -> if (c < ' ') out.append(String.format("\\u%04x", c.code)) else out.append(c)
            }
        }
        out.append('"')
    }

    private class Parser(val text: String) {
        var pos = 0

        fun skipSpace() {
            while (pos < text.length && text[pos].isWhitespace()) pos++
        }

        fun readValue(): Any? {
            skipSpace()
            if (pos >= text.length) fail("unexpected end")
            return when (val c = text[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c.isDigit()) readNumber() else fail("unexpected '$c'")
            }
        }

        fun literal(word: String, value: Any?): Any? {
            if (!text.startsWith(word, pos)) fail("expected $word")
            pos += word.length
            return value
        }

        fun readObject(): Map<String, Any?> {
            pos++
            val map = LinkedHashMap<String, Any?>()
            skipSpace()
            if (peek() == '}') { pos++; return map }
            while (true) {
                skipSpace()
                if (peek() != '"') fail("expected a key")
                val key = readString()
                skipSpace()
                if (peek() != ':') fail("expected ':'")
                pos++
                map[key] = readValue()
                skipSpace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> { pos++; return map }
                    else -> fail("expected ',' or '}'")
                }
            }
        }

        fun readArray(): List<Any?> {
            pos++
            val list = ArrayList<Any?>()
            skipSpace()
            if (peek() == ']') { pos++; return list }
            while (true) {
                list.add(readValue())
                skipSpace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> fail("expected ',' or ']'")
                }
            }
        }

        fun readString(): String {
            pos++
            val out = StringBuilder()
            while (true) {
                if (pos >= text.length) fail("unterminated string")
                when (val c = text[pos++]) {
                    '"' -> return out.toString()
                    '\\' -> {
                        if (pos >= text.length) fail("unterminated escape")
                        when (val e = text[pos++]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (pos + 4 > text.length) fail("short \\u escape")
                                out.append(text.substring(pos, pos + 4).toInt(16).toChar())
                                pos += 4
                            }
                            else -> fail("bad escape '\\$e'")
                        }
                    }
                    else -> out.append(c)
                }
            }
        }

        fun readNumber(): Any {
            val start = pos
            if (peek() == '-') pos++
            while (pos < text.length && (text[pos].isDigit() || text[pos] in ".eE+-")) pos++
            val raw = text.substring(start, pos)
            val whole = raw.none { it == '.' || it == 'e' || it == 'E' }
            if (whole) raw.toLongOrNull()?.let { return it }
            return raw.toDoubleOrNull() ?: fail("bad number '$raw'")
        }

        fun peek(): Char = if (pos < text.length) text[pos] else '\u0000'

        fun fail(why: String): Nothing = throw IllegalArgumentException("$why at $pos")
    }
}

// ---- reading forgivingly ----

fun JsonObject.string(key: String): String? = this[key] as? String

/** A string where empty means absent — the web app tests these for truthiness, so "" and
 *  null behave the same in every rule. */
fun JsonObject.nonEmptyString(key: String): String? = string(key)?.takeIf { it.isNotEmpty() }

/** A whole number, from a JSON integer or a float with nothing after the point. */
fun JsonObject.int(key: String): Int? = wholeNumber(this[key])

fun wholeNumber(v: Any?): Int? = when (v) {
    is Int -> v
    is Long -> if (v in Int.MIN_VALUE..Int.MAX_VALUE) v.toInt() else null
    is Double -> if (v.isFinite() && v == Math.floor(v) && Math.abs(v) < 2.0e9) v.toInt() else null
    is Float -> wholeNumber(v.toDouble())
    else -> null
}

/** Any number, as a Double. */
fun number(v: Any?): Double? = when (v) {
    is Int -> v.toDouble()
    is Long -> v.toDouble()
    is Double -> v
    is Float -> v.toDouble()
    else -> null
}

/** JavaScript truthiness, for fields the web app reads as `if (x.field)`. */
fun truthy(v: Any?): Boolean = when (v) {
    null -> false
    is Boolean -> v
    is Number -> number(v).let { it != null && it != 0.0 && !it.isNaN() }
    is String -> v.isNotEmpty()
    else -> true
}

fun JsonObject.truthy(key: String): Boolean = truthy(this[key])

/** The elements that read; the ones that do not are dropped, not fatal. Null when the field
 *  is absent or not a list. */
fun <T> JsonObject.lossy(key: String, read: (Any?) -> T?): List<T>? =
    (this[key] as? List<*>)?.mapNotNull(read)

@Suppress("UNCHECKED_CAST")
fun asObject(v: Any?): JsonObject? = (v as? Map<*, *>)?.takeIf { m -> m.keys.all { it is String } } as JsonObject?

/** Integers only, as a list of Swift `Int`s reads. */
fun asInt(v: Any?): Int? = when (v) {
    is Int -> v
    is Long -> if (v in Int.MIN_VALUE..Int.MAX_VALUE) v.toInt() else null
    else -> null
}

/** Sorted, keeping equal elements in the order they came — given the rules' "is less than",
 *  as the Swift port writes them. Kotlin's sort is stable, so this is a comparator. */
fun <T> List<T>.stableSorted(less: (T, T) -> Boolean): List<T> =
    sortedWith { a, b -> if (less(a, b)) -1 else if (less(b, a)) 1 else 0 }

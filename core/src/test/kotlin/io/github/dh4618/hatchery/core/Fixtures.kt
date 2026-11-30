package io.github.dh4618.hatchery.core

// The parity fixtures, which the prototype's scripts/make-fixtures.mjs wrote from the web
// app's own rules and the iOS app's tests hold its port to. These are the expected answers,
// so they are compared as plain JSON values rather than read forgivingly.

object Fixture {
    fun load(name: String): Any? {
        val stream = Fixture::class.java.getResourceAsStream("/fixtures/$name.json")
            ?: error("missing fixture $name.json")
        return Json.parse(stream.bufferedReader().readText())
    }

    fun list(name: String): List<JsonObject> = (load(name) as List<*>).map { asObject(it)!! }
}

/** A JSON value in one canonical form, so what the port produced and what a fixture holds
 *  compare equal when they say the same: whole numbers as Longs, map keys sorted, and a key
 *  holding null the same as one that is absent. */
fun norm(v: Any?): Any? = when (v) {
    null -> null
    is Map<*, *> -> v.entries.filter { it.value != null }.associate { it.key.toString() to norm(it.value) }.toSortedMap()
    is Iterable<*> -> v.map { norm(it) }
    is Int -> v.toLong()
    is Long -> v
    is UInt -> v.toLong()
    is Float -> norm(v.toDouble())
    is Double -> if (v == Math.rint(v) && Math.abs(v) < 9.0e15) v.toLong() else v
    else -> v
}

@Suppress("UNCHECKED_CAST")
fun JsonObject.obj(key: String): JsonObject = asObject(this[key]) ?: error("no object at $key")

fun JsonObject.objects(key: String): List<JsonObject> = (this[key] as List<*>).map { asObject(it)!! }

fun JsonObject.strings(key: String): List<String> = (this[key] as List<*>).map { it as String }

fun JsonObject.long(key: String): Long = (this[key] as Number).toLong()

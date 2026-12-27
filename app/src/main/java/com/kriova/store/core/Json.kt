package com.kriova.store.core

import android.util.JsonReader
import android.util.JsonToken
import java.io.Reader
import java.io.StringReader

/** Membaca satu nilai JSON menjadi Map / List / String / Long / Double / Boolean / null. */
fun JsonReader.readTree(): Any? =
    when (peek()) {
        JsonToken.BEGIN_OBJECT -> {
            val map = LinkedHashMap<String, Any?>()
            beginObject()
            while (hasNext()) map[nextName()] = readTree()
            endObject()
            map
        }
        JsonToken.BEGIN_ARRAY -> {
            val list = ArrayList<Any?>()
            beginArray()
            while (hasNext()) list.add(readTree())
            endArray()
            list
        }
        JsonToken.STRING -> nextString()
        JsonToken.NUMBER -> {
            val raw = nextString()
            raw.toLongOrNull() ?: raw.toDoubleOrNull()
        }
        JsonToken.BOOLEAN -> nextBoolean()
        JsonToken.NULL -> {
            nextNull()
            null
        }
        else -> {
            skipValue()
            null
        }
    }

fun parseJson(text: String): Any? = JsonReader(StringReader(text) as Reader).use { it.readTree() }

// Pembaca aman: data dari internet tidak boleh dipercaya bentuknya.
@Suppress("UNCHECKED_CAST")
fun Any?.obj(): Map<String, Any?> = this as? Map<String, Any?> ?: emptyMap()

fun Any?.list(): List<Any?> = this as? List<Any?> ?: emptyList()

fun Any?.str(): String = this as? String ?: ""

fun Any?.long(): Long = (this as? Number)?.toLong() ?: (this as? String)?.toLongOrNull() ?: 0L

fun Any?.bool(): Boolean = this as? Boolean ?: false

/** Ambil bertingkat: tree.at("owner", "login"). */
fun Any?.at(vararg path: String): Any? {
    var node: Any? = this
    for (key in path) node = node.obj()[key]
    return node
}

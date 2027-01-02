@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package org.json

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

class JSONException(message: String) : RuntimeException(message)

private fun toElement(v: Any?): JsonElement = when (v) {
    null -> JsonNull
    is JSONObject -> JsonObject(v.map.toMap())
    is JSONArray -> JsonArray(v.list.toList())
    is JsonElement -> v
    is Boolean -> JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    else -> JsonPrimitive(v.toString())
}

private fun fromElement(e: JsonElement?): Any? = when (e) {
    null -> null
    is JsonObject -> JSONObject(e.toMutableMap())
    is JsonArray -> JSONArray(e.toMutableList())
    is JsonNull -> JSONObject.NULL
    is JsonPrimitive -> if (e.isString) e.content else e.booleanOrNull ?: e.longOrNull ?: e.doubleOrNull ?: e.content
}

private fun number(e: JsonElement?) = (e as? JsonPrimitive)?.content?.toDoubleOrNull()

private fun parse(text: String): JsonElement =
    try { Json.parseToJsonElement(text) } catch (e: IllegalArgumentException) { throw JSONException(e.message ?: "JSON illisible") }

/** Sous-ensemble de org.json (fourni par Android) utilisé par le jeu. */
class JSONObject internal constructor(internal val map: MutableMap<String, JsonElement>) {
    constructor() : this(mutableMapOf())
    constructor(text: String) : this((parse(text) as? JsonObject ?: throw JSONException("objet attendu")).toMutableMap())

    fun put(key: String, value: Any?) = apply { if (value == null) map.remove(key) else map[key] = toElement(value) }
    fun has(key: String) = key in map
    fun isNull(key: String) = map[key].let { it == null || it is JsonNull }

    private fun <T> need(key: String, v: T?): T = v ?: throw JSONException("« $key » absent ou invalide")
    fun getInt(key: String) = need(key, number(map[key])).toInt()
    fun getDouble(key: String) = need(key, number(map[key]))
    fun getString(key: String): String = need(key, (map[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content)
    fun getJSONArray(key: String) = need(key, optJSONArray(key))
    fun getJSONObject(key: String) = need(key, optJSONObject(key))

    fun opt(key: String): Any? = fromElement(map[key])
    fun optString(key: String, def: String = ""): String = map[key]?.let { (it as? JsonPrimitive)?.content ?: it.toString() } ?: def
    fun optInt(key: String, def: Int = 0) = number(map[key])?.toInt() ?: def
    fun optDouble(key: String, def: Double = Double.NaN) = number(map[key]) ?: def
    fun optBoolean(key: String, def: Boolean = false) = (map[key] as? JsonPrimitive)?.booleanOrNull ?: def
    fun optJSONObject(key: String) = (map[key] as? JsonObject)?.let { JSONObject(it.toMutableMap()) }
    fun optJSONArray(key: String) = (map[key] as? JsonArray)?.let { JSONArray(it.toMutableList()) }

    override fun toString() = toElement(this).toString()

    companion object { val NULL = object { override fun toString() = "null" } }
}

class JSONArray internal constructor(internal val list: MutableList<JsonElement>) {
    constructor(values: Collection<*>) : this(values.mapTo(mutableListOf()) { toElement(it) })

    fun length() = list.size
    private fun at(i: Int) = list.getOrNull(i) ?: throw JSONException("pas d'élément $i")
    fun getDouble(i: Int) = number(at(i)) ?: throw JSONException("nombre attendu")
    fun getInt(i: Int) = getDouble(i).toInt()
    fun getString(i: Int) = (at(i) as? JsonPrimitive)?.content ?: throw JSONException("texte attendu")
    fun getJSONObject(i: Int) = JSONObject((at(i) as? JsonObject ?: throw JSONException("objet attendu")).toMutableMap())
    fun getJSONArray(i: Int) = JSONArray((at(i) as? JsonArray ?: throw JSONException("liste attendue")).toMutableList())
    override fun toString() = toElement(this).toString()
}

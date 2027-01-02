package com.leo.arperso

import platform.Foundation.NSUserDefaults

internal object PrefStore {
    private val d get() = NSUserDefaults.standardUserDefaults
    fun has(key: String) = d.objectForKey(key) != null
    fun getString(key: String) = d.stringForKey(key)
    fun getBoolean(key: String) = d.boolForKey(key)
    fun getInt(key: String) = d.integerForKey(key).toInt()
    fun getFloat(key: String) = d.floatForKey(key)

    fun set(key: String, value: Any?) = when (value) {
        null -> d.removeObjectForKey(key)
        is Boolean -> d.setBool(value, key)
        is Int -> d.setInteger(value.toLong(), key)
        is Float -> d.setFloat(value, key)
        else -> d.setObject(value.toString(), key)
    }

    fun clear(prefix: String) {
        d.dictionaryRepresentation().keys.map { it.toString() }.filter { it.startsWith(prefix) }.forEach { d.removeObjectForKey(it) }
    }
}

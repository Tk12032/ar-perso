package com.leo.arperso

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal fun NativeView(view: Any, modifier: Modifier) { Box(modifier) }

internal object PrefStore {
    private val values = mutableMapOf<String, Any>()
    fun has(key: String) = key in values
    fun getString(key: String) = values[key] as? String
    fun getBoolean(key: String) = values[key] as? Boolean ?: false
    fun getInt(key: String) = values[key] as? Int ?: 0
    fun getFloat(key: String) = values[key] as? Float ?: 0f
    fun set(key: String, value: Any?) { if (value == null) values.remove(key) else values[key] = value }
    fun clear(prefix: String) { values.keys.removeAll { it.startsWith(prefix) } }
}

/** Muet : l'aperçu ne joue pas de son. */
internal class PcmOutput(private val rate: Int) {
    fun start() = Unit
    fun write(data: ShortArray, offset: Int, size: Int): Boolean { Thread.sleep(size * 1000L / rate); return true }
    fun stop() = Unit
}

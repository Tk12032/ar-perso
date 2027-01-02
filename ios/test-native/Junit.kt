@file:Suppress("PackageDirectoryMismatch")

package org.junit

typealias Test = kotlin.test.Test

/** Les tests du jeu sont écrits pour JUnit 4 ; ils tournent ici tels quels, compilés pour l'iPhone. */
object Assert {
    fun assertTrue(ok: Boolean) = kotlin.test.assertTrue(ok)
    fun assertTrue(message: String, ok: Boolean) = kotlin.test.assertTrue(ok, message)
    fun assertFalse(bad: Boolean) = kotlin.test.assertFalse(bad)
    fun assertFalse(message: String, bad: Boolean) = kotlin.test.assertFalse(bad, message)
    fun assertEquals(expected: Any?, actual: Any?) = kotlin.test.assertEquals(expected, actual)
    fun assertEquals(message: String, expected: Any?, actual: Any?) = kotlin.test.assertEquals(expected, actual, message)
    fun assertEquals(expected: Double, actual: Double, delta: Double) = kotlin.test.assertEquals(expected, actual, delta)
    fun assertEquals(message: String, expected: Double, actual: Double, delta: Double) =
        kotlin.test.assertEquals(expected, actual, delta, message)
}

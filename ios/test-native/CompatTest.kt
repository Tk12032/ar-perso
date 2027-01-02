package com.leo.arperso

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Les remplaçants de Java et d'Android se comportent comme les originaux, pour ce que le jeu en fait. */
class CompatTest {
    @Test fun nombres() {
        assertEquals("01:02:09", "%02d:%02d:%02d".format(1, 2, 9))
        assertEquals("1,30 m", String.format(Locale.FRANCE, "%.2f m", 1.3f))
        assertEquals("105 %", String.format(Locale.FRANCE, "%.0f %%", 1.05f * 100))
        assertEquals("-0.5 et 12", String.format("%.1f et %s", -0.5, 12))
        assertEquals("ab  |   7", "%-4s|%4d".format("ab", 7))
    }

    @Test fun json() {
        val o = JSONObject("""{"a":1,"b":2.5,"t":true,"n":null,"s":"x","l":[[50.1,4.2]],"o":{"k":3}}""")
        assertEquals(1, o.getInt("a"))
        assertEquals(2.5, o.getDouble("b"))
        assertTrue(o.optBoolean("t") && o.isNull("n") && o.has("n"))
        assertEquals("null", o.optString("n"))
        assertEquals("", o.optString("absent"))
        assertEquals(4.2, o.getJSONArray("l").getJSONArray(0).getDouble(1))
        assertEquals(3, o.optJSONObject("o")!!.optInt("k", 9))
        assertEquals("x", o.opt("s"))
        assertFailsWith<JSONException> { o.getString("absent") }
        assertFailsWith<JSONException> { JSONObject("<html>") }
        assertEquals("""{"z":["a","b"],"d":1.5}""", JSONObject().put("z", JSONArray(listOf("a", "b"))).put("d", 1.5).toString())
    }

    @Test fun distances() {
        // Un degré de latitude fait environ 111 km.
        assertEquals(111_195.0, distanceM(50.0, 4.0, 51.0, 4.0), 20.0)
    }

    @Test fun zoneDuServeur() {
        val z = Zone.from(JSONObject("""{"id":3,"name":"Bois","kind":"forest","lat":50.0,"lon":4.0,"radius_m":30,"polygon":null,"legend":null}"""))
        assertEquals(null, z.legend)
        assertTrue(z.contains(50.0, 4.0) && !z.contains(50.01, 4.0))
    }
}

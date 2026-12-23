package org.junit

import kotlin.math.abs

/* The tests of the rules are written for Android (app/src/test). These few names let the same files run on an iPhone too: that shows that the Java classes rewritten in src/java answer alike. */

typealias Test = kotlin.test.Test
typealias Before = kotlin.test.BeforeTest
typealias After = kotlin.test.AfterTest

object Assert {
    fun assertEquals(a: Any?, b: Any?) = kotlin.test.assertEquals(a, b)
    fun assertEquals(m: String, a: Any?, b: Any?) = kotlin.test.assertEquals(a, b, m)
    fun assertEquals(a: Double, b: Double, delta: Double) = kotlin.test.assertTrue(abs(a - b) <= delta, "expected $a, was $b")
    fun assertEquals(m: String, a: Double, b: Double, delta: Double) = kotlin.test.assertTrue(abs(a - b) <= delta, "$m: expected $a, was $b")
    fun assertEquals(a: Float, b: Float, delta: Float) = kotlin.test.assertTrue(abs(a - b) <= delta, "expected $a, was $b")
    fun assertNotEquals(a: Any?, b: Any?) = kotlin.test.assertNotEquals(a, b)
    fun assertNotEquals(m: String, a: Any?, b: Any?) = kotlin.test.assertNotEquals(a, b, m)
    fun assertTrue(x: Boolean) = kotlin.test.assertTrue(x)
    fun assertTrue(m: String, x: Boolean) = kotlin.test.assertTrue(x, m)
    fun assertFalse(x: Boolean) = kotlin.test.assertFalse(x)
    fun assertFalse(m: String, x: Boolean) = kotlin.test.assertFalse(x, m)
    fun assertNull(x: Any?) = kotlin.test.assertNull(x)
    fun assertNull(m: String, x: Any?) = kotlin.test.assertNull(x, m)
    fun assertNotNull(x: Any?) { kotlin.test.assertNotNull(x) }
    fun assertNotNull(m: String, x: Any?) { kotlin.test.assertNotNull(x, m) }
    fun assertSame(a: Any?, b: Any?) = kotlin.test.assertSame(a, b)
    fun fail(m: String = "failed"): Nothing = kotlin.test.fail(m)
}

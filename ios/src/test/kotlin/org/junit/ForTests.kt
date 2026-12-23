@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package kotlin

import kotlinx.cinterop.toKString
import platform.posix.getenv
import java.io.File
import java.util.Currency

/* Java that only the tests use; see JUnit.kt. */

/** The files beside the Android tests; the build file says where they are. */
class TestFiles { fun getResourceAsStream(name: String) = getenv("LIFORA_TEST_FILES")?.toKString()?.let { java.io.ByteArrayInputStream(File(it + name).readBytes()) } }
val Any.javaClass: TestFiles get() = TestFiles()

/** Java's own list of currencies, which one test compares with: there is none here. */
fun Currency.Companion.getInstance(code: String): Currency = throw IllegalArgumentException(code)
val Currency.defaultFractionDigits: Int get() = 2
fun System.nanoTime(): Long = currentTimeMillis() * 1_000_000

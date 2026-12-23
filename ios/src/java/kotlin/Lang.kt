@file:Suppress("unused")

package kotlin

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import kotlin.math.nextDown

/*
 * What Java gives the shared code without an import (java.lang and Kotlin's additions for it). It stands in package kotlin so that it needs none here either;
 * that is what -Xallow-kotlin-package in the build file is for. See docs/IPHONE.md.
 */

object Math {
    fun abs(x: Double) = kotlin.math.abs(x)
    fun abs(x: Float) = kotlin.math.abs(x)
    fun abs(x: Int) = kotlin.math.abs(x)
    fun abs(x: Long) = kotlin.math.abs(x)
    fun floor(x: Double) = kotlin.math.floor(x)
    fun ceil(x: Double) = kotlin.math.ceil(x)
    fun min(a: Double, b: Double) = kotlin.math.min(a, b)
    fun min(a: Float, b: Float) = kotlin.math.min(a, b)
    fun min(a: Int, b: Int) = kotlin.math.min(a, b)
    fun max(a: Double, b: Double) = kotlin.math.max(a, b)
    fun max(a: Float, b: Float) = kotlin.math.max(a, b)
    fun max(a: Int, b: Int) = kotlin.math.max(a, b)
    /** Halves go up, also below zero; not a number is 0. The largest number under a half is not a half (adding .5 to it would round to 1). */
    fun round(x: Double): Long = if (x.isNaN()) 0 else if (x == 0.5.nextDown()) 0 else floor(x + 0.5).toLong()
    fun round(x: Float): Int = if (x.isNaN()) 0 else floor(x + 0.5).toInt()
    fun floorDiv(a: Int, b: Int) = a.floorDiv(b)
    fun floorDiv(a: Long, b: Long) = a.floorDiv(b)
    fun floorMod(a: Int, b: Int) = a.mod(b)
    fun floorMod(a: Long, b: Int): Int = a.mod(b)
    fun floorMod(a: Long, b: Long) = a.mod(b)
}

object System {
    fun currentTimeMillis(): Long = kotlin.math.floor(NSDate().timeIntervalSince1970 * 1000).toLong()
}

typealias Volatile = kotlin.concurrent.Volatile

/** The shared code locks only what more than one thread of Android could touch; here all of that runs on the main thread. */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER)
annotation class Synchronized

/** For work that waits on files or the network. */
val Dispatchers.IO: CoroutineDispatcher get() = Dispatchers.IO

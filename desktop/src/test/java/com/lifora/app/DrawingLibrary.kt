package com.lifora.app

import org.jetbrains.skiko.Library

/** Started once before the tests (desktop/build.gradle.kts): unpacks the drawing library, so that the test programs find it and do not unpack it at the same time. */
fun main() = Library.load()

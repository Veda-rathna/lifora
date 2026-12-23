// What Swift sees of the app. A module of its own, because everything public in a framework's own module is offered to Swift: with the whole app in it the
// program was much larger and took all of the build machine's memory.
plugins { alias(libs.plugins.kotlin.multiplatform) }

kotlin {
    for (t in listOf(iosArm64(), iosSimulatorArm64())) t.binaries.framework { baseName = "LiforaKit"; isStatic = true; binaryOption("bundleId", "com.lifora.kit") }
    sourceSets { iosMain { dependencies { implementation(project(":ios")) } } }
}

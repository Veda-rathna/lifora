plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.desktop)
}

kotlin {
    // what the Xcode project (ios/xcode) puts into the app; made on a Mac only
    for (t in listOf(iosArm64(), iosSimulatorArm64())) t.binaries.framework { baseName = "LiforaKit"; isStatic = true }
    compilerOptions { freeCompilerArgs.addAll("-Xallow-kotlin-package", "-Xcontext-parameters") }
    sourceSets {
        iosMain {
            kotlin.srcDir("src/main/kotlin")
            // the few Java classes the common code uses, and the glass library, in versions for the iPhone (docs/IPHONE.md)
            kotlin.srcDir("src/java")
            kotlin.srcDir("src/backdrop")
            // the code all of the apps have in common (docs/ARCHITECTURE.md, "Phone and computer")
            kotlin.srcDir("../shared/src/main/java")
            kotlin.srcDir("../phone/src/main/java")
            dependencies {
                implementation(compose.runtime); implementation(compose.foundation); implementation(compose.ui)
                implementation(libs.compose.backhandler)
                implementation(libs.desktop.material3)
                implementation(libs.desktop.icons)
                implementation(libs.desktop.navigation)
                implementation(libs.desktop.lifecycle)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
            }
        }
    }
}

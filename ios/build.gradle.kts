import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.desktop)
}

kotlin {
    // the framework for the Xcode project is made of this by ios/kit
    iosArm64()
    iosSimulatorArm64()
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
        iosTest {
            kotlin.srcDir("src/test/kotlin")
            // the rules' own tests, written once for Android
            kotlin.srcDir("../app/src/test/java")
            kotlin.include("org/**", "com/lifora/app/domain/*.kt", *listOf("core/JsonCoreTest", "notify/RemindersTest", "ui/calendar/CalLayoutTest", "ios/*").map { "com/lifora/app/$it.kt" }.toTypedArray())
            // how Android names its errors
            kotlin.exclude("com/lifora/app/domain/VoiceErrorsTest.kt")
            dependencies { implementation(kotlin("test")) }
        }
    }
}

// a simulator hands on what is named so to the program it starts
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    environment("SIMCTL_CHILD_LIFORA_TEST_FILES", file("../app/src/test/resources").path)
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

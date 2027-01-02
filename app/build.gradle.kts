import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

// Release signing comes from keystore.properties (never committed). See docs/BUILD.md.
val keyProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.lifora.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.lifora.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 45
        versionName = "3.23.0"
        // only the APK of the releases on GitHub installs new versions of itself (docs/UPDATES.md)
        buildConfigField("boolean", "SELF_UPDATE", "false")
        // only the lab build is "Lifora Test" (docs/TOGETHER.md)
        buildConfigField("boolean", "LAB", "false")
        // only the money build is the app Money (docs/MONEY_APP.md)
        buildConfigField("boolean", "MONEY", "false")
        buildConfigField("String", "LINK_SCHEME", "\"lifora\"")
        manifestPlaceholders["linkScheme"] = "lifora"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keyProps.isNotEmpty()) {
            create("release") {
                storeFile = file(keyProps.getProperty("storeFile"))
                storePassword = keyProps.getProperty("storePassword")
                keyAlias = keyProps.getProperty("keyAlias")
                keyPassword = keyProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keyProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
            buildConfigField("boolean", "SELF_UPDATE", "true")
        }
        // for the Play Store, which keeps its apps up to date itself and allows no other way: without the permissions for it (src/play/AndroidManifest.xml)
        create("play") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            buildConfigField("boolean", "SELF_UPDATE", "false")
        }
        // for trying something out: installs as "Lifora Test" next to the real app (docs/BUILD.md)
        create("lab") {
            initWith(getByName("release"))
            applicationIdSuffix = ".lab"
            buildConfigField("boolean", "SELF_UPDATE", "false")
            versionNameSuffix = "-test"
            buildConfigField("boolean", "LAB", "true")
            buildConfigField("String", "LINK_SCHEME", "\"lifora-test\"")
            manifestPlaceholders["linkScheme"] = "lifora-test"
            matchingFallbacks += "release"
        }
        // the app Money, from the same code: installs next to Lifora and has data of its own (docs/MONEY_APP.md)
        create("money") {
            initWith(getByName("release"))
            applicationIdSuffix = ".money"
            versionNameSuffix = "-test"
            // it is not released yet: without the key of the releases it can still be installed for trying it out
            if (keyProps.isEmpty) signingConfig = signingConfigs.getByName("debug")
            buildConfigField("boolean", "SELF_UPDATE", "false")
            buildConfigField("boolean", "MONEY", "true")
            buildConfigField("String", "LINK_SCHEME", "\"lifora-money\"")
            manifestPlaceholders["linkScheme"] = "lifora-money"
            matchingFallbacks += "release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // the code the phone and the computer app have in common (docs/ARCHITECTURE.md, "Phone and computer")
    sourceSets["main"].java.srcDir("../shared/src/main/java")
    // what only the apps that run on Java have in common: Android and computer
    sourceSets["main"].java.srcDir("../shared/src/jvm/java")
    // and what only the phones have in common: Android and iPhone
    sourceSets["main"].java.srcDir("../phone/src/main/java")
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "3g"
                // another look is another run (EveryPageTest, ReadmeShots)
                it.inputs.property("look", System.getenv("LIFORA_LOOK").orEmpty())
                it.inputs.property("pages", System.getenv("LIFORA_PAGES").orEmpty())
                // Robolectric fetches its Android jars at test time: use the same Maven Central mirror as the build
                it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
                it.systemProperty("robolectric.dependency.repo.id", "central-mirror")
                // draw like a phone does (blur and shaders), so the glass shows in screenshots
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                it.maxParallelForks = 2
                // GitHub keeps only the log: without this it says where a test failed but not why
                it.testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
            }
        }
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.remoteviews)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.datastore.preferences)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.backdrop)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.play.services.auth)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.work.testing)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}

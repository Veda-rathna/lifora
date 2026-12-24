import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.nio.file.Files
import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.desktop)
}

val appVersion = "1.3.0"
// the date every jar of the program gets: Java takes the ready-made classes only while the jars are as old as they were (JarTimes.kt)
val jarTime = 1_767_225_600_000L

// The Google client of type "Desktop app" (docs/GOOGLE_DRIVE.md). Never committed; without it the app works, but cannot connect to Google.
val google = Properties().apply {
    val f = rootProject.file("google-desktop.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val buildInfo = tasks.register("buildInfo") {
    val out = layout.buildDirectory.dir("generated/info")
    val values = mapOf(
        "version" to appVersion,
        "clientId" to (System.getenv("LIFORA_GOOGLE_CLIENT_ID") ?: google.getProperty("clientId", "")),
        "clientSecret" to (System.getenv("LIFORA_GOOGLE_CLIENT_SECRET") ?: google.getProperty("clientSecret", "")),
    )
    inputs.properties(values)
    outputs.dir(out)
    doLast { out.get().file("lifora.properties").asFile.writeText(values.entries.joinToString("\n", postfix = "\n") { "${it.key}=${it.value}" }) }
}

// the code the phone and the computer app have in common (docs/ARCHITECTURE.md, "Phone and computer")
sourceSets["main"].java.srcDir("../shared/src/main/java")
kotlin.sourceSets["main"].kotlin.srcDir("../shared/src/main/java")
sourceSets["main"].resources.srcDir(buildInfo)

java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.desktop.material3)
    implementation(libs.desktop.icons)
    implementation(libs.desktop.navigation)
    implementation(libs.desktop.lifecycle)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.jna.platform)
    implementation(libs.pdfbox)
    implementation(libs.org.json)
    testImplementation(libs.junit)
    testImplementation(libs.desktop.viewmodel)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
}

compose.desktop {
    application {
        mainClass = "com.lifora.app.MainKt"
        jvmArgs += listOf("-Xmx512m", "-Dfile.encoding=UTF-8")
        // opens in less than half the time with less memory: the classes come ready-made (prepareStart below), and the quick compiler is enough
        jvmArgs += listOf("-XX:SharedArchiveFile=\$APPDIR/lifora.jsa", "-XX:TieredStopAtLevel=1", "-Dlifora.jars=$jarTime")
        // lets Main.kt give the window its name on Linux and LinuxFrame.kt hand it to the window manager
        if (org.gradle.internal.os.OperatingSystem.current().isLinux) jvmArgs += listOf("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED", "--add-opens=java.desktop/sun.awt=ALL-UNNAMED")
        // the window belongs to the dark app, whatever the Mac is set to
        if (org.gradle.internal.os.OperatingSystem.current().isMacOsX) jvmArgs += "-Dapple.awt.application.appearance=NSAppearanceNameDarkAqua"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.Dmg)
            packageName = "Lifora"
            packageVersion = appVersion
            description = "Tasks, money, habits and renewals in one place"
            vendor = "Lifora"
            // sign-in listener, preferences of the system, unsafe (used by libraries)
            modules("jdk.httpserver", "java.naming", "jdk.unsupported", "jdk.crypto.ec", "java.management")
            windows {
                iconFile.set(project.file("icons/lifora.ico"))
                menu = true
                shortcut = true
                perUserInstall = true
                dirChooser = true
                // never change: it is how Windows knows a new version replaces the old one
                upgradeUuid = "7b1f7a52-52c7-4f0e-9d3b-2f5c2f0a9c41"
            }
            macOS {
                iconFile.set(project.file("icons/lifora.icns"))
                bundleID = "com.lifora.app"
                appCategory = "public.app-category.productivity"
                dockName = "Lifora"
                minimumSystemVersion = "12.0"
                // reminders come on time also while the window is closed
                infoPlist { extraKeysRawXml = "<key>LSAppNapIsDisabled</key><true/>" }
            }
            linux {
                iconFile.set(project.file("icons/lifora.png"))
                packageName = "lifora"
                shortcut = true
                menuGroup = "Office"
                appCategory = "Office"
            }
        }
        buildTypes.release.proguard { isEnabled.set(false) }
    }
}

// The program as it is installed: its classes made ready for a quick start, and on a Mac signed again, because this changes it.
// Compose also takes the signature off on an Intel Mac and gives none back; macOS calls such a downloaded app damaged.
tasks.matching { it.name == "createDistributable" }.configureEach {
    val os = org.gradle.internal.os.OperatingSystem.current()
    val mac = os.isMacOsX
    val intel = System.getProperty("os.arch") != "aarch64"
    val root = layout.buildDirectory.dir("compose/binaries/main/app/" + if (mac) "Lifora.app" else "Lifora")
    val classes = project.file("startup-classes.txt")
    inputs.file(classes)
    doLast {
        val app = root.get().asFile
        fun run(vararg command: String) {
            val p = ProcessBuilder(*command).redirectErrorStream(true).apply { environment().keys.removeAll(setOf("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS")) }.start()
            val said = p.inputStream.bufferedReader().readText()
            check(p.waitFor() == 0) { "${command[0]} failed: ${said.takeLast(2000)}" }
        }
        val jars = app.resolve(if (mac) "Contents/app" else if (os.isWindows) "app" else "lib/app")
        val runtime = app.resolve(if (mac) "Contents/runtime/Contents/Home" else if (os.isWindows) "runtime" else "lib/runtime")
        jars.listFiles { f -> f.name.endsWith(".jar") }!!.forEach { check(it.setLastModified(jarTime)) { "no date for $it" } }
        // the program carries no "java" of its own; it borrows one for this
        val name = if (os.isWindows) "java.exe" else "java"
        val bin = runtime.resolve("bin")
        val hadBin = bin.exists()
        val java = File(System.getProperty("java.home"), "bin/$name").copyTo(bin.resolve(name), overwrite = true).apply { setExecutable(true) }
        val path = jars.resolve("Lifora.cfg").readLines().filter { it.startsWith("app.classpath=") }.joinToString(File.pathSeparator) { jars.resolve(it.substringAfter('=').replace('\\', '/').substringAfter("\$APPDIR/")).path }
        // tells the setup of a later version that this one can be asked to end (desktop/installer/lifora.iss)
        jars.resolve("quits.txt").writeText("Lifora.exe --quit\n")
        val ready = jars.resolve("lifora.jsa")
        run(java.path, "-XX:SharedClassListFile=$classes", "-XX:SharedArchiveFile=$ready", "-cp", path, "-Xshare:dump")
        java.delete(); if (!hadBin) bin.delete()
        ready.setWritable(true)
        logger.lifecycle("classes made ready: ${ready.length() / 1_000_000} MB")
        if (!mac) return@doLast
        fun sign(f: File) = run("/usr/bin/codesign", "--force", "--sign", "-", f.path)
        // inside first, the app last
        if (intel) {
            val all = app.resolve("Contents/runtime")
            all.walk().filter { it.isFile && !Files.isSymbolicLink(it.toPath()) && (it.canExecute() || it.name.endsWith(".dylib")) }.toList().forEach(::sign)
            sign(all)
        }
        sign(app)
    }
}

// The setup people get on Windows (the .msi is for administrators). Needs Inno Setup 6.7: https://jrsoftware.org
tasks.register<Exec>("packageSetup") {
    dependsOn("createDistributable")
    val places = listOf("ISCC" to "", "LOCALAPPDATA" to "Programs/Inno Setup 6/ISCC.exe", "ProgramFiles(x86)" to "Inno Setup 6/ISCC.exe", "ProgramFiles" to "Inno Setup 6/ISCC.exe")
    val iscc = places.mapNotNull { (v, path) -> System.getenv(v)?.let { if (path.isEmpty()) File(it) else File(it, path) } }.firstOrNull { it.exists() }
    val out = layout.buildDirectory.dir("compose/binaries/main/setup").get().asFile
    workingDir = file("installer")
    commandLine(iscc?.path ?: "ISCC.exe", "/Q", "/DVersion=$appVersion", "/O$out", "lifora.iss")
}

// the installers hold exactly that program; by itself Compose would put together a second one for Windows and Linux
tasks.withType<org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask>().matching { it.name in setOf("packageMsi", "packageExe", "packageDeb", "packageRpm") }.configureEach {
    dependsOn("createDistributable")
    appImage.set(layout.buildDirectory.dir("compose/binaries/main/app/Lifora"))
}

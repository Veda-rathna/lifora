import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.nio.file.Files
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.desktop)
}

val appVersion = "1.18.0"
// the date every jar of the program gets: Java takes the ready-made classes only while the jars are as old as they were (platform/QuickStart.kt)
val jarTime = 1_767_225_600_000L

// The Google client of type "Desktop app" (docs/GOOGLE_DRIVE.md). Never committed; without it the app works, but cannot connect to Google.
val google = Properties().apply {
    val f = rootProject.file("google-desktop.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
// LIFORA_LAB=1 makes "Lifora Test" (docs/TOGETHER.md): a program of its own beside the real one. It never gets the real app's Google client.
val lab = System.getenv("LIFORA_LAB") == "1"
val appName = if (lab) "Lifora Test" else "Lifora"
val buildInfo = tasks.register("buildInfo") {
    val out = layout.buildDirectory.dir("generated/info")
    val values = mapOf(
        "version" to appVersion + if (lab) "-test" else "",
        "lab" to lab.toString(),
        "clientId" to if (lab) System.getenv("LIFORA_LAB_GOOGLE_CLIENT_ID").orEmpty() else System.getenv("LIFORA_GOOGLE_CLIENT_ID") ?: google.getProperty("clientId", ""),
        "clientSecret" to if (lab) System.getenv("LIFORA_LAB_GOOGLE_CLIENT_SECRET").orEmpty() else System.getenv("LIFORA_GOOGLE_CLIENT_SECRET") ?: google.getProperty("clientSecret", ""),
    )
    inputs.properties(values)
    outputs.dir(out)
    doLast { out.get().file("lifora.properties").asFile.writeText(values.entries.joinToString("\n", postfix = "\n") { "${it.key}=${it.value}" }) }
}

// the code the phone and the computer app have in common (docs/ARCHITECTURE.md, "Phone and computer")
sourceSets["main"].java.srcDir("../shared/src/main/java")
kotlin.sourceSets["main"].kotlin.srcDir("../shared/src/main/java")
// and what only the apps that run on Java have in common: Android and computer
kotlin.sourceSets["main"].kotlin.srcDir("../shared/src/jvm/java")
sourceSets["main"].resources.srcDir(buildInfo)

java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

// The library of all icons, cut down to the ones the program names. Found in its finished classes, so an icon that is used cannot be forgotten.
val allIcons = configurations.create("allIcons") { isTransitive = false; isCanBeConsumed = false }
val usedIcons = tasks.register("usedIcons") {
    val code = files(tasks.named("compileKotlin"), tasks.named("compileJava"))
    val library: FileCollection = allIcons
    val out = layout.buildDirectory.file("used-icons/icons.jar")
    inputs.files(code).withPropertyName("code")
    inputs.files(library).withPropertyName("library")
    outputs.file(out)
    doLast {
        val name = Regex("androidx/compose/material/icons/[A-Za-z0-9_/$]+")
        val used = code.asFileTree.filter { it.name.endsWith(".class") }.flatMapTo(HashSet()) { f -> name.findAll(f.readText(Charsets.ISO_8859_1)).map { it.value } }
        ZipFile(library.singleFile).use { zip ->
            ZipOutputStream(out.get().asFile.outputStream()).use { to ->
                for (e in zip.entries().asSequence().filter { it.name.removeSuffix(".class") in used }) {
                    to.putNextEntry(ZipEntry(e.name).apply { time = jarTime }); zip.getInputStream(e).use { it.copyTo(to) }; to.closeEntry()
                }
            }
        }
    }
}

dependencies {
    allIcons(libs.desktop.icons)
    implementation(compose.desktop.currentOs)
    implementation(libs.desktop.material3)
    // all icons are 38 MB; the program gets the ones it draws (usedIcons)
    compileOnly(libs.desktop.icons)
    testCompileOnly(libs.desktop.icons)
    runtimeOnly(files(usedIcons))
    runtimeOnly(libs.desktop.icons.core)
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

// Every test program unpacks the drawing library to the same place when it is not there yet, and Windows does not let one replace the file another has just opened
// (AccessDeniedException). So one program does it before they start
val drawingLibrary = tasks.register<JavaExec>("drawingLibrary") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass = "com.lifora.app.DrawingLibraryKt"
}

// another choice of pages is another run (EveryPageTest, tools/quick-check)
tasks.test {
    dependsOn(drawingLibrary)
    inputs.property("pages", System.getenv("LIFORA_PAGES").orEmpty())
    // GitHub runs them on two machines: these are half of the time, "rest" is everything else, so a new test is always in one of the two
    val half = System.getenv("LIFORA_HALF").orEmpty()
    inputs.property("half", half)
    val slow = listOf("SizesTest", "PagesTest", "LooksTest", "EveryPageTest", "CalendarSlideTest")
    filter { for (t in slow) if (half == "pages") includeTestsMatching("com.lifora.app.$t") else if (half == "rest") excludeTestsMatching("com.lifora.app.$t") }
    // three test files at a time, each in a program of its own; one processor is left for the rest
    maxParallelForks = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 3)
    // why a test failed, in full: on GitHub the log is all there is
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

compose.desktop {
    application {
        mainClass = "com.lifora.app.MainKt"
        jvmArgs += listOf("-Xmx512m", "-Dfile.encoding=UTF-8")
        // opens in less than half the time with less memory: the classes come ready-made (prepareStart below), and the quick compiler is enough
        // what Java has to say about them must not land between the answers to an AI assistant (Bridge.kt)
        jvmArgs += listOf("-Xlog:disable", "-Xlog:all=warning:stderr")
        jvmArgs += listOf("-XX:SharedArchiveFile=\$APPDIR/lifora.jsa", "-XX:TieredStopAtLevel=1", "-Dlifora.jars=$jarTime")
        // lets Main.kt give the window its name on Linux and LinuxFrame.kt hand it to the window manager
        if (org.gradle.internal.os.OperatingSystem.current().isLinux) jvmArgs += listOf("--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED", "--add-opens=java.desktop/sun.awt=ALL-UNNAMED")
        // the window belongs to the dark app, whatever the Mac is set to
        if (org.gradle.internal.os.OperatingSystem.current().isMacOsX) jvmArgs += "-Dapple.awt.application.appearance=NSAppearanceNameDarkAqua"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.Dmg)
            packageName = appName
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
                bundleID = if (lab) "com.lifora.app.lab" else "com.lifora.app"
                appCategory = "public.app-category.productivity"
                dockName = appName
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
    val root = layout.buildDirectory.dir("compose/binaries/main/app/" + if (mac) "$appName.app" else appName)
    val classes = project.file("startup-classes.txt")
    inputs.file(classes)
    inputs.dir("installer/linux")
    doLast {
        val app = root.get().asFile
        fun run(vararg command: String): String {
            val p = ProcessBuilder(*command).redirectErrorStream(true).apply { environment().keys.removeAll(setOf("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS")) }.start()
            val said = p.inputStream.bufferedReader().readText()
            check(p.waitFor() == 0) { "${command[0]} failed: ${said.takeLast(2000)}" }
            return said
        }
        val jars = app.resolve(if (mac) "Contents/app" else if (os.isWindows) "app" else "lib/app")
        val runtime = app.resolve(if (mac) "Contents/runtime/Contents/Home" else if (os.isWindows) "runtime" else "lib/runtime")
        jars.listFiles { f -> f.name.endsWith(".jar") }!!.forEach { check(it.setLastModified(jarTime)) { "no date for $it" } }
        // Java 21 looks for the jars where they were when the classes were made ready, not where they are. So they are made ready for the place Lifora is installed in: the
        // packages for Linux have only one, and nearly every Mac has the same. On Windows it is a folder of the person, so there Lifora does it itself after its first start (QuickStart.kt)
        // the test version is only unpacked somewhere (packageTest), so for it they are made for the place it is in now
        val home = File(if (mac) "/Applications/$appName.app" else if (lab) "/opt/lifora-test" else "/opt/lifora")
        val linked = !os.isWindows && !home.exists() && runCatching { Files.createSymbolicLink(home.toPath(), app.toPath()) }.isSuccess
        if (!os.isWindows && !linked) logger.warn("$home cannot be made here: Lifora will work, but open slowly once installed (docs/BUILD.md)")
        val placed = if (linked) home.resolve(jars.relativeTo(app)) else jars
        // the program carries no "java" of its own; it borrows one for this
        val name = if (os.isWindows) "java.exe" else "java"
        val bin = runtime.resolve("bin")
        val hadBin = bin.exists()
        val java = File(System.getProperty("java.home"), "bin/$name").copyTo(bin.resolve(name), overwrite = true).apply { setExecutable(true) }
        val path = jars.resolve("$appName.cfg").readLines().filter { it.startsWith("app.classpath=") }.joinToString(File.pathSeparator) { placed.resolve(it.substringAfter('=').replace('\\', '/').substringAfter("\$APPDIR/")).path }
        // tells the setup of a later version that this one can be asked to end (desktop/installer/lifora.iss)
        jars.resolve("quits.txt").writeText("$appName.exe --quit\n")
        // "Remove Lifora" in the menu of the icon (installer/linux/Lifora.desktop)
        if (os.isLinux) project.file("installer/linux/remove.sh").copyTo(jars.resolve("remove.sh"), overwrite = true).setExecutable(true, false)
        val ready = jars.resolve("lifora.jsa")
        if (os.isWindows) {
            // empty, so that the .msi knows them and takes them away again
            ready.writeText(""); jars.resolve("lifora.jsa.txt").writeText("")
            classes.copyTo(jars.resolve("startup-classes.txt"), overwrite = true)
        } else try {
            run(java.path, "-XX:SharedClassListFile=$classes", "-XX:SharedArchiveFile=$ready", "-cp", path, "-Xshare:dump")
        } finally { if (linked) Files.delete(home.toPath()) }
        // which Java the program carries, for the workflow
        layout.buildDirectory.file("java-inside.txt").get().asFile.writeText(run(java.path, "-Xshare:off", "-version"))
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

// the icon's menu on Linux (installer/linux/Lifora.desktop). Compose gives jpackage a --resource-dir that it empties itself, and the last one counts: a jpackage that adds ours at the end.
tasks.withType<org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask>().matching { it.name in setOf("packageDeb", "packageRpm") }.configureEach {
    val ours = project.file("installer/linux")
    val tool = layout.buildDirectory.file("jpackage-linux/bin/jpackage").get().asFile
    inputs.dir(ours)
    doFirst {
        val real = javaHome.get()
        javaHome.set(tool.parentFile.parentFile.path)
        tool.parentFile.mkdirs()
        tool.writeText("#!/bin/sh\nexec '$real/bin/jpackage' \"$@\" --resource-dir '$ours'\n")
        tool.setExecutable(true)
    }
}

// "Remove Lifora", which lies beside Lifora in the .dmg. --mac-dmg-content needs JDK 18 or newer.
val macRemover = tasks.register("macRemover") {
    val from = file("installer/mac")
    val out = layout.buildDirectory.dir("mac-remover")
    val version = appVersion
    inputs.dir(from)
    inputs.property("version", version)
    outputs.dir(out)
    doLast {
        fun run(vararg command: String) {
            val p = ProcessBuilder(*command).redirectErrorStream(true).start()
            val said = p.inputStream.bufferedReader().readText()
            check(p.waitFor() == 0) { "${command.joinToString(" ")} failed: $said" }
        }
        val app = out.get().file("Remove Lifora.app").asFile
        app.deleteRecursively()
        run("/usr/bin/osacompile", "-o", app.path, from.resolve("remove.applescript").path)
        val inside = app.resolve("Contents/Resources")
        from.resolve("remove.sh").copyTo(inside.resolve("remove.sh"))
        from.resolve("remove.icns").copyTo(inside.resolve("applet.icns"), overwrite = true)
        // newer systems put their own picture here, and it would win
        inside.resolve("Assets.car").delete()
        val plist = app.resolve("Contents/Info.plist").path
        ProcessBuilder("/usr/bin/plutil", "-remove", "CFBundleIconName", plist).start().waitFor()
        for ((k, v) in mapOf("CFBundleIdentifier" to "com.lifora.remove", "CFBundleName" to "Remove Lifora", "CFBundleShortVersionString" to version, "NSAppleEventsUsageDescription" to "Finder moves Lifora to the Bin."))
            run("/usr/bin/plutil", "-replace", k, "-string", v, plist)
        run("/usr/bin/codesign", "--force", "--deep", "--sign", "-", app.path)
    }
}
tasks.withType<org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask>().matching { it.name == "packageDmg" }.configureEach {
    dependsOn(macRemover)
    // quoted twice: jpackage takes this list apart at spaces once more
    freeArgs.addAll("--mac-dmg-content", "\"'${layout.buildDirectory.file("mac-remover/Remove Lifora.app").get().asFile.path}'\"")
}

// "Lifora Test" has no installers, so it can never take the place of the real Lifora: it is one file to unpack. LIFORA_LAB=1 ./gradlew :desktop:packageTest
tasks.register<Exec>("packageTest") {
    dependsOn("createDistributable")
    onlyIf { check(lab) { "packageTest needs LIFORA_LAB=1" }; true }
    val os = org.gradle.internal.os.OperatingSystem.current()
    val out = layout.buildDirectory.dir("compose/binaries/main/test").get().asFile
    workingDir = layout.buildDirectory.dir("compose/binaries/main/app").get().asFile
    // each system's own tool, so that links, rights and signatures stay as they are
    if (os.isMacOsX) commandLine("/usr/bin/ditto", "-c", "-k", "--keepParent", "$appName.app", "$out/Lifora-Test.zip")
    else if (os.isWindows) commandLine("tar", "-a", "-cf", "$out/Lifora-Test.zip", appName)
    else commandLine("tar", "-czf", "$out/Lifora-Test.tar.gz", appName)
    doFirst { workingDir.mkdirs(); out.mkdirs() }
}

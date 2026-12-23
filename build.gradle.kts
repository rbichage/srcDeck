import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.5.0"
}

version = "1.1.0"

repositories { mavenCentral() }

dependencies {
    implementation("com.formdev:flatlaf:3.8")
    implementation("net.java.dev.jna:jna-platform:5.19.1")
    testImplementation(kotlin("test"))
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

tasks.test { useJUnitPlatform() }

/** One runnable file with everything in it: build/libs/scrdeck.jar */
tasks.jar {
    archiveFileName = "scrdeck.jar"
    manifest { attributes("Main-Class" to "scrdeck.MainKt") }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from({ configurations.runtimeClasspath.get().map { if (it.isDirectory) it else zipTree(it) } })
    exclude("META-INF/versions/*/module-info.class", "module-info.class")
}

/** A native app with its own Java, for the system this runs on: build/app/ */
tasks.register<Exec>("packageApp") {
    dependsOn(tasks.jar)
    val input = layout.buildDirectory.dir("package-input").get().asFile
    val output = layout.buildDirectory.dir("app").get().asFile
    val jar = tasks.jar.get().archiveFile.get().asFile
    doFirst {
        delete(input, output)
        copy { from(jar); into(input) }
    }
    val jpackage = File(System.getProperty("java.home"), "bin/jpackage").path
    val os = System.getProperty("os.name").lowercase()
    val icon = file("packaging/ScrDeck." + if (os.startsWith("mac")) "icns" else if (os.startsWith("windows")) "ico" else "png")
    commandLine(
        jpackage, "--type", "app-image", "--name", "ScrDeck", "--app-version", version.toString(),
        "--input", input.path, "--main-jar", "scrdeck.jar", "--dest", output.path,
        "--icon", icon.path, "--vendor", "ScrDeck",
        "--add-modules", "java.desktop,java.prefs,java.logging,jdk.unsupported",
    )
    if (os.startsWith("mac")) {
        args("--mac-package-identifier", "local.scrdeck")
        // jpackage signs only the launcher, so sign the whole app for this Mac.
        doLast {
            val sign = ProcessBuilder("codesign", "--force", "--deep", "--sign", "-", File(output, "ScrDeck.app").path)
            check(sign.inheritIO().start().waitFor() == 0) { "codesign failed" }
        }
    }
}

/** One file to download and install, for the system this runs on: build/installer/ */
tasks.register("packageInstaller") {
    dependsOn("packageApp")
    val app = layout.buildDirectory.dir("app").get().asFile
    val output = layout.buildDirectory.dir("installer").get().asFile
    val staging = layout.buildDirectory.dir("installer-input").get().asFile
    val script = file("packaging/install.sh")
    val version = version.toString()
    val jpackage = File(System.getProperty("java.home"), "bin/jpackage").path
    val os = System.getProperty("os.name").lowercase()
    val arm = System.getProperty("os.arch") == "aarch64"
    doLast {
        fun run(vararg command: String) =
            check(ProcessBuilder(*command).inheritIO().start().waitFor() == 0) { "${command[0]} failed" }

        listOf(output, staging).forEach { it.deleteRecursively(); it.mkdirs() }
        val name = "ScrDeck-$version"
        when {
            os.startsWith("mac") -> {
                run("ditto", File(app, "ScrDeck.app").path, File(staging, "ScrDeck.app").path)
                run("ln", "-s", "/Applications", File(staging, "Applications").path)
                val file = File(output, "$name-mac-${if (arm) "apple-silicon" else "intel"}.dmg")
                run("hdiutil", "create", "-volname", "ScrDeck", "-srcfolder", staging.path, "-format", "UDZO", file.path)
            }
            os.startsWith("windows") -> {
                run(
                    jpackage, "--type", "exe", "--name", "ScrDeck", "--app-version", version, "--vendor", "ScrDeck",
                    "--app-image", File(app, "ScrDeck").path, "--dest", staging.path,
                    "--win-per-user-install", "--win-menu", "--win-shortcut",
                    // Has to stay the same, so that a new version replaces the old one.
                    "--win-upgrade-uuid", "6b1c7c0e-4d0b-4a53-9a51-5f3c3f0f7a26",
                )
                File(staging, "$name.exe").copyTo(File(output, "$name-windows-${if (arm) "arm64" else "x64"}.exe"))
            }
            else -> {
                val archive = File(staging, "app.tar.gz")
                run("tar", "-czf", archive.path, "-C", app.path, "ScrDeck")
                val file = File(output, "$name-linux-${if (arm) "arm64" else "x64"}.sh")
                file.outputStream().use { out -> listOf(script, archive).forEach { it.inputStream().use { part -> part.copyTo(out) } } }
                file.setExecutable(true)
            }
        }
    }
}

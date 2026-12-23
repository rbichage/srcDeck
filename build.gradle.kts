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

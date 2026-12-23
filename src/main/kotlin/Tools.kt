package scrdeck

import java.io.File
import java.util.concurrent.TimeUnit

class DeckException(message: String) : Exception(message)

val osName: String = System.getProperty("os.name").lowercase()
val isWindows = osName.startsWith("windows")
val isMac = osName.startsWith("mac")

object Tools {
    private val home: String = System.getProperty("user.home")

    /** The adb that Android Studio uses comes first, because two adb versions keep killing each other's server. */
    private fun sdkFolders(): List<String> = listOfNotNull(
        System.getenv("ANDROID_HOME"),
        System.getenv("ANDROID_SDK_ROOT"),
        when {
            isMac -> "$home/Library/Android/sdk"
            isWindows -> System.getenv("LOCALAPPDATA")?.let { "$it\\Android\\Sdk" }
            else -> "$home/Android/Sdk"
        },
    ).map { File(it, "platform-tools").path }

    /** Apps opened from Finder don't get the Terminal's PATH, so the usual install folders are listed too. */
    private fun pathFolders(): List<String> =
        System.getenv("PATH").orEmpty().split(File.pathSeparator).filter { it.isNotBlank() } +
            if (isWindows) emptyList() else listOf("/opt/homebrew/bin", "/usr/local/bin", "/opt/local/bin", "/snap/bin")

    fun findAdb(): File? = find("adb", sdkFolders() + pathFolders())
    fun findScrcpy(): File? = find("scrcpy", pathFolders())

    private fun find(name: String, folders: List<String>): File? {
        val fileName = if (isWindows) "$name.exe" else name
        return folders.map { File(it, fileName) }.firstOrNull { it.isFile && it.canExecute() }
    }

    /** Android Studio already brings adb, so only suggest installing it when there is none. */
    fun installHelp(adb: File?, scrcpy: File?): String = when {
        isMac -> listOfNotNull(
            "brew install scrcpy".takeIf { scrcpy == null },
            "brew install --cask android-platform-tools".takeIf { adb == null },
        ).joinToString("\n")
        isWindows -> "winget install --exact Genymobile.scrcpy"
        else -> "Install scrcpy and adb with your package manager"
    }

    /** Runs a command and returns its raw output. Call it off the UI thread. */
    fun run(tool: File, vararg args: String, timeoutSeconds: Long = 15): ByteArray {
        // Files rather than pipes: the adb server outlives this command and would hold a pipe open.
        val out = File.createTempFile("scrdeck", ".out")
        val err = File.createTempFile("scrdeck", ".err")
        try {
            val process = ProcessBuilder(tool.path, *args).redirectOutput(out).redirectError(err).start()
            process.outputStream.close()
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                throw DeckException("The phone took too long to answer.")
            }
            if (process.exitValue() != 0) {
                throw DeckException(err.readText().trim().ifEmpty { "${tool.name} failed." })
            }
            return out.readBytes()
        } finally {
            out.delete()
            err.delete()
        }
    }

    /** Asks a scrcpy process to finish. Ctrl+C is what makes it complete a recording properly. */
    fun interrupt(process: Process) {
        if (isWindows) process.destroy()
        else ProcessBuilder("kill", "-INT", process.pid().toString()).start().waitFor()
    }
}

package scrdeck

import com.sun.jna.Library
import com.sun.jna.Native
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.concurrent.thread

/**
 * Reads what scrcpy prints as it happens, and keeps a copy in a log file.
 *
 * On macOS and Linux scrcpy holds its messages back until it exits unless it's printing to a terminal, so it gets a
 * pseudo-terminal there. On Windows it always prints right away, and a pipe is enough.
 */
class Output private constructor(private val terminal: Terminal?) {
    private var reader: Thread? = null

    fun attachTo(builder: ProcessBuilder) {
        builder.redirectErrorStream(true)
        if (terminal != null) builder.redirectOutput(File(terminal.path))
    }

    fun read(process: Process, log: File, onLine: (String) -> Unit) {
        val input = terminal?.input ?: process.inputStream
        reader = thread(isDaemon = true, name = "scrcpy output") {
            log.printWriter().use { writer ->
                // adb redraws its progress line with carriage returns, which count as line ends here too.
                try {
                    input.bufferedReader().forEachLine { line ->
                        writer.println(line)
                        writer.flush()
                        onLine(line)
                    }
                } catch (_: IOException) {
                    // scrcpy is gone
                }
            }
            terminal?.close()
        }
    }

    /** Call when scrcpy has exited. Waits for the last lines, but not for long: an adb server it started keeps the output open. */
    fun finish() {
        terminal?.hangUp()
        reader?.join(1000)
    }

    companion object {
        fun open() = Output(if (isWindows) null else runCatching { Terminal() }.getOrNull())
    }
}

private class Terminal {
    @Suppress("FunctionName")
    private interface C : Library {
        fun posix_openpt(flags: Int): Int
        fun grantpt(fd: Int): Int
        fun unlockpt(fd: Int): Int
        fun ptsname(fd: Int): String?
        fun open(path: String, flags: Int): Int
        fun read(fd: Int, buffer: ByteArray, count: Long): Long
        fun close(fd: Int): Int
    }

    private val c = Native.load("c", C::class.java)
    private val flags = READ_WRITE or if (isMac) 0x20000 else 0x100 // O_NOCTTY
    private val ours = c.posix_openpt(flags).also { check(it >= 0) }
    val path: String
    private val theirs: Int // kept open until scrcpy exits, because macOS drops unread output once nobody holds this end

    init {
        check(c.grantpt(ours) == 0 && c.unlockpt(ours) == 0)
        path = checkNotNull(c.ptsname(ours))
        theirs = c.open(path, flags).also { check(it >= 0) }
    }

    val input = object : InputStream() {
        override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 1) -1 else it[0].toInt() and 0xff }

        override fun read(target: ByteArray, offset: Int, length: Int): Int {
            val buffer = ByteArray(length)
            val count = c.read(ours, buffer, length.toLong()).toInt()
            if (count <= 0) return -1
            buffer.copyInto(target, offset, 0, count)
            return count
        }
    }

    fun hangUp() { c.close(theirs) }
    fun close() { c.close(ours) }

    private companion object { const val READ_WRITE = 2 }
}

/** Turns scrcpy's log lines about files dropped on the phone window into messages. */
class DropReader {
    private var reason: String? = null

    fun read(line: String): Message? {
        installFailure.find(line)?.let { reason = it.value }
        installing.find(line)?.let { reason = null; return Message("Installing ${name(it)}", isOngoing = true) }
        copying.find(line)?.let { return Message("Copying ${name(it)} to the phone", isOngoing = true) }
        installed.find(line)?.let { return Message("Installed ${name(it)}") }
        copied.find(line)?.let { return Message("Copied ${name(it)} to the phone's Download folder") }
        installFailed.find(line)?.let {
            return Message("Couldn't install ${name(it)}" + reason?.let { code -> " ($code)" }.orEmpty(), isError = true)
        }
        copyFailed.find(line)?.let { return Message("Couldn't copy ${name(it)} to the phone", isError = true) }
        return null
    }

    private fun name(match: MatchResult) = match.groupValues[1].substringAfterLast('/').substringAfterLast('\\')

    private companion object {
        val installing = Regex("""INFO: Installing (.+)\.\.\.$""")
        val installed = Regex("""INFO: (.+) successfully installed$""")
        val installFailed = Regex("""ERROR: Failed to install (.+)$""")
        val installFailure = Regex("""INSTALL_[A-Z_]+""")
        val copying = Regex("""INFO: Pushing (.+)\.\.\.$""")
        val copied = Regex("""INFO: (.+) successfully pushed to /""")
        val copyFailed = Regex("""ERROR: Failed to push (.+) to /""")
    }
}

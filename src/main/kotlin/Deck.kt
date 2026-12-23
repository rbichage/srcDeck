package scrdeck

import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.File
import java.time.LocalDateTime
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.prefs.Preferences
import javax.imageio.ImageIO
import javax.swing.SwingUtilities

class Screenshot(val png: ByteArray) {
    val image: BufferedImage = ImageIO.read(png.inputStream()) ?: throw DeckException("The screenshot couldn't be read.")
}

/** What the app is doing. State is read and changed on the UI thread only; adb runs on workers. */
class Deck(private val prefs: Preferences) {
    var onChange: () -> Unit = {}
    var onPreview: (Screenshot) -> Unit = {}
    var onMessage: (Message) -> Unit = {}

    /** False until the first look for scrcpy, adb and phones is done. */
    var checked = false; private set
    var adb: File? = null; private set
    var scrcpy: File? = null; private set
    var phones: List<Phone> = emptyList(); private set
    var selected: String? = null; private set
    var mirrored: Phone? = null; private set
    var recording = false; private set
    var busy = false; private set
    var lastError: String? = null; private set
    var settings = Settings.load(prefs); private set

    @Volatile private var mirror: Process? = null
    @Volatile private var recorder: Process? = null
    private var restartMirror = false

    private val poller = Executors.newSingleThreadScheduledExecutor { Thread(it).apply { isDaemon = true } }
    private val worker = Executors.newSingleThreadExecutor { Thread(it).apply { isDaemon = true } }

    /** Buttons act on the phone being mirrored, whatever is picked in the menu. */
    val target: Phone? get() = mirrored ?: phones.firstOrNull { it.serial == selected && it.isReady }
    val mirrorPid: Long? get() = mirror?.pid()
    val toolsReady get() = adb != null && scrcpy != null

    fun start() {
        poller.scheduleWithFixedDelay(::poll, 0, 3, TimeUnit.SECONDS)
        Runtime.getRuntime().addShutdownHook(Thread(::shutDown))
    }

    private fun poll() {
        val adb = Tools.findAdb()
        val scrcpy = Tools.findScrcpy()
        val result = runCatching { adb?.let { Phone.parse(String(Tools.run(it, "devices", "-l"))) } ?: emptyList() }
        SwingUtilities.invokeLater {
            val found = result.getOrElse { phones }
            if (checked && adb == this.adb && scrcpy == this.scrcpy && found == phones) return@invokeLater
            checked = true
            this.adb = adb
            this.scrcpy = scrcpy
            phones = found
            if (found.none { it.serial == selected }) selected = (found.firstOrNull { it.isReady } ?: found.firstOrNull())?.serial
            onChange()
        }
    }

    fun select(phone: Phone) {
        selected = phone.serial
        onChange()
    }

    fun changeSettings(new: Settings) {
        val old = settings
        settings = new
        new.store(prefs)
        // scrcpy reads its options at launch, so a running mirror has to restart to pick them up.
        val phone = mirrored
        if (phone != null && old.mirrorArguments(phone) != new.mirrorArguments(phone)) {
            restartMirror = true
            stopMirror()
        }
        onChange()
    }

    // Mirroring

    fun startMirror() {
        if (mirror != null) return
        val phone = target ?: return
        attempt {
            val drops = DropReader()
            mirror = launch("mirror", settings.mirrorArguments(phone), ::mirrorEnded) { line ->
                drops.read(line)?.let { SwingUtilities.invokeLater { onMessage(it) } }
            }
            mirrored = phone
            lastError = null
            onChange()
        }
    }

    fun stopMirror() {
        mirror?.let { process -> worker.execute { Tools.interrupt(process) } }
    }

    private fun mirrorEnded(exitCode: Int) {
        val phone = mirrored
        mirror = null
        mirrored = null
        if (restartMirror) {
            restartMirror = false
            if (phone != null) selected = phone.serial
            return startMirror()
        }
        // The toolbar with the stop button is gone, so finish any recording too.
        recorder?.let { process -> worker.execute { Tools.interrupt(process) } }
        if (exitCode == 0 || (isWindows && exitCode == 1)) onChange() else report(lastLogLine("mirror"), isError = true)
    }

    fun pressKey(key: AndroidKey) = work { adb, phone ->
        Tools.run(adb, "-s", phone.serial, "shell", "input", "keyevent", key.code.toString())
        return@work {}
    }

    // Screenshots

    fun takeScreenshot(action: AfterScreenshot = settings.afterScreenshot) = work { adb, phone ->
        val png = extractPng(Tools.run(adb, "-s", phone.serial, "exec-out", "screencap", "-p"))
            ?: throw DeckException("The phone sent no image. The app on screen may block screenshots.")
        val shot = Screenshot(png)
        return@work {
            when (action) {
                AfterScreenshot.PREVIEW -> onPreview(shot)
                AfterScreenshot.COPY -> copy(shot)
                AfterScreenshot.SAVE -> save(shot)
                AfterScreenshot.COPY_AND_SAVE -> { copy(shot); save(shot) }
            }
        }
    }

    fun copy(shot: Screenshot) = attempt {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(ImageTransfer(shot.image), null)
        report("Screenshot copied")
    }

    fun save(shot: Screenshot) = attempt {
        val file = newFile("Screenshot", "png")
        file.writeBytes(shot.png)
        report("Screenshot saved", file)
    }

    // Recording. A second scrcpy does it, so it can start and stop without touching the mirror.

    fun toggleRecording() {
        recorder?.let { process -> return worker.execute { Tools.interrupt(process) } }
        val phone = target ?: return
        attempt {
            // Windows can't send scrcpy a Ctrl+C from here, and an mkv survives being cut off where an mp4 doesn't.
            val file = newFile("Recording", if (isWindows) "mkv" else "mp4")
            val arguments = listOf(
                "--serial=${phone.serial}", "--no-playback", "--no-window", "--no-control", "--no-audio",
                "--video-bit-rate=${settings.bitrate.mbit}M", "--record=${file.path}",
            )
            recorder = launch("record", arguments, { exitCode -> recordingEnded(file, exitCode) })
            recording = true
            report("Recording")
        }
    }

    private fun recordingEnded(file: File, exitCode: Int) {
        recorder = null
        recording = false
        if (file.length() == 0L) return report(lastLogLine("record"), isError = true)
        if (exitCode == 0 || isWindows) report("Recording saved", file)
        else report("Recording ended early", file, isError = true)
    }

    // Plumbing

    private fun newFile(prefix: String, ext: String): File {
        settings.folder.mkdirs()
        if (!settings.folder.isDirectory) throw DeckException("Can't create ${settings.folder}")
        return File(settings.folder, fileName(prefix, LocalDateTime.now(), ext))
    }

    private fun logFile(name: String) = File(System.getProperty("java.io.tmpdir"), "scrdeck-$name.log")

    private fun lastLogLine(name: String): String {
        val lines = runCatching { logFile(name).readLines() }.getOrDefault(emptyList()).filter { it.isNotBlank() }
        return lines.lastOrNull { "ERROR" in it } ?: lines.lastOrNull() ?: "scrcpy stopped unexpectedly."
    }

    private fun launch(log: String, arguments: List<String>, onExit: (Int) -> Unit, onLine: (String) -> Unit = {}): Process {
        val scrcpy = scrcpy ?: throw DeckException("scrcpy isn't installed.")
        val output = Output.open()
        val process = ProcessBuilder(listOf(scrcpy.path) + arguments)
            .apply(output::attachTo)
            .apply { adb?.let { environment()["ADB"] = it.path } }
            .start()
        process.outputStream.close()
        output.read(process, logFile(log), onLine)
        process.onExit().thenAccept {
            output.finish()
            SwingUtilities.invokeLater { onExit(it.exitValue()) }
        }
        return process
    }

    /** Runs the block on a worker, then the action it returns on the UI thread. */
    private fun work(block: (File, Phone) -> () -> Unit) {
        val adb = adb ?: return
        val phone = target ?: return
        if (busy) return
        busy = true
        onChange()
        worker.execute {
            val result = runCatching { block(adb, phone) }
            SwingUtilities.invokeLater {
                busy = false
                result.onSuccess { attempt(it) }.onFailure { report(it.message ?: "Something went wrong.", isError = true) }
                onChange()
            }
        }
    }

    private fun attempt(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            report(e.message ?: "Something went wrong.", isError = true)
        }
    }

    private fun report(text: String, file: File? = null, isError: Boolean = false) {
        if (isError) lastError = text
        onChange()
        onMessage(Message(text, file, isError))
    }

    private fun shutDown() {
        recorder?.let {
            Tools.interrupt(it)
            it.waitFor(5, TimeUnit.SECONDS) // lets scrcpy finish the file
        }
        mirror?.let(Tools::interrupt)
    }
}

class Message(val text: String, val file: File? = null, val isError: Boolean = false, val isOngoing: Boolean = false)

enum class AndroidKey(val code: Int) { POWER(26), VOLUME_UP(24), VOLUME_DOWN(25), BACK(4), HOME(3), RECENTS(187) }

private class ImageTransfer(private val image: BufferedImage) : Transferable {
    override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.imageFlavor)
    override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.imageFlavor
    override fun getTransferData(flavor: DataFlavor): Any =
        if (isDataFlavorSupported(flavor)) image else throw UnsupportedFlavorException(flavor)
}

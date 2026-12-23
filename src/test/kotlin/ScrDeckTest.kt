package scrdeck

import java.io.File
import java.time.LocalDateTime
import kotlin.test.*

class ScrDeckTest {
    @Test fun parsesPhones() {
        val phones = Phone.parse(
            """
            * daemon started successfully
            List of devices attached
            28291FDH device usb:1-1 product:cheetah model:Pixel_7_Pro device:cheetah transport_id:1
            192.168.1.5:5555 offline transport_id:2
            ABC unauthorized usb:1-2 transport_id:3

            """.trimIndent()
        )
        assertEquals(listOf("28291FDH", "192.168.1.5:5555", "ABC"), phones.map { it.serial })
        assertEquals("Pixel 7 Pro", phones[0].model)
        assertEquals(listOf(true, false, false), phones.map { it.isReady })
        assertTrue(Phone.parse("List of devices attached\r\n\r\n").isEmpty())
    }

    @Test fun findsPngAfterWarning() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2)
        assertContentEquals(png, extractPng("[Warning] displays\n".toByteArray() + png))
        assertContentEquals(png, extractPng(png))
        assertNull(extractPng(ByteArray(0)))
    }

    @Test fun namesFiles() {
        assertEquals("Screenshot 2026-12-23 at 09.05.01.007.png",
            fileName("Screenshot", LocalDateTime.of(2026, 12, 23, 9, 5, 1, 7_000_000), "png"))
    }

    @Test fun turnsSettingsIntoScrcpyArguments() {
        val phone = Phone("S1", "device", "Pixel 7 Pro")
        assertEquals(listOf("--serial=S1", "--window-title=Pixel 7 Pro", "--video-bit-rate=8M"), Settings().mirrorArguments(phone))
        val changed = Settings(audio = false, alwaysOnTop = true, phoneScreenOff = true, resolution = Resolution.HIGH)
        assertEquals(listOf("--max-size=1920", "--no-audio", "--always-on-top", "--turn-screen-off"),
            changed.mirrorArguments(phone).drop(3))
    }

    @Test fun reportsWhatACommandPrinted() {
        if (isWindows) return
        val sh = File("/bin/sh")
        assertEquals("hello", String(Tools.run(sh, "-c", "printf hello")))
        assertEquals("nope", assertFailsWith<DeckException> { Tools.run(sh, "-c", "echo nope >&2; exit 3") }.message)
    }

    @Test fun describesDroppedFiles() {
        val drops = DropReader()
        fun text(line: String) = drops.read(line)?.text
        assertEquals("Installing my app.apk", text("INFO: Installing /Users/me/my app.apk..."))
        assertEquals("Installed my app.apk", text("INFO: /Users/me/my app.apk successfully installed"))
        assertEquals("Copying a.pdf to the phone", text("INFO: Pushing C:\\Users\\me\\a.pdf..."))
        assertEquals("Copied a.pdf to the phone's Download folder", text("INFO: /tmp/a.pdf successfully pushed to /sdcard/Download/"))
        assertEquals("Couldn't copy a.pdf to the phone", text("ERROR: Failed to push /tmp/a.pdf to /sdcard/Download/"))
        assertNull(text("adb: failed to install /tmp/b.apk: Failure [INSTALL_FAILED_VERSION_DOWNGRADE: Downgrade detected]"))
        assertEquals("Couldn't install b.apk (INSTALL_FAILED_VERSION_DOWNGRADE)", text("ERROR: Failed to install /tmp/b.apk"))
        assertNull(text("INFO: Request to push /tmp/a.pdf"))
    }

    @Test fun readsOutputWhileTheProgramRuns() {
        if (isWindows) return
        val log = File.createTempFile("scrdeck", ".log")
        val lines = java.util.concurrent.LinkedBlockingQueue<String>()
        val output = Output.open()
        val process = ProcessBuilder("/bin/sh", "-c", "test -t 1 && echo terminal; read wait; echo last").apply(output::attachTo).start()
        output.read(process, log) { lines.add(it) }
        assertEquals("terminal", lines.poll(5, java.util.concurrent.TimeUnit.SECONDS))
        process.outputStream.close()
        process.waitFor()
        output.finish()
        assertEquals("last", lines.poll())
        assertEquals("terminal\nlast", log.readText().trim())
        log.delete()
    }
}

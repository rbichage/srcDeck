package scrdeck

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class Phone(val serial: String, val state: String, val model: String) {
    val isReady get() = state == "device"

    override fun toString() = when (state) {
        "device" -> model
        "unauthorized" -> "$model (accept the prompt on the phone)"
        else -> "$model ($state)"
    }

    companion object {
        /** Parses the output of `adb devices -l`. */
        fun parse(output: String): List<Phone> = output.lines().mapNotNull { line ->
            if (line.startsWith("List of devices") || line.startsWith("*")) return@mapNotNull null
            val fields = line.trim().split(Regex("\\s+"))
            if (fields.size < 2) return@mapNotNull null
            val model = fields.firstOrNull { it.startsWith("model:") }?.removePrefix("model:")?.replace('_', ' ')
            Phone(fields[0], fields[1], model ?: fields[0])
        }
    }
}

private val pngSignature = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

/** Some phones print a warning before the image, so start at the PNG signature. */
fun extractPng(output: ByteArray): ByteArray? {
    val start = (0..output.size - pngSignature.size).firstOrNull { i ->
        pngSignature.indices.all { output[i + it] == pngSignature[it] }
    } ?: return null
    return output.copyOfRange(start, output.size)
}

private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd 'at' HH.mm.ss.SSS")

fun fileName(prefix: String, time: LocalDateTime, ext: String) = "$prefix ${time.format(stamp)}.$ext"

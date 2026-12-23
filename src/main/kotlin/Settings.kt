package scrdeck

import java.io.File
import java.util.prefs.Preferences

enum class AfterScreenshot(private val label: String) {
    PREVIEW("Show a preview"), COPY("Copy it"), SAVE("Save it"), COPY_AND_SAVE("Copy and save it");
    override fun toString() = label
}

enum class Resolution(private val label: String, val maxSize: Int) {
    ORIGINAL("Original", 0), HIGH("Up to 1920", 1920), MEDIUM("Up to 1280", 1280), LOW("Up to 800", 800);
    override fun toString() = label
}

enum class Bitrate(private val label: String, val mbit: Int) {
    LOW("4 Mbit", 4), MEDIUM("8 Mbit", 8), HIGH("16 Mbit", 16), MAX("32 Mbit", 32);
    override fun toString() = label
}

data class Settings(
    val folder: File = File(System.getProperty("user.home"), "Pictures/ScrDeck"),
    val afterScreenshot: AfterScreenshot = AfterScreenshot.PREVIEW,
    val audio: Boolean = true,
    val alwaysOnTop: Boolean = false,
    val phoneScreenOff: Boolean = false,
    val resolution: Resolution = Resolution.ORIGINAL,
    val bitrate: Bitrate = Bitrate.MEDIUM,
) {
    fun mirrorArguments(phone: Phone): List<String> = buildList {
        add("--serial=${phone.serial}")
        add("--window-title=${phone.model}")
        add("--video-bit-rate=${bitrate.mbit}M")
        if (resolution.maxSize > 0) add("--max-size=${resolution.maxSize}")
        if (!audio) add("--no-audio")
        if (alwaysOnTop) add("--always-on-top")
        if (phoneScreenOff) add("--turn-screen-off")
    }

    fun store(prefs: Preferences) {
        prefs.put("folder", folder.path)
        prefs.put("afterScreenshot", afterScreenshot.name)
        prefs.putBoolean("audio", audio)
        prefs.putBoolean("alwaysOnTop", alwaysOnTop)
        prefs.putBoolean("phoneScreenOff", phoneScreenOff)
        prefs.put("resolution", resolution.name)
        prefs.put("bitrate", bitrate.name)
    }

    companion object {
        fun load(prefs: Preferences): Settings {
            val default = Settings()
            return Settings(
                folder = File(prefs.get("folder", default.folder.path)),
                afterScreenshot = prefs.enum("afterScreenshot", default.afterScreenshot),
                audio = prefs.getBoolean("audio", default.audio),
                alwaysOnTop = prefs.getBoolean("alwaysOnTop", default.alwaysOnTop),
                phoneScreenOff = prefs.getBoolean("phoneScreenOff", default.phoneScreenOff),
                resolution = prefs.enum("resolution", default.resolution),
                bitrate = prefs.enum("bitrate", default.bitrate),
            )
        }

        private inline fun <reified T : Enum<T>> Preferences.enum(key: String, default: T): T =
            enumValues<T>().firstOrNull { it.name == get(key, null) } ?: default
    }
}

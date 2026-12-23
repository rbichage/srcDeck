package scrdeck

import com.formdev.flatlaf.FlatDarkLaf
import com.formdev.flatlaf.FlatLaf
import com.formdev.flatlaf.FlatLightLaf
import java.awt.Color
import java.util.concurrent.TimeUnit
import javax.swing.UIManager

/** The app's colours, in a light and a dark set. */
enum class Theme(
    val background: Color, val card: Color, val control: Color, val line: Color, val text: Color, val muted: Color,
    val accent: Color, val onAccent: Color, val switchOff: Color, val ready: Color,
) {
    LIGHT(
        background = Color(0xF1F2F4), card = Color(0xFFFFFF), control = Color(0xF5F6F8), line = Color(0xDFE2E7),
        text = Color(0x17191D), muted = Color(0x5A626E), accent = Color(0x2F62D9), onAccent = Color(0xFFFFFF),
        switchOff = Color(0x8A929E), ready = Color(0x1F8A4C),
    ),
    DARK(
        background = Color(0x1B1D21), card = Color(0x25282D), control = Color(0x30343A), line = Color(0x3A3F47),
        text = Color(0xF1F3F6), muted = Color(0xA8B0BC), accent = Color(0x8FB4FF), onAccent = Color(0x0E1B33),
        switchOff = Color(0x565D68), ready = Color(0x5CC98A),
    );

    /** Restyles the standard controls and every open window. */
    fun apply() {
        UIManager.put("Component.arc", 14)
        UIManager.put("Button.arc", 14)
        UIManager.put("Component.focusWidth", 1)
        UIManager.put("ComboBox.background", control)
        UIManager.put("ComboBox.buttonBackground", control)
        UIManager.put("ComboBox.popupBackground", card)
        UIManager.put("ComboBox.padding", java.awt.Insets(4, 10, 4, 6))
        UIManager.put("ComboBox.buttonStyle", "none")
        UIManager.put("Component.borderColor", line)
        UIManager.put("Component.accentColor", accent)
        UIManager.put("Panel.background", background)
        UIManager.put("Label.foreground", text)
        if (this == DARK) FlatDarkLaf.setup() else FlatLightLaf.setup()
        FlatLaf.updateUI()
    }

    companion object {
        /** Asks the system whether it's in dark mode. It runs a command, so call it off the UI thread. */
        fun ofSystem(): Theme = if (runCatching { isSystemDark() }.getOrDefault(true)) DARK else LIGHT

        private fun isSystemDark(): Boolean = when {
            // This setting only exists in dark mode.
            isMac -> "Dark" in ask("defaults", "read", "-g", "AppleInterfaceStyle")
            isWindows -> "0x0" in ask(
                "reg", "query", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize", "/v", "AppsUseLightTheme",
            )
            else -> "dark" in ask("gsettings", "get", "org.gnome.desktop.interface", "color-scheme")
        }

        private fun ask(vararg command: String): String {
            val process = ProcessBuilder(*command).redirectErrorStream(true).start()
            process.outputStream.close()
            if (!process.waitFor(3, TimeUnit.SECONDS)) process.destroyForcibly()
            return process.inputStream.bufferedReader().readText()
        }
    }
}

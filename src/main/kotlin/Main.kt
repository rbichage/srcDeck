package scrdeck

import com.formdev.flatlaf.FlatDarkLaf
import java.util.prefs.Preferences
import javax.swing.SwingUtilities
import javax.swing.UIManager

fun main() {
    if (isMac) System.setProperty("apple.awt.application.name", "ScrDeck")
    SwingUtilities.invokeLater {
        UIManager.put("Button.arc", 10)
        UIManager.put("Component.arc", 10)
        FlatDarkLaf.setup()
        val deck = Deck(Preferences.userRoot().node("scrdeck"))
        val launcher = Launcher(deck)
        val toolbar = Toolbar(deck)
        deck.onChange = {
            launcher.refresh()
            toolbar.refresh()
        }
        deck.onMessage = toolbar::show
        deck.onPreview = { PreviewWindow(deck, it, toolbar::spotFor).isVisible = true }
        launcher.refresh()
        launcher.isVisible = true
        deck.start()
    }
}

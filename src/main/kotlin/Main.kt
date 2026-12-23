package scrdeck

import java.util.prefs.Preferences
import javax.swing.SwingUtilities

fun main() {
    if (isMac) {
        System.setProperty("apple.awt.application.name", "ScrDeck")
        System.setProperty("apple.awt.application.appearance", "system")
    }
    val theme = Theme.ofSystem()
    SwingUtilities.invokeLater {
        theme.apply()
        val deck = Deck(Preferences.userRoot().node("scrdeck"))
        val home = Home(deck, theme)
        val toolbar = Toolbar(deck, home::open)
        deck.onChange = {
            home.refresh()
            toolbar.refresh()
        }
        deck.onMessage = { if (toolbar.isVisible) toolbar.show(it) else home.show(it) }
        deck.onPreview = { PreviewWindow(deck, it, toolbar::spotFor).isVisible = true }
        home.isVisible = true
        deck.start()
    }
}

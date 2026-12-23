package scrdeck

import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import javax.swing.*

/** Picks a phone. It hides while the phone is mirrored and comes back when the phone window closes. */
class Launcher(private val deck: Deck) : JFrame("ScrDeck") {
    private val phones = JComboBox<Phone>()
    private val mirror = JButton("Mirror").apply { addActionListener { deck.startMirror() } }
    private val note = JTextArea().apply {
        isEditable = false
        isOpaque = false
        lineWrap = true
        wrapStyleWord = true
        border = null
    }
    private var updating = false

    init {
        defaultCloseOperation = EXIT_ON_CLOSE
        isResizable = false
        phones.addActionListener { if (!updating) (phones.selectedItem as? Phone)?.let(deck::select) }
        val settings = JButton(DeckIcon.SETTINGS).apply {
            toolTipText = "Settings"
            addActionListener { SettingsDialog(deck).isVisible = true }
        }
        contentPane = JPanel(BorderLayout(8, 12)).apply {
            border = BorderFactory.createEmptyBorder(20, 20, 20, 20)
            add(phones, BorderLayout.CENTER)
            add(settings, BorderLayout.EAST)
            add(JPanel(BorderLayout(0, 12)).apply {
                add(mirror, BorderLayout.NORTH)
                add(note, BorderLayout.CENTER)
            }, BorderLayout.SOUTH)
        }
        phones.preferredSize = Dimension(260, 34)
        mirror.preferredSize = Dimension(0, 34)
        note.setSize(300, 1)
        rootPane.defaultButton = mirror
        pack()
        setLocationRelativeTo(null)
    }

    fun refresh() {
        updating = true
        phones.model = DefaultComboBoxModel(deck.phones.toTypedArray())
        phones.selectedItem = deck.phones.firstOrNull { it.serial == deck.selected }
        updating = false
        phones.isEnabled = deck.phones.isNotEmpty()
        mirror.isEnabled = deck.toolsReady && deck.target != null
        val text = when {
            !deck.toolsReady -> "Install this first:\n${Tools.installHelp(deck.adb, deck.scrcpy)}"
            deck.phones.isEmpty() -> "Plug in your phone with USB debugging on."
            else -> deck.lastError
        }
        note.isVisible = text != null
        note.text = text.orEmpty()
        note.foreground = if (deck.toolsReady && deck.phones.isNotEmpty()) Color(0xFF6B68) else UIManager.getColor("Label.foreground")
        if (isDisplayable) pack()
        val show = deck.mirrored == null
        if (isVisible != show && (isDisplayable || !show)) isVisible = show
    }
}

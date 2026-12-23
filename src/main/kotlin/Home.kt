package scrdeck

import com.formdev.flatlaf.util.SystemFileChooser
import java.awt.BorderLayout
import java.awt.Desktop
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import java.net.URI
import javax.swing.*

private const val PAGE_WIDTH = 520

/**
 * The start window: the connected phones, with the settings under them.
 * It hides when mirroring starts, comes back when it stops, and opens from the toolbar's settings button.
 */
class Home(private val deck: Deck, private var theme: Theme) : JFrame("ScrDeck") {
    private val phones = JPanel(BorderLayout()).apply { isOpaque = false; alignmentX = LEFT_ALIGNMENT }
    private var shownPhones: Any? = null
    private var mirroring = false
    private var notice: Message? = null

    init {
        defaultCloseOperation = DO_NOTHING_ON_CLOSE
        rootPane.isFocusable = true
        isResizable = false
        if (isMac) {
            rootPane.putClientProperty("apple.awt.fullWindowContent", true)
            rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
        }
        addWindowListener(object : WindowAdapter() {
            override fun windowClosing(e: WindowEvent) {
                if (deck.mirrored != null) isVisible = false else System.exit(0)
            }

            // Otherwise the first menu starts out looking selected.
            override fun windowOpened(e: WindowEvent) { rootPane.requestFocusInWindow() }

            override fun windowActivated(e: WindowEvent) = followSystemTheme()
        })
        build()
        setLocationRelativeTo(null)
    }

    fun refresh() {
        if (deck.mirrored != null != mirroring) {
            mirroring = deck.mirrored != null
            if (mirroring) notice = null
            isVisible = !mirroring
        }
        showPhones()
    }

    fun show(message: Message) {
        notice = message
        showPhones()
    }

    fun open() {
        isVisible = true
        toFront()
    }

    private fun followSystemTheme() = Thread {
        val system = Theme.ofSystem()
        SwingUtilities.invokeLater {
            if (system != theme) {
                theme = system
                theme.apply()
                build()
            }
        }
    }.apply { isDaemon = true }.start()

    private fun build() {
        shownPhones = null
        val page = Page().apply {
            background = theme.background
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = BorderFactory.createEmptyBorder(if (isMac) 40 else 20, 24, 24, 24)
            add(phones)
            add(heading("Screenshots"))
            add(screenshotSettings())
            add(heading("Phone window"))
            add(windowSettings())
        }
        contentPane = JScrollPane(page, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER).apply {
            border = null
            viewport.background = theme.background
            verticalScrollBar.unitIncrement = 16
        }
        showPhones()
    }

    // Phones

    private fun showPhones() {
        val now = listOf(theme, deck.phones, deck.mirrored, deck.checked, deck.adb == null, deck.scrcpy == null, deck.lastError, notice)
        if (now == shownPhones) return
        shownPhones = now
        phones.removeAll()
        phones.add(
            Card(theme).apply {
                when {
                    !deck.checked -> addRow(line("Looking for phones"))
                    !deck.toolsReady -> addRow(installHelp())
                    deck.phones.isEmpty() -> addRow(plugInHelp())
                    else -> {
                        deck.phones.forEach { addRow(phoneRow(it)) }
                        addRow(line(notice?.text ?: deck.lastError ?: "Plug in another phone and it shows up here."))
                    }
                }
            },
        )
        fit()
    }

    private fun phoneRow(phone: Phone): JComponent {
        val isMirrored = deck.mirrored?.serial == phone.serial
        val state = when {
            isMirrored -> label("Mirroring now", theme.muted).apply { icon = Dot(java.awt.Color(0xE5484D)) }
            phone.isReady -> label("Connected by ${phone.connection}", theme.muted).apply { icon = Dot(theme.ready) }
            phone.state == "unauthorized" -> label("Unlock the phone and tap Allow", theme.muted).apply { icon = Dot(theme.switchOff) }
            else -> label("Not responding (${phone.state})", theme.muted).apply { icon = Dot(theme.switchOff) }
        }
        state.iconTextGap = 8
        val button = when {
            isMirrored -> ActionButton(theme, "Stop mirroring", DeckIcon.STOP_SQUARE) { deck.stopMirror() }
            else -> ActionButton(theme, "Mirror", DeckIcon.PLAY, main = true) {
                deck.select(phone)
                deck.startMirror()
            }.apply {
                isVisible = phone.isReady && deck.mirrored == null
                if (isVisible) this@Home.rootPane.defaultButton = this
            }
        }
        val text = Box.createVerticalBox().apply {
            add(Box.createVerticalGlue())
            add(label(phone.model, theme.text, 23f, bold = true).leftAligned())
            add(Box.createVerticalStrut(4))
            add(state.leftAligned())
            add(Box.createVerticalStrut(12))
            add(button.leftAligned())
            add(Box.createVerticalGlue())
        }
        return JPanel(BorderLayout(20, 0)).apply {
            border = BorderFactory.createEmptyBorder(20, 20, 20, 20)
            add(PhonePicture(theme), BorderLayout.WEST)
            add(text, BorderLayout.CENTER)
        }
    }

    private fun plugInHelp() = help(
        "Plug in your phone",
        "<ol style='margin-left:20px'><li>In Settings, open About phone and tap Build number seven times.</li>" +
            "<li>Search Settings for USB debugging and turn it on.</li>" +
            "<li>Connect the cable, then tap Allow on the phone.</li></ol>",
        label("Looking for phones", theme.muted),
    )

    private fun installHelp(): JComponent {
        val missing = listOfNotNull("scrcpy".takeIf { deck.scrcpy == null }, "adb".takeIf { deck.adb == null })
        val why = when (missing.singleOrNull()) {
            "scrcpy" -> "ScrDeck uses it to show your phone."
            "adb" -> "ScrDeck uses it to talk to your phone."
            else -> "ScrDeck uses them to talk to your phone and show it."
        }
        val command = Tools.installHelp(deck.adb, deck.scrcpy)
        val buttons = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
            isOpaque = false
            if (command != null) {
                add(ActionButton(theme, "Copy command", main = true) {
                    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(command), null)
                })
                add(Box.createHorizontalStrut(10))
            }
            add(ActionButton(theme, "Install guide") {
                val page = if (deck.scrcpy == null) "https://github.com/Genymobile/scrcpy#get-the-app"
                else "https://developer.android.com/tools/releases/platform-tools"
                Desktop.getDesktop().browse(URI(page))
            })
        }
        val how = if (command == null) "Follow the guide" else "Run this in ${if (isMac) "Terminal" else "a terminal"}"
        return help(
            "Install ${missing.joinToString(" and ")}",
            "$why $how, and this window updates by itself." +
                command?.let { "<br><br><code>${it.replace("\n", "<br>")}</code>" }.orEmpty(),
            buttons,
        )
    }

    private fun help(title: String, body: String, footer: JComponent) = JPanel(BorderLayout(0, 12)).apply {
        border = BorderFactory.createEmptyBorder(22, 22, 20, 22)
        add(label(title, theme.text, 23f, bold = true), BorderLayout.NORTH)
        add(label("<html><div width=400>$body</div></html>", theme.text), BorderLayout.CENTER)
        add(JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply { isOpaque = false; add(footer) }, BorderLayout.SOUTH)
    }

    private fun line(text: String) = JPanel(BorderLayout(12, 0)).apply {
        border = BorderFactory.createEmptyBorder(14, 20, 14, 20)
        val isError = text == deck.lastError && notice == null || notice?.isError == true
        val safe = text.take(300).replace("&", "&amp;").replace("<", "&lt;")
        add(label("<html><div width=300>$safe</div></html>", if (isError) theme.text else theme.muted, 13f), BorderLayout.CENTER)
        notice?.file?.let { file -> add(ActionButton(theme, "Show file") { reveal(file) }, BorderLayout.EAST) }
    }

    // Settings. Each change applies right away.

    private fun screenshotSettings() = Card(theme).apply {
        addSetting("After a screenshot", choice(AfterScreenshot.values(), deck.settings.afterScreenshot) { copy(afterScreenshot = it) })
        val where = label(deck.settings.folder.shortPath(), theme.muted, 13f)
        addSetting("Save to", ActionButton(theme, "Choose", DeckIcon.FOLDER) {
            val chooser = SystemFileChooser(deck.settings.folder).apply { fileSelectionMode = SystemFileChooser.DIRECTORIES_ONLY }
            if (chooser.showOpenDialog(this@Home) == SystemFileChooser.APPROVE_OPTION) {
                deck.changeSettings(deck.settings.copy(folder = chooser.selectedFile))
                where.text = chooser.selectedFile.shortPath()
            }
        }.apply { preferredSize = Dimension(172, 40) }, where)
    }

    private fun windowSettings() = Card(theme).apply {
        addSetting("Resolution", choice(Resolution.values(), deck.settings.resolution) { copy(resolution = it) })
        addSetting("Bitrate", choice(Bitrate.values(), deck.settings.bitrate) { copy(bitrate = it) })
        addSetting("Play phone audio here", switch(deck.settings.audio) { copy(audio = it) })
        addSetting("Keep the phone window on top", switch(deck.settings.alwaysOnTop) { copy(alwaysOnTop = it) })
        addSetting("Turn the phone's screen off", switch(deck.settings.phoneScreenOff) { copy(phoneScreenOff = it) })
    }

    private fun <T> choice(options: Array<T>, now: T, change: Settings.(T) -> Settings) = JComboBox(options).apply {
        selectedItem = now
        preferredSize = Dimension(172, 40)
        font = font.deriveFont(14f)
        addActionListener {
            @Suppress("UNCHECKED_CAST")
            deck.changeSettings(deck.settings.change(selectedItem as T))
        }
    }

    private fun switch(now: Boolean, change: Settings.(Boolean) -> Settings) =
        Switch(theme, now) { deck.changeSettings(deck.settings.change(it)) }

    // Layout

    private fun heading(text: String) = label(text, theme.muted, 13f, bold = true).leftAligned().apply {
        border = BorderFactory.createEmptyBorder(22, 4, 8, 0)
    }

    private fun fit() {
        val page = (contentPane as? JScrollPane)?.viewport?.view ?: return
        page.revalidate()
        val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds.height
        contentPane.preferredSize = Dimension(PAGE_WIDTH, minOf(page.preferredSize.height, screen - 60))
        pack()
        repaint()
    }

    /** Fills the window's width, so rows never scroll sideways. */
    private class Page : JPanel(), Scrollable {
        override fun getPreferredScrollableViewportSize(): Dimension = preferredSize
        override fun getScrollableUnitIncrement(visible: Rectangle, orientation: Int, direction: Int) = 16
        override fun getScrollableBlockIncrement(visible: Rectangle, orientation: Int, direction: Int) = visible.height
        override fun getScrollableTracksViewportWidth() = true
        override fun getScrollableTracksViewportHeight() = parent.height > preferredSize.height
    }
}

private fun <T : JComponent> T.leftAligned() = apply { alignmentX = JComponent.LEFT_ALIGNMENT }

private fun File.shortPath(): String {
    val home = System.getProperty("user.home")
    return if (path.startsWith(home + File.separator)) "~" + path.removePrefix(home) else path
}

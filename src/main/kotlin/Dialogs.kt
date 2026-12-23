package scrdeck

import com.formdev.flatlaf.util.SystemFileChooser
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Dimension
import java.awt.Graphics
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.GridLayout
import java.awt.Image
import java.awt.Insets
import java.awt.Point
import java.awt.Toolkit
import java.awt.event.ActionEvent
import java.awt.event.KeyEvent
import javax.swing.*

class PreviewWindow(private val deck: Deck, private val shot: Screenshot, place: (Dimension) -> Point) : JFrame("Screenshot") {
    init {
        defaultCloseOperation = DISPOSE_ON_CLOSE
        val copy = JButton("Copy").apply { addActionListener { deck.copy(shot); dispose() } }
        val save = JButton("Save").apply { addActionListener { deck.save(shot); dispose() } }
        contentPane = JPanel(BorderLayout(0, 12)).apply {
            border = BorderFactory.createEmptyBorder(12, 12, 12, 12)
            add(Picture(shot.image), BorderLayout.CENTER)
            add(JPanel(GridLayout(1, 2, 8, 0)).apply { add(copy); add(save) }, BorderLayout.SOUTH)
        }
        val command = Toolkit.getDefaultToolkit().menuShortcutKeyMaskEx
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_C, command), copy::doClick)
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_S, command), save::doClick)
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), ::dispose)
        rootPane.defaultButton = copy
        pack()
        isAlwaysOnTop = true
        location = place(size)
    }

    private fun bind(key: KeyStroke, action: () -> Unit) {
        rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, key)
        rootPane.actionMap.put(key, object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = action()
        })
    }

    private class Picture(private val image: Image) : JComponent() {
        private var scaled: Image? = null

        init {
            val w = image.getWidth(null)
            val h = image.getHeight(null)
            val scale = minOf(560.0 / maxOf(w, h), 1.0)
            preferredSize = Dimension((w * scale).toInt(), (h * scale).toInt())
        }

        override fun paintComponent(g: Graphics) {
            // Scale to real screen pixels so it stays sharp on Retina and HiDPI displays.
            val density = graphicsConfiguration.defaultTransform.scaleX
            val picture = scaled ?: image.getScaledInstance(
                (preferredSize.width * density).toInt(), (preferredSize.height * density).toInt(), Image.SCALE_SMOOTH,
            ).let { ImageIcon(it).image }.also { scaled = it }
            g.drawImage(picture, (width - preferredSize.width) / 2, 0, preferredSize.width, preferredSize.height, null)
        }
    }
}

class SettingsDialog(deck: Deck) : JDialog(null as JFrame?, "Settings", true) {
    init {
        val now = deck.settings
        var folder = now.folder
        val after = JComboBox(AfterScreenshot.values()).apply { selectedItem = now.afterScreenshot }
        val folderButton = JButton(folder.name).apply {
            toolTipText = folder.path
            addActionListener {
                // The system's own folder picker. It mustn't open behind this window.
                val chooser = SystemFileChooser(folder).apply { fileSelectionMode = SystemFileChooser.DIRECTORIES_ONLY }
                this@SettingsDialog.isAlwaysOnTop = false
                val choice = chooser.showOpenDialog(this@SettingsDialog)
                this@SettingsDialog.isAlwaysOnTop = true
                if (choice == SystemFileChooser.APPROVE_OPTION) {
                    folder = chooser.selectedFile
                    text = folder.name
                    toolTipText = folder.path
                }
            }
        }
        val resolution = JComboBox(Resolution.values()).apply { selectedItem = now.resolution }
        val bitrate = JComboBox(Bitrate.values()).apply { selectedItem = now.bitrate }
        val audio = JCheckBox("Play phone audio here", now.audio)
        val onTop = JCheckBox("Keep the phone window on top", now.alwaysOnTop)
        val screenOff = JCheckBox("Turn the phone's screen off", now.phoneScreenOff)

        val form = JPanel(GridBagLayout())
        var row = 0
        fun add(label: String?, field: Component) {
            val at = GridBagConstraints().apply { gridy = row++; insets = Insets(4, 4, 4, 4); fill = GridBagConstraints.HORIZONTAL }
            if (label != null) form.add(JLabel(label), at)
            form.add(field, at.apply { gridx = if (label != null) 1 else 0; gridwidth = if (label != null) 1 else 2; weightx = 1.0 })
        }
        add("After a screenshot", after)
        add("Save to", folderButton)
        add("Resolution", resolution)
        add("Bitrate", bitrate)
        add(null, audio)
        add(null, onTop)
        add(null, screenOff)

        val cancel = JButton("Cancel").apply { addActionListener { dispose() } }
        val save = JButton("Save").apply {
            addActionListener {
                deck.changeSettings(
                    Settings(
                        folder, after.selectedItem as AfterScreenshot, audio.isSelected, onTop.isSelected,
                        screenOff.isSelected, resolution.selectedItem as Resolution, bitrate.selectedItem as Bitrate,
                    )
                )
                dispose()
            }
        }
        contentPane = JPanel(BorderLayout(0, 12)).apply {
            border = BorderFactory.createEmptyBorder(16, 16, 16, 16)
            add(form, BorderLayout.CENTER)
            add(JPanel(GridLayout(1, 2, 8, 0)).apply { add(cancel); add(save) }, BorderLayout.SOUTH)
        }
        rootPane.defaultButton = save
        pack()
        isAlwaysOnTop = true
        setLocationRelativeTo(null)
    }
}
